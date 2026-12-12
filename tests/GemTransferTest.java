package com.forge.builds;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/** Whole-node transfers must preserve data that the native editor does not know. */
public final class GemTransferTest {
  private static final String BUILD="saved-build";
  private static final int REVISION=7;
  private static final String ACTIVE="/PathOfBuilding2/Skills/SkillSet[@id='2']";
  private static final String XML="<PathOfBuilding2 futureRoot=\"keep\">"
      +"<Build targetVersion=\"0_1\" mainSocketGroup=\"2\" mainSocketGroupCalcs=\"1\" futureBuild=\"keep\"/>"
      +"<Notes>notes &amp; symbols</Notes><Tree activeSpec=\"2\"><Spec futureTree=\"keep\"/></Tree>"
      +"<Skills activeSkillSet=\"2\" defaultGemLevel=\"normalMaximum\" futureSkills=\"keep\">"
      +"<SkillSet id=\"1\" title=\"inactive\"><Skill enabled=\"false\" source=\"Item:untouched\">"
      +"<Gem gemId=\"inactive\" level=\"9\" future=\"keep\"><Extension>inactive content</Extension></Gem>"
      +"</Skill></SkillSet><SkillSet id=\"2\" title=\"active\" futureSet=\"keep\">"
      +"<Skill label=\"source\" enabled=\"false\" includeInFullDPS=\"true\" slot=\"Weapon 1\" mainActiveSkill=\"2\" mainActiveSkillCalcs=\"1\" futureGroup=\"keep-source\">"
      +"<Gem gemId=\"active-first\" nameSpec=\"First active\" marker=\"active-first\" level=\"20\" quality=\"0\"/>"
      +"<!-- socket extension --><FutureGroup><Skill><Gem marker=\"nested-group-gem\"/></Skill></FutureGroup>"
      +"<Gem gemId=\"duplicate-support\" nameSpec=\"Duplicate\" marker=\"duplicate-a\" variantId=\"variant-a\" skillId=\"support-a\" level=\"17\" quality=\"23\" enabled=\"false\" enableGlobal1=\"false\" enableGlobal2=\"true\" corrupted=\"true\" corruptLevel=\"2\" count=\"3\" futureGem=\"alpha\">"
      +"<FutureGem key=\"a\"><Gem marker=\"nested-gem\"/><Data><![CDATA[unknown <content>]]></Data></FutureGem>"
      +"</Gem><Gem gemId=\"active-second\" nameSpec=\"Second active\" marker=\"active-second\" level=\"19\" quality=\"10\"/>"
      +"</Skill><Skill label=\"destination\" enabled=\"true\" includeInFullDPS=\"false\" mainActiveSkill=\"1\" mainActiveSkillCalcs=\"2\" futureGroup=\"keep-destination\">"
      +"<Gem gemId=\"duplicate-support\" nameSpec=\"Duplicate\" marker=\"duplicate-b\" variantId=\"variant-b\" level=\"3\" quality=\"5\" enabled=\"true\" futureGem=\"beta\"><FutureGem key=\"b\">preserve me</FutureGem></Gem>"
      +"<Gem gemId=\"destination-active\" marker=\"destination-active\" level=\"14\" quality=\"0\"/>"
      +"</Skill><Skill label=\"empty\" source=\"\" enabled=\"false\" mainActiveSkill=\"nil\" futureGroup=\"empty\"><EmptyExtension>keep</EmptyExtension></Skill>"
      +"</SkillSet></Skills><Items activeItemSet=\"5\"><ItemSet id=\"5\" futureItems=\"keep\"/></Items>"
      +"<UnknownSection key=\"future\"><Nested>keep all</Nested></UnknownSection></PathOfBuilding2>";

  private static int passed,failed;
  private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
  private static void test(String name,Runnable body){
    try{body.run();passed++;System.out.println("PASS: "+name);}
    catch(Throwable failure){failed++;System.err.println("FAIL: "+name+": "+failure);}
  }
  private static void rejectsArgument(Runnable body,String message){
    try{body.run();}catch(IllegalArgumentException expected){return;}
    throw new AssertionError(message);
  }
  private static void rejectsContext(Runnable body,String message){
    try{body.run();}catch(IllegalStateException expected){return;}
    throw new AssertionError(message);
  }
  private static Element element(Document doc,String path){
    try{return (Element)XPathFactory.newInstance().newXPath().evaluate(path,doc,XPathConstants.NODE);}
    catch(Exception error){throw new AssertionError(error);}
  }
  private static Element group(Document doc,int index){return element(doc,ACTIVE+"/Skill["+index+"]");}
  private static Element gem(Document doc,int group,int index){return element(doc,ACTIVE+"/Skill["+group+"]/Gem["+index+"]");}
  private static GemTransfer from(int group,int gem){return new GemTransfer(BUILD,REVISION,group,gem);}
  private static void sameNode(Node expected,Node actual,String message){
    check(expected!=null&&actual!=null&&expected.isEqualNode(actual),message);
  }
  private static void sameAttributes(Element expected,Element actual,String message){
    NamedNodeMap attributes=expected.getAttributes();
    check(actual!=null&&attributes.getLength()==actual.getAttributes().getLength(),message);
    for(int i=0;i<attributes.getLength();i++){
      Node attribute=attributes.item(i);
      check(actual.hasAttribute(attribute.getNodeName())&&attribute.getNodeValue().equals(actual.getAttribute(attribute.getNodeName())),message+": "+attribute.getNodeName());
    }
  }
  private static void order(Element group,String... expected){
    List<String> actual=new ArrayList<>();
    for(Node child=group.getFirstChild();child!=null;child=child.getNextSibling()){
      if(child instanceof Element&&"Gem".equals(child.getNodeName()))actual.add(((Element)child).getAttribute("marker"));
    }
    check(actual.equals(Arrays.asList(expected)),"Direct gem order: expected "+Arrays.toString(expected)+", got "+actual);
  }
  private static void metadataPreserved(Document before,Document after){
    sameAttributes(before.getDocumentElement(),after.getDocumentElement(),"Root attributes survive");
    for(String section:new String[]{"Build","Notes","Tree","Items","UnknownSection"}){
      sameNode(element(before,"/PathOfBuilding2/"+section),element(after,"/PathOfBuilding2/"+section),section+" survives unchanged");
    }
    sameAttributes(element(before,"/PathOfBuilding2/Skills"),element(after,"/PathOfBuilding2/Skills"),"Skills attributes survive");
    sameAttributes(element(before,ACTIVE),element(after,ACTIVE),"Active set attributes survive");
    sameNode(element(before,"/PathOfBuilding2/Skills/SkillSet[@id='1']"),element(after,"/PathOfBuilding2/Skills/SkillSet[@id='1']"),"Inactive set remains unchanged");
    for(int i=1;i<=3;i++)sameAttributes(group(before,i),group(after,i),"Group "+i+" flags, mainActiveSkill and mainActiveSkillCalcs survive");
    sameNode(element(before,ACTIVE+"/Skill[1]/FutureGroup"),element(after,ACTIVE+"/Skill[1]/FutureGroup"),"Nested group extension survives");
    sameNode(element(before,ACTIVE+"/Skill[3]/EmptyExtension"),element(after,ACTIVE+"/Skill[3]/EmptyExtension"),"Empty group extension survives");
  }
  private static void contexts(){
    GemTransfer transfer=from(1,2);
    transfer.checkContext(BUILD,REVISION);
    rejectsContext(()->transfer.checkContext("copied-build",REVISION),"Equal revisions do not permit another saved build");
    rejectsContext(()->transfer.checkContext(BUILD,REVISION+1),"Later revisions invalidate the pending transfer");
    rejectsContext(()->transfer.checkContext(null,REVISION),"Missing current build cannot match the source context");
  }
  private static void staleMutations(){
    GemTransfer transfer=from(1,2);
    rejectsContext(()->transfer.swap("imported-build",REVISION,XML,2,1),"Swap rejects an imported build");
    rejectsContext(()->transfer.swap(BUILD,REVISION+1,XML,1,2),"Self-swap still rejects a later edit");
    rejectsContext(()->transfer.move(BUILD,REVISION+1,XML,2),"Move rejects a later edit");
    rejectsContext(()->transfer.move("other",REVISION,"malformed XML",2),"Context is checked before parsing any replacement XML");
  }
  private static void swapWholeNodes(){
    Document before=BuildCodec.parse(XML);
    Document after=BuildCodec.parse(from(1,2).swap(BUILD,REVISION,XML,2,1));
    order(group(after,1),"active-first","duplicate-b","active-second");
    order(group(after,2),"duplicate-a","destination-active");
    sameNode(gem(before,1,2),gem(after,2,1),"Source level, quality, flags, IDs and nested fields travel with the full node");
    sameNode(gem(before,2,1),gem(after,1,2),"Duplicate-name destination remains distinct and retains its whole node");
    sameNode(gem(before,1,1),gem(after,1,1),"First active gem remains untouched");
    sameNode(gem(before,1,3),gem(after,1,3),"Second active gem remains untouched");
    metadataPreserved(before,after);
  }
  private static void moveWholeNode(){
    Document before=BuildCodec.parse(XML);
    Document after=BuildCodec.parse(from(1,2).move(BUILD,REVISION,XML,2));
    order(group(after,1),"active-first","active-second");
    order(group(after,2),"duplicate-b","destination-active","duplicate-a");
    sameNode(gem(before,1,2),gem(after,2,3),"Move appends the complete source node");
    sameNode(gem(before,2,1),gem(after,2,1),"Move preserves the duplicate already in the destination");
    metadataPreserved(before,after);
  }
  private static void moveToEmptyGroup(){
    Document before=BuildCodec.parse(XML);
    Document after=BuildCodec.parse(from(1,2).move(BUILD,REVISION,XML,3));
    order(group(after,1),"active-first","active-second");
    order(group(after,3),"duplicate-a");
    sameNode(gem(before,1,2),gem(after,3,1),"An empty ordinary group accepts the complete gem");
    metadataPreserved(before,after);
  }
  private static void sameGroupSwaps(){
    Document before=BuildCodec.parse(XML);
    Document forward=BuildCodec.parse(from(1,1).swap(BUILD,REVISION,XML,1,3));
    order(group(forward,1),"active-second","duplicate-a","active-first");
    metadataPreserved(before,forward);
    Document backward=BuildCodec.parse(from(1,3).swap(BUILD,REVISION,XML,1,1));
    order(group(backward,1),"active-second","duplicate-a","active-first");
    Document adjacent=BuildCodec.parse(from(1,2).swap(BUILD,REVISION,XML,1,3));
    order(group(adjacent,1),"active-first","active-second","duplicate-a");
    sameNode(gem(before,1,2),gem(adjacent,1,3),"Adjacent same-group swap retains nested fields");
  }
  private static void sameGroupMoveAndSelfSwap(){
    Document before=BuildCodec.parse(XML);
    Document moved=BuildCodec.parse(from(1,2).move(BUILD,REVISION,XML,1));
    order(group(moved,1),"active-first","active-second","duplicate-a");
    sameNode(gem(before,1,2),gem(moved,1,3),"Same-group plus drop appends the complete source gem");
    metadataPreserved(before,moved);
    Document last=BuildCodec.parse(from(1,3).move(BUILD,REVISION,XML,1));
    sameNode(before.getDocumentElement(),last.getDocumentElement(),"Appending the last gem leaves the document unchanged");
    Document self=BuildCodec.parse(from(1,2).swap(BUILD,REVISION,XML,1,2));
    sameNode(before.getDocumentElement(),self.getDocumentElement(),"Self-swap leaves the document unchanged");
  }
  private static void inlineLegacyAndDuplicateGems(){
    String legacy="<PathOfBuilding custom=\"legacy\"><Build targetVersion=\"0_1\" mainSocketGroup=\"1\"/>"
        +"<Skills futureSkills=\"keep\"><Skill source=\"\" mainActiveSkill=\"2\"><Gem gemId=\"same\" marker=\"a\" level=\"4\"/>"
        +"<Gem gemId=\"same\" marker=\"b\" level=\"18\"><Future>keep</Future></Gem></Skill>"
        +"<Skill enabled=\"false\"><Gem marker=\"c\" level=\"12\"/></Skill></Skills></PathOfBuilding>";
    Document before=BuildCodec.parse(legacy);
    Document swapped=BuildCodec.parse(from(1,1).swap(BUILD,REVISION,legacy,1,2));
    order(element(swapped,"/PathOfBuilding/Skills/Skill[1]"),"b","a");
    sameNode(element(before,"/PathOfBuilding/Skills/Skill[1]/Gem[2]"),element(swapped,"/PathOfBuilding/Skills/Skill[1]/Gem[1]"),"Identical IDs are addressed by position");
    Document moved=BuildCodec.parse(from(1,2).move(BUILD,REVISION,legacy,2));
    order(element(moved,"/PathOfBuilding/Skills/Skill[1]"),"a");
    order(element(moved,"/PathOfBuilding/Skills/Skill[2]"),"c","b");
    sameAttributes(element(before,"/PathOfBuilding/Skills/Skill[1]"),element(moved,"/PathOfBuilding/Skills/Skill[1]"),"Legacy selected active fields survive");
    sameAttributes(before.getDocumentElement(),moved.getDocumentElement(),"Legacy root remains intact");
  }
  private static void invalidSources(){
    for(int group:new int[]{-1,0,4,Integer.MAX_VALUE}){
      rejectsArgument(()->from(group,1).swap(BUILD,REVISION,XML,2,1),"Invalid source group "+group+" must reject swap");
      rejectsArgument(()->from(group,1).move(BUILD,REVISION,XML,2),"Invalid source group "+group+" must reject move");
    }
    for(int gem:new int[]{-1,0,4,Integer.MAX_VALUE}){
      rejectsArgument(()->from(1,gem).swap(BUILD,REVISION,XML,2,1),"Invalid direct source gem "+gem+" must reject swap");
      rejectsArgument(()->from(1,gem).move(BUILD,REVISION,XML,2),"Invalid direct source gem "+gem+" must reject move");
    }
    rejectsArgument(()->from(3,1).move(BUILD,REVISION,XML,3),"An empty source group cannot move an absent gem");
  }
  private static void invalidDestinations(){
    for(int group:new int[]{-1,0,4,Integer.MAX_VALUE}){
      rejectsArgument(()->from(1,2).swap(BUILD,REVISION,XML,group,1),"Invalid destination group "+group+" must reject swap");
      rejectsArgument(()->from(1,2).move(BUILD,REVISION,XML,group),"Invalid destination group "+group+" must reject move");
    }
    for(int gem:new int[]{-1,0,3,Integer.MAX_VALUE}){
      rejectsArgument(()->from(1,2).swap(BUILD,REVISION,XML,2,gem),"Invalid destination gem "+gem+" must reject swap");
    }
    rejectsArgument(()->from(1,2).swap(BUILD,REVISION,XML,3,1),"Swap needs an existing destination gem");
  }
  private static void sourceOwnedGroups(){
    for(String source:new String[]{"Tree:50098","Item:12:sceptre","future-source"," "}){
      String ownedSource=XML.replace("label=\"source\"","label=\"source\" source=\""+source+"\"");
      String ownedDestination=XML.replace("label=\"destination\"","label=\"destination\" source=\""+source+"\"");
      rejectsArgument(()->from(1,2).swap(BUILD,REVISION,ownedSource,2,1),"Cannot swap out of a source-owned group");
      rejectsArgument(()->from(1,2).move(BUILD,REVISION,ownedSource,2),"Cannot move out of a source-owned group");
      rejectsArgument(()->from(1,2).swap(BUILD,REVISION,ownedDestination,2,1),"Cannot swap into a source-owned group");
      rejectsArgument(()->from(1,2).move(BUILD,REVISION,ownedDestination,2),"Cannot append into a source-owned group");
      rejectsArgument(()->from(1,2).swap(BUILD,REVISION,ownedSource,1,2),"Source-owned self-swap is still rejected");
      rejectsArgument(()->from(1,2).move(BUILD,REVISION,ownedSource,1),"Source-owned same-group append is still rejected");
    }
  }
  private static void referenceIntegration(){
    try{
      String raw=new String(Files.readAllBytes(Paths.get("tests/fixtures/reference.xml")),StandardCharsets.UTF_8);
      String reference=BuildDocument.edit(raw,doc->{
        ((Element)BuildDocument.group(doc,4).getElementsByTagName("Gem").item(1)).setAttribute("futureTransfer","source");
        ((Element)BuildDocument.group(doc,5).getElementsByTagName("Gem").item(2)).setAttribute("futureTransfer","destination");
      });
      Document before=BuildCodec.parse(reference);
      String set="/PathOfBuilding2/Skills/SkillSet[@id='1']";
      // 1-based: Despair's Atziri's Allure (4,2) <-> Blasphemy's Heightened Curse (5,3).
      Element source=element(before,set+"/Skill[4]/Gem[2]");
      Element destination=element(before,set+"/Skill[5]/Gem[3]");
      check("Metadata/Items/Gem/SupportGemAtzirisAllure".equals(source.getAttribute("gemId")),"Reference source is the ordinary Atziri's Allure support");
      check("Metadata/Items/Gems/SupportGemHeightenedCurse".equals(destination.getAttribute("gemId")),"Reference destination is the ordinary Heightened Curse support");
      check("1".equals(source.getAttribute("level"))&&"1".equals(destination.getAttribute("level")),"Reference support levels are one");
      String result=from(4,2).swap(BUILD,REVISION,reference,5,3);
      Document after=BuildCodec.parse(result);
      sameNode(source,element(after,set+"/Skill[5]/Gem[3]"),"Reference source ID, level and all other metadata travel intact");
      sameNode(destination,element(after,set+"/Skill[4]/Gem[2]"),"Reference destination ID, level and all other metadata travel intact");
      sameNode(element(before,"/PathOfBuilding2/Build"),element(after,"/PathOfBuilding2/Build"),"Reference selected build fields remain unchanged");
      for(int i=1;i<=13;i++){
        Element previous=element(before,set+"/Skill["+i+"]"),next=element(after,set+"/Skill["+i+"]");
        if(i==4||i==5)sameAttributes(previous,next,"Reference affected group flags and selected main skills survive");
        else sameNode(previous,next,"Reference untouched group "+i+" survives");
      }
      for(int i:new int[]{11,12,13}){
        final int generated=i;
        check(!element(before,set+"/Skill["+i+"]").getAttribute("source").isEmpty(),"Reference group "+i+" is source-owned");
        rejectsArgument(()->from(generated,1).move(BUILD,REVISION,reference,4),"Reference generated source "+i+" rejects movement");
        rejectsArgument(()->from(4,2).swap(BUILD,REVISION,reference,generated,1),"Reference generated destination "+i+" rejects swapping");
      }
      Files.createDirectories(Paths.get("build"));
      Files.write(Paths.get("build/native-gem-transfer.xml"),result.getBytes(StandardCharsets.UTF_8));
      Files.write(Paths.get("build/native-gem-transfer-before.xml"),reference.getBytes(StandardCharsets.UTF_8));
    }catch(java.io.IOException error){throw new AssertionError(error);}
  }
  public static void main(String[] args){
    test("context binds the source to its saved build revision",GemTransferTest::contexts);
    test("stale swaps and moves reject before editing",GemTransferTest::staleMutations);
    test("cross-group swaps carry complete distinct nodes and preserve inactive sets",GemTransferTest::swapWholeNodes);
    test("cross-group moves append complete nodes without replacing duplicate IDs",GemTransferTest::moveWholeNode);
    test("moves can append into an empty ordinary group",GemTransferTest::moveToEmptyGroup);
    test("same-group forward, backward and adjacent swaps use positions",GemTransferTest::sameGroupSwaps);
    test("same-group append reorders while self-swap and last append preserve XML",GemTransferTest::sameGroupMoveAndSelfSwap);
    test("inline legacy groups and same-ID gems preserve their distinct metadata",GemTransferTest::inlineLegacyAndDuplicateGems);
    test("invalid source positions cannot resolve inactive or nested extension nodes",GemTransferTest::invalidSources);
    test("invalid destination positions reject both operations",GemTransferTest::invalidDestinations);
    test("all nonempty source attributes reject both endpoints including self-operations",GemTransferTest::sourceOwnedGroups);
    test("reference supports swap at (4,2) and (5,3), leaving generated groups 11-13 intact",GemTransferTest::referenceIntegration);
    if(failed!=0)throw new AssertionError(failed+" gem transfer regressions failed; "+passed+" passed");
    System.out.println("PASS: all "+passed+" gem transfer regressions; wrote build/native-gem-transfer.xml");
  }
}
