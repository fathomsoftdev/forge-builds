package com.forge.builds;
import org.w3c.dom.Element;
public class BuildDocumentTest {
  static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
  public static void main(String[] args){
    try {
      String real=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("tests/fixtures/reference.xml")),java.nio.charset.StandardCharsets.UTF_8);
      String realEdited=BuildDocument.setGem(real,1,1,"level","19");
      check(((Element)BuildDocument.group(BuildCodec.parse(realEdited),1).getElementsByTagName("Gem").item(0)).getAttribute("level").equals("19"),"Edit a gem in actual exported PoB XML");
      realEdited=BuildDocument.setGem(realEdited,1,1,"quality","10");
      Element firstGem=(Element)BuildDocument.group(BuildCodec.parse(real),1).getElementsByTagName("Gem").item(0);
      check(!firstGem.getAttribute("gemId").isEmpty(),"Real reference has a serialized game ID");
      realEdited=BuildDocument.addGroup(realEdited,firstGem.getAttribute("gemId"),firstGem.getAttribute("nameSpec"),firstGem.getAttribute("variantId"));
      java.nio.file.Files.createDirectories(java.nio.file.Paths.get("build"));
      java.nio.file.Files.write(java.nio.file.Paths.get("build/native-gem-edit.xml"),realEdited.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      String levelEdited=BuildDocument.setGem(real,2,1,"level","10");
      levelEdited=BuildDocument.setGem(levelEdited,2,1,"quality","12");
      java.nio.file.Files.write(java.nio.file.Paths.get("build/native-gem-levels.xml"),levelEdited.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      String blank=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("app/src/main/assets/blank.xml")),java.nio.charset.StandardCharsets.UTF_8);
      String fireball=BuildDocument.addGroup(blank,"Metadata/Items/Gem/SkillGemFireball","Fireball","Fireball");
      fireball=BuildDocument.setGem(fireball,1,1,"level","20");
      java.nio.file.Files.write(java.nio.file.Paths.get("build/native-gem-damage-high.xml"),fireball.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      fireball=BuildDocument.setGem(fireball,1,1,"level","10");
      java.nio.file.Files.write(java.nio.file.Paths.get("build/native-gem-damage-low.xml"),fireball.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    } catch(java.io.IOException error){throw new AssertionError(error);}
    String xml="<PathOfBuilding2><Build targetVersion=\"0_1\"/><Notes>my notes</Notes><Skills activeSkillSet=\"2\"><SkillSet id=\"1\"><Skill><Gem nameSpec=\"old set\" level=\"1\"/></Skill></SkillSet><SkillSet id=\"2\"><Skill><Gem nameSpec=\"active\" level=\"2\"/></Skill></SkillSet></Skills><Future value=\"keep\"/></PathOfBuilding2>";
    String edited=BuildDocument.setGem(xml,1,1,"level","20");
    org.w3c.dom.Document d=BuildCodec.parse(edited);
    check(((Element)d.getElementsByTagName("Gem").item(0)).getAttribute("level").equals("1"),"Inactive skill set must remain unchanged");
    check(((Element)d.getElementsByTagName("Gem").item(1)).getAttribute("level").equals("20"),"Edit the active skill set");
    String added=BuildDocument.addGroup(xml,"NewGem","new skill");
    Element set=(Element)BuildCodec.parse(added).getElementsByTagName("SkillSet").item(1);
    check(set.getElementsByTagName("Skill").getLength()==2,"New skills belong to the active skill set");
    String notes=BuildDocument.setNotes(xml,"<notes> & symbols");check(BuildDocument.notes(notes).equals("<notes> & symbols"),"Notes roundtrip");
    check(BuildCodec.parse(notes).getElementsByTagName("Future").getLength()==1,"Unknown XML section survives edit");
    System.out.println("PASS: active skill-set isolation, skill creation, escaped notes, unknown section preservation");
  }
}
