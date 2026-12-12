package com.forge.builds;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Real PoB items + current official catalogue -> production query/URL builder. */
public final class TradeCatalogFixtureTest {
  private static String decode(String value){return new String(Base64.getDecoder().decode(value),StandardCharsets.UTF_8);}
  private static String encode(String value){return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));}
  private static final class Item {
    final TradeSearch.Request request=new TradeSearch.Request();final ArrayList<String[]> mods=new ArrayList<>();
  }
  public static void main(String[] args)throws Exception{
    List<TradeSearch.Stat> stats=new ArrayList<>();Set<String> ids=new HashSet<>(),statuses=new HashSet<>(),categories=new HashSet<>(),currencies=new HashSet<>(),bases=new HashSet<>(),uniques=new HashSet<>();ArrayList<Item> items=new ArrayList<>();String league="";
    for(String record:Files.readAllLines(Paths.get("build/trade-fixtures.tsv"),StandardCharsets.UTF_8)){
      String[] fields=record.split("\t",-1);switch(fields[0]){
        case "S":String id=decode(fields[1]);stats.add(new TradeSearch.Stat(id,decode(fields[2]),decode(fields[3])));ids.add(id);break;
        case "T":statuses.add(decode(fields[1]));break;case "C":categories.add(decode(fields[1]));break;case "P":currencies.add(decode(fields[1]));break;case "B":bases.add(decode(fields[1]));break;case "U":uniques.add(decode(fields[1]));break;case "L":if(league.isEmpty())league=decode(fields[1]);break;
        case "I":Item item=new Item();item.request.name=decode(fields[1]);item.request.baseName=decode(fields[2]);item.request.rarity=decode(fields[3]);item.request.category=decode(fields[4]);items.add(item);break;
        case "M":items.get(Integer.parseInt(fields[1])).mods.add(new String[]{decode(fields[2]),decode(fields[3]),decode(fields[4]),fields[5]});break;
        default:throw new AssertionError("Unknown fixture record");
      }
    }
    StringBuilder queries=new StringBuilder();int matched=0,ambiguous=0,unmatched=0;
    for(Item item:items){
      TradeSearch.Request request=item.request;request.league=league;request.allowedStats=ids;request.allowedCategories=categories;request.allowedCurrencies=currencies;request.allowedStatuses=statuses;request.matchName=uniques.contains(request.name);request.matchBase=bases.contains(request.baseName);if(!categories.contains(request.category))request.category="";
      Set<String> selected=new HashSet<>();boolean unique=request.rarity.equals("UNIQUE")||request.rarity.equals("RELIC");
      for(String[] mod:item.mods){
        List<TradeSearch.Match> matches=TradeSearch.match(mod[0],mod[1],stats);
        if(matches.isEmpty())unmatched++;else if(matches.size()>1)ambiguous++;else{matched++;TradeSearch.Match match=matches.get(0);if(!unique&&mod[2].equals("explicit")&&mod[3].equals("false")&&selected.add(match.stat.id))request.filters.add(new TradeSearch.Filter(match.stat.id,match.value,null));}
      }
      if(request.rarity.equals("RARE")&&request.filters.isEmpty())throw new AssertionError("The real rare item produced no usable default modifier filters: "+request.name);
      queries.append(encode(request.name)).append('\t').append(encode(TradeSearch.query(request))).append('\t').append(encode(TradeSearch.url(request))).append('\n');
    }
    Files.write(Paths.get("build/trade-queries.tsv"),queries.toString().getBytes(StandardCharsets.UTF_8));
    System.out.println("PASS: current official catalogue and "+items.size()+" real PoB item queries; "+matched+" unambiguous / "+ambiguous+" choice / "+unmatched+" unmatched modifier rows");
  }
}
