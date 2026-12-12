package com.forge.builds;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;

/**
 * A small hammer strike with a few ember sparks beside the loading status. Pure Canvas paths (no assets,
 * nothing decoded); it only runs while the engine is already loading, at a modest 25 fps, and stops itself
 * when hidden, detached or when the system has animations turned off.
 */
final class ForgeHammerView extends View {
  private static final long CYCLE_MS=1100,FRAME_MS=40;
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path head=new Path(),anvil=new Path();
  private boolean active;private long start;
  private final Runnable tick=this::tick;
  ForgeHammerView(Context context){
    super(context);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    // Unit shapes (view is 1 x 1): anvil at the bottom right, hammer head drawn around its own pivot.
    anvil.moveTo(.50f,.80f);anvil.lineTo(.98f,.80f);anvil.lineTo(.90f,.88f);anvil.lineTo(.82f,.88f);anvil.lineTo(.86f,.98f);anvil.lineTo(.58f,.98f);anvil.lineTo(.62f,.88f);anvil.lineTo(.56f,.88f);anvil.close();
    head.addRect(-.13f,-.09f,.13f,.09f,Path.Direction.CW);
  }
  /** Shows and plays the strike while {@code loading}; hides and stops otherwise. */
  void setActive(boolean loading){
    if(loading==active)return;active=loading;setVisibility(loading?VISIBLE:GONE);
    removeCallbacks(tick);if(loading){start=SystemClock.uptimeMillis();if(isAttachedToWindow())postOnAnimation(tick);}
  }
  private void tick(){if(!active||!isAttachedToWindow()||!isShown())return;invalidate();if(ValueAnimator.areAnimatorsEnabled())postOnAnimationDelayed(tick,FRAME_MS);}
  @Override protected void onAttachedToWindow(){super.onAttachedToWindow();if(active){removeCallbacks(tick);postOnAnimation(tick);}}
  @Override protected void onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow();}
  @Override protected void onVisibilityChanged(View changed,int visibility){super.onVisibilityChanged(changed,visibility);if(active&&visibility==VISIBLE&&isAttachedToWindow()){removeCallbacks(tick);postOnAnimation(tick);}}
  @Override protected void onDraw(Canvas c){
    float w=getWidth(),h=getHeight();if(w==0||h==0)return;
    boolean moving=ValueAnimator.areAnimatorsEnabled();
    float t=moving?((SystemClock.uptimeMillis()-start)%CYCLE_MS)/(float)CYCLE_MS:.55f;
    // Raise slowly (0 to .55), strike fast (.55 to .62), rest. Angle 0 = head resting on the anvil.
    float angle=t<.55f?-55*ease(t/.55f):t<.62f?-55*(1-(t-.55f)/.07f):0;
    c.save();c.scale(w,h);
    paint.setStyle(Paint.Style.FILL);paint.setColor(0xFF59657A);c.drawPath(anvil,paint);
    paint.setColor(0xFF8794AA);c.drawRect(.50f,.80f,.98f,.82f,paint);
    c.save();c.translate(.16f,.70f);c.rotate(angle);
    paint.setColor(0xFF7A6250);c.drawRect(0,-.035f,.52f,.035f,paint);   // handle
    c.translate(.60f,.0f);paint.setColor(0xFFC9D3E0);c.drawPath(head,paint);paint.setColor(0xFF8E9AAE);c.drawRect(-.13f,.04f,.13f,.09f,paint);
    c.restore();
    // Embers: a few sparks thrown up from the strike point, fading out.
    if(moving&&t>=.60f){float life=(t-.60f)/.40f,fly=(float)Math.sqrt(life);for(int i=0;i<5;i++){
      // Thrown up and out from both sides of the head, then falling and fading.
      float dir=(float)Math.toRadians(i<2?-125-i*20:-110+(i-2)*17.5f),speed=.32f+.06f*(i%3),sx=i<2?.62f:.84f;
      float x=sx+(float)Math.cos(dir)*speed*fly,y=.78f+(float)Math.sin(dir)*speed*fly+.5f*life*life;
      paint.setColor(i%2==0?0xFFFFC26A:0xFFFF8A3D);paint.setAlpha((int)(255*(1-life)));c.drawCircle(x,y,.045f*(1-.5f*life),paint);}
      paint.setAlpha(255);}
    c.restore();
  }
  private static float ease(float x){return x*x*(3-2*x);}
}
