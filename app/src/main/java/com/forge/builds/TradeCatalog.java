package com.forge.builds;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Source-checked official metadata; parsed off the UI thread on first use. */
final class TradeCatalog {
  static final class Option {
    final String id,label;Option(String id,String label){this.id=id;this.label=label;}
    @Override public String toString(){return label;}
  }
  final ArrayList<Option> leagues=new ArrayList<>(),statuses=new ArrayList<>(),currencies=new ArrayList<>();
  final ArrayList<TradeSearch.Stat> stats=new ArrayList<>();
  final Set<String> allowedStats=new HashSet<>(),allowedCategories=new HashSet<>(),allowedStatuses=new HashSet<>(),allowedCurrencies=new HashSet<>();
  private final Set<String> bases=new HashSet<>(),uniqueNames=new HashSet<>();
  private final LinkedHashMap<String,String> categoryLabels=new LinkedHashMap<>();
  private final LinkedHashMap<String,ArrayList<TradeSearch.Stat>> matchingIndex=new LinkedHashMap<>();
  TradeCatalog(Context context)throws Exception{
    JSONArray leagueRows=read(context,"leagues").getJSONArray("result");
    for(int i=0;i<leagueRows.length();i++){JSONObject row=leagueRows.getJSONObject(i);if(row.optString("realm").equals("poe2"))leagues.add(new Option(row.getString("id"),row.optString("text",row.getString("id"))));}
    JSONArray statGroups=read(context,"stats").getJSONArray("result");
    for(int i=0;i<statGroups.length();i++){JSONObject group=statGroups.getJSONObject(i);String kind=group.getString("id");JSONArray entries=group.getJSONArray("entries");for(int n=0;n<entries.length();n++){JSONObject row=entries.getJSONObject(n);String id=row.getString("id");if(!id.startsWith(kind+"."))throw new IllegalArgumentException("Trade catalogue source mismatch");stats.add(new TradeSearch.Stat(id,row.getString("text"),kind));allowedStats.add(id);}}
    JSONArray itemGroups=read(context,"items").getJSONArray("result");
    for(int i=0;i<itemGroups.length();i++){JSONArray entries=itemGroups.getJSONObject(i).getJSONArray("entries");for(int n=0;n<entries.length();n++){JSONObject row=entries.getJSONObject(n);bases.add(row.getString("type"));JSONObject flags=row.optJSONObject("flags");if(!row.optString("name").isEmpty()&&flags!=null&&flags.optBoolean("unique"))uniqueNames.add(row.getString("name"));}}
    JSONArray groups=read(context,"filters").getJSONArray("result");
    for(int i=0;i<groups.length();i++){JSONObject group=groups.getJSONObject(i);JSONArray filters=group.getJSONArray("filters");for(int n=0;n<filters.length();n++){JSONObject filter=filters.getJSONObject(n);String id=filter.getString("id");JSONObject option=filter.optJSONObject("option");JSONArray choices=option==null?null:option.optJSONArray("options");if(choices==null)continue;for(int k=0;k<choices.length();k++){JSONObject choice=choices.getJSONObject(k);if(choice.isNull("id"))continue;String value=choice.getString("id"),label=choice.getString("text");if(id.equals("status")&&group.getString("id").equals("status_filters")){statuses.add(new Option(value,label));allowedStatuses.add(value);}else if(id.equals("category")){categoryLabels.put(value,label);allowedCategories.add(value);}else if(id.equals("price")&&group.getString("id").equals("trade_filters")){currencies.add(new Option(value,label));allowedCurrencies.add(value);}}}}
    if(leagues.isEmpty()||stats.isEmpty()||statuses.isEmpty()||currencies.isEmpty())throw new IllegalArgumentException("Official trade metadata is incomplete");
    for(TradeSearch.Stat stat:stats){String key=stat.kind+":"+signature(stat.text);ArrayList<TradeSearch.Stat> entries=matchingIndex.get(key);if(entries==null){entries=new ArrayList<>();matchingIndex.put(key,entries);}entries.add(stat);}
  }
  private JSONObject read(Context context,String name)throws Exception{
    try(InputStream in=context.getAssets().open("data/trade/"+name+".json");ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
      byte[] buffer=new byte[8192];int count;while((count=in.read(buffer))!=-1){if(bytes.size()+count>2*1024*1024)throw new IllegalArgumentException("Trade catalogue is too large");bytes.write(buffer,0,count);}return new JSONObject(bytes.toString("UTF-8"));
    }
  }
  boolean knownBase(String base){return bases.contains(base);}
  boolean knownUnique(String name){return uniqueNames.contains(name);}
  String category(JSONObject item){
    String preferred=item.optString("category");String type=normalize(item.optString("itemType"));
    // Refine an older broad helper category only with its actual child. Staff
    // subtypes must keep the helper's proven Quarterstaff/Staff distinction.
    for(String id:categoryLabels.keySet())if(normalize(categoryLabels.get(id)).equals(type)&&(!allowedCategories.contains(preferred)||id.startsWith(preferred+".")))return id;
    return allowedCategories.contains(preferred)?preferred:"";
  }
  private static String normalize(String value){return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
  String inferLeague(String source){
    try{
      URI uri=new URI(source);String slug="";String[] path=uri.getPath()==null?new String[0]:uri.getPath().split("/");
      for(int i=0;i<path.length-1;i++)if(path[i].equals("builds"))slug=path[i+1];
      if(uri.getRawQuery()!=null)for(String pair:uri.getRawQuery().split("&")){String[] bits=pair.split("=",2);if(bits.length==2&&(bits[0].equals("overview")||bits[0].equals("league")))slug=URLDecoder.decode(bits[1],"UTF-8");}
      for(Option league:leagues)if(!slug.isEmpty()&&normalize(league.id).equals(normalize(slug)))return league.id;
    }catch(Exception ignored){}
    return "";
  }
  void allow(TradeSearch.Request request){request.allowedStats=allowedStats;request.allowedCategories=allowedCategories;request.allowedStatuses=allowedStatuses;request.allowedCurrencies=allowedCurrencies;}
  private static String signature(String value){return TradeSearch.signature(value);}
  List<TradeSearch.Match> matches(JSONObject modifier){List<TradeSearch.Stat> candidates=matchingIndex.get(modifier.optString("kind")+":"+signature(modifier.optString("line")));return TradeSearch.match(modifier.optString("line"),modifier.optString("kind"),candidates==null?java.util.Collections.emptyList():candidates);}
}
