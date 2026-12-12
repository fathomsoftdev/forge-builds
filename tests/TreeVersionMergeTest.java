package com.forge.builds;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/** 1.0 preview: tree-version detection, and PoB's convert-to-new-set merged through the native XML path. */
public final class TreeVersionMergeTest {
  private static String read(String path)throws Exception{return new String(Files.readAllBytes(Paths.get(path)),StandardCharsets.UTF_8);}
  private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
  public static void main(String[] args)throws Exception{
    String two="<PathOfBuilding2><Build/><Tree activeSpec=\"2\"><Spec treeVersion=\"0_5\"/><Spec treeVersion=\"1_0\"/></Tree></PathOfBuilding2>";
    check(BuildDocument.treeVersion(two,"x").equals("1_0"),"active spec version");
    check(BuildDocument.treeVersion(two.replace("activeSpec=\"2\"","activeSpec=\"1\""),"x").equals("0_5"),"first spec version");
    check(BuildDocument.treeVersion("<PathOfBuilding2><Build/></PathOfBuilding2>","0_5").equals("0_5"),"missing tree falls back");
    check(BuildDocument.treeVersion(two.replace("activeSpec=\"2\"","activeSpec=\"9\""),"x").equals("1_0"),"out-of-range active spec is clamped");
    if(args.length<4){System.out.println("PASS: tree version detection");return;}
    String original=read(args[0]),before=read(args[1]),after=read(args[2]);
    String xml=BuildDocument.mergePreserved(original,before);
    check(BuildDocument.treeVersion(xml,"").equals("0_5"),"reference starts on 0.5");
    String merged=BuildDocument.mergeChanges(xml,before,after,"forge",0,0,false);
    check(BuildCodec.parse(merged).getElementsByTagName("Spec").getLength()==2,"converted build keeps both tree sets");
    check(BuildDocument.treeVersion(merged,"").equals("1_0"),"converted tree set is active");
    Files.write(Paths.get(args[3]),merged.getBytes(StandardCharsets.UTF_8));
    System.out.println("PASS: tree version detection and native merge of a PoB tree conversion");
  }
}
