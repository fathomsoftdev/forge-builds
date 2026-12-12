package com.forge.builds;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.LinearInterpolator;
import java.io.InputStream;
import java.util.ArrayList;

/** Native ignition, metal lettering, and lettering-to-smoke launch sequence. */
final class ForgeIntroView extends View {
  private static final int MESH_X=12,MESH_Y=16;
  private final Runnable completed;
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  private final Paint textPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF destination=new RectF();
  private final float[] mesh=new float[(MESH_X+1)*(MESH_Y+1)*2];
  private final ArrayList<LetterTile> letters=new ArrayList<>();
  private final ForgeBackdrop backdrop=new ForgeBackdrop();
  private final PorterDuffColorFilter ash=new PorterDuffColorFilter(0xFFC5BFB1,PorterDuff.Mode.SRC_IN);
  private final Path anvil=new Path();
  private Bitmap fire,wordmark,smokeSprite;
  private RadialGradient furnaceGlow;
  private ValueAnimator animator;
  private long elapsed;
  private boolean done;
  private float unit,wordsX,wordsY,anvilY;
  private static final class LetterTile {
    final Rect source;final float seed,delay;
    LetterTile(Rect source,float seed,float delay){this.source=source;this.seed=seed;this.delay=delay;}
  }

  ForgeIntroView(Context context,Runnable completed){
    super(context);this.completed=completed;
    setClickable(true);setFocusable(true);
    setContentDescription("Forge your future. Tap to skip the opening.");
    setOnClickListener(v->finishOpening());
    try{
      BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
      try(InputStream stream=context.getAssets().open("art/forge-fire-v1.png")){BitmapFactory.decodeStream(stream,null,options);}
      options.inJustDecodeBounds=false;options.inScaled=false;options.inSampleSize=1;
      while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1024)options.inSampleSize*=2;
      try(InputStream stream=context.getAssets().open("art/forge-fire-v1.png")){fire=BitmapFactory.decodeStream(stream,null,options);}
    }catch(Exception ignored){}
    smokeSprite=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
    Canvas fog=new Canvas(smokeSprite);paint.setShader(new RadialGradient(32,32,32,new int[]{0xAAB8AFA0,0x44878074,0},new float[]{0,.4f,1},Shader.TileMode.CLAMP));fog.drawCircle(32,32,32,paint);paint.setShader(null);
    anvil.moveTo(-.5f,0);anvil.lineTo(.35f,0);anvil.lineTo(.65f,-.10f);anvil.lineTo(.50f,.10f);anvil.lineTo(.23f,.17f);anvil.lineTo(.13f,.42f);anvil.lineTo(.34f,.60f);anvil.lineTo(.34f,.69f);anvil.lineTo(-.37f,.69f);anvil.lineTo(-.37f,.60f);anvil.lineTo(-.15f,.42f);anvil.lineTo(-.27f,.16f);anvil.lineTo(-.5f,.11f);anvil.close();
  }

  @Override protected void onAttachedToWindow(){
    super.onAttachedToWindow();
    if(done)return;
    if(!ValueAnimator.areAnimatorsEnabled()){post(this::finishOpening);return;}
    animator=ValueAnimator.ofFloat(0,ForgeIntroTimeline.DURATION_MS);
    animator.setDuration(ForgeIntroTimeline.DURATION_MS);animator.setInterpolator(new LinearInterpolator());
    animator.addUpdateListener(value->{elapsed=((Float)value.getAnimatedValue()).longValue();setAlpha(ForgeIntroTimeline.at(elapsed,false).cover);invalidate();});
    animator.addListener(new AnimatorListenerAdapter(){@Override public void onAnimationEnd(Animator animation){finishOpening();}});
    animator.start();
  }
  void finishOpening(){if(done)return;done=true;stopAnimation();completed.run();}
  void cancel(){if(done)return;done=true;stopAnimation();}
  private void stopAnimation(){if(animator!=null){animator.removeAllUpdateListeners();animator.removeAllListeners();animator.cancel();animator=null;}}
  @Override protected void onDetachedFromWindow(){cancel();fire=null;wordmark=null;smokeSprite=null;letters.clear();super.onDetachedFromWindow();}

  @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight){
    super.onSizeChanged(width,height,oldWidth,oldHeight);
    if(width<=0||height<=0)return;
    unit=Math.min(width*.9f,height*.88f);anvilY=height*.70f;
    furnaceGlow=new RadialGradient(width/2f,anvilY,unit*.78f,new int[]{0xBBA8400E,0x552D150B,0},new float[]{0,.45f,1},Shader.TileMode.CLAMP);
    backdrop.setBounds(0,0,width,height);
    int bitmapWidth=Math.max(1,(int)(unit*.94f)),bitmapHeight=Math.max(1,(int)(unit*.28f));
    wordmark=Bitmap.createBitmap(bitmapWidth,bitmapHeight,Bitmap.Config.ARGB_8888);
    Canvas title=new Canvas(wordmark);textPaint.setColor(Color.WHITE);textPaint.setTypeface(Typeface.create("serif",Typeface.BOLD));textPaint.setTextAlign(Paint.Align.CENTER);
    textPaint.setShader(new LinearGradient(0,0,0,bitmapHeight,new int[]{0xFFFFE9BF,0xFFE2B67C,0xFFAD6D3D},null,Shader.TileMode.CLAMP));
    textPaint.setShadowLayer(unit*.014f,0,unit*.004f,0xFF0C0806);
    textPaint.setTextSize(unit*.16f);title.drawText("FORGE",bitmapWidth/2f,unit*.15f,textPaint);
    textPaint.setTextSize(unit*.075f);title.drawText("YOUR FUTURE",bitmapWidth/2f,unit*.25f,textPaint);textPaint.setShader(null);textPaint.clearShadowLayer();
    wordsX=(width-bitmapWidth)/2f;wordsY=height*.38f-bitmapHeight*.35f;
    letters.clear();int[] pixels=new int[bitmapWidth*bitmapHeight];wordmark.getPixels(pixels,0,bitmapWidth,0,0,bitmapWidth,bitmapHeight);
    int step=Math.max(3,(int)(unit/105));int index=0;
    for(int y=0;y<bitmapHeight;y+=step)for(int x=0;x<bitmapWidth;x+=step){
      int right=Math.min(bitmapWidth,x+step),bottom=Math.min(bitmapHeight,y+step);boolean visible=false;
      for(int row=y;row<bottom&&!visible;row++)for(int col=x;col<right;col++)if((pixels[row*bitmapWidth+col]>>>24)>0){visible=true;break;}
      if(visible){float seed=random(++index);letters.add(new LetterTile(new Rect(x,y,right,bottom),seed,.6f*x/bitmapWidth+.3f*seed));}
    }
  }

  @Override protected void onDraw(Canvas canvas){
    super.onDraw(canvas);if(done||getWidth()==0||wordmark==null)return;
    ForgeIntroTimeline.Frame frame=ForgeIntroTimeline.at(elapsed,false);float seconds=elapsed/1000f;
    backdrop.draw(canvas);
    drawGlow(canvas,frame.fire);
    drawAnvil(canvas,Math.min(1,elapsed/600f)*(1-frame.smoke*.8f));
    drawFire(canvas,seconds,frame);
    drawEmbers(canvas,seconds,frame.fire);
    drawWords(canvas,frame);
    drawSmoke(canvas,seconds,frame.smoke);
    textPaint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));textPaint.setTextAlign(Paint.Align.CENTER);textPaint.setTextSize(Math.max(12*getResources().getDisplayMetrics().density,unit*.023f));textPaint.setColor(0xFFAA9680);textPaint.setAlpha((int)(150*(1-frame.smoke)));canvas.drawText("Tap to enter",getWidth()/2f,getHeight()-Math.max(42*getResources().getDisplayMetrics().density,getHeight()*.065f),textPaint);
  }
  private void drawGlow(Canvas canvas,float strength){
    if(strength<=0)return;float radius=unit*.78f;
    paint.setColor(Color.WHITE);paint.setAlpha((int)(150*strength));paint.setShader(furnaceGlow);canvas.drawCircle(getWidth()/2f,anvilY,radius,paint);paint.setShader(null);paint.setAlpha(255);
  }
  private void drawAnvil(Canvas canvas,float opacity){
    canvas.save();canvas.translate(getWidth()/2f,anvilY);canvas.scale(unit*.39f,unit*.24f);
    paint.setColor(0xFF17120F);paint.setAlpha((int)(255*opacity));paint.setStyle(Paint.Style.FILL);canvas.drawPath(anvil,paint);
    paint.setColor(0xFF8E5A35);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.008f);canvas.drawPath(anvil,paint);paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);canvas.restore();
  }
  private void drawFire(Canvas canvas,float time,ForgeIntroTimeline.Frame frame){
    if(fire==null||frame.fire<=0)return;
    float size=unit*.85f,left=(getWidth()-size)/2f,top=anvilY-size*.88f;
    top-=(1-frame.words)*unit*.12f;
    int at=0;
    for(int row=0;row<=MESH_Y;row++)for(int col=0;col<=MESH_X;col++){
      float y=row/(float)MESH_Y,x=col/(float)MESH_X;
      mesh[at++]=left+x*size+(float)Math.sin(time*3.3f+y*8+x*2)*unit*.015f*(1-y);
      mesh[at++]=top+y*size+(float)Math.sin(time*5.1f+x*7+y*5)*unit*.005f*(1-y);
    }
    paint.setColor(Color.WHITE);paint.setColorFilter(null);paint.setAlpha((int)(255*frame.fire*(.84f+.06f*Math.sin(time*7.2f)+.035f*Math.sin(time*13.1f))));
    canvas.drawBitmapMesh(fire,MESH_X,MESH_Y,mesh,0,null,0,paint);paint.setAlpha(255);
  }
  private void drawEmbers(Canvas canvas,float time,float opacity){
    if(opacity<=0)return;
    for(int i=0;i<42;i++){
      float seed=random(i+234),life=(time*(.18f+random(i+83)*.15f)+seed)%1;
      float x=getWidth()/2f+(seed-.5f)*unit*.85f+(float)Math.sin(time+i)*unit*.025f;
      float y=anvilY-life*unit*.94f;
      paint.setColor(i%3==0?0xFFFFD99A:0xFFDE7D38);paint.setAlpha((int)(220*opacity*Math.sin(life*Math.PI)));
      canvas.drawCircle(x,y,unit*(.0013f+random(i+7)*.002f),paint);
    }
    paint.setAlpha(255);
  }
  private void drawWords(Canvas canvas,ForgeIntroTimeline.Frame frame){
    if(frame.words<=0)return;
    paint.setColor(Color.WHITE);paint.setColorFilter(null);
    if(frame.smoke<=0){paint.setAlpha((int)(255*frame.words));canvas.drawBitmap(wordmark,wordsX,wordsY+(1-frame.words)*unit*.022f,paint);}
    else for(LetterTile tile:letters){
      float progress=clamp((frame.smoke-tile.delay*.58f)/.42f);
      float driftX=progress*unit*(.06f+tile.seed*.14f)+(float)Math.sin(progress*5+tile.seed*12)*unit*.012f*progress;
      float driftY=-unit*((.13f+tile.seed*.14f)*progress+.17f*progress*progress);
      float scale=1+progress*.9f;
      paint.setColorFilter(progress>0?ash:null);paint.setAlpha((int)(255*Math.pow(1-progress,1.6)));
      float x=wordsX+tile.source.left+driftX,y=wordsY+tile.source.top+driftY;
      destination.set(x,y,x+tile.source.width()*scale,y+tile.source.height()*scale);canvas.drawBitmap(wordmark,tile.source,destination,paint);
    }
    paint.setColorFilter(null);paint.setAlpha(255);
  }
  private void drawSmoke(Canvas canvas,float time,float progress){
    if(progress<=0||smokeSprite==null)return;
    float strength=(float)Math.sin(progress*Math.PI);
    for(int i=0;i<38;i++){
      float seed=random(i+729),lift=progress*(.25f+random(i+315)*.18f);
      float x=getWidth()/2f+(seed-.5f)*unit*.91f+progress*unit*.14f+(float)Math.sin(time+seed*10)*unit*.024f;
      float y=wordsY+wordmark.getHeight()*.65f-unit*lift;
      float radius=unit*(.033f+random(i+12)*.055f)*(1+progress*1.5f);
      destination.set(x-radius,y-radius,x+radius,y+radius);paint.setAlpha((int)(180*strength));canvas.drawBitmap(smokeSprite,null,destination,paint);
    }
    paint.setAlpha(255);
  }
  private static float random(int value){int n=value*747796405+289133645;n=((n>>>((n>>>28)+4))^n)*277803737;n=(n>>>22)^n;return (n&0x7fffffff)/(float)Integer.MAX_VALUE;}
  private static float clamp(float value){return Math.max(0,Math.min(1,value));}
}
