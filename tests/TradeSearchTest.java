package com.forge.builds;

import java.net.URI;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Trade URLs must carry only reviewed official filters, without guessed matches. */
public final class TradeSearchTest {
  private static int passed,failed;
  private static final String LIFE="explicit.life",FIRE="explicit.fire",LOCAL="explicit.local";
  private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
  private static void same(Object actual,Object expected,String message){check(expected==null?actual==null:expected.equals(actual),message+": expected "+expected+", got "+actual);}
  private static void test(String name,Runnable action){try{action.run();passed++;System.out.println("PASS: "+name);}catch(Throwable error){failed++;System.err.println("FAIL: "+name+": "+error);}}
  private static void rejects(Runnable action,String message){try{action.run();}catch(IllegalArgumentException expected){check(expected.getMessage()!=null&&!expected.getMessage().isEmpty(),"Validation explains how to correct the request");return;}throw new AssertionError(message);}
  private static TradeSearch.Request request(){
    TradeSearch.Request request=new TradeSearch.Request();request.league="Fate of the Vaal";request.rarity="RARE";request.name="Doom Finger";request.baseName="Gold Ring";request.category="accessory.ring";
    request.allowedStats=new LinkedHashSet<>(Arrays.asList(LIFE,FIRE,LOCAL));request.allowedStatuses=new LinkedHashSet<>(Arrays.asList("available","online","any"));
    request.allowedCategories=new LinkedHashSet<>(Arrays.asList("accessory.ring","armour.helmet"));request.allowedCurrencies=new LinkedHashSet<>(Arrays.asList("chaos","divine"));return request;
  }
  private static TradeSearch.Stat stat(String id,String text,String kind){return new TradeSearch.Stat(id,text,kind);}
  private static TradeSearch.Match only(String line,String kind,TradeSearch.Stat... stats){List<TradeSearch.Match> matches=TradeSearch.match(line,kind,Arrays.asList(stats));check(matches.size()==1,"Expected exactly one reviewed catalogue match, got "+matches.size());return matches.get(0);}
  private static void signedValues(){
    TradeSearch.Stat life=stat(LIFE,"# to maximum Life","explicit"),fire=stat(FIRE,"+#% to Fire Resistance","explicit");
    TradeSearch.Match match=only("+100 to maximum Life","explicit",life);check(match.stat==life,"Matcher returns the supplied official entry, not a fabricated ID");same(match.value,100d,"A single placeholder carries its actual value");
    same(only("100 to maximum Life","explicit",life).value,100d,"Leading plus is optional");
    same(only("-100 to maximum Life","explicit",life).value,-100d,"Negative life retains its actual sign");
    same(only("+30% to Fire Resistance","explicit",fire).value,30d,"Literal catalogue plus does not require a second sign");
    same(only("-12.5% to Fire Resistance","explicit",fire).value,-12.5d,"Negative decimal values retain their sign");
    same(only(".5 to maximum Life","explicit",life).value,.5d,"Fractional values remain numeric");
  }
  private static void normalizedAndAnchored(){
    TradeSearch.Stat life=stat(LIFE,"  #  to maximum\nLife  ","explicit");
    same(only(" \t+100 TO\u00A0MAXIMUM  life\n","EXPLICIT",life).value,100d,"Case and Unicode whitespace normalize without changing the value");
    check(TradeSearch.match("Gain +100 to maximum Life while moving","explicit",Arrays.asList(life)).isEmpty(),"Partial line matches cannot introduce an unrelated condition");
    TradeSearch.Stat literal=stat("explicit.literal","#% increased Damage (Fire) [while moving].","explicit");
    same(only("20% increased Damage (Fire) [while moving].","explicit",literal).value,20d,"Regex metacharacters in official text remain literal");
    check(TradeSearch.match("20% increased Damage XFireY [while moving].","explicit",Arrays.asList(literal)).isEmpty(),"Literal parentheses cannot become wildcard matching");
  }
  private static void rangeAndPresence(){
    TradeSearch.Stat damage=stat("explicit.damage","Adds # to # Physical Damage","explicit");
    same(only("Adds 12 to 24 Physical Damage","explicit",damage).value,18d,"Two range endpoints use PoB's midpoint");
    same(only("Adds -24 to -12 Physical Damage","explicit",damage).value,-18d,"Negative range midpoint retains its sign");
    TradeSearch.Stat multi=stat("explicit.multi","#% increased Damage for # seconds","explicit");
    same(only("20% increased Damage for 4 seconds","explicit",multi).value,null,"Other multi-variable templates are presence-only");
    TradeSearch.Stat three=stat("explicit.three","Adds # to # Damage per # Strength","explicit");
    same(only("Adds 12 to 24 Damage per 10 Strength","explicit",three).value,null,"A third variable prevents guessing a scalar threshold");
    TradeSearch.Stat notRange=stat("explicit.not_range","Changes #to# charges","explicit");
    same(only("Changes 12to24 charges","explicit",notRange).value,null,"Other literal two-variable formats do not borrow the documented range midpoint");
    same(only("Cannot be Frozen","explicit",stat("explicit.frozen","Cannot be Frozen","explicit")).value,null,"A fixed modifier is presence-only");
  }
  private static void localAmbiguity(){
    TradeSearch.Stat global=stat("explicit.global","#% increased Armour","explicit"),local=stat(LOCAL,"#% increased Armour (Local)","explicit");
    List<TradeSearch.Match> matches=TradeSearch.match("30% increased Armour","explicit",Arrays.asList(global,local));
    check(matches.size()==2&&matches.get(0).stat==global&&matches.get(1).stat==local,"Unmarked text returns both official local/global candidates in catalogue order");
    same(matches.get(0).value,30d,"Global threshold");same(matches.get(1).value,30d,"Local threshold");
    check(only("30% increased Armour (Local)","explicit",global,local).stat==local,"An explicit Local suffix does not match a different global entry");
  }
  private static void kindsAndUnsupported(){
    TradeSearch.Stat explicit=stat(LIFE,"# to maximum Life","explicit"),implicit=stat("implicit.life","# to maximum Life","implicit"),rune=stat("rune.life","# to maximum Life","rune"),augment=stat("augment.life","# to maximum Life","augment");
    List<TradeSearch.Stat> catalogue=Arrays.asList(explicit,implicit,rune,augment);
    List<TradeSearch.Match> implicitMatches=TradeSearch.match("+100 to maximum Life","implicit",catalogue),runeMatches=TradeSearch.match("+100 to maximum Life","rune",catalogue);
    check(implicitMatches.size()==1&&implicitMatches.get(0).stat==implicit,"Source group ID selects the official kind");
    check(runeMatches.size()==1&&runeMatches.get(0).stat==rune,"Rune group IDs are independent of entry display type augment");
    for(String kind:new String[]{"enchant","fractured","desecrated","crafted"})check(only("+10 to maximum Life",kind,stat(kind+".life","# to maximum Life",kind)).stat.kind.equals(kind),"Supported source group "+kind);
    check(TradeSearch.match("+100 to maximum Life","augment",catalogue).isEmpty(),"An unsupported group is not guessed to be rune");
    check(TradeSearch.match("100% reduced Damage","explicit",Arrays.asList(stat("explicit.increased","#% increased Damage","explicit"))).isEmpty(),"Inverse words are never guessed");
    check(TradeSearch.match("A custom unsupported modifier","explicit",catalogue).isEmpty(),"Unsupported modifiers do not fabricate trade IDs");
    check(TradeSearch.match("+100 to maximum Life","explicit",new ArrayList<>()).isEmpty(),"A missing catalogue never produces invented matches");
    check(TradeSearch.match(null,"explicit",catalogue).isEmpty()&&TradeSearch.match("",null,catalogue).isEmpty(),"Missing modifier input has no matches");
  }
  private static void catalogueAliases(){
    String id="explicit.stat_57434274";
    TradeSearch.Stat plain=stat(id,"#% increased Experience gain","explicit"),map=stat(id,"#% increased Experience gain in Map","explicit"),alias=stat(id,"#% increased Experience gain in Map (Local)","explicit");
    check(only("20% increased Experience gain in Map","explicit",plain,map).stat==map,"Every official text variant stays available before matching");
    List<TradeSearch.Match> matches=TradeSearch.match("20% increased Experience gain in Map","explicit",Arrays.asList(plain,map,alias));
    check(matches.size()==1&&matches.get(0).stat==map,"Aliases that match the same official ID do not create false ambiguity");
  }
  private static void indexCannotDropAMatch(){
    String[][] examples={{".5 to maximum Life","# to maximum Life"},{"+12. to maximum Life","# to maximum Life"},{"-12.5% increased Armour","#% increased Armour (Local)"},{"Adds 12 to 24 Physical Damage","Adds # to # Physical Damage"},{" \t+100 TO\u00A0MAXIMUM  life\n","# to maximum Life"}};
    for(String[] example:examples){check(!TradeSearch.match(example[0],"explicit",Arrays.asList(stat(LIFE,example[1],"explicit"))).isEmpty(),"The full matcher recognizes this input");same(TradeSearch.signature(example[0]),TradeSearch.signature(example[1]),"The fast catalogue index cannot discard a supported full match");}
  }
  private static void reviewedQuerySchema(){
    TradeSearch.Request request=request();request.matchName=true;request.filters.add(new TradeSearch.Filter(LIFE,100d,null));request.filters.add(new TradeSearch.Filter(FIRE,25d,40d));request.filters.add(new TradeSearch.Filter(LOCAL,null,null));
    Object json=json(TradeSearch.query(request));
    same(field(json,"query","status","option"),"available","Default status comes from the reviewed allowed option");
    same(field(json,"query","type"),"Gold Ring","Base matching defaults on");check(!object(field(json,"query")).containsKey("name"),"Random rare names are never sent even when name matching is requested");
    same(field(json,"query","filters","type_filters","filters","category","option"),"accessory.ring","Category uses official option schema");
    same(field(json,"query","filters","type_filters","filters","rarity","option"),"rare","Rarity uses official option schema");
    same(field(json,"query","stats","0","type"),"and","Selected modifiers use an AND group");
    same(field(json,"query","stats","0","filters","0","id"),LIFE,"Selected official ID is unchanged");same(field(json,"query","stats","0","filters","0","value","min"),100d,"Life minimum is serialized");
    same(field(json,"query","stats","0","filters","1","value","max"),40d,"Maximum threshold is serialized");same(field(json,"query","stats","0","filters","1","disabled"),false,"A reviewed selected filter is enabled");
    check(object(field(json,"query","stats","0","filters","2","value")).isEmpty(),"Presence filters have an empty value object");
    same(field(json,"sort","price"),"asc","Results sort by price");same(field(json,"engine"),"new","PoE2 trade engine is explicit");
    same(TradeSearch.query(request),TradeSearch.query(request),"The same request has deterministic JSON");
  }
  private static void rarityAndName(){
    String[] rarities={"NORMAL","MAGIC","RARE","UNIQUE","RELIC"},options={"normal","magic","rare","unique","uniquefoil"};
    for(int i=0;i<rarities.length;i++){
      TradeSearch.Request request=request();request.rarity=rarities[i];request.name="Known unique title";request.matchName=true;
      Object json=json(TradeSearch.query(request));same(field(json,"query","filters","type_filters","filters","rarity","option"),options[i],"Rarity mapping for "+rarities[i]);
      boolean named=object(field(json,"query")).containsKey("name");check(named==(i>=3),"Only unique/relic queries may contain the reviewed item name");
      if(named)same(field(json,"query","name"),"Known unique title","Unique title remains intact");
    }
    TradeSearch.Request request=request();request.rarity="UNIQUE";request.matchName=false;request.matchBase=false;request.category="";
    Map<String,Object> query=object(field(json(TradeSearch.query(request)),"query"));check(!query.containsKey("name")&&!query.containsKey("type"),"Unchecked identity filters are omitted");
    check(!object(field(query,"filters","type_filters","filters")).containsKey("category"),"An omitted category does not become an empty option");
  }
  private static void budgetAndCorruption(){
    TradeSearch.Request request=request();Object initial=json(TradeSearch.query(request));Map<String,Object> initialFilters=object(field(initial,"query","filters"));
    check(!initialFilters.containsKey("trade_filters")&&!initialFilters.containsKey("misc_filters"),"No budget or corruption constraint is invented");
    request.maxPrice=12.5;request.priceCurrency="chaos";request.corrupted="false";
    Object json=json(TradeSearch.query(request));same(field(json,"query","filters","trade_filters","filters","price","option"),"chaos","Budget uses the selected official currency");same(field(json,"query","filters","trade_filters","filters","price","max"),12.5d,"Budget maximum is numeric");
    same(field(json,"query","filters","misc_filters","filters","corrupted","option"),"false","Explicit non-corruption uses the option schema");
    request.maxPrice=0d;request.corrupted="true";Object zero=json(TradeSearch.query(request));same(field(zero,"query","filters","trade_filters","filters","price","max"),0d,"A zero budget remains a reviewed constraint");same(field(zero,"query","filters","misc_filters","filters","corrupted","option"),"true","Corruption true is explicit");
  }
  private static void unicodeEscapingAndTransport(){
    try{
      TradeSearch.Request request=request();request.rarity="UNIQUE";request.matchName=true;request.name="Étoile \"quoted\" \\ line\n\t\u0001 🛡";request.baseName="Anneau + & ?#";request.league="Fate of the Vaal / été";
      String query=TradeSearch.query(request);same(field(json(query),"query","name"),request.name,"JSON escaping preserves Unicode, quotes, slash and control characters");check(!query.contains("\n")&&!query.contains("\t")&&!query.contains("\u0001"),"Raw control characters cannot corrupt JSON");
      String url=TradeSearch.url(request);URI uri=new URI(url);same(uri.getScheme(),"https","Official URL uses HTTPS");same(uri.getHost(),"www.pathofexile.com","The destination host is fixed");same(uri.getRawPath(),"/trade2/search/poe2/Fate%20of%20the%20Vaal%20%2F%20%C3%A9t%C3%A9","League is one UTF-8 encoded path segment");
      check(uri.getFragment()==null&&uri.getRawQuery().startsWith("q=")&&!uri.getRawQuery().contains("&")&&!url.contains("+"),"Name/base punctuation cannot alter URL structure or turn spaces into plus signs");
      same(URLDecoder.decode(uri.getRawQuery().substring(2),"UTF-8"),query,"The q parameter roundtrips the exact reviewed JSON");
    }catch(Exception error){throw new AssertionError(error);}
  }
  private static void allowlists(){
    TradeSearch.Request request=request();request.filters.add(new TradeSearch.Filter("explicit.fabricated",1d,null));rejects(()->TradeSearch.query(request),"Unknown selected stat IDs must fail closed");
    TradeSearch.Request status=request();status.status="onlineleague";rejects(()->TradeSearch.query(status),"A status absent from the supplied catalogue is rejected");
    TradeSearch.Request category=request();category.category="weapon.fabricated";rejects(()->TradeSearch.query(category),"Unknown category is rejected");
    TradeSearch.Request currency=request();currency.priceCurrency="made-up";rejects(()->TradeSearch.query(currency),"A supplied currency is validated even without a budget");
    TradeSearch.Request missing=request();missing.allowedStatuses=null;rejects(()->TradeSearch.query(missing),"Missing allowlists cannot authorize a supplied value");
    TradeSearch.Request rarity=request();rarity.rarity="LEGENDARY";rejects(()->TradeSearch.query(rarity),"Unknown rarity is not guessed");
    TradeSearch.Request corrupt=request();corrupt.corrupted="yes";rejects(()->TradeSearch.query(corrupt),"Unsupported corruption input is rejected");
  }
  private static void numericValidation(){
    for(double value:new double[]{Double.NaN,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY}){
      TradeSearch.Request minimum=request();minimum.filters.add(new TradeSearch.Filter(LIFE,value,null));rejects(()->TradeSearch.query(minimum),"Nonfinite minimum must reject");
      TradeSearch.Request maximum=request();maximum.filters.add(new TradeSearch.Filter(LIFE,null,value));rejects(()->TradeSearch.query(maximum),"Nonfinite maximum must reject");
      TradeSearch.Request budget=request();budget.maxPrice=value;budget.priceCurrency="divine";rejects(()->TradeSearch.query(budget),"Nonfinite budget must reject");
    }
    TradeSearch.Request reversed=request();reversed.filters.add(new TradeSearch.Filter(LIFE,10d,9d));rejects(()->TradeSearch.query(reversed),"Minimum above maximum is not silently inverted");
    TradeSearch.Request negative=request();negative.maxPrice=-1d;negative.priceCurrency="chaos";rejects(()->TradeSearch.query(negative),"Negative budgets are rejected");
    TradeSearch.Request absent=request();absent.maxPrice=10d;rejects(()->TradeSearch.query(absent),"A reviewed budget needs a selected known currency");
    TradeSearch.Request signed=request();signed.filters.add(new TradeSearch.Filter(FIRE,-30d,-10d));same(field(json(TradeSearch.query(signed)),"query","stats","0","filters","0","value","min"),-30d,"Negative stat thresholds remain valid");
  }
  private static void duplicatesAndBounds(){
    TradeSearch.Request duplicate=request();duplicate.filters.add(new TradeSearch.Filter(LIFE,100d,null));duplicate.filters.add(new TradeSearch.Filter(LIFE,null,120d));rejects(()->TradeSearch.query(duplicate),"Duplicate selected IDs need an explicit user correction");
    TradeSearch.Request bounded=request();for(int i=0;i<32;i++){String id="explicit.selected_"+i;bounded.allowedStats.add(id);bounded.filters.add(new TradeSearch.Filter(id,null,null));}
    check(list(field(json(TradeSearch.query(bounded)),"query","stats","0","filters")).size()==32,"Thirty-two reviewed filters are supported");bounded.allowedStats.add("explicit.selected_32");bounded.filters.add(new TradeSearch.Filter("explicit.selected_32",null,null));rejects(()->TradeSearch.query(bounded),"More than thirty-two selected filters are rejected");
    TradeSearch.Request invalid=request();invalid.filters.add(null);rejects(()->TradeSearch.query(invalid),"An absent selected filter does not become an empty ID");
    TradeSearch.Request noLeague=request();noLeague.league=" \n ";rejects(()->TradeSearch.url(noLeague),"A search requires an explicitly chosen league");
    rejects(()->TradeSearch.query(null),"A missing request is rejected clearly");
  }

  @SuppressWarnings("unchecked") private static Map<String,Object> object(Object value){check(value instanceof Map,"Expected a JSON object, got "+value);return (Map<String,Object>)value;}
  @SuppressWarnings("unchecked") private static List<Object> list(Object value){check(value instanceof List,"Expected a JSON array, got "+value);return (List<Object>)value;}
  private static Object field(Object value,String... path){for(String key:path)value=value instanceof List?list(value).get(Integer.parseInt(key)):object(value).get(key);return value;}
  private static Object json(String text){return new Json(text).read();}
  /** Independent strict JSON reader keeps tests free of Android and third-party JSON. */
  private static final class Json {
    final String text;int index;
    Json(String text){this.text=text;}
    Object read(){Object value=value();space();check(index==text.length(),"Trailing JSON data");return value;}
    void space(){while(index<text.length()&&Character.isWhitespace(text.charAt(index)))index++;}
    boolean take(char c){space();if(index<text.length()&&text.charAt(index)==c){index++;return true;}return false;}
    void need(char c){check(take(c),"Expected JSON "+c+" at "+index);}
    Object value(){
      space();check(index<text.length(),"Unexpected end of JSON");char c=text.charAt(index);
      if(c=='{'){index++;Map<String,Object> result=new LinkedHashMap<>();if(take('}'))return result;do{space();String key=string();need(':');check(!result.containsKey(key),"Duplicate JSON object key");result.put(key,value());}while(take(','));need('}');return result;}
      if(c=='['){index++;List<Object> result=new ArrayList<>();if(take(']'))return result;do{result.add(value());}while(take(','));need(']');return result;}
      if(c=='\"')return string();
      for(String token:new String[]{"true","false","null"})if(text.startsWith(token,index)){index+=token.length();return token.equals("null")?null:token.equals("true");}
      int start=index;while(index<text.length()&&"-+0123456789.eE".indexOf(text.charAt(index))>=0)index++;check(index>start,"Invalid JSON value");String number=text.substring(start,index);check(number.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?"),"Invalid JSON number");return Double.valueOf(number);
    }
    String string(){
      need('\"');StringBuilder out=new StringBuilder();
      while(index<text.length()){char c=text.charAt(index++);if(c=='\"')return out.toString();check(c>=32,"Raw JSON control character");if(c!='\\'){out.append(c);continue;}
        check(index<text.length(),"Missing JSON escape");char escape=text.charAt(index++);switch(escape){case '\"':case '\\':case '/':out.append(escape);break;case 'b':out.append('\b');break;case 'f':out.append('\f');break;case 'n':out.append('\n');break;case 'r':out.append('\r');break;case 't':out.append('\t');break;case 'u':check(index+4<=text.length(),"Missing Unicode escape");out.append((char)Integer.parseInt(text.substring(index,index+4),16));index+=4;break;default:throw new AssertionError("Invalid JSON escape");}}
      throw new AssertionError("Unclosed JSON string");
    }
  }
  public static void main(String[] args){
    test("single official placeholders capture signed life and resistance values",TradeSearchTest::signedValues);
    test("stat matching normalizes case and whitespace but requires literal full lines",TradeSearchTest::normalizedAndAnchored);
    test("only one-variable and pure two-endpoint ranges receive thresholds",TradeSearchTest::rangeAndPresence);
    test("local and global ambiguity remains an explicit catalogue choice",TradeSearchTest::localAmbiguity);
    test("source group IDs select kinds without inverse or fabricated matches",TradeSearchTest::kindsAndUnsupported);
    test("catalogue text aliases survive lookup without duplicating a matched ID",TradeSearchTest::catalogueAliases);
    test("the fast index preserves decimal, range, local and Unicode matches",TradeSearchTest::indexCannotDropAMatch);
    test("reviewed filters generate the official PoE2 query schema",TradeSearchTest::reviewedQuerySchema);
    test("rare names stay excluded while unique and relic identity is optional",TradeSearchTest::rarityAndName);
    test("budget and corruption constraints are emitted only when supplied",TradeSearchTest::budgetAndCorruption);
    test("Unicode and escaped text roundtrip through a fixed encoded official URL",TradeSearchTest::unicodeEscapingAndTransport);
    test("all supplied option and filter IDs must belong to their catalogue allowlist",TradeSearchTest::allowlists);
    test("numeric bounds reject NaN, infinities, inversions and negative budgets",TradeSearchTest::numericValidation);
    test("duplicates, filter limits, absent filters and missing league reject clearly",TradeSearchTest::duplicatesAndBounds);
    if(failed!=0)throw new AssertionError(failed+" trade search regressions failed; "+passed+" passed");
    System.out.println("PASS: all "+passed+" trade search regressions");
  }
}
