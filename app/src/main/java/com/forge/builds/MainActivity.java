package com.forge.builds;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

public final class MainActivity extends Activity implements EngineBridge.Listener {
  private Ui u;private EngineBridge engine;private BuildStore store;
  private LinearLayout shell,bottom;private FrameLayout content;private TextView heading,subtitle,status;private ForgeHammerView hammer;
  private final ExecutorService io=Executors.newFixedThreadPool(2);
  private final HashMap<String,Object> data=new HashMap<>();
  private JSONObject treeData;private JSONArray allocated=new JSONArray();
  // 1.0 PREVIEW: the 1.0 tree is drawn from its own native file; every other build keeps the 0.5 drawing.
  static final String PREVIEW_TREE="1_0",PREVIEW_WARNING="1.0 preview: stats may be wrong until PoB2 releases 1.0.";
  private JSONObject treeData10;private String treeViewVersion="";private boolean previewNoticeShown;
  private String treeVersion(){try{return BuildDocument.treeVersion(xml,"0_5");}catch(Exception ex){return "0_5";}}
  private boolean previewTree(){return PREVIEW_TREE.equals(treeVersion());}
  private JSONObject currentTree(){return previewTree()?treeData10:treeData;}
  private static String treeLabel(String version){return PREVIEW_TREE.equals(version)?"1.0 preview tree":version.replace('_','.')+" tree";}
  private void previewBanner(LinearLayout body){if(!previewTree())return;LinearLayout card=u.card();TextView warn=u.text(PREVIEW_WARNING,14,Ui.GOLD);warn.setTypeface(Typeface.DEFAULT,Typeface.BOLD);u.add(card,warn);
    u.add(card,u.label("Calculations use PoB2's development version with the 1.0 tree. About 14% of 1.0 passive stat lines are not counted yet, and gems, items and uniques are still 0.5 data."));body.addView(card);}
  private String xml="",engineXml="",buildName="",source="",buildId="",page="Build",notesDraft;
  private AlertDialog engineFailureDialog;
  private final ImportRequestState imports=new ImportRequestState();
  private ImportSheet importSheet;private String importDraft="",lastImportError="",importDraftCacheToken="";
  private long importSerial;private int fileReadRevision;

  private ForgeIntroView opening;
  private GemIcons gemIcons;
  private GemUndo undoGem;
  private ItemIcons itemIcons;private GearUi gearUi;private GemUndo undoGear;
  private TradeCatalog tradeCatalog;private TradeSearchSheet tradeSheet;private int tradeRequestSerial;
  private boolean engineReady,loaded,busy,closed;private int generation;
  private String configSearch="";private EditText notesEditor;private PassiveTreeView treeView;
  private String treeSearch="";private ScrollView activeScroll;private String renderedPage="";
  private final HashMap<String,Integer> scrollPositions=new HashMap<>();
  private static final String[] QUERIES={"getStats","getSkills","getDefence","getDisplayStats","getItems","getGems","getConfigOptions","getCalcDisplay"};

  @Override public void onCreate(Bundle saved){
    super.onCreate(saved);u=new Ui(this);store=new BuildStore(this);gemIcons=new GemIcons(this);itemIcons=new ItemIcons(this);
    gearUi=new GearUi(this,itemIcons,new GearUi.Host(){
      public String buildId(){return MainActivity.this.buildId;}
      public int revision(){return generation;}
      public boolean current(String id,int revision){return !closed&&loaded&&engineReady&&!busy&&page.equals("Gear")&&id.equals(MainActivity.this.buildId)&&revision==generation;}
      public void call(String type,JSONObject args,GearUi.Reply reply){engine.call(type,args,reply::accept);}
      public void equip(int itemId,String slotName){changeGear("equipItem",j("itemId",itemId,"slotName",slotName));}
      public void apply(String token){changeGear("forge",j("name","forgeGearApply","args",j("token",token)));}
      public void applyCraft(String token){changeGear("forge",j("name","forgeCraftApply","args",j("token",token)));}
      public void switchWeapons(boolean second){if(available())editXml(BuildDocument.weaponSet(xml,second),null);}
      public void paste(String slotName){customItem(slotName);}
      public void trade(int itemId,String slotName,java.util.function.BooleanSupplier owner){findOnTrade(itemId,slotName,owner);}
      public void error(String message){MainActivity.this.error(message);}
      public boolean canUndo(){return undoGear!=null&&undoGear.isCurrent(MainActivity.this.buildId,generation,xml);}
      public void undo(){undoGearChange();}
    });
    FrameLayout root=new FrameLayout(this);root.setBackground(new ForgeBackdrop());
    engine=new EngineBridge(this,this);root.addView(engine.runtimeView(),new FrameLayout.LayoutParams(1,1));
    shell=u.column();root.addView(shell,new FrameLayout.LayoutParams(-1,-1));setContentView(root);
    root.setOnApplyWindowInsetsListener((v,insets)->{shell.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());return insets;});
    LinearLayout header=u.row();header.setPadding(u.dp(18),u.dp(10),u.dp(12),u.dp(8));
    LinearLayout titles=u.column();TextView brand=u.text("FORGE  /  BUILDS  ·  1.0 PREVIEW",13,Ui.ACCENT);brand.setLetterSpacing(.14f);brand.setTypeface(Typeface.DEFAULT,Typeface.BOLD);u.add(titles,brand);
    heading=u.text("Your workshop",22,Ui.TEXT);heading.setTypeface(Typeface.create("serif",Typeface.BOLD));u.add(titles,heading);
    subtitle=u.text("Path of Exile 2",13,Ui.MUTED);u.add(titles,subtitle);header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
    header.addView(u.button("Import",this::importDialog));shell.addView(header);
    LinearLayout statusRow=u.row();statusRow.setPadding(u.dp(18),u.dp(5),u.dp(18),u.dp(9));hammer=new ForgeHammerView(this);LinearLayout.LayoutParams hammerSize=new LinearLayout.LayoutParams(u.dp(22),u.dp(18));hammerSize.rightMargin=u.dp(8);statusRow.addView(hammer,hammerSize);
    status=u.text("Warming the forge…",13,Ui.MUTED);statusRow.addView(status,new LinearLayout.LayoutParams(0,-2,1));shell.addView(statusRow);hammer.setActive(true);
    content=new FrameLayout(this);shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));
    bottom=u.row();bottom.setPadding(u.dp(7),u.dp(7),u.dp(7),u.dp(5));bottom.setBackgroundColor(Ui.CARD);shell.addView(bottom);navigation();render();
    io.execute(()->{try{JSONObject parsed=new JSONObject(asset("data/native-tree.json"));runOnUiThread(()->{treeData=parsed;if(page.equals("Tree"))render();});}catch(Exception e){runOnUiThread(()->error("Passive tree data: "+e.getMessage()));}});
    io.execute(()->{try{JSONObject parsed=new JSONObject(asset("data/native-tree-1_0.json"));runOnUiThread(()->{treeData10=parsed;if(page.equals("Tree"))render();});}catch(Exception e){runOnUiThread(()->error("1.0 preview passive tree data: "+e.getMessage()));}});
    Intent launch=getIntent();boolean importing=launch!=null&&(Intent.ACTION_SEND.equals(launch.getAction())||Intent.ACTION_VIEW.equals(launch.getAction()));
    if(ForgeIntroTimeline.shouldShow(saved==null,importing,launch!=null&&launch.getBooleanExtra("skipIntro",false))){opening=new ForgeIntroView(this,()->{ForgeIntroView finished=opening;opening=null;if(finished!=null&&finished.getParent() instanceof ViewGroup)((ViewGroup)finished.getParent()).removeView(finished);});root.addView(opening,new FrameLayout.LayoutParams(-1,-1));}
    if(saved!=null){importDraft=restoreImportDraft(saved);if(saved.getBoolean("importPending")&&!importDraft.trim().isEmpty())imports.offer(importDraft);}else captureIntent(getIntent());engine.start();
  }
  @Override public void onNewIntent(Intent intent){super.onNewIntent(intent);if(opening!=null&&(Intent.ACTION_SEND.equals(intent.getAction())||Intent.ACTION_VIEW.equals(intent.getAction())))opening.finishOpening();setIntent(intent);captureIntent(intent);drainImports();}
  private void captureIntent(Intent intent){if(intent==null)return;String input=null;if(Intent.ACTION_SEND.equals(intent.getAction()))input=intent.getStringExtra(Intent.EXTRA_TEXT);else if(intent.getData()!=null)input=intent.getData().toString();if(input!=null&&!input.trim().isEmpty())importInput(input);}
  private void previewNotice(){if(previewNoticeShown||closed)return;previewNoticeShown=true;new AlertDialog.Builder(this).setTitle("Forge Builds 1.0 preview").setMessage(PREVIEW_WARNING+"\n\nNew builds use GGG's official 1.0 passive tree (1.0.0 preview export), including Duelist, Shadow and their ascendancies. PoB2 has not released 1.0 yet, so many new passive, keystone and ascendancy effects are not counted, and skills and items are still 0.5 data.\n\nPlan your tree here; check numbers again when PoB2 1.0 is out. Builds on the 0.5 tree work as before. Tree screen → Tree version copies a tree between 0.5 and 1.0.").setPositiveButton("I understand",null).show();}
  @Override public void ready(){engineReady=true;busy=false;android.util.Log.i("ForgeStartup","engine ready "+(android.os.SystemClock.uptimeMillis()-android.os.Process.getStartUptimeMillis())+" ms after process start");setStatus("The forge is ready");previewNotice();if(imports.hasPending()){drainImports();return;}
    if(loaded&&!xml.isEmpty()){loadXml(xml,buildName,source,buildId);return;}
    if(getIntent().getBooleanExtra("reference",false)){loadAsset("reference.xml","Forbidden Rites example");return;}
    String last=store.last();if(last!=null)try{JSONObject b=store.read(last);loadXml(b.getString("xml"),b.optString("name"),b.optString("source"),last);return;}catch(Exception ignored){}render();}
  @Override public void progress(String message){if(!loaded)setStatus("Warming the forge…");else if(busy)setStatus("Preparing your build…");}
  @Override public void failed(String message){if(closed)return;if(opening!=null)opening.finishOpening();engineReady=false;busy=false;++generation;imports.interrupt();importSerial=0;closeTradeSearch();if(gearUi!=null)gearUi.close();if(importSheet!=null)importSheet.setError("The engine stopped. Tap Retry in the engine message to continue your import.");persist();setStatus("Calculation engine needs a restart");if(engineFailureDialog!=null&&engineFailureDialog.isShowing())return;engineFailureDialog=new AlertDialog.Builder(this).setTitle("Calculation engine stopped").setMessage(message).setPositiveButton("Retry",(d,w)->restartEngine()).setNegativeButton("Close",null).show();}
  private void restartEngine(){View old=engine.runtimeView();ViewGroup parent=(ViewGroup)old.getParent();int index=parent.indexOfChild(old);parent.removeView(old);engine.close();engine=new EngineBridge(this,this);parent.addView(engine.runtimeView(),index,new FrameLayout.LayoutParams(1,1));engineReady=false;busy=true;setStatus("Restarting the on-device engine…");engine.start();}
  private void setStatus(String message){if(closed)return;status.setText(message);hammer.setActive(!engineReady&&(message.startsWith("Warming")||message.startsWith("Restarting")));}
  private void error(String message){if(closed)return;if(opening!=null)opening.finishOpening();setStatus("Needs attention");new AlertDialog.Builder(this).setTitle("Build could not be updated").setMessage(message).setPositiveButton("OK",null).show();}
  private boolean available(){if(!engineReady){Toast.makeText(this,"The local engine is still starting",Toast.LENGTH_SHORT).show();return false;}if(busy){Toast.makeText(this,"Finishing the current calculation",Toast.LENGTH_SHORT).show();return false;}return true;}
  private JSONObject j(Object... values){JSONObject out=new JSONObject();try{for(int i=0;i<values.length;i+=2)out.put(String.valueOf(values[i]),values[i+1]);}catch(Exception ex){throw new IllegalArgumentException(ex);}return out;}
  private JSONObject object(String key){Object o=data.get(key);return o instanceof JSONObject?(JSONObject)o:new JSONObject();}
  private JSONArray array(String key){Object o=data.get(key);return o instanceof JSONArray?(JSONArray)o:new JSONArray();}
  private String responseError(JSONObject r){if(r.optString("type").equals("error"))return r.optString("message","Calculation failed");String e=r.optString("error","");JSONObject d=r.optJSONObject("data");if(e.isEmpty()&&d!=null)e=d.optString("error","");return e;}
  private String asset(String name)throws Exception{try(InputStream in=getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}}

  private void navigation(){bottom.removeAllViews();for(String name:new String[]{"Build","Tree","Skills","Gear","More"}){
    Button button=u.button(name,()->{if(name.equals("More"))more();else navigate(name);});button.setTextSize(12);button.setPadding(0,u.dp(8),0,u.dp(8));boolean selected=name.equals(page)||name.equals("More")&&!(page.equals("Build")||page.equals("Tree")||page.equals("Skills")||page.equals("Gear"));button.setTextColor(selected?Ui.ACCENT:Ui.MUTED);u.weighted(bottom,button);}
    bottom.setVisibility(loaded?View.VISIBLE:View.GONE);
  }
  private void more(){String[] actions={"Configuration","Calculations","Notes","Build sets","Saved builds","New build","About and licences"};new AlertDialog.Builder(this).setTitle("Build tools").setItems(actions,(d,i)->{if(i==3)loadouts();else if(i==4)library();else if(i==5)newBuild();else if(i==6)about();else navigate(i==0?"Config":i==1?"Calcs":"Notes");}).show();}
  private void navigate(String next){
    if(!next.equals("Gear"))closeTradeSearch();
    persist();
    page=next;render();
  }
  private void render(){if(closed)return;if(activeScroll!=null)scrollPositions.put(renderedPage,activeScroll.getScrollY());activeScroll=null;content.removeAllViews();notesEditor=null;navigation();
    if(!loaded){welcome();return;}
    heading.setText(buildName);subtitle.setText("Lv "+BuildDocument.attribute(xml,"level","1")+" · "+BuildDocument.attribute(xml,"className","")+" · "+BuildDocument.attribute(xml,"ascendClassName","None"));
    if(page.equals("Tree")){tree();return;}
    LinearLayout body=u.column();activeScroll=u.scroll(body);content.addView(activeScroll);renderedPage=page;ScrollView restoring=activeScroll;int y=scrollPositions.containsKey(page)?scrollPositions.get(page):0;restoring.post(()->restoring.scrollTo(0,y));
    switch(page){case "Build":overview(body);break;case "Skills":skills(body);break;case "Gear":gear(body);break;case "Config":config(body);break;case "Calcs":calculations(body);break;case "Notes":notes(body);break;default:overview(body);}
  }
  private void welcome(){
    heading.setText("Your workshop");subtitle.setText("Path of Exile 2");LinearLayout body=u.column();content.addView(u.scroll(body));u.gap(body,20);u.add(body,u.title("Shape your next build."));TextView previewWarn=u.text(PREVIEW_WARNING+" New builds use the 1.0 passive tree.",14,Ui.GOLD);previewWarn.setPadding(0,0,0,u.dp(10));u.add(body,previewWarn);u.add(body,u.body("Bring a build to the forge. Shape its tree, hone its equipment, and plan what comes next."));u.gap(body,24);
    u.add(body,u.primary("Import a PoB link or code",this::importDialog));u.gap(body,12);u.add(body,u.button("Create a new build",this::newBuild));u.gap(body,12);u.add(body,u.button("Open saved builds",this::library));u.gap(body,26);
    LinearLayout card=u.card();u.add(card,u.label("TRY A COMPLETE BUILD"));u.add(card,u.body("Forbidden Rites · Level 100 Monk"));u.add(card,u.label("A public poe.ninja reference, bundled for offline use."));u.add(card,u.button("Open example",()->loadAsset("reference.xml","Forbidden Rites example")));body.addView(card);
    u.add(body,u.label("Powered by the Path of Building Community engine."));
  }
  private void overview(LinearLayout body){
    u.add(body,u.title("Build overview"));previewBanner(body);JSONObject stats=object("getStats"),skills=object("getSkills"),main=skills.optJSONObject("mainSkillStats");
    String skillName="Main skill";JSONArray groups=skills.optJSONArray("groups");if(groups!=null){int chosen=skills.optInt("mainSocketGroup",1);for(int i=0;i<groups.length();i++){JSONObject g=groups.optJSONObject(i);if(g.optInt("index")==chosen){JSONArray names=g.optJSONArray("activeSkillNames");skillName=names!=null&&names.length()>0?names.optString(0):g.optString("label","Main skill");}}}
    LinearLayout hero=u.card();u.add(hero,u.label(skillName.toUpperCase(Locale.ROOT)));Object dps=main==null?stats.opt("CombinedDPS"):main.optBoolean("isMinion")?main.opt("minionDps"):main.opt("CombinedDPS");TextView number=u.text(format(dps),39,Ui.GOLD);number.setTypeface(Typeface.DEFAULT,Typeface.BOLD);u.add(hero,number);u.add(hero,u.label(main!=null&&main.optBoolean("isMinion")?"Main minion DPS":"Main skill combined DPS"));u.add(hero,u.button("Choose main skill",this::chooseSkill));body.addView(hero);
    LinearLayout row=u.row();tile(row,"Life",stats.opt("Life"));tile(row,"Energy shield",stats.opt("EnergyShield"));body.addView(row);row=u.row();tile(row,"Mana",stats.opt("Mana"));tile(row,"Armour",stats.opt("Armour"));body.addView(row);
    LinearLayout defence=u.card();u.add(defence,u.label("DEFENCES"));for(String key:new String[]{"FireResist","ColdResist","LightningResist","ChaosResist","Evasion","BlockChance","PhysicalDamageReduction"})u.keyValue(defence,human(key),format(stats.opt(key))+(key.contains("Resist")||key.contains("Chance")||key.contains("Reduction")?"%":""));body.addView(defence);
    keystoneNotes(body);
    LinearLayout actions=u.row();u.weighted(actions,u.button("Character settings",this::characterSettings));u.weighted(actions,u.button("Save / share",this::saveShare));body.addView(actions);u.gap(body,12);
    JSONArray display=array("getDisplayStats");for(int i=0;i<display.length();i++){JSONArray group=display.optJSONArray(i);if(group==null)continue;LinearLayout card=u.card();for(int k=0;k<group.length();k++){JSONObject stat=group.optJSONObject(k);if(stat!=null)u.keyValue(card,stat.optString("label"),stat.optString("value"));}body.addView(card);}
    if(!source.isEmpty())u.add(body,u.label("Imported from "+source));
  }
  /** 1.0 keystones the bundled PoB2 does not model: shown apart from the numbers, labelled as such. */
  private void keystoneNotes(LinearLayout body){if(!previewTree())return;java.util.HashSet<Integer> taken=new java.util.HashSet<>();for(int i=0;i<allocated.length();i++)taken.add(allocated.optInt(i));
    ArrayList<String[]> lines=KeystoneNotes.lines(taken,characterLevel());if(lines.isEmpty())return;LinearLayout card=u.card();u.add(card,u.label("1.0 KEYSTONES NOT IN THE NUMBERS"));
    for(String[] l:lines){u.keyValue(card,l[0],l[1]);TextView note=u.text(l[2],13,Ui.MUTED);note.setPadding(0,0,0,u.dp(6));u.add(card,note);}body.addView(card);}
  private int characterLevel(){try{return Integer.parseInt(BuildDocument.attribute(xml,"level","1").trim());}catch(Exception e){return 1;}}
  private void tile(LinearLayout row,String label,Object value){LinearLayout card=u.card();u.add(card,u.label(label));TextView v=u.text(format(value),25,Ui.TEXT);v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);u.add(card,v);u.weighted(row,card);}
  private void chooseSkill(){JSONArray groups=object("getSkills").optJSONArray("groups");if(groups==null||groups.length()==0){Toast.makeText(this,"Add a skill first",Toast.LENGTH_SHORT).show();return;}String[] names=new String[groups.length()];for(int i=0;i<groups.length();i++){JSONObject g=groups.optJSONObject(i);names[i]=g.optString("label");if(names[i].isEmpty())names[i]=join(g.optJSONArray("activeSkillNames"),", ");if(names[i].isEmpty())names[i]="Skill group "+g.optInt("index");}new AlertDialog.Builder(this).setTitle("Main skill").setItems(names,(d,i)->mutate("switchMainSkill",j("index",groups.optJSONObject(i).optInt("index")))).show();}

  private void tree(){
    LinearLayout body=u.column();body.setPadding(u.dp(12),0,u.dp(12),u.dp(8));content.addView(body);
    LinearLayout searchRow=u.row();EditText search=u.input("Search passive names or effects");search.setSingleLine(true);searchRow.addView(search,new LinearLayout.LayoutParams(0,-2,1));searchRow.addView(u.button("Find",()->{if(treeView==null)return;ArrayList<JSONObject> matches=treeView.matches();if(matches.isEmpty()){Toast.makeText(this,"No matching passives",Toast.LENGTH_SHORT).show();return;}String[] labels=new String[Math.min(100,matches.size())];for(int i=0;i<labels.length;i++)labels[i]=matches.get(i).optString("name");new AlertDialog.Builder(this).setTitle(matches.size()+" matches").setItems(labels,(d,i)->{treeView.focus(matches.get(i));nodeDetails(matches.get(i));}).show();}));body.addView(searchRow);
    String version=treeVersion();if(previewTree()){TextView warn=u.text(PREVIEW_WARNING,13,Ui.GOLD);warn.setTypeface(Typeface.DEFAULT,Typeface.BOLD);warn.setPadding(0,u.dp(4),0,u.dp(4));body.addView(warn);}
    else if(!version.equals("0_5"))u.add(body,u.label("This build uses the "+treeLabel(version)+". The phone view draws it on the 0.5 layout; use Tree version to copy it to 0.5 or 1.0."));
    JSONObject data=currentTree();if(data==null){u.add(body,u.body("Loading passive tree…"));return;}if(treeView==null||!treeViewVersion.equals(version)){treeView=new PassiveTreeView(this,data,this::nodeDetails);treeViewVersion=version;}else if(treeView.getParent()!=null)((ViewGroup)treeView.getParent()).removeView(treeView);treeView.update(allocated,BuildDocument.attribute(xml,"ascendClassName","None"),BuildDocument.attribute(xml,"className",""));treeView.clearPreview();body.addView(treeView,new LinearLayout.LayoutParams(-1,0,1));
    levelSlider(body,version);
    search.setText(treeSearch);treeView.search(treeSearch);search.addTextChangedListener(watcher(()->{treeSearch=search.getText().toString();treeView.search(treeSearch);}));
    LinearLayout tools=u.row();u.weighted(tools,u.button("Fit build",()->treeView.fit()));u.weighted(tools,u.button("Ascendancy",()->{treeView.showAscendancy(true); }));u.weighted(tools,u.button("Main tree",()->treeView.showAscendancy(false)));body.addView(tools);
    LinearLayout versionRow=u.row();versionRow.setGravity(android.view.Gravity.CENTER_VERTICAL);TextView versionText=u.label(treeLabel(version)+" · "+allocated.length()+" allocated · Pinch to zoom · Tap to inspect");versionRow.addView(versionText,new LinearLayout.LayoutParams(0,-2,1));versionRow.addView(u.button("Tree version",this::treeVersionDialog));body.addView(versionRow);
  }
  // Drag previews checkpoints locally; releasing or selecting a checkpoint applies the linked sets once.
  private LevelPlan levelPlan;private TextView levelStatus,levelBudget;private SeekBar levelBar;
  private void levelSlider(LinearLayout body,String version){
    LinearLayout box=u.column();box.setPadding(0,u.dp(4),0,0);LinearLayout top=u.row();TextView value=u.text("Lv —",14,Ui.TEXT);value.setTypeface(Typeface.DEFAULT,Typeface.BOLD);value.setMinWidth(u.dp(52));top.addView(value);
    SeekBar bar=new SeekBar(this);bar.setMax(99);bar.setEnabled(false);bar.setContentDescription("Character level preview, 1 to 100");top.addView(bar,new LinearLayout.LayoutParams(0,-2,1));
    TextView status=levelSummaryLine("Reading this build's tree sets…",Ui.MUTED);
    TextView budget=levelSummaryLine("",Ui.TEXT);
    top.addView(u.button("Details",()->{
      CharSequence details=budget.getText();
      new AlertDialog.Builder(this).setTitle("Level plan")
          .setMessage(status.getText()+(details.length()==0?"":"\n\n"+details))
          .setPositiveButton("Close",null).show();
    }));
    u.add(box,top);u.add(box,status);u.add(box,budget);
    HorizontalScrollView scroller=new HorizontalScrollView(this);scroller.setHorizontalScrollBarEnabled(false);LinearLayout snaps=u.row();scroller.addView(snaps);
    box.addView(scroller,new LinearLayout.LayoutParams(-1,u.dp(48)));body.addView(box);
    levelBar=bar;levelStatus=status;levelBudget=budget;levelPlan=null;
    if(!engineReady)return;String origin=buildId;int revision=generation;String notes=BuildDocument.notes(xml);
    engine.call("forge",j("name","forgeLevelPlan"),r->{if(closed||levelBar!=bar||!origin.equals(buildId)||revision!=generation)return;JSONObject d=r.optJSONObject("data");if(d==null||d.has("error")){status.setText("Level plan unavailable: "+(d==null?responseError(r):d.optString("error")));return;}
      LevelPlan plan=levelPlanFrom(d,notes,version);levelPlan=plan;
      if(plan.checkpoints.isEmpty()){status.setText("Level plan: "+plan.summary()+". Name a tree set like \"Level 22 - Gas Arrow\" (or give its level in the notes) to use the slider.");return;}
      bar.setEnabled(true);bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean user){if(user)showLevel(p+1,value);}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){applyCheckpoint(plan.at(s.getProgress()+1));}});
      for(LevelPlan.Checkpoint c:plan.checkpoints){Button b=u.button("Lv "+c.level+" · "+shortTitle(c.spec.title),()->{bar.setProgress(c.level-1);showLevel(c.level,value);applyCheckpoint(c);});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.rightMargin=u.dp(6);snaps.addView(b,lp);}
      Button current=u.button("Current tree",()->{endLevelPreview();value.setText("Lv —");});snaps.addView(current);
      status.setText("Level plan: "+plan.summary()+". Drag to preview; release to apply linked sets.");for(LevelPlan.Checkpoint c:plan.checkpoints){if(c.spec.active){bar.setProgress(c.level-1);value.setText("Lv "+c.level);break;}}});
  }
  private void applyCheckpoint(LevelPlan.Checkpoint c){
    if(c==null||!available())return;
    // Confirm the engine's authored index still identifies the same tree in the saved document.
    Element tree=BuildDocument.first(BuildCodec.parse(xml),"Tree");
    Element spec=tree==null?null:(Element)tree.getElementsByTagName("Spec").item(c.index);
    if(spec==null||!c.spec.title.equals(spec.getAttribute("title"))||!c.spec.treeVersion.equals(spec.getAttribute("treeVersion"))){
      endLevelPreview();error("The checkpoint changed. Reopen the tree and try again.");return;
    }
    applyTreeSet(String.valueOf(c.index+1));
  }
  private void applyTreeSet(String id){
    if(!available())return;
    try{
      BuildDocument.LinkedSelection selected=BuildDocument.selectTree(xml,id);
      if(!selected.notice.isEmpty())Toast.makeText(this,selected.notice,Toast.LENGTH_LONG).show();
      if(selected.xml.equals(xml)){endLevelPreview();return;}
      editXml(selected.xml,null);
      if(busy&&levelBar!=null)levelBar.setEnabled(false);
      else if(!busy)endLevelPreview();
    }catch(Exception ex){endLevelPreview();error(ex.getMessage());}
  }
  // The canvas takes the remaining height. Reserve these lines before scrubbing updates their text.
  private TextView levelSummaryLine(String text,int color){
    TextView line=u.text(text,13,color);
    line.setSingleLine(true);
    line.setLines(1);
    line.setEllipsize(TextUtils.TruncateAt.END);
    return line;
  }
  private static String shortTitle(String t){t=t.replaceAll("(?i)\\b(?:level|lvl|lv)\\.?\\s*\\d{1,3}\\b","").replaceAll("^[\\s\\-–:·]+","").trim();return t.isEmpty()?"checkpoint":t.length()>22?t.substring(0,21)+"…":t;}
  private LevelPlan levelPlanFrom(JSONObject d,String notes,String version){
    JSONArray acts=d.optJSONArray("acts");int n=acts==null?0:acts.length();int[] levels=new int[n],points=new int[n];for(int i=0;i<n;i++){levels[i]=acts.optJSONObject(i).optInt("level");points[i]=acts.optJSONObject(i).optInt("questPoints");}
    ArrayList<LevelPlan.Spec> specs=new ArrayList<>();JSONArray list=d.optJSONArray("specs");if(list!=null)for(int i=0;i<list.length();i++){JSONObject s=list.optJSONObject(i);JSONArray ids=s.optJSONArray("nodes");int[] nodes=new int[ids==null?0:ids.length()];for(int k=0;k<nodes.length;k++)nodes[k]=ids.optInt(k);
      specs.add(new LevelPlan.Spec(s.optString("title"),s.optString("treeVersion"),nodes,s.optInt("used"),s.optInt("ascendancy"),s.optInt("weaponSet1"),s.optInt("weaponSet2"),s.optBoolean("active")));}
    return new LevelPlan(specs,notes,version,levels,points,d.optInt("extraPoints"),d.optInt("extraWeaponSetPoints"));
  }
  private void showLevel(int level,TextView value){LevelPlan plan=levelPlan;if(plan==null||treeView==null)return;value.setText("Lv "+level);LevelPlan.Checkpoint c=plan.at(level);LevelPlan.Budget b=plan.budget(level);
    if(c==null){treeView.preview(new int[0],new int[0]);levelStatus.setText("No checkpoint at or below level "+level+" · first checkpoint is level "+plan.checkpoints.get(0).level);}
    else{treeView.preview(c.spec.nodes,plan.newNodes(c));LevelPlan.Checkpoint next=null;int i=plan.checkpoints.indexOf(c);if(i+1<plan.checkpoints.size())next=plan.checkpoints.get(i+1);
      levelStatus.setText((c.level==level?"Checkpoint ":"Holding ")+"\""+c.spec.title+"\" (level "+c.level+", read from its "+c.source+")"+(next!=null?" until level "+next.level:"")+" · "+plan.newNodes(c).length+" new passives ringed · "+plan.summary());}
    boolean over=b.spent>b.available;levelBudget.setTextColor(over?Ui.RED:Ui.TEXT);
    levelBudget.setText("Passive points "+b.spent+" / "+b.available+(over?" (over budget)":"")+"\nWeapon sets "+b.weaponSet1+" / "+b.weaponSet2+" of "+b.weaponSetAvailable+"  ·  Ascendancy "+b.ascendancy+" / "+LevelPlan.ASCENDANCY_MAX
      +"\nPoB2 rules: level − 1 + "+b.questPoints+" quest points (PoB2 quest table, by act area level); weapon-set points from the same quests. Ascendancy: from Trials, no level in PoB2, shown as this build allocates them.");}
  private void endLevelPreview(){if(treeView==null||!treeView.previewing())return;treeView.clearPreview();if(levelStatus!=null&&levelPlan!=null)levelStatus.setText("Showing the build's current tree · "+levelPlan.summary());if(levelBudget!=null)levelBudget.setText("");}
  private void nodeDetails(JSONObject node){
    if(!available())return;endLevelPreview();int id=node.optInt("hash");boolean on=treeView.allocated.contains(id);LinearLayout box=u.column();box.setPadding(u.dp(18),u.dp(8),u.dp(18),u.dp(12));u.add(box,u.body(join(node.optJSONArray("stats"),"\n")));
    String honesty=previewTree()?KeystoneNotes.forNode(id,characterLevel()):null;if(honesty!=null){TextView h=u.text(honesty,13,Ui.GOLD);h.setPadding(0,u.dp(6),0,0);u.add(box,h);}TextView impact=u.label("Checking the change with PoB…");u.add(box,impact);
    AlertDialog dialog=new AlertDialog.Builder(this).setTitle(node.optString("name")).setView(box).setPositiveButton(on?"Refund passive":"Allocate path",(d,w)->mutate(on?"deallocNode":"allocNode",j("nodeId",id))).setNegativeButton("Close",null).create();dialog.show();
    engine.call("calcNodeImpact",j("nodeId",id),r->{if(!dialog.isShowing())return;JSONObject result=r.optJSONObject("data");if(result==null){impact.setText(responseError(r));return;}String summary=deltaText(result.optJSONObject("deltas"));impact.setText((on?"On refund":"Path cost: "+result.optInt("pathCount")+" points")+"\n"+summary);});
  }

  /** PoB's convert: copy the active passive tree to another version as a new tree set; the old set stays in Build sets. */
  private void treeVersionDialog(){if(!available())return;String current=treeVersion();String target=previewTree()?"0_5":PREVIEW_TREE;
    String message="This passive tree uses the "+treeLabel(current)+".\n\nCopy it to the "+treeLabel(target)+"? PoB keeps the passives that still exist there and drops the rest. Your current tree stays as its own set: switch back any time in More → Build sets → Passive trees."+(target.equals(PREVIEW_TREE)?"\n\n"+PREVIEW_WARNING:"");
    new AlertDialog.Builder(this).setTitle("Tree version").setMessage(message).setPositiveButton("Copy to "+treeLabel(target),(d,w)->mutate("forge",j("name","forgeConvertTree","args",j("version",target)))).setNegativeButton("Cancel",null).show();}
  private String appVersion(){try{String version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;return version==null?"":version;}catch(Exception ignored){return "";}}
  private void skills(LinearLayout body){
    u.add(body,u.title("Skills and supports"));LinearLayout tools=u.row();u.weighted(tools,u.button("Add skill group",()->gemPicker(false,null,null)));u.weighted(tools,u.button("Main skill",this::chooseSkill));body.addView(tools);u.gap(body,12);
    JSONObject s=object("getSkills");JSONArray parts=s.optJSONArray("parts");if(parts!=null&&parts.length()>1){String[] labels=new String[parts.length()];for(int i=0;i<labels.length;i++)labels[i]=parts.optJSONObject(i).optString("name");u.add(body,u.button("Skill part: "+labels[Math.max(0,Math.min(labels.length-1,s.optInt("selectedPart",1)-1))],()->new AlertDialog.Builder(this).setTitle("Skill part").setItems(labels,(d,i)->mutate("switchSkillPart",j("partIndex",parts.optJSONObject(i).optInt("index")))).show()));u.gap(body,12);}
    u.add(body,u.label("Tap a gem for its menu. Hold a gem to read what it does. Hold, then slide onto another gem to swap, or onto + to move."));
    if(undoGem!=null&&undoGem.isCurrent(buildId,generation,xml))u.add(body,u.button("Undo last gem move / swap",this::undoGemTransfer));
    JSONArray groups=array("getGems");if(groups.length()==0)u.add(body,u.body("Add a skill group to start building."));
    knownChanges(body,groups);
    u.add(body,new GemSocketBoard(this,gemIcons,groups,buildId,generation,new GemSocketBoard.Actions(){
      public boolean canTransfer(){return available();}
      public void open(int group,int index,JSONObject gem){if(gem.optBoolean("editable",false))editGem(group,index,gem);else gemDetails(group,index,gem);}
      public void add(int group){addGemToGroup(group);}
      public void settings(int group){groupSettings(group);}
      public void drop(GemSocketBoard.Drag source,int group,int index){applyGemTransfer(source.transfer,source.name,group,index);}
    }));
  }
  /** KnownChanges: a small, clearly marked note for gems whose 1.0 numbers differ from the app's 0.5 data. */
  private void knownChanges(LinearLayout body,JSONArray groups){java.util.LinkedHashMap<String,String> found=new java.util.LinkedHashMap<>();
    for(int i=0;i<groups.length();i++){JSONObject g=groups.optJSONObject(i);JSONArray gems=g==null?null:g.optJSONArray("gems");if(gems!=null)for(int k=0;k<gems.length();k++){String name=gems.optJSONObject(k)==null?null:gems.optJSONObject(k).optString("name");String note=KnownChanges.note(name);if(note!=null)found.put(name,note);}}
    if(found.isEmpty())return;LinearLayout card=u.card();TextView head=u.text(KnownChanges.TITLE,13,Ui.GOLD);head.setTypeface(Typeface.DEFAULT,Typeface.BOLD);u.add(card,head);
    for(java.util.Map.Entry<String,String> e:found.entrySet()){TextView t=u.text(e.getKey()+": "+e.getValue(),13,Ui.MUTED);t.setPadding(0,u.dp(4),0,0);u.add(card,t);}body.addView(card);}
  private void gemDetails(int group,int index,JSONObject gem){
    if(!available())return;String origin=buildId;int revision=generation;
    LinearLayout box=u.column();box.setPadding(u.dp(18),0,u.dp(18),u.dp(12));u.add(box,u.label(gem.optString("tagString")));u.add(box,u.body(gem.optString("description","")));u.add(box,u.label("Effective level "+gem.optInt("level")+" · Effective quality "+gem.optInt("quality")+"%"));
    String known=KnownChanges.note(gem.optString("name"));if(known!=null){TextView k=u.text(KnownChanges.TITLE+"\n"+known,13,Ui.GOLD);k.setPadding(0,u.dp(6),0,0);u.add(box,k);}
    String toggle=gem.optBoolean("enabled",true)?"Disable gem":"Enable gem";
    String[] actions=gem.optBoolean("editable",false)?new String[]{"Edit base level and quality",toggle,"Replace gem","Remove gem"}:new String[]{"View level source",toggle};
    new AlertDialog.Builder(this).setTitle(gem.optString("name")).setView(box).setItems(actions,(d,i)->{if(!sameGemContext(origin,revision))return;if(i==0)editGem(group,index,gem);else if(i==1)mutate("toggleGem",j("groupIndex",group,"gemIndex",index,"enabled",!gem.optBoolean("enabled",true)));else if(i==2)gemPicker(gem.optBoolean("isSupport"),group,index);else mutate("replaceGem",j("groupIndex",group,"gemIndex",index,"gemId",JSONObject.NULL));}).setNegativeButton("Close",null).show();
  }
  private void editGem(int group,int index,JSONObject gem){
    if(!available())return;
    String origin=buildId;int revision=generation;GemEdit draft=new GemEdit(origin,revision,group,index);
    GemEditor.show(this,gem,(level,quality)->{
      if(!available())return false;
      try{String next=draft.apply(buildId,generation,xml,level,quality);editXml(next,null);return busy;}
      catch(Exception ex){error(ex.getMessage());return false;}
    },new GemEditor.Actions(){
      public boolean replace(){if(!available()||!sameGemContext(origin,revision))return false;gemPicker(gem.optBoolean("isSupport"),group,index);return true;}
      public boolean transfer(){if(!available()||!sameGemContext(origin,revision))return false;gemTransferMenu(new GemTransfer(origin,revision,group,index),group,index,gem.optString("name"));return true;}
      public boolean details(){if(!available()||!sameGemContext(origin,revision))return false;gemDetails(group,index,gem);return true;}
    });
  }
  private boolean sameGemContext(String origin,int revision){if(closed)return false;if(!origin.equals(buildId)||revision!=generation){Toast.makeText(this,"The build changed. Reopen the gem to continue.",Toast.LENGTH_LONG).show();return false;}return true;}
  private void addGemToGroup(int group){
    if(!available())return;String origin=buildId;int revision=generation;
    new AlertDialog.Builder(this).setTitle("Add to this skill group").setItems(new String[]{"Support gem","Active skill"},(d,which)->{
      if(!sameGemContext(origin,revision))return;Element raw=BuildDocument.group(BuildCodec.parse(xml),group);if(raw==null||!raw.getAttribute("source").isEmpty())return;
      gemPicker(which==0,group,raw.getElementsByTagName("Gem").getLength()+1);
    }).setNegativeButton("Cancel",null).show();
  }
  private void gemTransferMenu(GemTransfer transfer,int sourceGroup,int sourceGem,String name){
    new AlertDialog.Builder(this).setTitle(name).setItems(new String[]{"Move to a skill group","Swap with another gem"},(dialog,which)->{
      if(!available())return;try{transfer.checkContext(buildId,generation);}catch(Exception ex){error(ex.getMessage());return;}
      JSONArray targets=new JSONArray(),groups=array("getGems");
      for(int i=0;i<groups.length();i++){
        JSONObject group=groups.optJSONObject(i);if(!group.optString("source").isEmpty())continue;int gi=group.optInt("index",i+1);JSONArray gems=group.optJSONArray("gems");
        String label=group.optString("label");if(label.isEmpty())label=gems!=null&&gems.length()>0?gems.optJSONObject(0).optString("name"):"Skill group "+gi;
        if(which==0)targets.put(j("name",label,"iconName",gems!=null&&gems.length()>0?gems.optJSONObject(0).optString("name"):"","symbol","+","subtitle",gi==sourceGroup?"Move to the end of this group":"Move into this group","group",gi,"gem",0));
        else if(gems!=null)for(int k=0;k<gems.length();k++){JSONObject gem=gems.optJSONObject(k);int index=gem.optInt("index",k+1);if(!gem.optBoolean("editable",false)||gi==sourceGroup&&index==sourceGem)continue;targets.put(j("name",gem.optString("name")+" · "+label,"iconName",gem.optString("name"),"subtitle","Level "+gem.optInt("level")+" · "+label,"group",gi,"gem",index));}
      }
      if(targets.length()==0){Toast.makeText(this,"No other editable gems are available.",Toast.LENGTH_SHORT).show();return;}
      GemPicker.show(this,gemIcons,which==0?"Move "+name:"Swap "+name,targets,false,target->applyGemTransfer(transfer,name,target.optInt("group"),target.optInt("gem")));
    }).setNegativeButton("Cancel",null).show();
  }
  private void applyGemTransfer(GemTransfer transfer,String name,int group,int index){
    if(!available())return;
    try{String before=xml;String next=index==0?transfer.move(buildId,generation,xml,group):transfer.swap(buildId,generation,xml,group,index);
      editXml(next,()->{undoGem=new GemUndo(buildId,generation,before,xml);setStatus(name+(index==0?" moved":" swapped")+" · Saved on this device");render();});
    }catch(Exception ex){error(ex.getMessage());}
  }
  private void undoGemTransfer(){if(!available()||undoGem==null)return;try{String previous=undoGem.restore(buildId,generation,xml);editXml(previous,()->{undoGem=null;setStatus("Gem move undone · Saved on this device");render();});}catch(Exception ex){undoGem=null;render();error(ex.getMessage());}}
  private void groupSettings(int index){
    Element group=BuildDocument.group(BuildCodec.parse(xml),index);if(group==null)return;
    LinearLayout box=u.column();box.setPadding(u.dp(18),0,u.dp(18),0);EditText name=u.input("Group label");name.setText(group.getAttribute("label"));u.add(box,name);
    CheckBox enabled=new CheckBox(this),full=new CheckBox(this);enabled.setText("Enable this skill group");enabled.setChecked(!group.getAttribute("enabled").equals("false"));full.setText("Include in full DPS");full.setChecked(group.getAttribute("includeInFullDPS").equals("true"));u.add(box,enabled);u.add(box,full);
    new AlertDialog.Builder(this).setTitle("Skill group").setView(box).setPositiveButton("Apply",(d,w)->{String next=BuildDocument.setGroupAttribute(xml,index,"label",name.getText().toString());next=BuildDocument.setGroupAttribute(next,index,"enabled",String.valueOf(enabled.isChecked()));next=BuildDocument.setGroupAttribute(next,index,"includeInFullDPS",String.valueOf(full.isChecked()));editXml(next,null);}).setNegativeButton("Cancel",null).show();
  }
  private void loadouts(){
    String[] labels={"Passive trees","Skill sets","Equipment sets","Configuration sets"};String[] sections={"Tree","Skills","Items","Config"},tags={"Spec","SkillSet","ItemSet","ConfigSet"};
    new AlertDialog.Builder(this).setTitle("Build sets").setItems(labels,(dialog,which)->{
      String section=sections[which],tag=tags[which];Element owner=BuildDocument.first(BuildCodec.parse(xml),section);if(owner==null)return;NodeList sets=owner.getElementsByTagName(tag);String[] names=new String[sets.getLength()+1];String[] ids=new String[sets.getLength()];String active=owner.getAttribute(BuildDocument.activeAttribute(section));
      for(int i=0;i<sets.getLength();i++){Element set=(Element)sets.item(i);ids[i]=tag.equals("Spec")?String.valueOf(i+1):set.getAttribute("id");String title=set.getAttribute("title");names[i]=(ids[i].equals(active)?"Selected · ":"")+(title.isEmpty()?"Set "+ids[i]:title)+(tag.equals("Spec")&&!set.getAttribute("treeVersion").isEmpty()&&!title.contains(treeLabel(set.getAttribute("treeVersion")))?" · "+treeLabel(set.getAttribute("treeVersion")):"");}names[names.length-1]="Duplicate selected set";
      new AlertDialog.Builder(this).setTitle(labels[which]).setItems(names,(d,i)->{if(i==ids.length)prompt("Duplicate set","Set name","New set",name->editXml(BuildDocument.duplicateActive(xml,section,tag,name),null));else if(section.equals("Tree"))applyTreeSet(ids[i]);else if(!ids[i].equals(active))editXml(BuildDocument.setActive(xml,section,ids[i]),null);}).setNegativeButton("Close",null).show();
    }).setNegativeButton("Close",null).show();
  }
  private void gemPicker(boolean support,Integer group,Integer index){
    if(!available())return;String origin=buildId;int revision=generation;setStatus("Loading gem catalogue…");
    if(support&&group!=null)engine.call("getAvailableSupports",j("groupIndex",group),r->{if(sameGemContext(origin,revision))pickGems(r.optJSONArray("data"),true,group,index);});
    else engine.call("forge",j("name","forgeGemCatalog"),r->{if(!sameGemContext(origin,revision))return;JSONArray all=r.optJSONArray("data"),filtered=new JSONArray();if(all!=null)for(int i=0;i<all.length();i++)if(all.optJSONObject(i).optBoolean("support")==support)filtered.put(all.optJSONObject(i));pickGems(filtered,support,group,index);});
  }
  private void pickGems(JSONArray gems,boolean support,Integer group,Integer index){
    if(gems==null){error("Gem catalogue is unavailable");return;}String origin=buildId;int revision=generation;
    GemPicker.show(this,gemIcons,support?"Support gems":"Active skills",gems,support,chosen->{if(!available()||!sameGemContext(origin,revision))return;if(group==null)editXml(BuildDocument.addGroup(xml,chosen.optString("gameId"),chosen.optString("name"),chosen.optString("variantId")),null);else mutate("replaceGem",j("groupIndex",group,"gemIndex",index,"gemId",chosen.optString("id")));});
  }

  private void gear(LinearLayout body){gearUi.render(body);}
  private synchronized TradeCatalog loadTradeCatalog()throws Exception{if(tradeCatalog==null)tradeCatalog=new TradeCatalog(getApplicationContext());return tradeCatalog;}
  private boolean currentTrade(String origin,int revision,int request,java.util.function.BooleanSupplier owner){boolean valid=!closed&&engineReady&&loaded&&!busy&&page.equals("Gear")&&origin.equals(buildId)&&revision==generation&&request==tradeRequestSerial;if(valid&&!owner.getAsBoolean()){setStatus("Trade search closed");return false;}return valid;}
  private void closeTradeSearch(){++tradeRequestSerial;if(tradeSheet!=null){tradeSheet.dismiss();tradeSheet=null;}}
  private void findOnTrade(int itemId,String slotName,java.util.function.BooleanSupplier owner){
    if(!available())return;closeTradeSearch();final String origin=buildId;final int revision=generation,request=tradeRequestSerial;setStatus("Preparing the item trade search…");
    io.execute(()->{try{TradeCatalog catalog=loadTradeCatalog();runOnUiThread(()->{if(!currentTrade(origin,revision,request,owner))return;engine.call("forge",j("name","forgeTradeItemMetadata","args",j("itemId",itemId,"slotName",slotName)),response->{if(!currentTrade(origin,revision,request,owner))return;String issue=responseError(response);JSONObject metadata=response.optJSONObject("data");if(!issue.isEmpty()||metadata==null){error(issue.isEmpty()?"This item's trade details are unavailable.":issue);return;}tradeSheet=TradeSearchSheet.show(this,catalog,metadata,source,()->currentTrade(origin,revision,request,owner));setStatus("Trade search ready");});});}catch(Exception failure){runOnUiThread(()->{if(currentTrade(origin,revision,request,owner))error("The item trade search could not be prepared: "+failure.getMessage());});}});
  }
  private void changeGear(String type,JSONObject args){
    if(!available()||!persist())return;String before=xml,origin=buildId;
    mutate(type,args,()->{if(!origin.equals(buildId))return;undoGear=new GemUndo(buildId,generation,before,xml);setStatus("Equipment updated \u00b7 Saved on this device");render();});
  }
  private void undoGearChange(){if(!available()||undoGear==null||!persist())return;try{String before=undoGear.restore(buildId,generation,xml);editXml(before,()->{undoGear=null;setStatus("Equipment change undone \u00b7 Saved on this device");render();});}catch(Exception ex){undoGear=null;render();error(ex.getMessage());}}

  private void customItem(String slot){
    if(!available())return;final String openedBuild=buildId;final int openedRevision=generation;LinearLayout box=u.column();box.setPadding(u.dp(18),0,u.dp(18),0);EditText text=u.input("Rarity: Rare\nItem name\nBase type\n…");text.setMinLines(7);text.setGravity(Gravity.TOP);text.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);u.add(box,text);
    new AlertDialog.Builder(this).setTitle("Paste item text").setView(box).setPositiveButton("Add item",(d,w)->{
      if(!available())return;if(!openedBuild.equals(buildId)||openedRevision!=generation){error("The build changed. Reopen Paste item text to add it to the current build.");return;}if(!persist())return;busy=true;int turn=++generation;String previous=engineXml,origin=buildId;setStatus("Adding item…");
      engine.call("addCustomItem",j("rawText",text.getText().toString()),r->{if(turn!=generation)return;String e=responseError(r);if(!e.isEmpty()){restoreEngine(previous,turn,e);return;}JSONObject added=r.optJSONObject("data");if(added==null){restoreEngine(previous,turn,"PoB did not return the new item.");return;}
        afterMutation("addCustomItem",null,()->{if(!origin.equals(buildId))return;JSONArray valid=added.optJSONArray("validSlots");if(valid==null||valid.length()==0){Toast.makeText(this,"Item saved in the item list",Toast.LENGTH_SHORT).show();return;}String[] names=new String[valid.length()];for(int i=0;i<names.length;i++)names[i]=valid.optString(i);new AlertDialog.Builder(this).setTitle("Item saved · Compare in a slot").setItems(names,(a,index)->compareAddedItem(added.optInt("itemId"),names[index],origin)).setNegativeButton("Keep in item list",null).show();});
      });
    }).setNegativeButton("Cancel",null).show();
  }
  private void compareAddedItem(int itemId,String slot,String origin){if(!available()||!origin.equals(buildId))return;int turn=generation;engine.call("calcItemImpact",j("itemId",itemId,"slotName",slot),r->{if(turn!=generation||!origin.equals(buildId))return;String e=responseError(r);if(!e.isEmpty()){error(e);return;}JSONObject result=r.optJSONObject("data");new AlertDialog.Builder(this).setTitle("Compare in "+slot).setMessage(deltaText(result==null?null:result.optJSONObject("deltas"))).setPositiveButton("Equip",(d,w)->{if(turn==generation&&origin.equals(buildId))mutate("equipItem",j("itemId",itemId,"slotName",slot));}).setNegativeButton("Keep in item list",null).show();});}

  private void config(LinearLayout body){
    u.add(body,u.title("Configuration"));u.add(body,u.label("Conditions change the calculation. Set them to match your actual character and encounter."));EditText filter=u.input("Search conditions and settings");filter.setSingleLine(true);filter.setText(configSearch);u.add(body,filter);LinearLayout results=u.column();u.add(body,results);Runnable fill=()->{results.removeAllViews();String query=filter.getText().toString().toLowerCase(Locale.ROOT);configSearch=query;JSONArray sections=object("getConfigOptions").optJSONArray("sections");if(sections==null)return;for(int i=0;i<sections.length();i++){JSONObject section=sections.optJSONObject(i);JSONArray options=section.optJSONArray("options");LinearLayout card=u.card();boolean any=false;if(options!=null)for(int k=0;k<options.length();k++){JSONObject option=options.optJSONObject(k);String label=option.optString("label");if(!query.isEmpty()&&!(label+" "+option.optString("var")+" "+section.optString("name")).toLowerCase(Locale.ROOT).contains(query))continue;if(query.isEmpty()&&!option.optBoolean("visible",true))continue;
        if(!any){u.add(card,u.title(section.optString("name")));any=true;}String value=option.isNull("value")?"Default":option.optString("value");if(option.optString("type").equals("check"))value=option.optBoolean("value")?"On":"Off";
        JSONArray choices=option.optJSONArray("list");if(choices!=null)for(int n=0;n<choices.length();n++){JSONObject choice=choices.optJSONObject(n);if(String.valueOf(choice.opt("val")).equals(String.valueOf(option.opt("value"))))value=choice.optString("label");}
        Button row=u.button(label+"\n"+value,()->configOption(option));row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);u.add(card,row);u.gap(card,5);
      }if(any)results.addView(card);}};filter.addTextChangedListener(watcher(fill));fill.run();u.gap(body,12);u.add(body,u.button("Reset configuration",()->new AlertDialog.Builder(this).setTitle("Reset configuration?").setMessage("Restore PoB's default conditions for this build.").setPositiveButton("Reset",(d,w)->mutate("resetConfig",null)).setNegativeButton("Cancel",null).show()));
  }
  private void configOption(JSONObject option){String key=option.optString("var"),type=option.optString("type"),label=option.optString("label");
    if(type.equals("check")){new AlertDialog.Builder(this).setTitle(label).setMessage(option.optString("tooltip","")).setPositiveButton("On",(d,w)->mutate("setConfig",j("var",key,"value",true))).setNeutralButton("Off",(d,w)->mutate("setConfig",j("var",key,"value",false))).setNegativeButton("Default",(d,w)->mutate("setConfig",j("var",key,"value",JSONObject.NULL))).show();return;}
    JSONArray list=option.optJSONArray("list");if(list!=null){String[] labels=new String[list.length()+1];labels[0]="Default";for(int i=0;i<list.length();i++)labels[i+1]=list.optJSONObject(i).optString("label");new AlertDialog.Builder(this).setTitle(label).setItems(labels,(d,i)->mutate("setConfig",j("var",key,"value",i==0?JSONObject.NULL:list.optJSONObject(i-1).opt("val")))).show();return;}
    EditText input=u.input(label);input.setText(option.isNull("value")?"":option.optString("value"));if(!type.equals("text"))input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);LinearLayout box=u.column();box.setPadding(u.dp(18),0,u.dp(18),0);u.add(box,u.label(option.optString("tooltip","")));u.add(box,input);new AlertDialog.Builder(this).setTitle(label).setView(box).setPositiveButton("Apply",(d,w)->{try{String text=input.getText().toString().trim();Object value=text.isEmpty()?JSONObject.NULL:type.equals("text")?text:Double.valueOf(text);mutate("setConfig",j("var",key,"value",value));}catch(Exception ex){error("Enter a valid value");}}).setNeutralButton("Default",(d,w)->mutate("setConfig",j("var",key,"value",JSONObject.NULL))).setNegativeButton("Cancel",null).show();
  }
  private void calculations(LinearLayout body){u.add(body,u.title("Calculations"));previewBanner(body);u.add(body,u.label("PoB's detailed calculation sections for the selected main skill."));JSONArray sections=array("getCalcDisplay");for(int i=0;i<sections.length();i++){JSONObject section=sections.optJSONObject(i);JSONArray groups=section.optJSONArray("subsections");if(groups==null)continue;for(int g=0;g<groups.length();g++){JSONObject group=groups.optJSONObject(g);LinearLayout card=u.card();u.add(card,u.title(group.optString("label",section.optString("id"))));JSONArray rows=group.optJSONArray("stats");if(rows!=null)for(int k=0;k<rows.length();k++){JSONObject row=rows.optJSONObject(k);JSONArray values=row.optJSONArray("values");ArrayList<String> formatted=new ArrayList<>();if(values!=null)for(int n=0;n<values.length();n++)formatted.add(format(values.optJSONObject(n).opt("value")));u.keyValue(card,row.optString("label"),android.text.TextUtils.join(" / ",formatted));}body.addView(card);}}}
  private void notes(LinearLayout body){u.add(body,u.title("Build notes"));notesEditor=u.input("Build goals, levelling steps, and equipment notes");notesEditor.setMinLines(16);notesEditor.setGravity(Gravity.TOP);notesEditor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);notesEditor.setText(notesDraft==null?BuildDocument.notes(xml):notesDraft);notesEditor.addTextChangedListener(watcher(()->notesDraft=notesEditor.getText().toString()));u.add(body,notesEditor);u.add(body,u.label("Notes save when you leave this screen."));u.gap(body,12);u.add(body,u.primary("Save notes",()->{if(persist())setStatus("Notes saved on this device");}));}

  private void importDialog(){
    if(importSheet!=null&&importSheet.isShowing())return;
    String initial=imports.hasPending()||imports.isRunning()?imports.retainedInput():importSheet==null?importDraft:importSheet.input();if(importSheet==null&&initial.isEmpty())initial=imports.retainedInput();
    importSheet=ImportSheet.show(this,initial,new ImportSheet.Handler(){public void importText(String text){importInput(text);}public void openFile(){Intent intent=new Intent(Intent.ACTION_GET_CONTENT);intent.setType("*/*");intent.addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(intent,7);}catch(Exception ex){importSheet.setError("No file picker is available. Paste a PoB link or code instead.");}}});
    final ImportSheet opened=importSheet;opened.setOnDismiss(()->importDraft=opened.input());
    if(imports.isRunning()||imports.hasPending())importSheet.setProgress(engineReady?"Preparing your build...":"Waiting for the local engine...");else if(!lastImportError.isEmpty())importSheet.setError(lastImportError);
  }
  private void importInput(String input){
    try{imports.offer(input);}catch(Exception ex){if(importSheet!=null)importSheet.setError(ex.getMessage());else Toast.makeText(this,ex.getMessage(),Toast.LENGTH_LONG).show();return;}
    ++fileReadRevision;importDraft=input;lastImportError="";closeTradeSearch();if(gearUi!=null)gearUi.close();
    if(opening!=null)opening.finishOpening();
    if(!engineReady||busy){String waiting=engineReady?"Import queued. Finishing the current calculation...":"Build received. Starting the local engine...";setStatus(waiting);if(importSheet!=null){importSheet.setInput(input);importSheet.setProgress(waiting);}}
    drainImports();
  }
  private void drainImports(){
    if(closed)return;ImportRequestState.Request request=imports.begin(engineReady,busy);if(request==null)return;
    importSerial=request.serial;busy=true;final int turn=++generation;setStatus("Reading your build...");if(importSheet!=null){importSheet.setInput(request.input);importSheet.setProgress("Reading your build...");}
    io.execute(()->{try{String normalized=BuildLinks.normalize(request.input);String value=BuildDocument.normalizeRoot(BuildImporter.load(normalized));String from=normalized.regionMatches(true,0,"https://",0,8)||normalized.regionMatches(true,0,"pob2://",0,7)?normalized:"PoB build code";
      Element character=BuildDocument.first(BuildCodec.parse(value),"Build");if(character==null)throw new IllegalArgumentException("This build has no character details.");String ascend=character.getAttribute("ascendClassName"),cls=character.getAttribute("className"),level=character.getAttribute("level");String name="Lv "+(level.isEmpty()?"1":level)+" "+(ascend.isEmpty()||ascend.equals("None")?(cls.isEmpty()?"Build":cls):ascend);
      runOnUiThread(()->{if(closed||importSerial!=request.serial)return;if(turn!=generation||!engineReady)return;if(!imports.isCurrent(request.serial)){busy=false;finishImport(request.serial,false,"");return;}busy=false;if(importSheet!=null)importSheet.setProgress("Loading tree, equipment and gems...");loadXml(value,name,from,null,(success,message)->finishImport(request.serial,success,message));});
    }catch(Exception ex){runOnUiThread(()->{if(closed||importSerial!=request.serial)return;if(turn!=generation)return;busy=false;finishImport(request.serial,false,ex.getMessage());});}});
  }
  private void finishImport(long serial,boolean success,String message){
    boolean current=imports.finish(serial,success);if(importSerial==serial)importSerial=0;
    if(current){if(success){importDraft="";lastImportError="";if(importSheet!=null){importSheet.setInput("");importSheet.complete();}}else{if(loaded)render();lastImportError=message==null||message.isEmpty()?"The build could not be imported. Your input is ready to retry.":message;setStatus("Import needs attention");if(importSheet!=null&&importSheet.isShowing())importSheet.setError(lastImportError);else Toast.makeText(this,lastImportError,Toast.LENGTH_LONG).show();}}
    drainImports();
  }
  @Override protected void onActivityResult(int req,int result,Intent value){super.onActivityResult(req,result,value);if(req==7&&result==RESULT_OK&&value!=null&&value.getData()!=null){final int readTurn=++fileReadRevision;if(importSheet!=null)importSheet.setProgress("Reading build file...");io.execute(()->{try(InputStream in=getContentResolver().openInputStream(value.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IllegalArgumentException("This file could not be opened.");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>BuildCodec.MAX_XML)throw new IllegalArgumentException("Build file is too large");out.write(b,0,n);}String text=out.toString("UTF-8");runOnUiThread(()->{if(!closed&&readTurn==fileReadRevision)importInput(text);});}catch(Exception ex){runOnUiThread(()->{if(closed||readTurn!=fileReadRevision)return;lastImportError=ex.getMessage();if(importSheet!=null)importSheet.setError(lastImportError);else error(lastImportError);});}});}}
  private interface LoadResult{void finish(boolean success,String message);}
  private void loadProblem(LoadResult result,String message){if(result!=null)result.finish(false,message);else{if(loaded)render();error(message);}drainImports();}
  private void loadAsset(String path,String name){if(!available())return;try{loadXml(asset(path),name,"Bundled reference",null);}catch(Exception ex){error(ex.getMessage());}}
  private void loadXml(String value,String name,String from,String id){loadXml(value,name,from,id,null);}
  private void loadXml(String value,String name,String from,String id,LoadResult result){
    if(!available()){if(result!=null)result.finish(false,"The engine is still preparing. Try again when it is ready.");return;}final String incoming;try{incoming=BuildDocument.normalizeRoot(value);}catch(Exception ex){loadProblem(result,ex.getMessage());return;}
    if(!persist()){loadProblem(result,"Your current build could not be saved. Free some storage and retry.");return;}busy=true;int turn=++generation;String previous=engineXml;setStatus("Loading tree, equipment, skills and conditions...");
    engine.call("loadBuild",j("xml",incoming),r->{if(turn!=generation)return;String e=responseError(r);if(!r.optBoolean("success")||!e.isEmpty()){restoreEngine(previous,turn,e.isEmpty()?"PoB rejected the build":e,result);return;}
      engine.call("exportBuild",null,exported->{if(turn!=generation)return;try{String err=responseError(exported);if(!err.isEmpty())throw new IllegalArgumentException(err);String normalized=BuildCodec.decode(exported.getJSONObject("data").getString("code"));String complete=BuildDocument.mergePreserved(incoming,normalized);
        xml=complete;engineXml=normalized;notesDraft=null;buildName=name;source=from;buildId=id==null?store.newId():id;allocated=r.optJSONArray("allocatedNodes");if(allocated==null)allocated=new JSONArray();treeView=null;treeSearch="";scrollPositions.clear();loaded=true;page="Build";closeTradeSearch();if(gearUi!=null)gearUi.close();
        fetchAll(()->{if(result!=null)result.finish(true,"");},()->{if(result!=null)result.finish(false,"The build opened, but saving on this device failed. Free some storage and retry.");});
      }catch(Exception ex){restoreEngine(previous,turn,ex.getMessage(),result);}});
    });
  }
  private void restoreEngine(String previous,int turn,String message){restoreEngine(previous,turn,message,null);}
  private void restoreEngine(String previous,int turn,String message,LoadResult result){if(turn!=generation)return;if(previous.isEmpty()){busy=false;loadProblem(result,message);return;}engine.call("loadBuild",j("xml",previous),r->{if(turn!=generation)return;busy=false;if(!r.optBoolean("success")){failed("The calculation engine needs a restart. Your saved build has been retained.");return;}loadProblem(result,message);});}
  private void fetchAll(Runnable then){fetchAll(then,null);}
  private void fetchAll(Runnable then,Runnable saveFailed){int turn=++generation;HashMap<String,Object> fresh=new HashMap<>();ArrayList<String> errors=new ArrayList<>();for(int i=0;i<QUERIES.length;i++){String type=QUERIES[i];boolean last=i==QUERIES.length-1;engine.call(type,null,r->{if(turn!=generation)return;String e=responseError(r);if(e.isEmpty())fresh.put(type,r.opt("data"));else errors.add(type+": "+e);if(last){data.clear();data.putAll(fresh);JSONArray nodes=object("getStats").optJSONArray("_allocatedNodes");if(nodes!=null)allocated=nodes;busy=false;boolean saved=persist();if(saved)setStatus(errors.isEmpty()?"Saved on this device \u00b7 Calculated by PoB2":"Some panels need attention");render();if(!errors.isEmpty())error(android.text.TextUtils.join("\n",errors));if(saved&&then!=null)then.run();else if(!saved&&saveFailed!=null)saveFailed.run();drainImports();}});}}
  private void afterMutation(){afterMutation("",null,null);}
  private void afterMutation(String action,JSONObject args,Runnable then){int turn=generation;String previous=engineXml;engine.call("exportBuild",null,r->{if(turn!=generation)return;try{String e=responseError(r);if(!e.isEmpty())throw new IllegalArgumentException(e);String exported=BuildCodec.decode(r.getJSONObject("data").getString("code"));String complete=previous.isEmpty()?BuildDocument.mergePreserved(xml,exported):BuildDocument.mergeChanges(xml,previous,exported,action,args==null?0:args.optInt("groupIndex"),args==null?0:args.optInt("gemIndex"),args!=null&&args.isNull("gemId"));if("forge".equals(action)&&args!=null&&"forgeConvertTree".equals(args.optString("name"))){
      busy=false;editXml(complete,then);return;
    }xml=complete;engineXml=exported;fetchAll(then);}catch(Exception ex){restoreEngine(previous,turn,ex.getMessage());}});}
  private void mutate(String type,JSONObject args){mutate(type,args,null);}
  private void mutate(String type,JSONObject args,Runnable then){if(!available()||!persist())return;busy=true;int turn=++generation;String previous=engineXml;setStatus("Recalculating with PoB\u2026");engine.call(type,args,r->{if(turn!=generation)return;String e=responseError(r);if(!e.isEmpty()){restoreEngine(previous,turn,e);return;}afterMutation(type,args,then);});}
  private void editXml(String next,Runnable then){if(!available())return;if(next.equals(xml)&&notesDraft==null){if(then!=null)then.run();return;}final String incoming;try{incoming=BuildDocument.normalizeRoot(notesDraft==null?next:BuildDocument.setNotes(next,notesDraft));}catch(Exception ex){error(ex.getMessage());return;}if(!persist())return;busy=true;int turn=++generation;String previous=engineXml;setStatus("Applying build changes…");engine.call("loadBuild",j("xml",incoming),r->{if(turn!=generation)return;if(!r.optBoolean("success")||!responseError(r).isEmpty()){restoreEngine(previous,turn,responseError(r));return;}engine.call("exportBuild",null,exported->{if(turn!=generation)return;try{String e=responseError(exported);if(!e.isEmpty())throw new IllegalArgumentException(e);String normalized=BuildCodec.decode(exported.getJSONObject("data").getString("code"));xml=BuildDocument.mergePreserved(incoming,normalized);engineXml=normalized;notesDraft=null;allocated=r.optJSONArray("allocatedNodes");fetchAll(then);}catch(Exception ex){restoreEngine(previous,turn,ex.getMessage());}});});}
  private boolean persist(){if(!loaded||xml.isEmpty())return true;try{if(notesDraft!=null){xml=BuildDocument.setNotes(xml,notesDraft);notesDraft=null;}store.save(buildId,buildName,xml,source);return true;}catch(Exception ex){setStatus("Save failed: "+ex.getMessage());return false;}}

  private void newBuild(){if(!available())return;try{String blank=asset("blank.xml");prompt("New build","Build name","New build",name->loadXml(blank,name,"Created on this device",null));}catch(Exception ex){error(ex.getMessage());}}
  private void characterSettings(){JSONObject tree=currentTree();if(!available()||tree==null)return;JSONArray classes=tree.optJSONArray("classes");if(classes==null)return;LinearLayout box=u.column();box.setPadding(u.dp(18),0,u.dp(18),0);EditText level=u.input("Character level");level.setInputType(InputType.TYPE_CLASS_NUMBER);level.setText(BuildDocument.attribute(xml,"level","1"));u.add(box,u.label("Character level"));u.add(box,level);Spinner cls=new Spinner(this),asc=new Spinner(this);String[] names=new String[classes.length()];int selected=0;for(int i=0;i<names.length;i++){names[i]=classes.optJSONObject(i).optString("name");if(names[i].equals(BuildDocument.attribute(xml,"className","")))selected=i;}cls.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));u.add(box,u.label("Class"));u.add(box,cls);u.add(box,u.label("Ascendancy"));u.add(box,asc);
    cls.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){JSONArray a=classes.optJSONObject(position).optJSONArray("ascendancies");String[] options=new String[(a==null?0:a.length())+1];options[0]="None";int chosen=0;for(int k=1;k<options.length;k++){options[k]=a.optJSONObject(k-1).optString("name");if(options[k].equals(BuildDocument.attribute(xml,"ascendClassName","None")))chosen=k;}asc.setAdapter(new ArrayAdapter<>(MainActivity.this,android.R.layout.simple_spinner_dropdown_item,options));asc.setSelection(chosen);}});cls.setSelection(selected);
    new AlertDialog.Builder(this).setTitle("Character settings").setView(box).setPositiveButton("Apply",(d,w)->{try{int lv=Integer.parseInt(level.getText().toString());if(lv<1||lv>100)throw new IllegalArgumentException("Level must be between 1 and 100");JSONObject chosen=classes.optJSONObject(cls.getSelectedItemPosition());mutate("forge",j("name","forgeSetCharacter","args",j("level",lv,"classId",chosen.optInt("integerId"),"ascendancyId",asc.getSelectedItemPosition())));}catch(Exception ex){error(ex.getMessage());}}).setNegativeButton("Cancel",null).show();
  }
  private void saveShare(){if(!available()||!persist())return;String[] options={"Copy PoB build code","Share PoB build code","Rename build","Save a separate copy","Open saved builds"};new AlertDialog.Builder(this).setTitle("Save and export").setItems(options,(d,i)->{if(i==0||i==1){String code=BuildCodec.encode(xml);if(i==0){((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(buildName,code));Toast.makeText(this,"PoB code copied",Toast.LENGTH_SHORT).show();}else{Intent intent=new Intent(Intent.ACTION_SEND);intent.setType("text/plain");intent.putExtra(Intent.EXTRA_SUBJECT,buildName);intent.putExtra(Intent.EXTRA_TEXT,code);startActivity(Intent.createChooser(intent,"Share build"));}}else if(i==2)prompt("Rename build","Name",buildName,name->{buildName=name;persist();render();});else if(i==3)prompt("Save a copy","Name",buildName+" copy",name->{buildId=store.newId();buildName=name;persist();render();});else library();}).show();}
  private void library(){if(!available()||!persist())return;ArrayList<JSONObject> builds=store.list();if(builds.isEmpty()){Toast.makeText(this,"No saved builds yet",Toast.LENGTH_SHORT).show();return;}String[] names=new String[builds.size()];for(int i=0;i<names.length;i++)names[i]=builds.get(i).optString("name");new AlertDialog.Builder(this).setTitle("Saved on this device").setItems(names,(d,i)->{JSONObject b=builds.get(i);loadXml(b.optString("xml"),b.optString("name"),b.optString("source"),b.optString("id"));}).setNegativeButton("Close",null).show();}
  private void about(){LinearLayout body=u.column();u.add(body,u.title("Forge Builds "+appVersion()));u.add(body,u.body("A native Android companion using the Path of Building Community PoE2 engine and the PoB Web runtime. Calculations and saved builds stay on this device."));u.gap(body,12);u.add(body,u.body(PREVIEW_WARNING+" The 1.0 passive tree is GGG's official skill tree export (poe2-skilltree-export, commit 73854d1, \"1.0.0 preview\"), as included in PoB2's development branch (commit 31aa878). Calculations use that PoB2 development version plus seven open PoB2 pull requests for 1.0 keystones and stat wording, and a few marked Forge parsing rules. Gem, item and unique data are still 0.5 until official 1.0 data is published."));u.gap(body,12);u.add(body,u.body("Not affiliated with Grinding Gear Games or the Path of Building Community."));u.gap(body,12);u.add(body,u.button("Open-source licences",()->{try{TextView text=u.body(asset("licenses/PoB-Web-LICENSE.txt")+"\n\n"+asset("licenses/PoB2-LICENSE.md"));ScrollView scroll=new ScrollView(this);scroll.setPadding(u.dp(16),0,u.dp(16),0);scroll.addView(text);new AlertDialog.Builder(this).setTitle("Third-party licences").setView(scroll).setPositiveButton("Close",null).show();}catch(Exception ex){error(ex.getMessage());}}));new AlertDialog.Builder(this).setView(u.scroll(body)).setPositiveButton("Close",null).show();}
  private interface Choice{void accept(JSONObject chosen);}
  private void chooseSearch(String title,JSONArray options,String label,Choice action){LinearLayout box=u.column();box.setPadding(u.dp(12),0,u.dp(12),0);EditText search=u.input("Search");search.setSingleLine(true);box.addView(search);ListView list=new ListView(this);box.addView(list,new LinearLayout.LayoutParams(-1,u.dp(350)));ArrayList<JSONObject> filtered=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels);list.setAdapter(adapter);Runnable fill=()->{filtered.clear();labels.clear();String query=search.getText().toString().toLowerCase(Locale.ROOT);for(int i=0;i<options.length();i++){JSONObject item=options.optJSONObject(i);if(item==null)continue;String name=item.optString(label),base=item.optString("baseName");if((name+" "+base).toLowerCase(Locale.ROOT).contains(query)){filtered.add(item);labels.add(name+(base.isEmpty()?"":" · "+base));}}adapter.notifyDataSetChanged();};search.addTextChangedListener(watcher(fill));fill.run();AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("Cancel",null).create();list.setOnItemClickListener((p,v,i,id)->{JSONObject chosen=filtered.get(i);dialog.dismiss();action.accept(chosen);});dialog.show();}
  private interface TextAction{void accept(String value);}
  private void prompt(String title,String hint,String initial,TextAction action){EditText input=u.input(hint);input.setText(initial);LinearLayout box=u.column();box.setPadding(u.dp(18),0,u.dp(18),0);box.addView(input);new AlertDialog.Builder(this).setTitle(title).setView(box).setPositiveButton("Save",(d,w)->{String text=input.getText().toString().trim();if(!text.isEmpty())action.accept(text);}).setNegativeButton("Cancel",null).show();}
  private TextWatcher watcher(Runnable run){return new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){run.run();}public void afterTextChanged(Editable e){}};}
  private String join(JSONArray a,String separator){if(a==null)return "";ArrayList<String> out=new ArrayList<>();for(int i=0;i<a.length();i++)out.add(a.optString(i));return android.text.TextUtils.join(separator,out);}
  private String human(String key){return key.replaceAll("([a-z])([A-Z])","$1 $2").replace("Resist"," resistance");}
  private String format(Object value){if(value==null||value==JSONObject.NULL)return "—";if(value instanceof Number){double n=((Number)value).doubleValue();if(!Double.isFinite(n))return "∞";return new DecimalFormat(Math.abs(n)>=100?"#,##0":"#,##0.##").format(n);}return String.valueOf(value);}
  private String deltaText(JSONObject deltas){if(deltas==null||deltas.length()==0)return "No reported change";ArrayList<String> lines=new ArrayList<>();java.util.Iterator<String> keys=deltas.keys();while(keys.hasNext()){JSONObject d=deltas.optJSONObject(keys.next());if(d!=null){double value=d.optDouble("value",0);if(Math.abs(value)>.00001)lines.add((value>0?"+":"")+format(value)+" "+d.optString("label"));}}return lines.isEmpty()?"No reported change":android.text.TextUtils.join("\n",lines);}
  private String restoreImportDraft(Bundle state){
    String token=state.getString("importDraftFile","");if(token.isEmpty())return state.getString("importDraft","");if(!token.matches("import-[0-9a-f-]{36}\\.txt"))return "";importDraftCacheToken=token;
    try{java.io.File file=new java.io.File(getCacheDir(),token);if(file.length()>BuildCodec.MAX_XML*4L)return "";return new String(new android.util.AtomicFile(file).readFully(),java.nio.charset.StandardCharsets.UTF_8);}catch(Exception ignored){return "";}
  }
  @Override protected void onSaveInstanceState(Bundle state){
    super.onSaveInstanceState(state);boolean pending=imports.hasPending()||imports.isRunning();String draft=pending?imports.retainedInput():importSheet==null?importDraft:importSheet.input();state.putBoolean("importPending",pending);
    if(draft.length()<=16384){state.putString("importDraft",draft);return;}
    // Keep multi-megabyte codes/XML out of Android's saved-state transaction.
    if(importDraftCacheToken.isEmpty())importDraftCacheToken="import-"+java.util.UUID.randomUUID()+".txt";android.util.AtomicFile file=new android.util.AtomicFile(new java.io.File(getCacheDir(),importDraftCacheToken));java.io.FileOutputStream out=null;
    try{if(draft.length()>BuildCodec.MAX_XML)throw new IllegalArgumentException("Import draft is too large");out=file.startWrite();out.write(draft.getBytes(java.nio.charset.StandardCharsets.UTF_8));file.finishWrite(out);state.putString("importDraftFile",file.getBaseFile().getName());}catch(Exception ex){if(out!=null)file.failWrite(out);state.putBoolean("importPending",false);setStatus("Import draft could not be saved. Keep the link to retry.");}
  }
  @Override protected void onPause(){super.onPause();if(opening!=null)opening.finishOpening();persist();}
  @Override protected void onDestroy(){closed=true;closeTradeSearch();if(opening!=null){opening.cancel();opening=null;}if(gemIcons!=null)gemIcons.clear();if(gearUi!=null)gearUi.close();if(itemIcons!=null)itemIcons.clear();if(importSheet!=null)importSheet.dismiss();io.shutdownNow();engine.close();super.onDestroy();}
  @Override public void onBackPressed(){if(!page.equals("Build")){navigate("Build");return;}super.onBackPressed();}
}
