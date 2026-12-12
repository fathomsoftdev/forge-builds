package com.forge.builds;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native equipment, item details and reviewed PoB-backed planned edits. */
final class GearUi {
  interface Reply {void accept(JSONObject response);}
  interface Host {
    String buildId(); int revision(); boolean current(String id,int revision);
    void call(String type,JSONObject args,Reply reply);
    void equip(int itemId,String slotName); void apply(String token); void applyCraft(String token);
    void switchWeapons(boolean second); void paste(String slotName); void error(String message);
    void trade(int itemId,String slotName,java.util.function.BooleanSupplier owner);
    boolean canUndo(); void undo();
  }
  private final Activity context;private final Ui ui;private final ItemIcons icons;private final Host host;
  private final ArrayList<Dialog> dialogs=new ArrayList<>();private int epoch;
  GearUi(Activity context,ItemIcons icons,Host host){this.context=context;this.ui=new Ui(context);this.icons=icons;this.host=host;}
  private final class Guard {
    final String id=host.buildId();final int revision=host.revision(),screenEpoch=epoch;
    boolean valid(){return screenEpoch==epoch&&host.current(id,revision);}
  }
  private static JSONObject obj(Object... values){JSONObject out=new JSONObject();try{for(int i=0;i<values.length;i+=2)out.put(String.valueOf(values[i]),values[i+1]);}catch(Exception e){throw new IllegalArgumentException(e);}return out;}
  private static String error(JSONObject response){String e=response.optString("error");JSONObject data=response.optJSONObject("data");if(e.isEmpty()&&data!=null)e=data.optString("error");if(e.isEmpty()&&response.optString("type").equals("error"))e=response.optString("message","PoB could not complete this change.");return e;}
  private void forge(String name,JSONObject args,Guard guard,Reply reply){
    host.call("forge",obj("name",name,"args",args),response->{if(!guard.valid())return;String e=error(response);if(!e.isEmpty()){host.error(e);return;}JSONObject data=response.optJSONObject("data");if(data==null){host.error("PoB did not return this item's details.");return;}reply.accept(data);});
  }
  void render(LinearLayout body){
    close();
    ui.add(body,ui.title("Equipment"));ui.add(body,ui.label("Tap an item to inspect, swap or edit it. Hold a slot (or tap Create item) to make an item by choosing its base and mods, no item text needed."));
    LinearLayout area=ui.column();ui.add(body,area);TextView loading=ui.label("Opening your equipment…");ui.add(area,loading);Guard guard=new Guard();
    forge("forgeGearState",new JSONObject(),guard,state->{if(area.getWindowToken()==null&&!area.isAttachedToWindow())return;area.removeAllViews();
      LinearLayout tools=ui.row();int weaponSet=state.optInt("weaponSet",1);
      ui.weighted(tools,ui.button("Weapon set "+(weaponSet==2?"II":"I")+"  ⇄",()->{if(guard.valid())host.switchWeapons(weaponSet!=2);}));
      ui.weighted(tools,ui.button("Create item",()->{if(guard.valid())createForSlot(state,guard);}));
      ui.weighted(tools,ui.button("Paste item",()->{if(guard.valid())host.paste(null);}));ui.add(area,tools);ui.gap(area,12);
      area.addView(new EquipmentBoard(context,state,icons,new EquipmentBoard.Select(){
        public void open(JSONObject slot,JSONObject item){if(!guard.valid())return;if(item==null)picker(slot.optString("slotName"),guard);else itemPanel(slot.optString("slotName"),item,guard);}
        public void hold(JSONObject slot,JSONObject item){if(guard.valid())craftBases(slot.optString("slotName"),item,guard);}
      }),new LinearLayout.LayoutParams(-1,-2));
      addStrip(area,state,"Flasks & charms",0,guard);addStrip(area,state,"Jewels",1,guard);addStrip(area,state,"Other equipment",2,guard);
      if(host.canUndo()){ui.gap(area,12);ui.add(area,ui.button("Undo equipment change",()->{if(guard.valid())host.undo();}));}
    });
  }
  private void addStrip(LinearLayout body,JSONObject state,String title,int kind,Guard guard){
    boolean jewels=kind==1;
    JSONArray slots=state.optJSONArray("slots");ArrayList<JSONObject> selected=new ArrayList<>();
    if(slots!=null)for(int i=0;i<slots.length();i++){JSONObject slot=slots.optJSONObject(i);if(slot==null)continue;String name=slot.optString("slotName"),group=slot.optString("group").toLowerCase(Locale.ROOT);boolean isJewel=group.contains("jewel")||name.startsWith("Jewel");boolean isUtility=name.startsWith("Flask")||name.startsWith("Charm");if(kind==1?isJewel:kind==0?isUtility:!isJewel&&!isUtility&&!EquipmentBoard.arranged(name))selected.add(slot);}
    if(selected.isEmpty())return;ui.add(body,ui.label(title.toUpperCase(Locale.ROOT)));
    EquipmentStrip strip=new EquipmentStrip(context);
    for(int i=0;i<selected.size();i++){JSONObject slot=selected.get(i);String name=slot.optString("slotName");JSONObject item=EquipmentBoard.findItem(state,slot.optInt("itemId"),name);String label=slot.optString("displayName",name);if(jewels)label="Jewel "+(i+1);strip.addTile(EquipmentBoard.tile(context,icons,label,item,()->{if(!guard.valid())return;if(item==null)picker(name,guard);else itemPanel(name,item,guard);},()->{if(guard.valid())craftBases(name,item,guard);}));}
    body.addView(strip,new LinearLayout.LayoutParams(-1,-2));
  }
  private final class Sheet {
    final Dialog dialog;final LinearLayout body,footer;
    Sheet(String title){
      dialog=new Dialog(context,android.R.style.Theme_Material_NoActionBar);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout root=ui.column();root.setPadding(ui.dp(16),ui.dp(8),ui.dp(16),ui.dp(8));
      root.setOnApplyWindowInsetsListener((view,insets)->{root.setPadding(ui.dp(16)+insets.getStableInsetLeft(),ui.dp(8)+insets.getStableInsetTop(),ui.dp(16)+insets.getStableInsetRight(),ui.dp(8)+insets.getStableInsetBottom());return insets;});
      LinearLayout header=ui.row();TextView heading=ui.title(title);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));header.addView(ui.button("Close",dialog::dismiss));ui.add(root,header);
      body=ui.column();ScrollView scroll=new ScrollView(context);scroll.setFillViewport(true);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));footer=ui.column();ui.gap(footer,8);ui.add(root,footer);dialog.setContentView(root);dialogs.add(dialog);dialog.setOnDismissListener(d->dialogs.remove(dialog));
    }
    void show(){dialog.show();Window window=dialog.getWindow();window.setLayout(-1,-1);window.setBackgroundDrawable(new ForgeBackdrop());window.setStatusBarColor(Ui.BG);window.setNavigationBarColor(Ui.BG);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
  }
  private void itemPanel(String slot,JSONObject item,Guard guard){
    Sheet sheet=new Sheet(slot);details(sheet.body,item);ui.add(sheet.footer,ui.primary("Swap item",()->{if(guard.valid()){sheet.dialog.dismiss();picker(slot,guard);}}));ui.gap(sheet.footer,6);
    ui.add(sheet.footer,ui.button("Edit tiers & rolls",()->{if(guard.valid()){sheet.dialog.dismiss();editor(item.optInt("itemId"),slot,null,guard);}}));ui.gap(sheet.footer,6);ui.add(sheet.footer,ui.button("Find on trade",()->{if(guard.valid())host.trade(item.optInt("itemId"),slot,()->guard.valid()&&sheet.dialog.isShowing());}));sheet.show();
  }
  private void details(LinearLayout body,JSONObject item){
    LinearLayout hero=ui.row();hero.addView(icons.view(context,item),new LinearLayout.LayoutParams(ui.dp(78),ui.dp(104)));
    LinearLayout name=ui.column();name.setPadding(ui.dp(12),0,0,0);ui.add(name,ui.text(item.optString("name",item.optString("baseName")),22,EquipmentBoard.colour(item)));ui.add(name,ui.label(item.optString("baseName")));hero.addView(name,new LinearLayout.LayoutParams(0,-2,1));ui.add(body,hero);
    LinearLayout properties=ui.card();ui.keyValue(properties,"Item level",String.valueOf(item.optInt("itemLevel")));ui.keyValue(properties,"Required level",String.valueOf(item.optInt("levelReq")));if(item.optInt("quality")!=0)ui.keyValue(properties,"Quality",item.optInt("quality")+"%");
    JSONObject weapon=item.optJSONObject("weapon");if(weapon!=null){number(properties,weapon,"totalDps","Weapon DPS",false);number(properties,weapon,"physDps","Physical DPS",false);number(properties,weapon,"aps","Attacks per second",false);number(properties,weapon,"critChance","Critical chance",true);}
    JSONObject armour=item.optJSONObject("armour");if(armour!=null){number(properties,armour,"armour","Armour",false);number(properties,armour,"evasion","Evasion",false);number(properties,armour,"energyShield","Energy shield",false);}
    JSONObject flask=item.optJSONObject("flask");if(flask==null)flask=item.optJSONObject("charm");if(flask!=null){number(properties,flask,"duration","Duration",false);number(properties,flask,"chargesUsed","Charges used",false);number(properties,flask,"chargesMax","Maximum charges",false);}
    ui.add(body,properties);
    String[] groups={"enchantMods","implicitMods","runeMods","explicitMods","buffMods"},labels={"ENCHANTMENTS","IMPLICITS","AUGMENTS","MODIFIERS","EFFECT"};
    for(int i=0;i<groups.length;i++){JSONArray mods=item.optJSONArray(groups[i]);if(mods==null||mods.length()==0)continue;ui.add(body,ui.label(labels[i]));for(int k=0;k<mods.length();k++){JSONObject mod=mods.optJSONObject(k);if(mod==null)continue;TextView line=ui.body(mod.optString("line"));line.setTextColor(mod.optBoolean("fractured")?Ui.GOLD:mod.optBoolean("crafted")?Ui.GREEN:0xFFB4BFE9);line.setPadding(0,ui.dp(4),0,ui.dp(4));ui.add(body,line);}}
    ArrayList<String> flags=new ArrayList<>();for(String key:new String[]{"corrupted","mirrored","fractured","doubleCorrupted"})if(item.optBoolean(key))flags.add(key.equals("doubleCorrupted")?"Double corrupted":Character.toUpperCase(key.charAt(0))+key.substring(1));if(!flags.isEmpty())ui.add(body,ui.text(android.text.TextUtils.join(" · ",flags),14,Ui.RED));ui.gap(body,12);
  }
  private void number(LinearLayout body,JSONObject data,String key,String label,boolean percent){double value=data.optDouble(key,0);if(value>0)ui.keyValue(body,label,format(value)+(percent?"%":""));}
  private interface Pick {void choose(JSONObject item);}
  private void choose(String title,String hint,JSONArray choices,Guard guard,Pick action){
    Sheet sheet=new Sheet(title);((View)sheet.body.getParent()).setVisibility(View.GONE);LinearLayout root=(LinearLayout)sheet.footer.getParent();int at=root.indexOfChild(sheet.footer);
    LinearLayout area=ui.column();EditText search=ui.input(hint);search.setSingleLine(true);ui.add(area,search);ui.gap(area,8);ArrayList<JSONObject> all=new ArrayList<>(),filtered=new ArrayList<>();for(int i=0;i<choices.length();i++){JSONObject choice=choices.optJSONObject(i);if(choice!=null)all.add(choice);}filtered.addAll(all);
    ListView list=new ListView(context);list.setDividerHeight(ui.dp(1));BaseAdapter adapter=new BaseAdapter(){
      public int getCount(){return filtered.size();}public JSONObject getItem(int position){return filtered.get(position);}public long getItemId(int position){return position;}
      public View getView(int position,View old,ViewGroup parent){JSONObject item=getItem(position);LinearLayout row=ui.row();row.setPadding(ui.dp(5),ui.dp(8),ui.dp(5),ui.dp(8));row.setMinimumHeight(ui.dp(64));boolean art=item.has("iconName")||item.has("itemId");if(art)row.addView(icons.view(context,item),new LinearLayout.LayoutParams(ui.dp(44),ui.dp(54)));LinearLayout text=ui.column();text.setPadding(ui.dp(art?10:4),0,0,0);ui.add(text,ui.text(item.optString("label",item.optString("name")),16,EquipmentBoard.colour(item)));String sub=item.optString("subtitle",item.optString("baseName"));if(item.optBoolean("isEquipped"))sub="Equipped"+(sub.isEmpty()?"":" · "+sub);if(!sub.isEmpty())ui.add(text,ui.text(sub,13,Ui.MUTED));row.addView(text,new LinearLayout.LayoutParams(0,-2,1));return row;}
    };list.setAdapter(adapter);FrameLayout frame=new FrameLayout(context);frame.addView(list,new FrameLayout.LayoutParams(-1,-1));TextView empty=ui.body("No matching items. Paste item text to add another.");empty.setGravity(Gravity.CENTER);frame.addView(empty,new FrameLayout.LayoutParams(-1,-1));list.setEmptyView(empty);area.addView(frame,new LinearLayout.LayoutParams(-1,0,1));root.addView(area,at,new LinearLayout.LayoutParams(-1,0,1));
    search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){String query=s.toString().trim().toLowerCase(Locale.ROOT);filtered.clear();for(JSONObject item:all)if((item.optString("name")+" "+item.optString("label")+" "+item.optString("baseName")+" "+item.optString("subtitle")).toLowerCase(Locale.ROOT).contains(query))filtered.add(item);adapter.notifyDataSetChanged();}public void afterTextChanged(Editable value){}});
    list.setOnItemClickListener((parent,view,position,id)->{if(!guard.valid())return;JSONObject item=filtered.get(position);sheet.dialog.dismiss();action.choose(item);});sheet.show();
  }
  private void picker(String slot,Guard guard){
    host.call("getSlotItems",obj("slotName",slot),response->{if(!guard.valid())return;String e=error(response);if(!e.isEmpty()){host.error(e);return;}JSONArray entries=response.optJSONArray("data");if(entries==null)entries=new JSONArray();
      if(entries.length()==0){Sheet sheet=new Sheet(slot);ui.add(sheet.body,ui.body("No compatible items are saved for this slot yet."));ui.add(sheet.footer,ui.primary("Create item (pick base & mods)",()->{if(guard.valid()){sheet.dialog.dismiss();craftBases(slot,null,guard);}}));ui.gap(sheet.footer,6);ui.add(sheet.footer,ui.button("Paste item text",()->{if(guard.valid()){sheet.dialog.dismiss();host.paste(slot);}}));sheet.show();return;}
      JSONArray options=entries;choose("Swap · "+slot,"Search saved items",options,guard,item->compareSaved(slot,item,guard));
    });
  }
  private void compareSaved(String slot,JSONObject item,Guard guard){
    host.call("calcItemImpact",obj("itemId",item.optInt("itemId"),"slotName",slot),response->{if(!guard.valid())return;String e=error(response);if(!e.isEmpty()){host.error(e);return;}Sheet sheet=new Sheet("Compare · "+slot);ui.add(sheet.body,ui.title(item.optString("name")));ui.add(sheet.body,ui.label(item.optString("baseName")));ui.add(sheet.body,ui.label("CHANGE FROM EQUIPPED ITEM"));JSONObject data=response.optJSONObject("data");deltas(sheet.body,data==null?null:data.optJSONObject("deltas"));ui.add(sheet.footer,ui.primary("Equip item",()->{if(guard.valid()){sheet.dialog.dismiss();host.equip(item.optInt("itemId"),slot);}}));ui.gap(sheet.footer,6);ui.add(sheet.footer,ui.button("Paste another item",()->{if(guard.valid()){sheet.dialog.dismiss();host.paste(slot);}}));sheet.show();});
  }
  private void editor(int itemId,String slot,String token,Guard guard){
    JSONObject args=obj("itemId",itemId,"slotName",slot);if(token!=null)try{args.put("token",token);}catch(Exception ignored){}
    forge("forgeGearEditor",args,guard,result->{JSONObject item=result.optJSONObject("item");if(item==null)return;Sheet sheet=new Sheet("Tiers & rolls");ui.add(sheet.body,ui.text(item.optString("name"),21,EquipmentBoard.colour(item)));ui.add(sheet.body,ui.label("Plan a copy. Review the changes before equipping it."));
      if(result.optBoolean("qualityEditable"))ui.add(sheet.body,ui.button("Quality  ·  "+item.optInt("quality")+"%",()->{if(guard.valid())numeric("Quality",item.optInt("quality"),0,result.optInt("qualityMax",30),guard,value->{sheet.dialog.dismiss();preview(itemId,slot,token,obj("kind","quality","value",value),guard);});}));
      JSONArray bases=result.optJSONArray("bases");if(bases!=null&&bases.length()>0){ui.gap(sheet.body,6);ui.add(sheet.body,ui.button("Change base  ·  "+item.optString("baseName"),()->{if(guard.valid()){sheet.dialog.dismiss();choose("Base type","Search compatible bases",bases,guard,base->preview(itemId,slot,token,obj("kind","base","name",base.optString("name")),guard));}}));}
      JSONArray mods=result.optJSONArray("modifiers");ui.add(sheet.body,ui.label("MODIFIER TIERS"));int editable=0;
      if(mods!=null)for(int i=0;i<mods.length();i++){JSONObject mod=mods.optJSONObject(i);if(mod==null)continue;JSONArray families=mod.optJSONArray("choices");LinearLayout card=ui.card();ui.add(card,ui.body(mod.optString("line")));if(families!=null&&families.length()>0){editable++;ui.gap(card,8);ui.add(card,ui.button("Choose tier",()->{if(guard.valid()){sheet.dialog.dismiss();family(itemId,slot,token,mod,guard);}}));}else ui.add(card,ui.text("Kept as imported",12,Ui.MUTED));ui.add(sheet.body,card);}
      if(editable==0)ui.add(sheet.body,ui.body("This item has no supported modifier tier replacements. Existing modifiers will be preserved."));else ui.add(sheet.body,ui.label("Imported rolls are shown as received. Choose a modifier family and tier to replace a supported line."));
      JSONArray ranges=result.optJSONArray("ranges");if(ranges!=null&&ranges.length()>0){ui.add(sheet.body,ui.label("ROLLS"));for(int i=0;i<ranges.length();i++){JSONObject range=ranges.optJSONObject(i);if(range==null)continue;ui.add(sheet.body,ui.button(range.optString("label","Roll")+"  ·  "+Math.round(range.optDouble("range",.5)*100)+"%",()->{if(guard.valid())roll("Roll within item range",range.optDouble("range",.5),guard,value->{sheet.dialog.dismiss();preview(itemId,slot,token,obj("kind","range","lineIndex",range.optInt("index"),"roll",value),guard);});}));ui.gap(sheet.body,6);}}
      JSONArray variants=result.optJSONArray("variants");if(variants!=null&&variants.length()>0){ui.add(sheet.body,ui.label("VARIANTS"));for(int i=0;i<variants.length();i++){JSONObject variant=variants.optJSONObject(i);if(variant==null)continue;ui.add(sheet.body,ui.button(variant.optString("label"),()->{if(guard.valid()){sheet.dialog.dismiss();preview(itemId,slot,token,obj("kind","variant","value",variant.optInt("index")),guard);}}));ui.gap(sheet.body,6);}}
      sheet.show();
    });
  }
  private void family(int itemId,String slot,String token,JSONObject modifier,Guard guard){
    JSONArray families=modifier.optJSONArray("choices");if(families==null||families.length()==0)return;
    if(families.length()==1){tiers(itemId,slot,token,modifier,families.optJSONObject(0),guard);return;}
    choose("Choose modifier family","Search modifier families",families,guard,choice->tiers(itemId,slot,token,modifier,choice,guard));
  }
  private void tiers(int itemId,String slot,String token,JSONObject modifier,JSONObject family,Guard guard){
    Sheet sheet=new Sheet("Choose tier");ui.add(sheet.body,ui.body("Replacing: "+modifier.optString("line")));ui.add(sheet.body,ui.label(family.optString("label")));JSONArray tiers=family.optJSONArray("tiers");
    if(tiers!=null)for(int i=0;i<tiers.length();i++){JSONObject tier=tiers.optJSONObject(i);if(tier==null)continue;LinearLayout card=ui.card();String low=tier.optString("minLine"),high=tier.optString("maxLine");ui.add(card,ui.text(tier.optString("label","T"+tier.optInt("tier")),18,Ui.GOLD));if(!low.isEmpty())ui.add(card,ui.body(low+(high.isEmpty()||low.equals(high)?"":"\nthrough\n"+high)));int required=tier.optInt("requiredLevel");ui.add(card,ui.label("Requires item level "+required));Button choose=ui.button(tier.optBoolean("available",true)?"Choose this tier":tier.optString("unavailableReason","Needs a higher item level"),()->{if(guard.valid())roll("Choose tier roll",.5,guard,value->{sheet.dialog.dismiss();preview(itemId,slot,token,obj("kind","tier","lineIndex",modifier.optInt("index"),"familyId",family.optString("id"),"modId",tier.optString("id"),"roll",value),guard);});});choose.setEnabled(tier.optBoolean("available",true));choose.setAlpha(choose.isEnabled()?1:.45f);ui.add(card,choose);ui.add(sheet.body,card);}
    sheet.show();
  }
  private interface IntChoice {void choose(int value);}private interface RollChoice {void choose(double value);}
  private void numeric(String title,int initial,int min,int max,Guard guard,IntChoice action){
    Sheet sheet=new Sheet(title);ui.add(sheet.body,ui.label("Choose a value from "+min+" to "+max));EditText value=ui.input(title);value.setInputType(InputType.TYPE_CLASS_NUMBER);value.setText(String.valueOf(initial));ui.add(sheet.body,value);TextView problem=ui.text("",14,Ui.RED);ui.add(sheet.body,problem);ui.add(sheet.footer,ui.primary("Preview",()->{if(!guard.valid())return;try{int n=Integer.parseInt(value.getText().toString());if(n<min||n>max)throw new IllegalArgumentException();sheet.dialog.dismiss();action.choose(n);}catch(Exception e){problem.setText("Enter a whole number from "+min+" to "+max+".");}}));sheet.show();
  }
  private void roll(String title,double initial,Guard guard,RollChoice action){
    Sheet sheet=new Sheet(title);ui.add(sheet.body,ui.body("0% is the lowest roll. 100% is the highest."));TextView value=ui.title(Math.round(initial*100)+"%");ui.add(sheet.body,value);SeekBar bar=new SeekBar(context);bar.setMax(100);bar.setProgress((int)Math.round(initial*100));bar.setContentDescription("Roll percentage");bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int progress,boolean user){value.setText(progress+"%");}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});ui.add(sheet.body,bar);LinearLayout ends=ui.row();ui.weighted(ends,ui.button("Min",()->bar.setProgress(0)));ui.weighted(ends,ui.button("Mid",()->bar.setProgress(50)));ui.weighted(ends,ui.button("Max",()->bar.setProgress(100)));ui.add(sheet.body,ends);ui.add(sheet.footer,ui.primary("Preview change",()->{if(guard.valid()){sheet.dialog.dismiss();action.choose(bar.getProgress()/100d);}}));sheet.show();
  }
  private void preview(int itemId,String slot,String token,JSONObject operation,Guard guard){
    JSONObject args=obj("itemId",itemId,"slotName",slot,"operation",operation);if(token!=null)try{args.put("token",token);}catch(Exception ignored){}
    forge("forgeGearPreview",args,guard,result->{Sheet sheet=new Sheet("Review planned item");ui.add(sheet.body,ui.label("CHANGE FROM YOUR EQUIPPED ITEM"));deltas(sheet.body,result.optJSONObject("deltas"));JSONArray changes=result.optJSONArray("changes");if(changes!=null)for(int i=0;i<changes.length();i++)ui.add(sheet.body,ui.label(changes.optString(i)));JSONObject item=result.optJSONObject("item");if(item!=null)details(sheet.body,item);String next=result.optString("token");
      ui.add(sheet.footer,ui.primary("Equip planned copy",()->{if(guard.valid()&&!next.isEmpty()){close();host.apply(next);}}));ui.gap(sheet.footer,6);ui.add(sheet.footer,ui.button("Keep editing",()->{if(guard.valid()){sheet.dialog.dismiss();editor(itemId,slot,next,guard);}}));sheet.show();
    });
  }
  // ---- Create an item for the build by choosing its base and mods (no item text) ----
  private void createForSlot(JSONObject state,Guard guard){
    JSONArray slots=state.optJSONArray("slots"),choices=new JSONArray();
    if(slots!=null)for(int i=0;i<slots.length();i++){JSONObject slot=slots.optJSONObject(i);if(slot==null)continue;JSONObject item=EquipmentBoard.findItem(state,slot.optInt("itemId"),slot.optString("slotName"));
      choices.put(obj("label",slot.optString("displayName",slot.optString("slotName")),"slotName",slot.optString("slotName"),"heldId",slot.optInt("itemId"),"subtitle",item==null?"Empty":"Now: "+item.optString("name")));}
    choose("Create item · which slot?","Search slots",choices,guard,slot->craftBases(slot.optString("slotName"),EquipmentBoard.findItem(state,slot.optInt("heldId"),slot.optString("slotName")),guard));
  }
  private void craftBases(String slot,JSONObject held,Guard guard){
    forge("forgeCraftBases",obj("slotName",slot),guard,result->{
      JSONArray bases=result.optJSONArray("bases");if(bases==null||bases.length()==0){host.error("No bases fit "+slot+".");return;}
      // The held item's base goes first, so remaking it is one tap.
      JSONArray ordered=new JSONArray();String current=held==null?"":held.optString("baseName");
      for(int i=0;i<bases.length();i++)if(bases.optJSONObject(i).optString("name").equals(current))ordered.put(bases.optJSONObject(i));
      for(int i=0;i<bases.length();i++)if(!bases.optJSONObject(i).optString("name").equals(current))ordered.put(bases.optJSONObject(i));
      choose("New item · "+slot+" · base","Search bases",ordered,guard,base->craftStart(slot,base.optString("name"),100,guard));
    });
  }
  private void craftStart(String slot,String base,int level,Guard guard){
    forge("forgeCraftStart",obj("slotName",slot,"baseName",base,"itemLevel",level),guard,state->craftSheet(state,guard));
  }
  private void craftSheet(JSONObject state,Guard guard){
    String slot=state.optString("slotName"),token=state.optString("token");JSONObject item=state.optJSONObject("item");if(item==null)return;
    Sheet sheet=new Sheet("New item · "+slot);details(sheet.body,item);
    ui.add(sheet.body,ui.button("Change base",()->{if(guard.valid()){sheet.dialog.dismiss();craftBases(slot,item,guard);}}));
    JSONArray prefixes=state.optJSONArray("prefixes"),suffixes=state.optJSONArray("suffixes");
    if((prefixes==null||prefixes.length()==0)&&(suffixes==null||suffixes.length()==0))ui.add(sheet.body,ui.body("This base has no prefixes or suffixes to choose."));
    affixCards(sheet,"PREFIXES","Prefix",prefixes,token,guard);affixCards(sheet,"SUFFIXES","Suffix",suffixes,token,guard);
    ui.add(sheet.footer,ui.primary("Review & equip",()->{if(guard.valid())forge("forgeCraftPreview",obj("token",token),guard,review->{
      Sheet check=new Sheet("Review new item");ui.add(check.body,ui.label("CHANGE FROM YOUR EQUIPPED ITEM"));deltas(check.body,review.optJSONObject("deltas"));JSONObject shown=review.optJSONObject("item");if(shown!=null)details(check.body,shown);
      ui.add(check.footer,ui.primary("Equip this item",()->{if(guard.valid()){close();host.applyCraft(token);}}));ui.gap(check.footer,6);ui.add(check.footer,ui.button("Keep editing",check.dialog::dismiss));check.show();});}));
    sheet.show();
  }
  private void affixCards(Sheet sheet,String title,String kind,JSONArray rows,String token,Guard guard){
    if(rows==null||rows.length()==0)return;ui.add(sheet.body,ui.label(title));
    for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row==null)continue;int index=row.optInt("index");boolean set=!row.optString("modId","None").equals("None");
      LinearLayout card=ui.card();ui.add(card,set?ui.body(row.optString("line")):ui.text("Empty "+kind.toLowerCase(Locale.ROOT),16,Ui.MUTED));
      if(set&&!row.optString("affix").isEmpty())ui.add(card,ui.label(row.optString("affix")));
      LinearLayout buttons=ui.row();
      ui.weighted(buttons,ui.button(set?"Change":"Choose mod",()->{if(guard.valid())forge("forgeCraftChoices",obj("token",token,"kind",kind,"index",index),guard,choices->{JSONArray families=choices.optJSONArray("families");if(families==null||families.length()==0){host.error("No more "+kind.toLowerCase(Locale.ROOT)+"es can roll on this item.");return;}
        choose(kind+" "+index+" · pick a mod","Search mods",families,guard,family->craftTiers(sheet,kind,index,token,family,guard));});}));
      if(set)ui.weighted(buttons,ui.button("Clear",()->{if(guard.valid()){sheet.dialog.dismiss();forge("forgeCraftSet",obj("token",token,"kind",kind,"index",index,"modId","None"),guard,next->craftSheet(next,guard));}}));
      ui.gap(card,8);ui.add(card,buttons);ui.add(sheet.body,card);}
  }
  private void craftTiers(Sheet parent,String kind,int index,String token,JSONObject family,Guard guard){
    Sheet sheet=new Sheet("Choose tier");ui.add(sheet.body,ui.label(family.optString("label")));JSONArray tiers=family.optJSONArray("tiers");
    if(tiers!=null)for(int i=0;i<tiers.length();i++){JSONObject tier=tiers.optJSONObject(i);if(tier==null)continue;LinearLayout card=ui.card();String low=tier.optString("minLine"),high=tier.optString("maxLine");
      ui.add(card,ui.text(tier.optString("label"),18,Ui.GOLD));if(!low.isEmpty())ui.add(card,ui.body(low.equals(high)||high.isEmpty()?low:low+"\nto\n"+high));
      boolean ok=tier.optBoolean("available",true);Button pick=ui.button(ok?"Choose this tier":tier.optString("unavailableReason","Needs a higher item level"),()->{if(guard.valid())roll("Roll",.5,guard,value->{sheet.dialog.dismiss();parent.dialog.dismiss();forge("forgeCraftSet",obj("token",token,"kind",kind,"index",index,"modId",tier.optString("id"),"roll",value),guard,next->craftSheet(next,guard));});});
      pick.setEnabled(ok);pick.setAlpha(ok?1:.45f);ui.add(card,pick);ui.add(sheet.body,card);}
    sheet.show();
  }
  private void deltas(LinearLayout body,JSONObject values){
    int count=0;LinearLayout card=ui.card();if(values!=null){Iterator<String> keys=values.keys();while(keys.hasNext()){JSONObject stat=values.optJSONObject(keys.next());if(stat==null)continue;double value=stat.optDouble("value",0);if(Math.abs(value)<.00001)continue;count++;ui.keyValue(card,stat.optString("label"),(value>0?"+":"")+format(value));}}if(count==0)ui.add(card,ui.body("No reported change to the displayed build stats."));ui.add(body,card);
  }
  private static String format(double value){return new DecimalFormat(Math.abs(value)>=100?"#,##0":"#,##0.##").format(value);}
  void close(){epoch++;for(Dialog dialog:new ArrayList<>(dialogs))dialog.dismiss();dialogs.clear();}
}
