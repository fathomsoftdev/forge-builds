package com.forge.builds;

public final class GemEditTest {
  private static final String XML="<PathOfBuilding2><Build targetVersion=\"0_1\"/><Skills><Skill><Gem nameSpec=\"first\" level=\"18\" quality=\"0\"/></Skill></Skills></PathOfBuilding2>";
  static void reject(Runnable action,String message){try{action.run();}catch(IllegalStateException expected){return;}throw new AssertionError(message);}
  public static void main(String[] args){
    GemEdit draft=new GemEdit("original-build",7,1,1);
    reject(()->draft.apply("imported-build",8,XML,10,12),"A draft must not edit a newly imported build at the same gem index");
    reject(()->draft.apply("original-build",8,XML,10,12),"A draft must not edit a different revision of the same saved build");
    reject(()->draft.apply("copied-build",7,XML,10,12),"A draft must remain bound to its saved build even when XML is identical");
    String next=draft.apply("original-build",7,XML,10,12);
    org.w3c.dom.Element gem=(org.w3c.dom.Element)BuildDocument.group(BuildCodec.parse(next),1).getElementsByTagName("Gem").item(0);
    if(!gem.getAttribute("level").equals("10")||!gem.getAttribute("quality").equals("12"))throw new AssertionError("The current build accepts the gem level and quality together");
    System.out.println("PASS: gem edits reject imported/revised/copied build contexts and apply to the original target");
  }
}
