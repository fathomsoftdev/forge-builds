package com.forge.builds;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Builds reviewed official PoE2 trade links without contacting trade services. */
public final class TradeSearch {
  private static final String NUMBER="([+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+))";
  private static final char[] HEX="0123456789ABCDEF".toCharArray();
  private TradeSearch(){}
  public static final class Stat {
    public final String id,text,kind;
    public Stat(String id,String text,String kind){this.id=id;this.text=text;this.kind=kind;}
  }
  public static final class Match {
    public final Stat stat;public final Double value;
    public Match(Stat stat,Double value){this.stat=stat;this.value=value;}
  }
  public static final class Filter {
    public final String id;public final Double min,max;
    public Filter(String id,Double min,Double max){this.id=id;this.min=min;this.max=max;}
  }
  public static final class Request {
    public String league="",name="",baseName="",rarity="",category="",status="available",priceCurrency="",corrupted="";
    public boolean matchName,matchBase=true;public Double maxPrice;
    public List<Filter> filters=new ArrayList<>();
    public Set<String> allowedStats=new HashSet<>(),allowedStatuses=new HashSet<>(),allowedCategories=new HashSet<>(),allowedCurrencies=new HashSet<>();
  }
  public static List<Match> match(String line,String kind,List<Stat> stats){
    List<Match> result=new ArrayList<>();String input=normalized(line),group=normalized(kind);
    if(input.isEmpty()||!knownKind(group)||stats==null)return result;
    Set<String> seen=new HashSet<>();
    for(Stat stat:stats){
      if(stat==null||stat.id==null||stat.id.isEmpty()||seen.contains(stat.id)||!group.equals(normalized(stat.kind)))continue;
      String template=normalized(stat.text);if(template.isEmpty())continue;
      boolean local=template.endsWith(" (local)");if(local)template=template.substring(0,template.length()-8);
      StringBuilder pattern=new StringBuilder();List<String> literals=new ArrayList<>();int start=0,count=0;
      for(int i=0;i<template.length();i++)if(template.charAt(i)=='#'){
        int end=i;if(end>start&&(template.charAt(end-1)=='+'||template.charAt(end-1)=='-'))end--;
        String literal=template.substring(start,end);literals.add(literal);pattern.append(Pattern.quote(literal)).append(NUMBER);start=i+1;count++;
      }
      pattern.append(Pattern.quote(template.substring(start)));if(local)pattern.append("(?: \\(local\\))?");
      Matcher matcher=Pattern.compile(pattern.toString()).matcher(input);if(!matcher.matches())continue;
      Double value=null;
      if(count==1)value=number(matcher.group(1));
      else if(count==2&&literals.get(1).equals(" to ")){
        Double low=number(matcher.group(1)),high=number(matcher.group(2));
        if(low!=null&&high!=null)value=BigDecimal.valueOf(low).add(BigDecimal.valueOf(high)).divide(BigDecimal.valueOf(2)).doubleValue();
      }
      result.add(new Match(stat,value));seen.add(stat.id);
    }
    return result;
  }
  private static boolean knownKind(String kind){
    switch(kind){case "explicit":case "implicit":case "enchant":case "rune":case "fractured":case "desecrated":case "crafted":return true;default:return false;}
  }
  static String normalized(String value){
    if(value==null)return "";
    StringBuilder result=new StringBuilder();boolean space=false;
    for(int i=0;i<value.length();i++){
      char c=value.charAt(i);if(Character.isWhitespace(c)||Character.isSpaceChar(c)){if(result.length()>0)space=true;}
      else{if(space)result.append(' ');result.append(c);space=false;}
    }
    return result.toString().toLowerCase(Locale.ROOT);
  }
  static String signature(String value){return normalized(value).replaceAll("\\s*\\(local\\)\\s*$","").replaceAll("[+\\-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)|\\+?#","#");}
  private static Double number(String value){
    try{double number=Double.parseDouble(value);return Double.isNaN(number)||Double.isInfinite(number)?null:number;}catch(NumberFormatException error){return null;}
  }
  public static String query(Request request){
    if(request==null)throw new IllegalArgumentException("Choose an item to search for.");
    if(request.league==null||request.league.trim().isEmpty())throw new IllegalArgumentException("Choose a trade league.");
    allowed(request.status,request.allowedStatuses,"trade status");
    if(present(request.category))allowed(request.category,request.allowedCategories,"item category");
    if(present(request.priceCurrency))allowed(request.priceCurrency,request.allowedCurrencies,"price currency");
    String rarity=rarity(request.rarity);
    if(present(request.corrupted)&&!request.corrupted.equals("true")&&!request.corrupted.equals("false"))throw new IllegalArgumentException("Choose any, corrupted or not corrupted.");
    finite(request.maxPrice,"Maximum price");
    if(request.maxPrice!=null){
      if(request.maxPrice<0)throw new IllegalArgumentException("Maximum price cannot be negative.");
      allowed(request.priceCurrency,request.allowedCurrencies,"price currency");
    }
    if(request.filters==null)throw new IllegalArgumentException("Selected trade filters are missing.");
    if(request.filters.size()>32)throw new IllegalArgumentException("Choose no more than 32 stat filters.");
    Set<String> selected=new HashSet<>();
    for(Filter filter:request.filters){
      if(filter==null)throw new IllegalArgumentException("A selected stat filter is missing.");
      allowed(filter.id,request.allowedStats,"stat filter");
      if(!selected.add(filter.id))throw new IllegalArgumentException("Duplicate selected stat filter: "+filter.id+". Select each stat once.");
      finite(filter.min,"Stat minimum");finite(filter.max,"Stat maximum");
      if(filter.min!=null&&filter.max!=null&&filter.min>filter.max)throw new IllegalArgumentException("A stat minimum cannot be above its maximum.");
    }
    StringBuilder out=new StringBuilder("{\"query\":{\"status\":{\"option\":").append(quoted(request.status)).append('}');
    if(request.matchName&&(rarity.equals("unique")||rarity.equals("uniquefoil"))&&present(request.name))out.append(",\"name\":").append(quoted(request.name));
    if(request.matchBase&&present(request.baseName))out.append(",\"type\":").append(quoted(request.baseName));
    out.append(",\"stats\":[{\"type\":\"and\",\"filters\":[");
    for(int i=0;i<request.filters.size();i++){
      Filter filter=request.filters.get(i);if(i>0)out.append(',');
      out.append("{\"id\":").append(quoted(filter.id)).append(",\"value\":{");
      if(filter.min!=null)out.append("\"min\":").append(decimal(filter.min));
      if(filter.max!=null){if(filter.min!=null)out.append(',');out.append("\"max\":").append(decimal(filter.max));}
      out.append("},\"disabled\":false}");
    }
    out.append("]}],\"filters\":{\"type_filters\":{\"filters\":{");
    if(present(request.category))out.append("\"category\":{\"option\":").append(quoted(request.category)).append("},");
    out.append("\"rarity\":{\"option\":").append(quoted(rarity)).append("}}}");
    if(present(request.corrupted))out.append(",\"misc_filters\":{\"filters\":{\"corrupted\":{\"option\":").append(quoted(request.corrupted)).append("}}}");
    if(request.maxPrice!=null)out.append(",\"trade_filters\":{\"filters\":{\"price\":{\"option\":").append(quoted(request.priceCurrency)).append(",\"max\":").append(decimal(request.maxPrice)).append("}}}");
    return out.append("}},\"sort\":{\"price\":\"asc\"},\"engine\":\"new\"}").toString();
  }
  private static String rarity(String value){
    switch(value==null?"":value.trim().toUpperCase(Locale.ROOT)){
      case "NORMAL":return "normal";case "MAGIC":return "magic";case "RARE":return "rare";case "UNIQUE":return "unique";case "RELIC":return "uniquefoil";
      default:throw new IllegalArgumentException("This item has an unsupported trade rarity.");
    }
  }
  private static boolean present(String value){return value!=null&&!value.isEmpty();}
  private static void allowed(String value,Set<String> choices,String label){
    if(!present(value)||choices==null||!choices.contains(value))throw new IllegalArgumentException("Choose a known "+label+" from the official catalogue.");
  }
  private static void finite(Double value,String label){
    if(value!=null&&(Double.isNaN(value)||Double.isInfinite(value)))throw new IllegalArgumentException(label+" must be a finite number.");
  }
  private static String decimal(double value){return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();}
  private static String quoted(String value){
    StringBuilder out=new StringBuilder("\"");
    for(int i=0;i<value.length();i++){
      char c=value.charAt(i);
      switch(c){
        case '"':out.append("\\\"");break;case '\\':out.append("\\\\");break;case '\b':out.append("\\b");break;case '\f':out.append("\\f");break;case '\n':out.append("\\n");break;case '\r':out.append("\\r");break;case '\t':out.append("\\t");break;
        default:if(c<32||Character.isSurrogate(c)){out.append("\\u");for(int shift=12;shift>=0;shift-=4)out.append(HEX[(c>>shift)&15]);}else out.append(c);
      }
    }
    return out.append('"').toString();
  }
  public static String url(Request request){
    String payload=query(request);
    return "https://www.pathofexile.com/trade2/search/poe2/"+encoded(request.league)+"?q="+encoded(payload);
  }
  private static String encoded(String value){
    StringBuilder out=new StringBuilder();
    for(byte octet:value.getBytes(StandardCharsets.UTF_8)){
      int c=octet&255;
      if(c>='a'&&c<='z'||c>='A'&&c<='Z'||c>='0'&&c<='9'||c=='-'||c=='_'||c=='.'||c=='~')out.append((char)c);
      else out.append('%').append(HEX[c>>4]).append(HEX[c&15]);
    }
    return out.toString();
  }
}
