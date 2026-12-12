package com.forge.builds;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Equipment rows keep 48dp hit areas when the app window becomes narrow. */
final class EquipmentStrip extends ViewGroup {
  private final Ui ui;private int columns=1,cellWidth;
  EquipmentStrip(Context context){super(context);ui=new Ui(context);}
  void addTile(View view){addView(view);}
  @Override protected void onMeasure(int widthSpec,int heightSpec){
    int width=MeasureSpec.getSize(widthSpec);columns=Math.max(1,Math.min(5,width/ui.dp(52)));cellWidth=width/columns;
    for(int i=0;i<getChildCount();i++)getChildAt(i).measure(MeasureSpec.makeMeasureSpec(Math.max(1,cellWidth-ui.dp(4)),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(ui.dp(83),MeasureSpec.EXACTLY));
    setMeasuredDimension(width,resolveSize(((getChildCount()+columns-1)/columns)*ui.dp(89),heightSpec));
  }
  @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
    for(int i=0;i<getChildCount();i++){View child=getChildAt(i);int x=(i%columns)*cellWidth+ui.dp(2),y=(i/columns)*ui.dp(89)+ui.dp(3);child.layout(x,y,x+child.getMeasuredWidth(),y+child.getMeasuredHeight());}
  }
}
