package com.forge.builds;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
/** Actual engine-created copy must survive the same canonical XML merge as the app. */
public final class GearEngineRoundtripTest {
  private static Element item(Document document,String id){NodeList items=document.getElementsByTagName("Item");for(int i=0;i<items.getLength();i++){Element element=(Element)items.item(i);if(element.getAttribute("id").equals(id))return element;}throw new AssertionError("Missing saved item "+id);}
  public static void main(String[] args)throws Exception{
    String before=new String(Files.readAllBytes(Paths.get("build/gear-before.xml")),StandardCharsets.UTF_8),after=new String(Files.readAllBytes(Paths.get("build/gear-after.xml")),StandardCharsets.UTF_8);
    String original=BuildDocument.edit(before,d->item(d,args[0]).setAttribute("futureItemExtension","keep original"));
    String merged=BuildDocument.mergeChanges(original,before,after,"forge",0,0,false);Document complete=BuildCodec.parse(merged);
    if(!item(complete,args[0]).getAttribute("futureItemExtension").equals("keep original"))throw new AssertionError("Original item metadata was lost while adding a planned copy");
    if(!item(complete,args[1]).getTextContent().contains("Forge untranslated modifier marker"))throw new AssertionError("Unknown modifier was lost in the planned copy");
    if(complete.getElementsByTagName("Item").getLength()!=BuildCodec.parse(after).getElementsByTagName("Item").getLength())throw new AssertionError("Merge duplicated or removed library items");
    Files.write(Paths.get("build/gear-preserved.xml"),merged.getBytes(StandardCharsets.UTF_8));
    System.out.println("PASS: actual gear-copy export merges through native XML preservation with source metadata and unknown modifiers intact");
  }
}
