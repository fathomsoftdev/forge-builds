package com.forge.builds;
import java.net.URI;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
/** Explicit public-link routes. No arbitrary URL or local resource access. */
public final class BuildLinks {
  private static final Pattern SHARED_URL=Pattern.compile("(?:https?://|pob2://)[^\\s<>\"']+",Pattern.CASE_INSENSITIVE);
  private BuildLinks(){}
  /** Preserve codes/XML; shared prose must contain exactly one supported build URL. */
  public static String normalize(String input){
    if(input==null)throw new IllegalArgumentException("Paste a PoB link or build code first.");
    if(input.length()>BuildCodec.MAX_XML)throw new IllegalArgumentException("Build input is too large");
    String value=input.trim();
    if(value.startsWith("\uFEFF"))value=value.substring(1).trim();
    if(value.isEmpty())throw new IllegalArgumentException("Paste a PoB link or build code first.");
    // URLs inside notes or other XML fields are build data, not import targets.
    if(value.startsWith("<")&&!value.regionMatches(true,1,"https://",0,8)
        &&!value.regionMatches(true,1,"http://",0,7)&&!value.regionMatches(true,1,"pob2://",0,7))return value;
    Matcher urls=SHARED_URL.matcher(value);String selected=null;int count=0;
    IllegalArgumentException invalid=null;
    while(urls.find()){
      String candidate=urls.group();
      // A complete valid URL may legitimately end in punctuation in a character name.
      if(urls.start()!=0||urls.end()!=value.length())candidate=withoutDecoration(candidate);
      try{
        try{endpoint(candidate);}catch(IllegalArgumentException original){
          String cleaned=withoutDecoration(candidate);
          if(cleaned.equals(candidate))throw original;
          endpoint(cleaned);candidate=cleaned;
        }
        selected=candidate;
        if(++count>1)throw new IllegalArgumentException("More than one build link was found. Paste one link at a time.");
      }catch(IllegalArgumentException error){
        if(count>1)throw error;
        invalid=error;
      }
    }
    if(count==1)return selected;
    if(invalid!=null)throw invalid;
    return value;
  }
  private static String withoutDecoration(String value){
    int round=balance(value,'(',')'),square=balance(value,'[',']'),brace=balance(value,'{','}'),end=value.length();
    while(end>0){
      char last=value.charAt(end-1);
      if(last=='.'||last==','||last==';'||last=='!'||last==':')end--;
      else if(last==')'&&round<0){round++;end--;}
      else if(last==']'&&square<0){square++;end--;}
      else if(last=='}'&&brace<0){brace++;end--;}
      else break;
    }
    return value.substring(0,end);
  }
  private static int balance(String value,char open,char close){
    int count=0;for(int i=0;i<value.length();i++){if(value.charAt(i)==open)count++;else if(value.charAt(i)==close)count--;}return count;
  }
  public static String endpoint(String input){
    try{
      URI u=new URI(input.trim());
      if("pob2".equalsIgnoreCase(u.getScheme())&&(u.getUserInfo()!=null||u.getPort()!=-1))
        throw new IllegalArgumentException("Use a PoB share link without a username or port");
      if("pob2".equalsIgnoreCase(u.getScheme())&&"poeninja".equalsIgnoreCase(u.getHost())&&"/overview/code".equals(u.getPath())){
        java.util.HashMap<String,String> args=new java.util.HashMap<>();
        if(u.getRawQuery()==null)throw new IllegalArgumentException("This poe.ninja export link is missing its build details");
        for(String pair:u.getRawQuery().split("&")){String[] parts=pair.split("=",2);if(parts.length==2)args.put(parts[0],URLDecoder.decode(parts[1],"UTF-8"));}
        String account=args.get("account"),name=args.get("name"),overview=args.get("overview");
        if(account==null||name==null||overview==null||account.contains("/")||name.contains("/")||!overview.matches("[A-Za-z0-9_-]+"))throw new IllegalArgumentException("Invalid poe.ninja export link");
        return ninjaCode(account,name,overview);
      }
      if("pob2".equalsIgnoreCase(u.getScheme())&&"pobbin".equalsIgnoreCase(u.getHost()))return endpoint("https://pobb.in"+u.getRawPath());
      if(!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||u.getPort()!=-1)
        throw new IllegalArgumentException("Use an HTTPS PoB share link");
      String host=u.getHost();if(host==null)throw new IllegalArgumentException("Invalid build link");
      String path=u.getRawPath();
      if(host.equalsIgnoreCase("pobb.in")){
        String id=path.replaceFirst("^/","").replaceFirst("/raw/?$","").replaceFirst("/$","");
        checkId(id);return "https://pobb.in/"+id+"/raw";
      }
      if(host.equalsIgnoreCase("pastebin.com")){
        String id=path.replaceFirst("^/(raw/)?","").replaceFirst("/$","");
        checkId(id);return "https://pastebin.com/raw/"+id;
      }
      if(host.equalsIgnoreCase("pob.awx.at")&&path.startsWith("/b/")){
        String id=path.substring(3);checkId(id);return "https://pob.awx.at/api/raw/"+id;
      }
      if(host.equalsIgnoreCase("poe.ninja")||host.equalsIgnoreCase("poe2.ninja")){
        String[] p=path.split("/");
        String prefix=path.startsWith("/poe2/pob/")?"/poe2/pob/":path.startsWith("/pob/")?"/pob/":null;
        if(prefix!=null){String id=path.substring(prefix.length());if(id.startsWith("raw/"))id=id.substring(4);checkId(id);return "https://poe.ninja/poe2/pob/raw/"+id;}
        String account=null,character=null;
        if(p.length>=6&&p[1].equals("poe2")&&p[2].equals("profile")&&p[4].equals("character")){account=p[3];character=p[5];}
        if(p.length>=7&&p[1].equals("poe2")&&p[2].equals("builds")&&p[4].equals("character")){account=p[5];character=p[6];}
        if(account!=null&&character!=null){
          if(p[2].equals("builds")){
            String slug=p[3],overview=slug.equals("forbiddenrites")?"forbidden-rites":slug.equals("runesofaldur")?"runes-of-aldur":slug.equals("standard")?"standard":null;
            if(overview!=null)return ninjaCode(URLDecoder.decode(account,"UTF-8"),URLDecoder.decode(character,"UTF-8"),overview);
          }
          return "https://poe.ninja"+path+(u.getRawQuery()==null?"":"?"+u.getRawQuery());
        }
      }
      if(host.equalsIgnoreCase("maxroll.gg")&&path.startsWith("/poe2/pob/")){String id=path.substring(10);checkId(id);return "https://maxroll.gg/poe2/api/pob/"+id;}
      if(host.equalsIgnoreCase("poe2db.tw")&&path.startsWith("/pob/")){String id=path.substring(5).replaceFirst("/raw$","");checkId(id);return "https://poe2db.tw/pob/"+id+"/raw";}
      throw new IllegalArgumentException("Supported links: pobb.in, Pastebin, PoB Web and poe.ninja PoE2 characters");
    }catch(IllegalArgumentException ex){throw ex;}catch(Exception ex){throw new IllegalArgumentException("Invalid build link",ex);}
  }
  private static String ninjaCode(String account,String name,String overview)throws Exception{return "https://poe.ninja/poe2/pob/raw/overview/code?account="+java.net.URLEncoder.encode(account,"UTF-8")+"&name="+java.net.URLEncoder.encode(name,"UTF-8")+"&overview="+java.net.URLEncoder.encode(overview,"UTF-8");}
  private static void checkId(String id){if(!id.matches("[A-Za-z0-9_-]{1,160}"))throw new IllegalArgumentException("Invalid share-link ID");}
}
