package com.forge.builds;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.util.AtomicFile;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/** Original item artwork, loaded by exact source identity with bounded decoding. */
final class ItemIcons {
  private final Context context;
  private JSONObject names=new JSONObject(),aliases=new JSONObject();
  private final ExecutorService io=Executors.newFixedThreadPool(2);
  private final Handler main=new Handler(Looper.getMainLooper());
  private final HashMap<String,ArrayList<Ready>> pending=new HashMap<>();
  private final HashSet<String> missing=new HashSet<>();private volatile boolean closed;
  private interface Ready{void accept(Bitmap bitmap);}
  private final LruCache<String,Bitmap> images=new LruCache<String,Bitmap>(4*1024*1024){
    @Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}
  };
  ItemIcons(Context context){
    this.context=context.getApplicationContext();
    try(InputStream in=context.getAssets().open("art/items/index.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
      byte[] buffer=new byte[4096];int count;while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
      names=new JSONObject(out.toString("UTF-8"));
    }catch(Exception ignored){}
    try(InputStream in=context.getAssets().open("data/item-icon-aliases.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
      byte[] buffer=new byte[4096];int count;while((count=in.read(buffer))!=-1)out.write(buffer,0,count);aliases=new JSONObject(out.toString("UTF-8"));
    }catch(Exception ignored){}
  }
  private String name(JSONObject item){String name=item.optString("iconName");if(name.isEmpty())name=item.optString("baseName");return name;}
  private String bundledFile(JSONObject item){
    String file=names.optString(name(item),"");
    if((item.optString("rarity").equalsIgnoreCase("UNIQUE")||item.optString("rarity").equalsIgnoreCase("RELIC"))&&names.has(item.optString("name")))file=names.optString(item.optString("name"));
    return file.matches("[A-Za-z0-9_-]+\\.(png|webp)")?file:"";
  }
  Bitmap get(JSONObject item){String file=bundledFile(item);return images.get(file.isEmpty()?"remote:"+name(item):file);}
  private Bitmap decode(byte[] bytes){
    BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
    if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>4096||bounds.outHeight>4096)throw new IllegalArgumentException("Invalid item artwork");
    BitmapFactory.Options options=new BitmapFactory.Options();options.inScaled=false;options.inSampleSize=1;while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>384)options.inSampleSize*=2;
    Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(bitmap==null)throw new IllegalArgumentException("Unreadable item artwork");return bitmap;
  }
  /** Native image view; unavailable art retains an explicit text fallback. */
  View view(Context owner,JSONObject item){
    Ui ui=new Ui(owner);FrameLayout frame=new FrameLayout(owner);ImageView image=new ImageView(owner);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);frame.addView(image,new FrameLayout.LayoutParams(-1,-1));
    StringBuilder letters=new StringBuilder();for(String word:item.optString("baseName",item.optString("name")).split(" "))if(!word.isEmpty()&&letters.length()<3)letters.append(word.charAt(0));
    TextView fallback=ui.text(letters.length()==0?"?":letters.toString(),15,Ui.MUTED);fallback.setGravity(Gravity.CENTER);fallback.setContentDescription("Item artwork unavailable");frame.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
    Ready ready=bitmap->{if(bitmap!=null&&!closed){image.setImageBitmap(bitmap);fallback.setVisibility(View.GONE);}};
    Bitmap offline=get(item);if(offline!=null)ready.accept(offline);else load(name(item),bundledFile(item),ready);return frame;
  }
  private void load(String name,String bundled,Ready ready){
    String requestKey=bundled.isEmpty()?"remote:"+name:bundled;
    synchronized(pending){if(closed||missing.contains(requestKey)||name.isEmpty())return;if(pending.containsKey(requestKey)){pending.get(requestKey).add(ready);return;}if(pending.size()>=64)return;ArrayList<Ready> callbacks=new ArrayList<>();callbacks.add(ready);pending.put(requestKey,callbacks);}
    io.execute(()->{
      Bitmap bitmap=null;boolean confirmedMissing=false;
      try{
        if(!bundled.isEmpty()){
          try(InputStream in=context.getAssets().open("art/items/"+bundled);ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buffer=new byte[8192];int count;while((count=in.read(buffer))!=-1){if(bytes.size()+count>1024*1024)throw new IllegalArgumentException("Artwork too large");bytes.write(buffer,0,count);}bitmap=decode(bytes.toByteArray());
          }
        }else{
          String title=ItemArtSource.title(name,aliases.optString(name));StringBuilder key=new StringBuilder();for(byte value:MessageDigest.getInstance("SHA-256").digest(title.getBytes("UTF-8")))key.append(String.format(java.util.Locale.ROOT,"%02x",value&255));
          File file=new File(context.getCacheDir(),"item-art-"+key+".bin");byte[] bytes=null;
          if(file.isFile()&&file.length()<=1024*1024)try{bytes=new AtomicFile(file).readFully();}catch(Exception ignored){}
          if(bytes==null){
            JSONObject reply=new JSONObject(new String(fetch(ItemArtSource.query(title),false,256*1024),"UTF-8"));JSONObject pages=reply.getJSONObject("query").getJSONObject("pages");String url="";Iterator<String> ids=pages.keys();
            while(ids.hasNext()){JSONObject page=pages.getJSONObject(ids.next());if(page.optString("title").equals(title)){
              if(page.optJSONArray("imageinfo")!=null&&page.getJSONArray("imageinfo").length()>0)url=page.getJSONArray("imageinfo").getJSONObject(0).getString("url");
              else confirmedMissing=true;
            }}
            if(url.isEmpty())throw new IllegalArgumentException("No source artwork");bytes=fetch(url,true,1024*1024);
          }
          bitmap=decode(bytes);
          if(!file.exists()){AtomicFile atomic=new AtomicFile(file);FileOutputStream out=null;try{out=atomic.startWrite();out.write(bytes);atomic.finishWrite(out);trimCache();}catch(Exception error){if(out!=null)atomic.failWrite(out);}}
        }
        images.put(requestKey,bitmap);
      }catch(Exception ignored){}
      final Bitmap result=bitmap;final boolean noSource=confirmedMissing;
      main.post(()->{ArrayList<Ready> callbacks;synchronized(pending){callbacks=pending.remove(requestKey);if(result==null&&noSource)missing.add(requestKey);}if(!closed&&callbacks!=null)for(Ready callback:callbacks)callback.accept(result);});
    });
  }
  private byte[] fetch(String input,boolean image,int max)throws Exception{
    String next=input;for(int redirects=0;redirects<3;redirects++){
      if(!ItemArtSource.allowed(next,image))throw new IllegalArgumentException("Unsupported artwork source");HttpURLConnection connection=(HttpURLConnection)new URL(next).openConnection();connection.setConnectTimeout(8000);connection.setReadTimeout(10000);connection.setInstanceFollowRedirects(false);connection.setRequestProperty("User-Agent","ForgeBuilds/0.4 item-art");
      try{int status=connection.getResponseCode();if(status>=300&&status<400){String location=connection.getHeaderField("Location");if(location==null)throw new IllegalArgumentException("Invalid art redirect");next=new URI(next).resolve(location).toString();continue;}if(status!=200)throw new IllegalArgumentException("Artwork unavailable");try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[8192];int read;while((read=in.read(buffer))!=-1){if(out.size()+read>max)throw new IllegalArgumentException("Artwork too large");out.write(buffer,0,read);}return out.toByteArray();}}finally{connection.disconnect();}
    }throw new IllegalArgumentException("Too many art redirects");
  }
  private synchronized void trimCache(){File[] files=context.getCacheDir().listFiles((dir,name)->name.matches("item-art-[0-9a-f]{64}\\.bin"));if(files==null)return;Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());long total=0;for(File file:files){total+=file.length();if(total>8L*1024*1024)file.delete();}}
  void clear(){closed=true;io.shutdownNow();synchronized(pending){pending.clear();}images.evictAll();}
}
