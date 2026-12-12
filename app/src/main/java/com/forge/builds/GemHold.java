package com.forge.builds;

import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import org.json.JSONObject;

/** Hold a gem: its description shows and stays after release until the next tap. Tap still opens the full menu.
 *  On a writable gem, sliding the held finger closes the description and starts the drag. */
final class GemHold implements View.OnTouchListener {
  interface Drag { boolean start(View cell); }
  private final Ui ui;private final JSONObject gem;private final Drag drag;
  private final Handler handler=new Handler(Looper.getMainLooper());
  private PopupWindow popup;private float downX,downY;private boolean holding;private View cell;
  private final Runnable show=this::show;

  GemHold(Ui ui,JSONObject gem,Drag drag){this.ui=ui;this.gem=gem;this.drag=drag;}

  @Override public boolean onTouch(View v,MotionEvent e){
    int slop=ViewConfiguration.get(v.getContext()).getScaledTouchSlop();
    switch(e.getActionMasked()){
      case MotionEvent.ACTION_DOWN:
        cell=v;downX=e.getRawX();downY=e.getRawY();holding=false;handler.postDelayed(show,ViewConfiguration.getLongPressTimeout());return false;
      case MotionEvent.ACTION_MOVE:
        boolean moved=Math.hypot(e.getRawX()-downX,e.getRawY()-downY)>slop;
        if(!holding){if(moved)handler.removeCallbacks(show);return false;}
        if(moved&&drag!=null){dismiss();holding=false;drag.start(v);}
        return true;
      case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:
        handler.removeCallbacks(show);boolean consumed=holding;holding=false;if(consumed)pin();return consumed;
      default:return holding;
    }
  }

  private void show(){
    if(cell==null||!cell.isAttachedToWindow())return;holding=true;
    // Stop the tap and the list scroll: this touch now belongs to the description.
    MotionEvent cancel=MotionEvent.obtain(0,0,MotionEvent.ACTION_CANCEL,0,0,0);cell.onTouchEvent(cancel);cancel.recycle();
    if(cell.getParent()!=null)cell.getParent().requestDisallowInterceptTouchEvent(true);
    cell.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
    LinearLayout box=ui.card();
    box.addView(ui.text(gem.optString("name"),18,Ui.GOLD));
    String tags=gem.optString("tagString");if(!tags.isEmpty()){android.widget.TextView t=ui.label(tags);t.setPadding(0,ui.dp(4),0,ui.dp(6));box.addView(t);}
    String text=gem.optString("description");box.addView(ui.body(text.isEmpty()?"No description for this gem.":text));
    android.widget.TextView level=ui.label("Level "+gem.optInt("level",1)+" · Quality "+gem.optInt("quality",0)+"%");box.addView(level);
    int screenW=cell.getResources().getDisplayMetrics().widthPixels;int width=Math.min(screenW-ui.dp(24),ui.dp(340));
    box.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
    int height=box.getMeasuredHeight();
    popup=new PopupWindow(box,width,height,false);popup.setTouchable(false);popup.setElevation(ui.dp(8));
    int[] at=new int[2];cell.getLocationOnScreen(at);
    int x=Math.max(ui.dp(12),Math.min(screenW-width-ui.dp(12),at[0]+cell.getWidth()/2-width/2));
    // Above the finger when it fits, otherwise below the gem.
    int y=at[1]-height-ui.dp(8);if(y<ui.dp(24))y=at[1]+cell.getHeight()+ui.dp(8);
    popup.showAtLocation(cell.getRootView(),Gravity.NO_GRAVITY,x,y);
  }
  /** After the finger lifts the description stays up; any tap (on it or elsewhere) closes it. */
  private void pin(){
    if(popup==null)return;PopupWindow open=popup;
    open.getContentView().setOnClickListener(v->open.dismiss());
    open.setTouchable(true);open.setOutsideTouchable(true);open.setFocusable(true);open.update();
    open.setOnDismissListener(()->{if(popup==open)popup=null;});
  }
  private void dismiss(){if(popup!=null){popup.dismiss();popup=null;}}
}
