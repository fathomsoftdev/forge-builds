package com.forge.builds;
import java.net.URI;
import java.net.URLEncoder;

/** Same exact-name file-title contract as the pinned PoB Web item resolver. */
public final class ItemArtSource {
  private ItemArtSource(){}
  public static String title(String name,String redirect){
    if(name==null||name.trim().isEmpty()||name.length()>256||name.matches("(?s).*[\\p{Cntrl}|].*"))throw new IllegalArgumentException("Invalid item art identity");
    return "File:"+(redirect==null||redirect.isEmpty()?name+" inventory icon":redirect)+".png";
  }
  public static String query(String title)throws Exception{return "https://www.poe2wiki.net/w/api.php?action=query&prop=imageinfo&iiprop=url&format=json&titles="+URLEncoder.encode(title,"UTF-8");}
  public static boolean allowed(String value,boolean image){
    try{URI uri=new URI(value);return "https".equals(uri.getScheme())&&"www.poe2wiki.net".equals(uri.getHost())&&uri.getUserInfo()==null&&uri.getPort()==-1&&uri.getFragment()==null&&(image?uri.getPath().startsWith("/images/"):uri.getPath().equals("/w/api.php"));}catch(Exception error){return false;}
  }
}
