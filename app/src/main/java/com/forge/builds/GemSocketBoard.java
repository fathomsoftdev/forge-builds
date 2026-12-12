package com.forge.builds;

import android.content.ClipData;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native wrapping sockets; drag and menu transfers share the same XML command. */
final class GemSocketBoard extends LinearLayout {
  interface Actions {
    boolean canTransfer();void open(int group,int index,JSONObject gem);void add(int group);
    void settings(int group);void drop(Drag source,int group,int index);
  }
  static final class Drag {
    final GemTransfer transfer;final int group,index;final String name;
    Drag(String buildId,int revision,int group,int index,String name){this.transfer=new GemTransfer(buildId,revision,group,index);this.group=group;this.index=index;this.name=name;}
  }
  private final Ui ui;private final GemIcons icons;private final Actions actions;
  private final String buildId;private final int revision;
  GemSocketBoard(Context context,GemIcons icons,JSONArray groups,String buildId,int revision,Actions actions){
    super(context);setOrientation(VERTICAL);this.ui=new Ui(context);this.icons=icons;this.actions=actions;this.buildId=buildId;this.revision=revision;
    for(int i=0;i<groups.length();i++)addGroup(groups.optJSONObject(i),i+1);
  }
  private void addGroup(JSONObject group,int fallback){
    if(group==null)return;int groupIndex=group.optInt("index",fallback);JSONArray gems=group.optJSONArray("gems");
    boolean editable=group.optString("source").isEmpty();LinearLayout card=ui.card();String name=group.optString("label");
    if(name.isEmpty()&&gems!=null&&gems.length()>0)name=gems.optJSONObject(0).optString("name");
    ui.add(card,ui.title(name.isEmpty()?"Skill group "+groupIndex:name));SocketFlow flow=new SocketFlow(getContext(),ui.dp(8));boolean incompatible=false;
    if(gems!=null)for(int i=0;i<gems.length();i++){
      JSONObject gem=gems.optJSONObject(i);if(gem==null)continue;int index=gem.optInt("index",i+1);boolean writable=editable&&gem.optBoolean("editable",false);
      LinearLayout cell=cell(gem.optString("name"));FrameLayout socket=frame(gem.optBoolean("isSupport"),gem.optBoolean("isSupport")&&!gem.optBoolean("compatible",true)?Ui.RED:Ui.EDGE);
      Bitmap bitmap=icons.get(gem.optString("name"));
      if(bitmap!=null){ImageView image=new ImageView(getContext());image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImageBitmap(bitmap);image.setBackground(ui.shape(Ui.BG,gem.optBoolean("isSupport")?40:5));image.setClipToOutline(true);image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);FrameLayout.LayoutParams art=new FrameLayout.LayoutParams(-1,-1);art.setMargins(ui.dp(4),ui.dp(4),ui.dp(4),ui.dp(4));socket.addView(image,art);}
      else{TextView missing=ui.text("?",22,Ui.MUTED);missing.setGravity(Gravity.CENTER);socket.addView(missing,new FrameLayout.LayoutParams(-1,-1));}
      TextView level=ui.text(String.valueOf(gem.optInt("level",1)),10,Ui.GOLD);level.setPadding(ui.dp(3),0,ui.dp(3),0);level.setBackground(ui.shape(Ui.BG,3));socket.addView(level,new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.BOTTOM));
      cell.addView(socket,0,new LinearLayout.LayoutParams(ui.dp(52),ui.dp(52)));cell.setContentDescription(gem.optString("name")+", level "+gem.optInt("level")+", "+(writable?"tap to edit level and quality; hold to read its description, then slide to move or swap":"granted skill; tap for details, hold to read its description"));
      if(!gem.optBoolean("enabled",true))cell.setAlpha(.5f);
      cell.setOnClickListener(v->actions.open(groupIndex,index,gem));
      cell.setOnTouchListener(new GemHold(ui,gem,writable?v->actions.canTransfer()&&v.startDragAndDrop(ClipData.newPlainText("Forge gem",gem.optString("name")),new View.DragShadowBuilder(v),new Drag(buildId,revision,groupIndex,index,gem.optString("name")),0):null));
      if(writable){listen(cell,socket,groupIndex,index,gem.optBoolean("isSupport"),gem.optBoolean("isSupport")&&!gem.optBoolean("compatible",true)?Ui.RED:Ui.EDGE);}
      if(gem.optBoolean("isSupport")&&!gem.optBoolean("compatible",true)&&gem.optBoolean("enabled",true))incompatible=true;
      flow.addView(cell,new ViewGroup.LayoutParams(ui.dp(64),-2));
    }
    if(editable){LinearLayout plus=cell("Add gem");FrameLayout socket=frame(true,Ui.EDGE);TextView sign=ui.text("+",27,Ui.ACCENT);sign.setGravity(Gravity.CENTER);socket.addView(sign,new FrameLayout.LayoutParams(-1,-1));plus.addView(socket,0,new LinearLayout.LayoutParams(ui.dp(52),ui.dp(52)));plus.setContentDescription("Add a gem, or drop a gem here to move it into this skill group");plus.setOnClickListener(v->actions.add(groupIndex));listen(plus,socket,groupIndex,0,true,Ui.EDGE);flow.addView(plus,new ViewGroup.LayoutParams(ui.dp(64),-2));}
    ui.add(card,flow);
    if(incompatible)ui.add(card,ui.label("Some supports don't affect an active skill in this group."));
    if(!editable&&gems!=null&&gems.length()>0)ui.add(card,ui.label(gems.optJSONObject(0).optString("sourceDescription")));
    ui.gap(card,6);ui.add(card,ui.button("Group settings",()->actions.settings(groupIndex)));addView(card);
  }
  private LinearLayout cell(String label){LinearLayout cell=ui.column();cell.setGravity(Gravity.CENTER_HORIZONTAL);cell.setPadding(0,ui.dp(4),0,ui.dp(4));cell.setClickable(true);cell.setFocusable(true);TextView name=ui.text(label,11,Ui.TEXT);name.setGravity(Gravity.CENTER);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);name.setPadding(0,ui.dp(4),0,0);ui.add(cell,name);return cell;}
  private FrameLayout frame(boolean round,int border){FrameLayout frame=new FrameLayout(getContext());frame.setBackground(shape(round,border));return frame;}
  private GradientDrawable shape(boolean round,int border){GradientDrawable shape=ui.shape(Ui.BG,round?40:7);shape.setStroke(ui.dp(1),border);return shape;}
  private void listen(View cell,FrameLayout socket,int group,int index,boolean round,int border){
    cell.setOnDragListener((view,event)->{
      if(!(event.getLocalState() instanceof Drag))return false;Drag drag=(Drag)event.getLocalState();
      switch(event.getAction()){
        case DragEvent.ACTION_DRAG_STARTED:return true;
        case DragEvent.ACTION_DRAG_ENTERED:socket.setBackground(shape(round,Ui.GOLD));return true;
        case DragEvent.ACTION_DRAG_EXITED:case DragEvent.ACTION_DRAG_ENDED:socket.setBackground(shape(round,border));return true;
        case DragEvent.ACTION_DROP:socket.setBackground(shape(round,border));if(drag.group!=group||drag.index!=index)actions.drop(drag,group,index);return true;
        default:return true;
      }
    });
  }
  private static final class SocketFlow extends ViewGroup {
    private final int gap;SocketFlow(Context context,int gap){super(context);this.gap=gap;}
    @Override protected void onMeasure(int widthSpec,int heightSpec){int width=MeasureSpec.getSize(widthSpec),available=Math.max(0,width-getPaddingLeft()-getPaddingRight()),x=0,y=0,row=0;
      for(int i=0;i<getChildCount();i++){View child=getChildAt(i);child.measure(MeasureSpec.makeMeasureSpec(child.getLayoutParams().width,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));int w=child.getMeasuredWidth(),h=child.getMeasuredHeight();if(x>0&&x+w>available){x=0;y+=row+gap;row=0;}x+=w+gap;row=Math.max(row,h);}setMeasuredDimension(resolveSize(width,widthSpec),resolveSize(y+row+getPaddingTop()+getPaddingBottom(),heightSpec));}
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){int available=right-left-getPaddingRight(),x=getPaddingLeft(),y=getPaddingTop(),row=0;for(int i=0;i<getChildCount();i++){View child=getChildAt(i);int w=child.getMeasuredWidth(),h=child.getMeasuredHeight();if(x>getPaddingLeft()&&x+w>available){x=getPaddingLeft();y+=row+gap;row=0;}child.layout(x,y,x+w,y+h);x+=w+gap;row=Math.max(row,h);}}
  }
}
