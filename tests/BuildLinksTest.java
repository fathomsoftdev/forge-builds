package com.forge.builds;
public final class BuildLinksTest {
  static void same(String a,String b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
  public static void main(String[] args){
    same(BuildLinks.endpoint("https://pobb.in/abc_123?x=1"),"https://pobb.in/abc_123/raw");
    same(BuildLinks.endpoint("https://pobb.in/abc_123/raw"),"https://pobb.in/abc_123/raw");
    same(BuildLinks.endpoint("https://pastebin.com/aBC12"),"https://pastebin.com/raw/aBC12");
    same(BuildLinks.endpoint("https://poe.ninja/poe2/builds/forbiddenrites/character/account-1234/character"),"https://poe.ninja/poe2/pob/raw/overview/code?account=account-1234&name=character&overview=forbidden-rites");
    same(BuildLinks.endpoint("https://poe.ninja/poe2/builds/forbiddenrites/character/a-1234/%EB%AF%B8"),"https://poe.ninja/poe2/pob/raw/overview/code?account=a-1234&name=%EB%AF%B8&overview=forbidden-rites");
    same(BuildLinks.endpoint("pob2://poeninja/overview/code?account=a-1234&name=build&overview=forbidden-rites"),"https://poe.ninja/poe2/pob/raw/overview/code?account=a-1234&name=build&overview=forbidden-rites");
    for(String value:new String[]{"file:///private/data","http://pobb.in/a","https://pobb.in.evil.example/a","https://user@pobb.in/a","https://pobb.in:8443/a","https://pobb.in/a/b"}){
      try{BuildLinks.endpoint(value);throw new AssertionError("Unsafe URL accepted: "+value);}catch(IllegalArgumentException expected){}
    }
    System.out.println("PASS: PoB and ninja link routing, unsafe schemes/hosts/credentials/ports rejected");
  }
}
