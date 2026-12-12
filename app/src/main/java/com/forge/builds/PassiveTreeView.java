package com.forge.builds;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native Canvas tree with PoB-derived coordinates and engine-owned allocation. */
final class PassiveTreeView extends View {
  interface Selection{void selected(JSONObject node);}
  final ArrayList<JSONObject> nodes=new ArrayList<>();
  final HashMap<String,JSONObject> byId=new HashMap<>();
  private final ArrayList<float[]> edges=new ArrayList<>();
  private final ArrayList<String[]> edgeIds=new ArrayList<>();
  final HashSet<Integer> allocated=new HashSet<>();
  // Level slider: a view-only allocation shown instead of the build's own (never written back), and the nodes new since the previous checkpoint.
  private HashSet<Integer> preview;private final HashSet<Integer> fresh=new HashSet<>();
  private final Paint paint=new Paint(3);private final Selection selection;
  private final ScaleGestureDetector scaleDetector;private final GestureDetector gesture;
  private float zoom=.10f,offsetX,offsetY;private boolean positioned;
  private String search="",ascendancy="",className="";private boolean ascendancyOnly;
  // GGG export art (TreeArt): per-node sprites, frame names, override labels; null until the sheets are decoded.
  private final TreeArt treeArt;private final JSONArray classes;private final boolean treeVersion10;private final int[] sizeClass;private final float[] labelX,screenX,screenY,screenR;
  private Rect[] iconOn,iconOff;private String[][] frameNames;private String[] labels;private final HashSet<Integer> reachable=new HashSet<>();
  PassiveTreeView(Context context,JSONObject data,Selection selection){
    super(context);this.selection=selection;setBackgroundColor(Ui.BG);setContentDescription("Interactive passive skill tree. Pinch to zoom, drag to move, tap a passive for its effect and allocation controls.");
    JSONArray list=data.optJSONArray("nodes");if(list!=null)for(int i=0;i<list.length();i++){JSONObject n=list.optJSONObject(i);nodes.add(n);byId.put(n.optString("id"),n);}
    sizeClass=new int[nodes.size()];labelX=new float[nodes.size()];screenX=new float[nodes.size()];screenY=new float[nodes.size()];screenR=new float[nodes.size()];for(int i=0;i<sizeClass.length;i++)sizeClass[i]=sizeClass(nodes.get(i));
    classes=data.optJSONArray("classes");treeVersion10="1_0".equals(data.optString("treeVersion"));
    treeArt=TreeArt.get(context);treeArt.load(()->post(()->{resolveArt();invalidate();}));
    JSONArray connections=data.optJSONArray("connections");if(connections!=null)for(int i=0;i<connections.length();i++){
      JSONObject e=connections.optJSONObject(i),a=byId.get(e.optString("from")),b=byId.get(e.optString("to"));
      if(a!=null&&b!=null){edges.add(new float[]{(float)a.optDouble("x"),(float)a.optDouble("y"),(float)b.optDouble("x"),(float)b.optDouble("y")});edgeIds.add(new String[]{e.optString("from"),e.optString("to")});}
    }
    scaleDetector=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){@Override public boolean onScale(ScaleGestureDetector d){float old=zoom;zoom=Math.max(.025f,Math.min(1.8f,zoom*d.getScaleFactor()));float ratio=zoom/old;offsetX=d.getFocusX()-(d.getFocusX()-offsetX)*ratio;offsetY=d.getFocusY()-(d.getFocusY()-offsetY)*ratio;invalidate();return true;}});
    gesture=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
      @Override public boolean onDown(MotionEvent e){return true;}
      @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){if(!scaleDetector.isInProgress()){offsetX-=dx;offsetY-=dy;invalidate();}return true;}
      @Override public boolean onSingleTapUp(MotionEvent e){JSONObject n=nearest(e.getX(),e.getY());if(n!=null)selection.selected(n);performClick();return true;}
      @Override public boolean onDoubleTap(MotionEvent e){float old=zoom;zoom=Math.min(1.8f,zoom*1.7f);float r=zoom/old;offsetX=e.getX()-(e.getX()-offsetX)*r;offsetY=e.getY()-(e.getY()-offsetY)*r;invalidate();return true;}
    });
  }
  boolean visible(JSONObject n){String a=n.optString("ascendancy");return ascendancyOnly?!a.isEmpty()&&a.equals(ascendancy):a.isEmpty();}
  void update(JSONArray ids,String asc){update(ids,asc,className);}
  void update(JSONArray ids,String asc,String cls){allocated.clear();if(ids!=null)for(int i=0;i<ids.length();i++)allocated.add(ids.optInt(i));
    String a=asc==null||asc.equals("None")?"":asc,c=cls==null||cls.equals("None")?"":cls;boolean changed=!a.equals(ascendancy)||!c.equals(className);ascendancy=a;className=c;
    reachable();if(changed||iconOn==null)resolveArt();invalidate();}
  /** Shows {@code nodes} instead of the build's allocation and rings {@code newNodes}; the build itself is untouched. */
  void preview(int[] nodes,int[] newNodes){preview=new HashSet<>();if(nodes!=null)for(int n:nodes)preview.add(n);fresh.clear();if(newNodes!=null)for(int n:newNodes)fresh.add(n);reachable();invalidate();}
  /** Back to the build's current tree set. */
  void clearPreview(){if(preview==null&&fresh.isEmpty())return;preview=null;fresh.clear();reachable();invalidate();}
  boolean previewing(){return preview!=null;}
  private HashSet<Integer> shown(){return preview!=null?preview:allocated;}
  void showAscendancy(boolean yes){ascendancyOnly=yes;fit();}
  void search(String value){search=value.toLowerCase(Locale.ROOT);invalidate();}
  ArrayList<JSONObject> matches(){ArrayList<JSONObject> out=new ArrayList<>();for(JSONObject n:nodes)if(visible(n)&&matches(n))out.add(n);return out;}
  private boolean matches(JSONObject n){return !search.isEmpty()&&(n.optString("name")+" "+n.optJSONArray("stats")).toLowerCase(Locale.ROOT).contains(search);}
  void focus(JSONObject n){zoom=.40f;offsetX=getWidth()/2f-(float)n.optDouble("x")*zoom;offsetY=getHeight()/2f-(float)n.optDouble("y")*zoom;positioned=true;invalidate();}
  void fit(){
    float x1=Float.MAX_VALUE,y1=x1,x2=-x1,y2=-x1;
    boolean useAllocated=!ascendancyOnly&&allocated.size()>1;
    for(JSONObject n:nodes)if(visible(n)&&(!useAllocated||allocated.contains(n.optInt("hash")))){float x=(float)n.optDouble("x"),y=(float)n.optDouble("y");x1=Math.min(x1,x);x2=Math.max(x2,x);y1=Math.min(y1,y);y2=Math.max(y2,y);}
    if(x1==Float.MAX_VALUE)return;zoom=Math.min(.30f,Math.min((getWidth()-60)/Math.max(600,x2-x1),(getHeight()-80)/Math.max(600,y2-y1)));
    zoom=Math.max(.025f,zoom);offsetX=getWidth()/2f-(x1+x2)/2*zoom;offsetY=getHeight()/2f-(y1+y2)/2*zoom;positioned=true;invalidate();
  }
  private JSONObject nearest(float x,float y){JSONObject found=null;float best=34*getResources().getDisplayMetrics().density;for(JSONObject n:nodes)if(visible(n)){float dx=offsetX+(float)n.optDouble("x")*zoom-x,dy=offsetY+(float)n.optDouble("y")*zoom-y;float d=(float)Math.sqrt(dx*dx+dy*dy);if(d<best){best=d;found=n;}}return found;}
  @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){super.onSizeChanged(w,h,oldW,oldH);if(!positioned)post(this::fit);}
  @Override protected void onDraw(Canvas c){super.onDraw(c);float density=getResources().getDisplayMetrics().density;boolean art=art();HashSet<Integer> allocated=shown();
    if(art)drawBackdrops(c);
    // Lines like the game: dim iron grey, gold when allocated, width grows with zoom, curves follow each cluster's orbit ring.
    paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);
    for(int pass=0;pass<2;pass++)for(int i=0;i<edges.size();i++){String[] ids=edgeIds.get(i);JSONObject a=byId.get(ids[0]),b=byId.get(ids[1]);if(!visible(a)||!visible(b))continue;boolean on=allocated.contains(a.optInt("hash"))&&allocated.contains(b.optInt("hash"));if(on!=(pass==1))continue;
      paint.setColor(on?LINE_ON:LINE_OFF);paint.setStrokeWidth(Math.max(on?1.6f*density:.9f*density,(on?12:8)*zoom));
      if(!arc(c,a,b)){float[] e=edges.get(i);c.drawLine(offsetX+e[0]*zoom,offsetY+e[1]*zoom,offsetX+e[2]*zoom,offsetY+e[3]*zoom,paint);}}
    paint.setAlpha(255);
    for(int i=0;i<nodes.size();i++){labelX[i]=Float.NaN;screenR[i]=Float.NaN;JSONObject n=nodes.get(i);if(!visible(n))continue;float x=offsetX+(float)n.optDouble("x")*zoom,y=offsetY+(float)n.optDouble("y")*zoom;float reach=Math.max(30,FRAME_SIZE[sizeClass[i]]*zoom);if(x< -reach||y< -reach||x>getWidth()+reach||y>getHeight()+reach)continue;
      String type=n.optString("type");int hash=n.optInt("hash");boolean on=allocated.contains(hash),match=matches(n),small=type.equals("normal");float r;
      if(art&&frameNames[i]!=null){
        // GGG art at PoB2's node sizes (tree units, GetNodeTargetSize); never smaller on screen than the old markers.
        float frame=FRAME_SIZE[sizeClass[i]]*zoom,grow=Math.max(1,3*density/frame),icon=ICON_SIZE[sizeClass[i]]*zoom*grow;frame*=grow;r=frame;
        // Use GGG's dedicated inactive sprites at full opacity so an empty allocation is still readable.
        Rect src=on?iconOn[i]:iconOff[i];if(src!=null){dst.set(x-icon,y-icon,x+icon,y+icon);c.drawBitmap(on?treeArt.skills:treeArt.skillsInactive,src,dst,paint);}
        Rect fr=treeArt.frameRects.get(frameNames[i][on?0:reachable.contains(hash)?1:2]);if(fr!=null){dst.set(x-frame,y-frame,x+frame,y+frame);c.drawBitmap(treeArt.frames,fr,dst,paint);}
      }else{
        r=Math.max(3*density,(float)n.optDouble("size",6)*zoom*2.8f);r=Math.min(16*density,r);if(type.equals("keystone"))r+=2*density;
        paint.setStyle(Paint.Style.FILL);paint.setColor(on?(small?NODE_ON:NOTABLE_ON):NODE_FILL);c.drawCircle(x,y,r,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth((small?1:1.6f)*density);paint.setColor(on?FRAME_ON:small?FRAME_OFF:FRAME_NOTABLE);c.drawCircle(x,y,r,paint);
      }
      if(match){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*density);paint.setColor(Ui.GOLD);c.drawCircle(x,y,r+3*density,paint);}
      if(fresh.contains(hash)){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.5f*density);paint.setColor(Ui.ACCENT);c.drawCircle(x,y,r+(match?6:3)*density,paint);}
      paint.setStyle(Paint.Style.FILL);screenX[i]=x;screenY[i]=y;screenR[i]=r;labelX[i]=zoom>.55f&&!small?x+r+5:Float.NaN;
    }
    if(zoom>.55f)drawLabels(c,density,allocated);
  }
  /** Names after all nodes. In busy clusters a name never overlaps another name or a passive: it moves to the
   *  left side, else the lower-priority name is hidden (keystone > notable > other; search matches, taken nodes first). */
  private void drawLabels(Canvas c,float density,HashSet<Integer> allocated){
    ArrayList<Integer> order=new ArrayList<>();for(int i=0;i<nodes.size();i++)if(!Float.isNaN(labelX[i]))order.add(i);
    order.sort((a,b)->{int pa=labelPriority(a,allocated),pb=labelPriority(b,allocated);return pa!=pb?Integer.compare(pb,pa):Integer.compare(a,b);});
    paint.setStyle(Paint.Style.FILL);paint.setTextSize(11*density);paint.setColor(Ui.TEXT);paint.setShadowLayer(3*density,0,0,0xFF000000);
    Paint.FontMetrics fm=paint.getFontMetrics();ArrayList<RectF> placed=new ArrayList<>();float pad=2*density;
    for(int i:order){JSONObject n=nodes.get(i);String text=labels!=null&&labels[i]!=null?labels[i]:n.optString("name");float w=paint.measureText(text),base=screenY[i]+4;
      RectF right=new RectF(screenX[i]+screenR[i]+5-pad,base+fm.ascent-pad,screenX[i]+screenR[i]+5+w+pad,base+fm.descent+pad);
      RectF left=new RectF(screenX[i]-screenR[i]-5-w-pad,right.top,screenX[i]-screenR[i]-5+pad,right.bottom);
      RectF box=free(right,i,placed)?right:free(left,i,placed)?left:null;if(box==null)continue;
      placed.add(box);c.drawText(text,box.left+pad,base,paint);}
    paint.clearShadowLayer();
  }
  private int labelPriority(int i,HashSet<Integer> allocated){JSONObject n=nodes.get(i);String t=n.optString("type");int p=t.equals("keystone")?3:t.equals("notable")?2:1;if(matches(n))p+=8;if(allocated.contains(n.optInt("hash")))p+=4;return p;}
  private boolean free(RectF box,int self,ArrayList<RectF> placed){
    if(box.left<0||box.right>getWidth())return false;for(RectF r:placed)if(RectF.intersects(r,box))return false;
    for(int j=0;j<nodes.size();j++){if(j==self||Float.isNaN(screenR[j]))continue;float cx=Math.max(box.left,Math.min(screenX[j],box.right)),cy=Math.max(box.top,Math.min(screenY[j],box.bottom)),dx=screenX[j]-cx,dy=screenY[j]-cy;if(dx*dx+dy*dy<screenR[j]*screenR[j]*.8f)return false;}
    return true;
  }
  /** Class (or chosen ascendancy) art and the start circle at the tree centre; the ascendancy's own art in the ascendancy view; mastery patterns. */
  private void drawBackdrops(Canvas c){
    JSONObject cls=classData();
    if(ascendancyOnly){JSONObject asc=ascendancyData(cls);if(asc!=null){JSONObject bg=asc.optJSONObject("background");if(bg!=null)drawCutout(c,bg.optString("image"),(float)bg.optDouble("x"),(float)bg.optDouble("y"),(float)bg.optDouble("width",1500),255);}return;}
    if(cls!=null){JSONObject bg=cls.optJSONObject("background");if(bg!=null){
      String image=bg.optString("image");JSONObject asc=ascendancyData(cls);if(asc!=null&&asc.optJSONObject("background")!=null&&treeArt.hasBackground(asc.optJSONObject("background").optString("image")))image=asc.optJSONObject("background").optString("image");
      float bx=(float)bg.optDouble("x"),by=(float)bg.optDouble("y");drawCutout(c,image,bx,by,(float)bg.optDouble("width",1500),255);
      JSONObject ring=bg.optJSONObject("bg");drawCutout(c,null,bx,by,ring==null?2000:(float)ring.optDouble("width",2000),255);}}
    float density=getResources().getDisplayMetrics().density;if(treeArt.masteryActive==null||treeArt.masteryInactive==null)return;
    for(Object[] m:treeArt.masteries){float x=offsetX+(Float)m[0]*zoom,y=offsetY+(Float)m[1]*zoom,r=MASTERY_SIZE*zoom;if(r<4*density||x+r<0||y+r<0||x-r>getWidth()||y-r>getHeight())continue;
      boolean lit=false;for(int id:(int[])m[3])if(shown().contains(id)){lit=true;break;}
      Rect src=(lit?treeArt.masteryOn:treeArt.masteryOff).get((String)m[2]);if(src==null)continue;
      dst.set(x-r,y-r,x+r,y+r);paint.setAlpha(lit?220:90);c.drawBitmap(lit?treeArt.masteryActive:treeArt.masteryInactive,src,dst,paint);paint.setAlpha(255);}
  }
  private void drawCutout(Canvas c,String image,float tx,float ty,float radius,int alpha){
    if(image!=null&&!treeArt.hasBackground(image))return;Bitmap b=treeArt.background(image,this::postInvalidate);if(b==null)return;
    float x=offsetX+tx*zoom,y=offsetY+ty*zoom,r=radius*zoom;if(x+r<0||y+r<0||x-r>getWidth()||y-r>getHeight())return;
    dst.set(x-r,y-r,x+r,y+r);paint.setAlpha(alpha);c.drawBitmap(b,null,dst,paint);paint.setAlpha(255);
  }
  private JSONObject classData(){if(classes==null)return null;for(int i=0;i<classes.length();i++){JSONObject c=classes.optJSONObject(i);if(c!=null&&c.optString("name").equals(className))return c;}return null;}
  private JSONObject ascendancyData(JSONObject cls){if(cls==null||ascendancy.isEmpty())return null;JSONArray list=cls.optJSONArray("ascendancies");if(list!=null)for(int i=0;i<list.length();i++){JSONObject a=list.optJSONObject(i);if(a!=null&&(ascendancy.equals(a.optString("id"))||ascendancy.equals(a.optString("name"))))return a;}return null;}
  private boolean art(){return treeArt.ready()&&iconOn!=null;}
  /** Per-node sprites for the current class: GGG's class overrides (e.g. Shadow's Nimble Hands) replace icon and label. */
  private void resolveArt(){
    if(!treeArt.ready())return;int size=nodes.size();Rect[] on=new Rect[size],off=new Rect[size];String[][] frames=new String[size][];String[] names=new String[size];
    HashMap<Integer,String[]> classOverrides=treeVersion10?treeArt.overrides.get(className):null,ascOverrides=treeVersion10?treeArt.overrides.get(ascendancy):null;
    for(int i=0;i<size;i++){JSONObject n=nodes.get(i);String type=n.optString("type"),icon=n.optString("icon");int hash=n.optInt("hash");
      String[] o=ascOverrides!=null?ascOverrides.get(hash):null;if(o==null&&classOverrides!=null)o=classOverrides.get(hash);if(o!=null){icon=o[1];names[i]=o[0];}
      if(!type.equals("jewel")&&!type.equals("ascendancyStart")&&!type.equals("classStart")){on[i]=treeArt.icon(type,icon,true);off[i]=treeArt.icon(type,icon,false);}
      JSONObject overlay=n.optJSONObject("nodeOverlay");String[] f=overlay!=null?new String[]{overlay.optString("alloc"),overlay.optString("path"),overlay.optString("unalloc")}:treeArt.kindOverlay.get(type);
      // A node with neither icon nor frame (the 6 class starts) keeps the plain marker.
      if(f!=null&&(on[i]!=null||type.equals("jewel")||type.equals("ascendancyStart")))frames[i]=f;}
    iconOn=on;iconOff=off;frameNames=frames;labels=names;
  }
  private void reachable(){reachable.clear();HashSet<Integer> allocated=shown();for(String[] ids:edgeIds){JSONObject a=byId.get(ids[0]),b=byId.get(ids[1]);if(a==null||b==null)continue;int ha=a.optInt("hash"),hb=b.optInt("hash");boolean ia=allocated.contains(ha),ib=allocated.contains(hb);if(ia&&!ib)reachable.add(hb);else if(ib&&!ia)reachable.add(ha);}}
  // PoB2 PassiveTree:GetNodeTargetSize, in tree units (half-widths): icon / frame per node class.
  private static final int SIZE_NORMAL=0,SIZE_NOTABLE=1,SIZE_KEYSTONE=2,SIZE_JEWEL=3,SIZE_ASC_NORMAL=4,SIZE_ASC_NOTABLE=5,SIZE_ASC_START=6,SIZE_CLASS_START=7;
  private static final float[] ICON_SIZE={37,54,82,0,37,54,0,0},FRAME_SIZE={54,80,120,76,80,100,50,37};
  private static final float MASTERY_SIZE=380;
  private static int sizeClass(JSONObject n){String t=n.optString("type");boolean asc=!n.optString("ascendancy").isEmpty();
    switch(t){case "ascendancyStart":return SIZE_ASC_START;case "classStart":return SIZE_CLASS_START;case "jewel":return SIZE_JEWEL;case "keystone":return SIZE_KEYSTONE;case "notable":return asc?SIZE_ASC_NOTABLE:SIZE_NOTABLE;default:return asc?SIZE_ASC_NORMAL:SIZE_NORMAL;}}
  // Iron paths stay visible under every allocation, including an empty preview.
  private static final int LINE_OFF=0xFF546074,LINE_ON=0xF0D9A84E,NODE_FILL=0xFF12161D,NODE_ON=0xFFC99A48,NOTABLE_ON=0xFFD9AA52,FRAME_OFF=0xFF56627A,FRAME_NOTABLE=0xFF8C95A8,FRAME_ON=0xFFE6BE6A;
  private final RectF oval=new RectF(),dst=new RectF();
  /** Two passives on the same orbit ring of the same cluster are joined along the ring, as in game. */
  private boolean arc(Canvas c,JSONObject a,JSONObject b){
    double radius=a.optDouble("orbitRadius",0);if(radius<=0||radius!=b.optDouble("orbitRadius",0))return false;
    double gx=a.optDouble("groupX",Double.NaN),gy=a.optDouble("groupY",Double.NaN);if(Double.isNaN(gx)||gx!=b.optDouble("groupX",Double.NaN)||gy!=b.optDouble("groupY",Double.NaN))return false;
    double start=Math.toDegrees(Math.atan2(a.optDouble("y")-gy,a.optDouble("x")-gx)),end=Math.toDegrees(Math.atan2(b.optDouble("y")-gy,b.optDouble("x")-gx));
    double sweep=end-start;while(sweep>180)sweep-=360;while(sweep<-180)sweep+=360;
    float cx=offsetX+(float)gx*zoom,cy=offsetY+(float)gy*zoom,rr=(float)radius*zoom;oval.set(cx-rr,cy-rr,cx+rr,cy+rr);
    c.drawArc(oval,(float)start,(float)sweep,false,paint);return true;
  }
  @Override public boolean onTouchEvent(MotionEvent e){getParent().requestDisallowInterceptTouchEvent(true);scaleDetector.onTouchEvent(e);gesture.onTouchEvent(e);return true;}
  @Override public boolean performClick(){super.performClick();return true;}
}
