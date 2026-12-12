package com.forge.builds;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class Ui {
  static final int BG=Color.rgb(9,12,17),CARD=Color.rgb(19,24,32),EDGE=Color.rgb(50,61,78),TEXT=Color.rgb(242,236,220),MUTED=Color.rgb(166,175,189),ACCENT=Color.rgb(156,186,222),GREEN=Color.rgb(160,196,152),GOLD=Color.rgb(228,192,118),RED=Color.rgb(236,146,126);
  final Context c;Ui(Context c){this.c=c;}
  int dp(float v){return (int)(v*c.getResources().getDisplayMetrics().density+.5f);}
  LinearLayout column(){LinearLayout v=new LinearLayout(c);v.setOrientation(LinearLayout.VERTICAL);return v;}
  LinearLayout row(){LinearLayout v=new LinearLayout(c);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
  GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));d.setStroke(dp(1),EDGE);return d;}
  TextView text(String s,int size,int color){TextView v=new TextView(c);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setFontFeatureSettings("tnum");return v;}
  TextView title(String s){TextView v=text(s,23,TEXT);v.setTypeface(Typeface.create("serif",Typeface.BOLD));v.setPadding(0,dp(12),0,dp(8));return v;}
  TextView label(String s){TextView v=text(s,14,MUTED);v.setPadding(0,dp(10),0,dp(6));return v;}
  TextView body(String s){TextView v=text(s,16,TEXT);v.setLineSpacing(dp(3),1);return v;}
  Button button(String s,Runnable action){Button b=new Button(c);b.setText(s);b.setTextSize(14);b.setTextColor(TEXT);b.setAllCaps(false);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setPadding(dp(14),dp(6),dp(14),dp(6));b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33A9C2E0),shape(CARD,7),null));b.setOnClickListener(v->action.run());return b;}
  Button primary(String s,Runnable action){Button b=button(s,action);GradientDrawable metal=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xFFC4D3E4,0xFF8098B5});metal.setCornerRadius(dp(7));metal.setStroke(dp(1),0xFFD6E1EE);b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF),metal,null));b.setTextColor(BG);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return b;}
  EditText input(String hint){EditText e=new EditText(c);e.setHint(hint);e.setTextSize(16);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setPadding(dp(12),dp(12),dp(12),dp(12));e.setBackground(shape(BG,10));e.setMinHeight(dp(50));return e;}
  LinearLayout card(){LinearLayout l=column();l.setPadding(dp(16),dp(13),dp(16),dp(13));GradientDrawable iron=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xFF1A212C,CARD});iron.setCornerRadius(dp(10));iron.setStroke(dp(1),EDGE);l.setBackground(iron);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);l.setLayoutParams(p);return l;}
  void add(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(-1,-2));}
  void gap(LinearLayout p,int height){View v=new View(c);p.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
  void weighted(LinearLayout row,View child){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(child,p);}
  void keyValue(LinearLayout parent,String key,String value){LinearLayout r=row();TextView k=text(key,15,MUTED),v=text(value,16,TEXT);v.setGravity(Gravity.END);r.addView(k,new LinearLayout.LayoutParams(0,-2,1));r.addView(v,new LinearLayout.LayoutParams(0,-2,1));r.setPadding(0,dp(7),0,dp(7));parent.addView(r);}
  ScrollView scroll(LinearLayout content){ScrollView s=new ScrollView(c);s.setFillViewport(true);s.setClipToPadding(false);s.setPadding(dp(16),dp(8),dp(16),dp(24));s.addView(content);return s;}
}
