package com.forge.builds;
public final class BuildImportLiveTest{
  public static void main(String[] args)throws Exception{
    String xml=BuildImporter.load(args[0]);org.w3c.dom.Document doc=BuildCodec.parse(xml);
    if(!doc.getDocumentElement().getTagName().equals("PathOfBuilding2"))throw new AssertionError("Expected real PoB2 export");
    if(doc.getElementsByTagName("Gem").getLength()<10)throw new AssertionError("Reference gems missing");
    if(args.length>1&&args[1].equals("--xml")){System.out.print(xml);return;}
    System.out.println("PASS: live poe.ninja URL imports "+doc.getElementsByTagName("Item").getLength()+" items and "+doc.getElementsByTagName("Gem").getLength()+" gems");
  }
}
