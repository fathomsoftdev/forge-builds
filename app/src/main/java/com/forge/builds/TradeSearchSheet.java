package com.forge.builds;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native, editable item search. Only the official site handles login/results. */
final class TradeSearchSheet {
  private final Activity activity;private final Ui ui;private final TradeCatalog catalog;private final JSONObject item;
  private final BooleanSupplier current;private final Dialog dialog;private final SharedPreferences preferences;
  private final ArrayList<ModifierRow> modifiers=new ArrayList<>();
  private final Spinner league,status,currency,corruption;private final EditText customLeague,budget;
  private final CheckBox sameBase;private final TextView problem;private final boolean unique,nameKnown,baseKnown;
  private final String category;
  static TradeSearchSheet show(Activity activity,TradeCatalog catalog,JSONObject item,String source,BooleanSupplier current){TradeSearchSheet sheet=new TradeSearchSheet(activity,catalog,item,source,current);sheet.show();return sheet;}
  private TradeSearchSheet(Activity activity,TradeCatalog catalog,JSONObject item,String source,BooleanSupplier current){
    this.activity=activity;this.ui=new Ui(activity);this.catalog=catalog;this.item=item;this.current=current;preferences=activity.getSharedPreferences("trade-search",0);
    unique=item.optString("rarity").equals("UNIQUE")||item.optString("rarity").equals("RELIC");nameKnown=unique&&catalog.knownUnique(item.optString("name"));baseKnown=catalog.knownBase(item.optString("baseName"));category=catalog.category(item);
    dialog=new Dialog(activity,android.R.style.Theme_Material_NoActionBar);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
    LinearLayout root=ui.column();root.setPadding(ui.dp(16),ui.dp(8),ui.dp(16),ui.dp(8));root.setOnApplyWindowInsetsListener((view,insets)->{root.setPadding(ui.dp(16)+insets.getStableInsetLeft(),ui.dp(8)+insets.getStableInsetTop(),ui.dp(16)+insets.getStableInsetRight(),ui.dp(8)+insets.getStableInsetBottom());return insets;});
    LinearLayout header=ui.row();header.addView(ui.title("Find on trade"),new LinearLayout.LayoutParams(0,-2,1));header.addView(ui.button("Close",dialog::dismiss));ui.add(root,header);
    LinearLayout body=ui.column();ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(true);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    ui.add(body,ui.text(item.optString("name"),21,EquipmentBoard.colour(item)));ui.add(body,ui.label(item.optString("baseName")));
    ui.add(body,ui.body(nameKnown?"Search this unique, then select any rolls you want to require.":"Search this base and the modifiers you select. Loosen filters if there are no matches."));
    if(unique&&!nameKnown)ui.add(body,ui.label("This unique name is absent from the trade catalogue. The search will use its base or category."));
    ui.add(body,ui.label("LEAGUE"));ArrayList<String> leagueLabels=new ArrayList<>();leagueLabels.add("Choose a league");for(TradeCatalog.Option option:catalog.leagues)leagueLabels.add(option.label);leagueLabels.add("Another league…");league=spinner(leagueLabels);ui.add(body,league);
    customLeague=ui.input("League name");customLeague.setSingleLine(true);customLeague.setVisibility(View.GONE);ui.add(body,customLeague);
    String selected=catalog.inferLeague(source);if(selected.isEmpty())selected=preferences.getString("league","");int selectedIndex=0;for(int i=0;i<catalog.leagues.size();i++)if(catalog.leagues.get(i).id.equals(selected))selectedIndex=i+1;if(!selected.isEmpty()&&selectedIndex==0){selectedIndex=leagueLabels.size()-1;customLeague.setText(selected);}league.setSelection(selectedIndex);
    league.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> parent){}public void onItemSelected(AdapterView<?> parent,View view,int position,long id){customLeague.setVisibility(position==catalog.leagues.size()+1?View.VISIBLE:View.GONE);}});
    sameBase=new CheckBox(activity);sameBase.setText("Match base type · "+item.optString("baseName"));sameBase.setTextColor(Ui.TEXT);sameBase.setChecked(baseKnown);sameBase.setEnabled(baseKnown&&!category.isEmpty());if(baseKnown&&category.isEmpty())sameBase.setChecked(true);ui.add(body,sameBase);
    if(!baseKnown)ui.add(body,ui.label("Base unavailable in the current catalogue. Search uses the supported category or unique name."));
    ui.add(body,ui.label("LISTINGS"));ArrayList<String> statusLabels=new ArrayList<>();int defaultStatus=0;for(int i=0;i<catalog.statuses.size();i++){TradeCatalog.Option option=catalog.statuses.get(i);statusLabels.add(option.label);if(option.id.equals("available"))defaultStatus=i;}status=spinner(statusLabels);status.setSelection(defaultStatus);ui.add(body,status);
    ui.add(body,ui.label("CORRUPTION"));corruption=spinner(java.util.Arrays.asList("Any","Uncorrupted only","Corrupted only"));ui.add(body,corruption);
    ui.add(body,ui.label("MAXIMUM PRICE · OPTIONAL"));budget=ui.input("No maximum");budget.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);budget.setSingleLine(true);ui.add(body,budget);ArrayList<String> currencyLabels=new ArrayList<>();int defaultCurrency=0;for(int i=0;i<catalog.currencies.size();i++){TradeCatalog.Option option=catalog.currencies.get(i);currencyLabels.add(option.label);if(option.id.equals("divine"))defaultCurrency=i;}currency=spinner(currencyLabels);currency.setSelection(defaultCurrency);ui.add(body,currency);
    ui.add(body,ui.label("MODIFIERS TO REQUIRE"));ui.add(body,ui.label("Checked modifiers are required. Values are minimums. Choose a stat when more than one could match."));
    JSONArray rows=item.optJSONArray("modifiers");if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject modifier=rows.optJSONObject(i);if(modifier!=null){ModifierRow row=new ModifierRow(modifier,catalog.matches(modifier));modifiers.add(row);ui.add(body,row.body);}}
    problem=ui.text("",14,Ui.RED);problem.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);ui.add(body,problem);ui.gap(body,12);
    ui.add(body,ui.label("Opens the official trade site in your browser. Sign in there if requested. Your build stays unchanged."));
    LinearLayout actions=ui.column();ui.gap(actions,8);ui.add(actions,ui.primary("Open trade search",()->handoff(false)));ui.gap(actions,6);ui.add(actions,ui.button("Copy search link",()->handoff(true)));ui.add(body,actions);dialog.setContentView(root);
  }
  private Spinner spinner(List<String> labels){Spinner spinner=new Spinner(activity);spinner.setMinimumHeight(ui.dp(48));spinner.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,labels));return spinner;}
  private final class ModifierRow {
    final LinearLayout body;final CheckBox checked;final EditText minimum;final List<TradeSearch.Match> matches;final Spinner choice;final TextView hint;
    ModifierRow(JSONObject modifier,List<TradeSearch.Match> matches){
      this.matches=matches;body=ui.card();checked=new CheckBox(activity);checked.setText(modifier.optString("line"));checked.setTextSize(15);checked.setTextColor(Ui.TEXT);checked.setMinimumHeight(ui.dp(48));ui.add(body,checked);ui.add(body,ui.text(modifier.optString("kind"),12,Ui.MUTED));
      minimum=ui.input("Any roll");minimum.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);minimum.setSingleLine(true);hint=ui.text("",13,Ui.MUTED);
      if(matches.isEmpty()){choice=null;checked.setEnabled(false);hint.setText("No verified trade filter. Adjust this modifier on the trade site.");ui.add(body,hint);return;}
      if(matches.size()>1){ArrayList<String> labels=new ArrayList<>();labels.add("Choose the matching trade stat");for(TradeSearch.Match match:matches)labels.add(match.stat.text);choice=spinner(labels);ui.add(body,choice);choice.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> parent){}public void onItemSelected(AdapterView<?> parent,View view,int position,long id){refresh(position==0?null:matches.get(position-1));}});checked.setEnabled(false);}
      else{choice=null;refresh(matches.get(0));checked.setChecked(!unique&&modifier.optString("group").equals("explicit")&&!modifier.optBoolean("unsupported"));}
      ui.add(body,hint);ui.add(body,minimum);checked.setOnCheckedChangeListener((button,on)->minimum.setEnabled(on&&selected()!=null&&selected().value!=null));minimum.setEnabled(checked.isChecked()&&selected()!=null&&selected().value!=null);
    }
    TradeSearch.Match selected(){return matches.isEmpty()?null:choice==null?matches.get(0):choice.getSelectedItemPosition()<=0?null:matches.get(choice.getSelectedItemPosition()-1);}
    void refresh(TradeSearch.Match match){
      checked.setEnabled(match!=null);if(match==null){checked.setChecked(false);minimum.setVisibility(View.GONE);hint.setText("Choose local or global explicitly when both are offered.");return;}
      if(match.value==null){minimum.setVisibility(View.GONE);hint.setText("Requires this modifier; no numeric threshold is inferred.");}
      else{minimum.setVisibility(View.VISIBLE);minimum.setText(new DecimalFormat("0.##########",java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT)).format(match.value));minimum.setEnabled(checked.isChecked());hint.setText(TradeSearch.normalized(match.stat.text).contains("# to #")?"Minimum average value for the displayed range":"Minimum value · lower it to broaden results");}
    }
  }
  private void handoff(boolean copy){
    if(!current.getAsBoolean()){problem.setText("The build changed. Close this search and reopen the item.");return;}
    try{
      TradeSearch.Request request=new TradeSearch.Request();catalog.allow(request);int selection=league.getSelectedItemPosition();request.league=selection==0?"":selection==catalog.leagues.size()+1?customLeague.getText().toString().trim():catalog.leagues.get(selection-1).id;
      request.name=item.optString("name");request.baseName=item.optString("baseName");request.rarity=item.optString("rarity");request.category=category;request.matchName=nameKnown;request.matchBase=sameBase.isChecked()&&baseKnown;request.status=catalog.statuses.get(status.getSelectedItemPosition()).id;
      int corrupt=corruption.getSelectedItemPosition();request.corrupted=corrupt==1?"false":corrupt==2?"true":"";
      String max=budget.getText().toString().trim();request.priceCurrency=catalog.currencies.get(currency.getSelectedItemPosition()).id;if(!max.isEmpty())request.maxPrice=Double.valueOf(max);
      if(!request.matchName&&!request.matchBase&&category.isEmpty())throw new IllegalArgumentException("This item has no verified trade identity. Choose its base on the official site.");
      for(ModifierRow row:modifiers)if(row.checked.isChecked()){TradeSearch.Match match=row.selected();if(match==null)throw new IllegalArgumentException("Choose a trade stat for each checked modifier.");String value=row.minimum.getText().toString().trim();Double min=match.value==null||value.isEmpty()?null:Double.valueOf(value);request.filters.add(new TradeSearch.Filter(match.stat.id,min,null));}
      String url=TradeSearch.url(request);
      if(copy){((ClipboardManager)activity.getSystemService(Activity.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("PoE2 item search",url));Toast.makeText(activity,"Trade search link copied",Toast.LENGTH_SHORT).show();}
      else{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
      preferences.edit().putString("league",request.league).apply();problem.setText("");
    }catch(android.content.ActivityNotFoundException error){problem.setText("No browser is available. Copy the search link to open it elsewhere.");}
    catch(Exception error){problem.setText(error.getMessage()==null?"Check the search options and try again.":error.getMessage());}
  }
  private void show(){dialog.show();Window window=dialog.getWindow();window.setLayout(-1,-1);window.setBackgroundDrawable(new ForgeBackdrop());window.setStatusBarColor(Ui.BG);window.setNavigationBarColor(Ui.BG);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
  void dismiss(){dialog.dismiss();}
}
