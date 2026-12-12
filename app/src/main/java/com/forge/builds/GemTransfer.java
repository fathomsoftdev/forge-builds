package com.forge.builds;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** A pending whole-gem transfer uses 1-based positions in the active skill set. */
public final class GemTransfer {
  private final String buildId;
  private final int revision,sourceGroup,sourceGem;

  public GemTransfer(String buildId,int revision,int sourceGroup,int sourceGem){
    this.buildId=buildId;this.revision=revision;this.sourceGroup=sourceGroup;this.sourceGem=sourceGem;
  }
  public void checkContext(String currentBuildId,int currentRevision){
    if(buildId==null||!buildId.equals(currentBuildId)||revision!=currentRevision)
      throw new IllegalStateException("The build changed. Reopen the gem before moving or swapping it.");
  }
  public String swap(String currentBuildId,int currentRevision,String xml,int destinationGroup,int destinationGem){
    checkContext(currentBuildId,currentRevision);
    return BuildDocument.edit(xml,document->{
      Element source=editableGroup(document,sourceGroup),destination=editableGroup(document,destinationGroup);
      Element from=child(source,"Gem",sourceGem),to=child(destination,"Gem",destinationGem);
      if(from==to)return;
      // A temporary position works for adjacent and reverse-order siblings on Android DOM.
      Node position=document.createTextNode("");
      source.replaceChild(position,from);
      destination.replaceChild(from,to);
      source.replaceChild(to,position);
    });
  }
  public String move(String currentBuildId,int currentRevision,String xml,int destinationGroup){
    checkContext(currentBuildId,currentRevision);
    return BuildDocument.edit(xml,document->{
      Element source=editableGroup(document,sourceGroup),destination=editableGroup(document,destinationGroup);
      destination.appendChild(child(source,"Gem",sourceGem));
    });
  }
  private static Element editableGroup(Document document,int index){
    Element group=child(BuildDocument.skillsContainer(document),"Skill",index);
    if(!group.getAttribute("source").isEmpty())
      throw new IllegalArgumentException("Item and passive skill groups cannot move or swap gems.");
    return group;
  }
  private static Element child(Element parent,String tag,int index){
    if(index>0){
      for(Node node=parent.getFirstChild();node!=null;node=node.getNextSibling()){
        if(node instanceof Element&&tag.equals(node.getNodeName())&&--index==0)return (Element)node;
      }
    }
    throw new IllegalArgumentException("Gem".equals(tag)?"Gem not found":"Skill group not found");
  }
}
