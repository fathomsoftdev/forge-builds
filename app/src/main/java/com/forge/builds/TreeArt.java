package com.forge.builds;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Rect;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * GGG's official passive tree art (github.com/grindinggear/poe2-skilltree-export @ 73854d1), as indexed by
 * scripts/prepare-tree-art.mjs. Sheets are decoded off the UI thread only when the tree is first shown, so
 * the art never adds to app startup; class and ascendancy backgrounds are cut out of their sheets on demand.
 */
final class TreeArt {
  static final String[] KINDS={"normal","notable","keystone"};
  private static TreeArt instance;
  static synchronized TreeArt get(Context context){if(instance==null)instance=new TreeArt(context.getApplicationContext());return instance;}

  private final Context context;
  private final ExecutorService io=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"tree-art");t.setPriority(Thread.MIN_PRIORITY);return t;});
  private final ArrayList<Runnable> listeners=new ArrayList<>();
  private volatile boolean ready,started;
  Bitmap skills,skillsInactive,frames,masteryActive,masteryInactive;
  final HashMap<String,HashMap<String,Rect>> icons=new HashMap<>(),iconsInactive=new HashMap<>();
  final HashMap<String,Rect> frameRects=new HashMap<>(),masteryOn=new HashMap<>(),masteryOff=new HashMap<>();
  final HashMap<String,String[]> kindOverlay=new HashMap<>();
  final HashMap<String,HashMap<Integer,String[]>> overrides=new HashMap<>();
  /** Mastery group-centre art: x, y, effect path, member node hashes. */
  final ArrayList<Object[]> masteries=new ArrayList<>();
  private JSONObject backgrounds;private Rect startCircle;
  private final LinkedHashMap<String,Bitmap> cutouts=new LinkedHashMap<String,Bitmap>(4,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,Bitmap> e){return size()>3;}};
  private final HashSet<String> pending=new HashSet<>();
  private TreeArt(Context context){this.context=context;}

  boolean ready(){return ready;}
  /** Starts decoding on first use; {@code done} runs on the art thread when the sheets are ready. */
  synchronized void load(Runnable done){if(ready){done.run();return;}listeners.add(done);if(started)return;started=true;io.execute(this::decode);}

  private void decode(){
    try{
      JSONObject index=new JSONObject(text("tree-art/index.json"));
      for(String kind:KINDS){icons.put(kind,rects(index.getJSONObject("icons").getJSONObject(kind),1));iconsInactive.put(kind,rects(index.getJSONObject("iconsInactive").getJSONObject(kind),1));}
      frameRects.putAll(rects(index.getJSONObject("frames"),1));
      masteryOn.putAll(rects(index.getJSONObject("masteryActive"),2));masteryOff.putAll(rects(index.getJSONObject("masteryInactive"),2));
      JSONObject kinds=index.getJSONObject("kindOverlay");for(Iterator<String> it=kinds.keys();it.hasNext();){String k=it.next();kindOverlay.put(k,overlay(kinds.getJSONObject(k)));}
      JSONObject owners=index.getJSONObject("overrides");for(Iterator<String> it=owners.keys();it.hasNext();){String owner=it.next();JSONObject pairs=owners.getJSONObject(owner);HashMap<Integer,String[]> map=new HashMap<>();for(Iterator<String> p=pairs.keys();p.hasNext();){String hash=p.next();JSONArray v=pairs.getJSONArray(hash);map.put(Integer.parseInt(hash),new String[]{v.getString(0),v.getString(1)});}overrides.put(owner,map);}
      JSONArray list=index.getJSONArray("masteries");for(int i=0;i<list.length();i++){JSONArray m=list.getJSONArray(i);JSONArray members=m.getJSONArray(3);int[] ids=new int[members.length()];for(int j=0;j<ids.length;j++)ids[j]=members.getInt(j);masteries.add(new Object[]{(float)m.getDouble(0),(float)m.getDouble(1),m.getString(2),ids});}
      backgrounds=index.getJSONObject("backgrounds");startCircle=rect(index.getJSONObject("startCircle").getJSONArray("bg"),1);
      // Icons and frames at the export's full sheet resolution; the large mastery patterns are faint backdrop art, so half resolution.
      skills=bitmap("tree-art/skills.webp",1);skillsInactive=bitmap("tree-art/skills-disabled.webp",1);frames=bitmap("tree-art/frame.webp",1);
      masteryActive=bitmap("tree-art/mastery-effect-active.webp",2);masteryInactive=bitmap("tree-art/mastery-effect-disabled.webp",2);
      ready=skills!=null&&skillsInactive!=null&&frames!=null;
    }catch(Exception e){ready=false;}
    ArrayList<Runnable> done;synchronized(this){done=new ArrayList<>(listeners);listeners.clear();}
    for(Runnable r:done)r.run();
  }

  /** Icon rect for a node: its own kind first, then any kind holding the same art. 0.5 paths say .dds, the export .png. */
  Rect icon(String kind,String path,boolean active){
    if(path==null||path.isEmpty())return null;if(path.endsWith(".dds"))path=path.substring(0,path.length()-4)+".png";
    HashMap<String,HashMap<String,Rect>> set=active?icons:iconsInactive;
    HashMap<String,Rect> own=set.get(kind);Rect r=own==null?null:own.get(path);if(r!=null)return r;
    for(String k:KINDS){HashMap<String,Rect> m=set.get(k);if(m!=null&&(r=m.get(path))!=null)return r;}
    return null;
  }
  boolean hasBackground(String image){return backgrounds!=null&&image!=null&&backgrounds.has(image);}
  /** A class/ascendancy background (or the start circle when {@code image} is null), cut from its sheet off the UI thread. */
  Bitmap background(String image,Runnable changed){
    String key=image==null?"startNode:MainCircle":image;
    synchronized(cutouts){Bitmap b=cutouts.get(key);if(b!=null||pending.contains(key))return b;pending.add(key);}
    io.execute(()->{Bitmap b=null;try{
      String file;Rect r;if(image==null){file="group-background.webp";r=startCircle;}else{JSONObject bg=backgrounds.getJSONObject(image);file=bg.getString("file");r=rect(bg.getJSONArray("rect"),1);}
      try(InputStream in=context.getAssets().open("tree-art/"+file)){
        @SuppressWarnings("deprecation") BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(in,false);
        BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=2;b=decoder.decodeRegion(r,o);decoder.recycle();}
    }catch(Exception ignored){}
      synchronized(cutouts){pending.remove(key);if(b!=null)cutouts.put(key,b);}if(b!=null)changed.run();});
    return null;
  }

  private static String[] overlay(JSONObject o){return new String[]{o.optString("alloc"),o.optString("path"),o.optString("unalloc")};}
  private static Rect rect(JSONArray a,int sample){int x=a.optInt(0)/sample,y=a.optInt(1)/sample;return new Rect(x,y,x+Math.max(1,a.optInt(2)/sample),y+Math.max(1,a.optInt(3)/sample));}
  private static HashMap<String,Rect> rects(JSONObject o,int sample){HashMap<String,Rect> m=new HashMap<>();for(Iterator<String> it=o.keys();it.hasNext();){String k=it.next();m.put(k,rect(o.optJSONArray(k),sample));}return m;}
  private Bitmap bitmap(String path,int sample){try(InputStream in=context.getAssets().open(path)){BitmapFactory.Options o=new BitmapFactory.Options();o.inScaled=false;o.inSampleSize=sample;return BitmapFactory.decodeStream(in,null,o);}catch(Exception e){return null;}}
  private String text(String path)throws Exception{try(InputStream in=context.getAssets().open(path)){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[65536];int n;while((n=in.read(buf))>0)out.write(buf,0,n);return new String(out.toByteArray(),StandardCharsets.UTF_8);}}
}
