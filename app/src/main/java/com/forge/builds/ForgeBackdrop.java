package com.forge.builds;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Blue-black iron grain and a cold forge light, generated locally at tiny resolution. */
final class ForgeBackdrop extends Drawable {
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Shader grain;
  private Shader glow;
  ForgeBackdrop(){
    Bitmap texture=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
    int[] pixels=new int[96*96];int seed=92821;
    for(int i=0;i<pixels.length;i++){seed=seed*1664525+1013904223;int alpha=3+((seed>>>24)&7);pixels[i]=(alpha<<24)|0x9FB2C8;}
    texture.setPixels(pixels,0,96,0,0,96,96);
    grain=new BitmapShader(texture,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
  }
  @Override protected void onBoundsChange(Rect bounds){glow=new RadialGradient(bounds.centerX(),bounds.bottom,Math.max(1,bounds.height()*.78f),new int[]{0xFF142030,Ui.BG,Ui.BG},new float[]{0,.72f,1},Shader.TileMode.CLAMP);}
  @Override public void draw(Canvas canvas){paint.setShader(glow);paint.setColor(Ui.BG);canvas.drawRect(getBounds(),paint);paint.setShader(grain);paint.setColor(0xFFFFFFFF);canvas.drawRect(getBounds(),paint);paint.setShader(null);}
  @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
  @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
  @Override public int getOpacity(){return PixelFormat.OPAQUE;}
}
