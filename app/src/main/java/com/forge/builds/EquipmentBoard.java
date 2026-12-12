package com.forge.builds;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native, proportional equipment arrangement; each slot is an accessible button. */
final class EquipmentBoard extends ViewGroup {
  interface Select {void open(JSONObject slot,JSONObject item);default void hold(JSONObject slot,JSONObject item){}}
  private final Ui ui;private final ArrayList<float[]> cells=new ArrayList<>();private boolean narrow;
  EquipmentBoard(Context context,JSONObject state,ItemIcons icons,Select select){
    super(context);ui=new Ui(context);
    boolean second=state.optInt("weaponSet",1)==2;
    String suffix=second?" Swap":"";
    addSlot(state,"Helmet","Helm",2.2f,0,1.6f,1.45f,icons,select);
    addSlot(state,"Amulet","Amulet",3.95f,.2f,1.05f,1.1f,icons,select);
    addSlot(state,"Weapon 1"+suffix,"Main hand",0,1.6f,1.2f,3,icons,select);
    addSlot(state,"Weapon 2"+suffix,"Off hand",4.8f,1.6f,1.2f,3,icons,select);
    addSlot(state,"Body Armour","Body",2.3f,1.6f,1.4f,2.8f,icons,select);
    addSlot(state,"Ring 1","Ring 1",1.25f,2.6f,1,1.2f,icons,select);
    addSlot(state,"Ring 2","Ring 2",3.75f,2.6f,1,1.2f,icons,select);
    addSlot(state,"Gloves","Gloves",.8f,4.8f,1.4f,1.5f,icons,select);
    addSlot(state,"Belt","Belt",2.3f,4.8f,1.4f,1.05f,icons,select);
    addSlot(state,"Boots","Boots",3.8f,4.8f,1.4f,1.65f,icons,select);
  }
  private void addSlot(JSONObject state,String name,String label,float x,float y,float w,float h,ItemIcons icons,Select select){
    JSONObject slot=findSlot(state,name);if(slot==null)return;JSONObject item=findItem(state,slot.optInt("itemId"),name);
    View tile=tile(getContext(),icons,label,item,()->select.open(slot,item),()->select.hold(slot,item));addView(tile);cells.add(new float[]{x,y,w,h});
  }
  static JSONObject findSlot(JSONObject state,String name){JSONArray slots=state.optJSONArray("slots");if(slots!=null)for(int i=0;i<slots.length();i++){JSONObject slot=slots.optJSONObject(i);if(slot!=null&&slot.optString("slotName").equals(name))return slot;}return null;}
  static boolean arranged(String name){for(String slot:new String[]{"Helmet","Amulet","Weapon 1","Weapon 2","Weapon 1 Swap","Weapon 2 Swap","Body Armour","Ring 1","Ring 2","Gloves","Belt","Boots"})if(slot.equals(name))return true;return false;}
  static JSONObject findItem(JSONObject state,int id,String slot){JSONArray items=state.optJSONArray("items");if(items!=null)for(int i=0;i<items.length();i++){JSONObject item=items.optJSONObject(i);if(item!=null&&item.optInt("itemId")==id&&(item.optString("slot",slot).equals(slot)))return item;}return null;}
  static int colour(JSONObject item){String rarity=item==null?"":item.optString("rarity");if(rarity.equalsIgnoreCase("UNIQUE"))return 0xFFCD8756;if(rarity.equalsIgnoreCase("RARE"))return Ui.GOLD;if(rarity.equalsIgnoreCase("MAGIC"))return 0xFF9DA8DD;return Ui.MUTED;}
  static View tile(Context context,ItemIcons icons,String label,JSONObject item,Runnable action){return tile(context,icons,label,item,action,null);}
  /** hold: long-press action (craft a new item for this slot), or null. */
  static View tile(Context context,ItemIcons icons,String label,JSONObject item,Runnable action,Runnable hold){
    Ui ui=new Ui(context);FrameLayout cell=new FrameLayout(context);int colour=colour(item);
    if(hold!=null)cell.setOnLongClickListener(v->{v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);hold.run();return true;});
    GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{item==null?Ui.BG:0xFF1C2330,Ui.BG});bg.setCornerRadius(ui.dp(4));bg.setStroke(ui.dp(1),item==null?Ui.EDGE:colour);
    cell.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44A9C2E0),bg,null));
    cell.setMinimumWidth(ui.dp(48));cell.setMinimumHeight(ui.dp(48));cell.setFocusable(true);cell.setClickable(true);cell.setOnClickListener(v->action.run());
    cell.setContentDescription(label+": "+(item==null?"Empty. Choose an item":item.optString("name")+", "+item.optString("baseName")+". Inspect or change item")+(hold!=null?". Hold to create an item by choosing its base and mods":""));
    View artwork;
    if(item!=null)artwork=icons.view(context,item);
    else{TextView empty=ui.text("+",22,Ui.EDGE);empty.setGravity(Gravity.CENTER);empty.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);artwork=empty;}
    FrameLayout.LayoutParams artLayout=new FrameLayout.LayoutParams(-1,-1);artLayout.setMargins(ui.dp(4),ui.dp(4),ui.dp(4),ui.dp(23));cell.addView(artwork,artLayout);
    TextView title=ui.text(label,10,Ui.MUTED);title.setGravity(Gravity.CENTER);title.setMaxLines(1);title.setBackgroundColor(0xCC090C11);title.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);cell.addView(title,new FrameLayout.LayoutParams(-1,ui.dp(22),Gravity.BOTTOM));return cell;
  }
  private static String abbreviation(String text){StringBuilder out=new StringBuilder();for(String word:text.split(" "))if(!word.isEmpty()&&out.length()<3)out.append(word.charAt(0));return out.toString();}
  @Override protected void onMeasure(int widthSpec,int heightSpec){
    int width=MeasureSpec.getSize(widthSpec);narrow=width<ui.dp(288);float unit=width/6f;int height=narrow?((getChildCount()+1)/2)*ui.dp(104):(int)(unit*6.6f);
    for(int i=0;i<getChildCount();i++){float[] c=cells.get(i);int childWidth=narrow?width/2-ui.dp(4):Math.max(ui.dp(48),(int)(c[2]*unit)-ui.dp(3));int childHeight=narrow?ui.dp(100):Math.max(ui.dp(48),(int)(c[3]*unit)-ui.dp(3));getChildAt(i).measure(MeasureSpec.makeMeasureSpec(childWidth,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(childHeight,MeasureSpec.EXACTLY));}
    setMeasuredDimension(width,resolveSize(height,heightSpec));
  }
  @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){float unit=(right-left)/6f;for(int i=0;i<getChildCount();i++){float[] c=cells.get(i);View v=getChildAt(i);int x=narrow?(i%2)*(right-left)/2:(int)(c[0]*unit),y=narrow?(i/2)*ui.dp(104):(int)(c[1]*unit);v.layout(x,y,x+v.getMeasuredWidth(),y+v.getMeasuredHeight());}}
}
