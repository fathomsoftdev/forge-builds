package com.forge.builds;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native numeric drafts; only Apply sends them to the existing build editor. */
final class GemEditor {
  interface Apply { boolean save(int level,int quality); }
  interface Actions {boolean replace();boolean transfer();boolean details();}

  static void show(Context context,JSONObject gem,Apply apply,Actions actions){
    Ui ui=new Ui(context);JSONArray levels=gem.optJSONArray("availableLevels");
    if(!gem.optBoolean("editable",false)){
      new AlertDialog.Builder(context).setTitle(gem.optString("name"))
        .setMessage(gem.optString("sourceDescription","This skill's level is controlled by its granting source."))
        .setPositiveButton("Close",null).show();return;
    }
    if(levels==null||levels.length()==0){
      new AlertDialog.Builder(context).setTitle(gem.optString("name"))
        .setMessage("This gem's level data is unavailable in the bundled PoB engine.")
        .setPositiveButton("Close",null).show();return;
    }
    LinearLayout box=ui.column();box.setPadding(ui.dp(18),0,ui.dp(18),ui.dp(12));
    EditText level=number(ui,gem.optInt("baseLevel",1)),quality=number(ui,gem.optInt("baseQuality",0));
    level.setContentDescription("Gem base level");quality.setContentDescription("Gem base quality percent");
    row(ui,box,"Base level",level,levels,levels.optInt(0),levels.optInt(levels.length()-1));
    ui.add(box,ui.label(levels.length()==1?"This gem has one level in PoB's data.":"Available levels: "+levels.optInt(0)+"–"+levels.optInt(levels.length()-1)));
    row(ui,box,"Base quality (%)",quality,null,0,100);
    quality.setImeOptions(EditorInfo.IME_ACTION_DONE);
    ui.gap(box,8);
    ui.add(box,ui.body("Current total: level "+gem.optInt("level")+" · quality "+gem.optInt("quality")+"%"));
    ui.add(box,ui.label("Edit the gem's base values here. PoB calculates equipment, passive and skill-specific bonuses after Apply."));
    AlertDialog dialog=new AlertDialog.Builder(context).setTitle(gem.optString("name"))
      .setView(ui.scroll(box)).setPositiveButton("Apply",null).setNegativeButton("Cancel",null).create();
    if(actions!=null){
      ui.gap(box,10);ui.add(box,ui.button("Replace gem",()->{if(actions.replace())dialog.dismiss();}));ui.gap(box,6);
      ui.add(box,ui.button("Move / swap",()->{if(actions.transfer())dialog.dismiss();}));ui.gap(box,6);
      ui.add(box,ui.button("Details and enable / remove",()->{if(actions.details())dialog.dismiss();}));
    }
    dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
      Integer l=parse(level),q=parse(quality);if(l==null||q==null)return;
      boolean valid=false;for(int i=0;i<levels.length();i++)if(levels.optInt(i)==l){valid=true;break;}
      if(!valid){level.setError("Choose an available level for this gem");level.requestFocus();return;}
      if(q<0||q>100){quality.setError("Enter quality from 0 to 100");quality.requestFocus();return;}
      if(apply.save(l,q))dialog.dismiss();
    }));
    dialog.show();
  }
  private static EditText number(Ui ui,int value){
    EditText input=ui.input("");input.setSingleLine(true);input.setInputType(InputType.TYPE_CLASS_NUMBER);
    input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});input.setGravity(Gravity.CENTER);
    input.setText(String.valueOf(value));input.setSelectAllOnFocus(true);return input;
  }
  private static Integer parse(EditText input){
    try{return Integer.parseInt(input.getText().toString().trim());}
    catch(NumberFormatException error){input.setError("Enter a whole number");input.requestFocus();return null;}
  }
  private static void row(Ui ui,LinearLayout box,String label,EditText input,JSONArray choices,int min,int max){
    ui.add(box,ui.label(label));LinearLayout row=ui.row();
    Button minus=ui.button("−",()->step(input,-1,choices,min,max));minus.setContentDescription("Decrease "+label);
    Button plus=ui.button("+",()->step(input,1,choices,min,max));plus.setContentDescription("Increase "+label);
    row.addView(minus,new LinearLayout.LayoutParams(ui.dp(52),ui.dp(52)));
    LinearLayout.LayoutParams field=new LinearLayout.LayoutParams(0,-2,1);field.setMargins(ui.dp(8),0,ui.dp(8),0);row.addView(input,field);
    row.addView(plus,new LinearLayout.LayoutParams(ui.dp(52),ui.dp(52)));ui.add(box,row);
    if(min==max){minus.setEnabled(false);plus.setEnabled(false);input.setEnabled(false);}
  }
  private static void step(EditText input,int direction,JSONArray choices,int min,int max){
    Integer current=parse(input);if(current==null)return;int next=current;
    if(choices==null)next=Math.max(min,Math.min(max,current+direction));
    else if(direction>0){for(int i=0;i<choices.length();i++)if(choices.optInt(i)>current){next=choices.optInt(i);break;}}
    else{for(int i=choices.length()-1;i>=0;i--)if(choices.optInt(i)<current){next=choices.optInt(i);break;}}
    input.setError(null);input.setText(String.valueOf(next));input.setSelection(input.length());
  }
}
