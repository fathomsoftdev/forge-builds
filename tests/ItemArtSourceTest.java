package com.forge.builds;
public final class ItemArtSourceTest {
  public static void main(String[] args)throws Exception{
    String exact=ItemArtSource.title("Gold Ring","");if(!exact.equals("File:Gold Ring inventory icon.png"))throw new AssertionError("Exact base identity changed");
    if(!ItemArtSource.title("Bound Cuffs","Rope Cuffs inventory icon").equals("File:Rope Cuffs inventory icon.png"))throw new AssertionError("Pinned redirect received a second suffix");
    if(!ItemArtSource.query(exact).contains("File%3AGold+Ring+inventory+icon.png"))throw new AssertionError("File identity was not encoded");
    if(!ItemArtSource.allowed(ItemArtSource.query(exact),false)||!ItemArtSource.allowed("https://www.poe2wiki.net/images/a/a1/Gold_Ring_inventory_icon.png",true))throw new AssertionError("Source routes rejected");
    for(String url:new String[]{"http://www.poe2wiki.net/images/x.png","https://evil.example/images/x.png","https://www.poe2wiki.net.evil.example/images/x.png","https://user@www.poe2wiki.net/images/x.png","https://www.poe2wiki.net:443/images/x.png","file:///images/x.png","https://www.poe2wiki.net/w/api.php"})if(ItemArtSource.allowed(url,true))throw new AssertionError("Unsupported image route: "+url);
    try{ItemArtSource.title("Gold Ring|Other File","");throw new AssertionError("Batch delimiter accepted");}catch(IllegalArgumentException expected){}
    System.out.println("PASS: exact item-art titles, pinned redirects, bounded source routes and unsafe redirects");
  }
}
