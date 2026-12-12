package com.forge.builds;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.Deflater;
import java.io.ByteArrayOutputStream;
public final class BuildCodecTest {
  private static final String XML="<PathOfBuilding><Build level=\"80\" className=\"Ranger\" targetVersion=\"0_5\"/><Notes>keep my notes &amp; symbols</Notes><CustomFuture keep=\"yes\"/></PathOfBuilding>";
  static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  static void refused(String value){try{BuildCodec.decode(value);throw new AssertionError("Unsafe input accepted");}catch(IllegalArgumentException expected){}}
  public static void main(String[] args)throws Exception{
    check(BuildCodec.decode(XML).equals(XML),"Raw PoB XML must be preserved intact");
    String current=XML.replace("PathOfBuilding>","PathOfBuilding2>");
    check(BuildCodec.decode(current).equals(current),"Current PoB2 root format must import");
    String code=BuildCodec.encode(XML);
    check(!code.isEmpty(),"Export produces a compressed PoB code");
    check(BuildCodec.decode(code).equals(XML),"Code export/reimport preserves full XML including notes and unknown sections");
    check(BuildCodec.decode(" \n"+code+"\n ").equals(XML),"Pasted whitespace is accepted");
    refused("nonsense"); refused("<html>not a build</html>");
    refused("<!DOCTYPE PathOfBuilding [<!ENTITY x SYSTEM 'file:///private'>]><PathOfBuilding><Notes>&x;</Notes></PathOfBuilding>");
    refused("<PathOfBuilding><Build targetVersion=\"3_0\"/></PathOfBuilding>");
    System.out.println("PASS: XML, compressed codes, lossless roundtrip, whitespace, malformed data, external entities and PoE1 rejection");
  }
}
