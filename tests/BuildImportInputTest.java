package com.forge.builds;

/** Shared prose must identify one build without mistaking XML notes for links. */
public final class BuildImportInputTest {
  private static final String XML="<PathOfBuilding2><Build targetVersion=\"0_1\"/><Notes>https://pobb.in/a https://pobb.in/b</Notes><Future keep=\"yes\"/></PathOfBuilding2>";
  private static int passed,failed;
  private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
  private static void same(String actual,String expected){check(expected.equals(actual),"Expected "+expected+", got "+actual);}
  private static void test(String name,Runnable body){
    try{body.run();passed++;System.out.println("PASS: "+name);}
    catch(Throwable error){failed++;System.err.println("FAIL: "+name+": "+error);}
  }
  private static void rejects(String input,String explanation){
    try{BuildLinks.normalize(input);}catch(IllegalArgumentException expected){
      check(expected.getMessage()!=null&&!expected.getMessage().isEmpty(),"Rejected input has an actionable message");return;
    }
    throw new AssertionError(explanation);
  }
  private static void sharedText(){
    same(BuildLinks.normalize("My build\nhttps://pobb.in/abc_123\nLevel 90"),"https://pobb.in/abc_123");
    same(BuildLinks.normalize("Build: [PoB](https://pobb.in/abc_123)."),"https://pobb.in/abc_123");
    same(BuildLinks.normalize("Try <https://pastebin.com/aBC12>, thanks"),"https://pastebin.com/aBC12");
    same(BuildLinks.normalize("Character (https://poe.ninja/poe2/profile/account/character/name)."),"https://poe.ninja/poe2/profile/account/character/name");
    same(BuildLinks.normalize("<https://pobb.in/abc_123>"),"https://pobb.in/abc_123");
    same(BuildLinks.normalize("Guide https://example.org/guide; build https://pobb.in/abc_123"),"https://pobb.in/abc_123");
  }
  private static void existingRoutesAndCase(){
    for(String link:new String[]{"https://pobb.in/abc_123?source=share","https://pastebin.com/aBC12","https://pob.awx.at/b/a_12","https://poe.ninja/poe2/pob/a_12","https://poe2.ninja/pob/a_12","https://maxroll.gg/poe2/pob/a_12","https://poe2db.tw/pob/a_12","pob2://pobbin/a_12","pob2://poeninja/overview/code?account=a-1234&name=build&overview=standard"}){
      same(BuildLinks.normalize("My build: "+link),link);
    }
    same(BuildLinks.normalize("  HTTPS://POBB.IN/abc_123  "),"HTTPS://POBB.IN/abc_123");
    same(BuildLinks.endpoint(BuildLinks.normalize("Shared HTTPS://POBB.IN/abc_123")),"https://pobb.in/abc_123/raw");
    same(BuildLinks.normalize("https://poe.ninja/poe2/profile/account/character/name."),"https://poe.ninja/poe2/profile/account/character/name.");
    same(BuildLinks.normalize("Build https://poe.ninja/poe2/profile/account/character/name%2E"),"https://poe.ninja/poe2/profile/account/character/name%2E");
  }
  private static void ambiguousLinks(){
    rejects("Choose https://pobb.in/first or https://pastebin.com/second","Multiple supported links need an explicit choice");
    rejects("https://pobb.in/same\nhttps://pobb.in/same","Repeated links are still multiple supplied links");
    rejects("Build https://pobb.in/first and pob2://pobbin/second","Deep links also count toward ambiguity");
  }
  private static void invalidAndEmptyInputs(){
    rejects(null,"Missing clipboard text has a meaningful error");rejects(" \n\t ","Blank input has a meaningful error");
    for(String input:new String[]{"http://pobb.in/id","https://example.org/build","Build: https://pobb.in.evil.example/id","https://user@pobb.in/id","https://pobb.in:8443/id","https://pobb.in/id/extra"}){
      rejects(input,"Unsupported or invalid URL must not be treated as a build code: "+input);
    }
    rejects("pob2://user@pobbin/id","Credentials on a custom link cannot bypass route validation");
    rejects("pob2://pobbin:8443/id","Ports on a custom link cannot bypass route validation");
    rejects("pob2://poeninja/overview/code","Missing export parameters have a meaningful error");
  }
  private static void rawInputRoundtrip(){
    try{
      same(BuildLinks.normalize("  "+XML+"\n"),XML);
      same(BuildImporter.load("  "+XML+"\n"),XML);
      same(BuildImporter.load("\uFEFF"+XML),XML);
      String code=BuildCodec.encode(XML),wrapped="  \n"+code.substring(0,code.length()/2)+"\n"+code.substring(code.length()/2)+"\n ";
      same(BuildImporter.load(wrapped),XML);
      check(BuildLinks.normalize(wrapped).contains("\n"),"Normalization leaves valid code line wraps intact for bounded decoding");
    }catch(Exception error){throw new AssertionError(error);}
  }
  private static void failedCodeAndXml(){
    for(String input:new String[]{"not a copied build","<html>not a build</html>","<!DOCTYPE PathOfBuilding><PathOfBuilding><Build/></PathOfBuilding>","<PathOfBuilding><Build targetVersion=\"3_0\"/></PathOfBuilding>"}){
      try{BuildImporter.load(input);throw new AssertionError("Invalid code/XML accepted");}
      catch(IllegalArgumentException expected){check(expected.getMessage()!=null&&!expected.getMessage().isEmpty(),"Import error explains the failed input");}
      catch(Exception unexpected){throw new AssertionError(unexpected);}
    }
    try{BuildImporter.load(null);throw new AssertionError("Missing text accepted");}
    catch(IllegalArgumentException expected){check(!expected.getMessage().isEmpty(),"Missing input explains how to continue");}
    catch(Exception unexpected){throw new AssertionError(unexpected);}
  }
  public static void main(String[] args){
    test("shared prose and Markdown yield exactly one supported build link",BuildImportInputTest::sharedText);
    test("existing hosts, deep links and uppercase HTTPS stay supported",BuildImportInputTest::existingRoutesAndCase);
    test("multiple supported links never silently select one",BuildImportInputTest::ambiguousLinks);
    test("missing input and unsafe or unsupported links report errors",BuildImportInputTest::invalidAndEmptyInputs);
    test("raw XML, BOM files and wrapped codes preserve full build data",BuildImportInputTest::rawInputRoundtrip);
    test("failed code/XML decoding and missing text remain meaningful",BuildImportInputTest::failedCodeAndXml);
    if(failed!=0)throw new AssertionError(failed+" import input regressions failed; "+passed+" passed");
    System.out.println("PASS: all "+passed+" import input regressions");
  }
}
