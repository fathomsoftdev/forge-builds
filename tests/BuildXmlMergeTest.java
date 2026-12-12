package com.forge.builds;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
public final class BuildXmlMergeTest {
  static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
  static Element gem(String xml,int index){return (Element)BuildDocument.group(BuildCodec.parse(xml),1).getElementsByTagName("Gem").item(index-1);}
  public static void main(String[] args){
    String before="<PathOfBuilding2><Build targetVersion=\"0_1\" level=\"1\"/><Notes>old notes</Notes><Skills activeSkillSet=\"1\"><SkillSet id=\"1\"><Skill><Gem gemId=\"A\" level=\"1\" enabled=\"true\"/><Gem gemId=\"A\" level=\"1\" enabled=\"true\"/></Skill></SkillSet></Skills></PathOfBuilding2>";
    String original=before.replace("<PathOfBuilding2>","<PathOfBuilding2 futureRoot=\"keep\">").replace("level=\"1\"/>","level=\"1\" futureBuild=\"keep\"/>").replace("<SkillSet id=\"1\">","<SkillSet id=\"1\" futureSet=\"keep\"><Extension value=\"keep\"/>");
    original=BuildDocument.edit(original,d->{Element group=BuildDocument.group(d,1);((Element)group.getElementsByTagName("Gem").item(0)).setAttribute("metadata","first");((Element)group.getElementsByTagName("Gem").item(1)).setAttribute("metadata","second");});
    String normalized=BuildDocument.mergePreserved(original,before);
    Document doc=BuildCodec.parse(normalized);
    check(doc.getDocumentElement().getAttribute("futureRoot").equals("keep"),"Root extension preserved during normalization");
    check(BuildDocument.first(doc,"Build").getAttribute("futureBuild").equals("keep"),"Nested attribute preserved");
    check(doc.getElementsByTagName("Extension").getLength()==1,"Nested extension element preserved");
    String legacy="<PathOfBuilding2><Build targetVersion=\"0_1\"/><Skills activeSkillSet=\"1\"><SkillSet id=\"1\"><Skill><Gem gemId=\"A\" nameSpec=\"same\" metadata=\"keep\"/></Skill></SkillSet></Skills></PathOfBuilding2>";
    String canonical=legacy.replace(" metadata=\"keep\""," variantId=\"default\"");
    String converted=BuildDocument.mergePreserved(legacy,canonical);
    check(BuildCodec.parse(converted).getElementsByTagName("Gem").getLength()==1,"Adding a normalized variant must not duplicate a gem");
    check(gem(converted,1).getAttribute("metadata").equals("keep"),"Legacy gem metadata survives normalized identity");
    String mixed=legacy.replace("metadata=\"keep\"","level=\"1\" metadata=\"first\"").replace("</Skill>","<Gem gemId=\"A\" variantId=\"default\" level=\"20\" metadata=\"second\"/></Skill>");
    String mixedNormalized=mixed.replace("nameSpec=\"same\" level=\"1\" metadata=\"first\"","nameSpec=\"same\" variantId=\"default\" level=\"1\"").replace(" metadata=\"second\"","");
    String mixedMerged=BuildDocument.mergePreserved(mixed,mixedNormalized);
    check(gem(mixedMerged,1).getAttribute("metadata").equals("first")&&gem(mixedMerged,2).getAttribute("metadata").equals("second"),"Mixed legacy and modern duplicate gems keep metadata on their original positions");
    String named=legacy.replace(" gemId=\"A\"","");
    converted=BuildDocument.mergePreserved(named,canonical);
    check(BuildCodec.parse(converted).getElementsByTagName("Gem").getLength()==1,"Name-only gems normalize in place");
    String inline=legacy.replace(" activeSkillSet=\"1\"","").replace("<SkillSet id=\"1\">","").replace("</SkillSet>","");
    converted=BuildDocument.mergePreserved(inline,canonical);
    check(BuildCodec.parse(converted).getElementsByTagName("Skill").getLength()==1,"Legacy inline skills migrate into the active set without duplication");
    check(gem(converted,1).getAttribute("metadata").equals("keep"),"Inline skill metadata migrates into the active set");
    String deleted=BuildDocument.edit(before,d->{Element group=BuildDocument.group(d,1);group.removeChild(group.getElementsByTagName("Gem").item(0));});
    String merged=BuildDocument.mergeChanges(original,before,deleted,"replaceGem",1,1,true);
    check(gem(merged,1).getAttribute("metadata").equals("second"),"Removing the first duplicate preserves the survivor's metadata");
    check(BuildDocument.group(BuildCodec.parse(merged),1).getElementsByTagName("Gem").getLength()==1,"Deleted gem is not resurrected");
    String replaced=BuildDocument.edit(before,d->{Element g=(Element)BuildDocument.group(d,1).getElementsByTagName("Gem").item(0);g.setAttribute("gemId","B");g.setAttribute("level","20");g.removeAttribute("enabled");});
    merged=BuildDocument.mergeChanges(original,before,replaced,"replaceGem",1,1,false);
    check(gem(merged,1).getAttribute("gemId").equals("B")&&gem(merged,2).getAttribute("gemId").equals("A"),"Replacement stays before its supports");
    check(gem(merged,1).getAttribute("level").equals("20"),"Engine calculation fields update");
    check(!gem(merged,1).hasAttribute("enabled"),"Deliberate known attribute removal is applied");
    check(gem(merged,1).getAttribute("metadata").equals("first")&&gem(merged,2).getAttribute("metadata").equals("second"),"Duplicate metadata does not transfer to another gem");
    String notes=BuildDocument.setNotes(original,"my newer draft");
    check(BuildDocument.notes(BuildDocument.mergeChanges(notes,before,before,"",0,0,false)).equals("my newer draft"),"Unchanged engine notes do not overwrite a native draft");
    check(BuildCodec.parse(BuildDocument.normalizeRoot("<PathOfBuilding><Build targetVersion=\"0_1\"/></PathOfBuilding>")).getDocumentElement().getTagName().equals("PathOfBuilding2"),"Legacy PoB2 root is normalized explicitly");
    System.out.println("PASS: nested XML extensions, duplicate removal, replacement order, known deletion, native notes and legacy normalization");
  }
}
