package com.forge.builds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/** Applies engine changes to complete XML without discarding unsupported fields. */
public final class BuildXmlMerge {
  private BuildXmlMerge() {}

  public static String merge(String original,String before,String after,String action,int group,int gem,boolean removeGem) {
    Document previous=before==null?null:BuildCodec.parse(before);
    Document next=BuildCodec.parse(after);
    return BuildDocument.edit(original,target->{
      if(previous!=null&&"replaceGem".equals(action)) {
        alignGem(target,previous,next,group,gem,removeGem);
      }
      mergeElement(target.getDocumentElement(),previous==null?null:previous.getDocumentElement(),next.getDocumentElement());
    });
  }

  // A deletion's exact index matters when identical gems have different metadata.
  private static void alignGem(Document target,Document before,Document after,int group,int index,boolean remove) {
    Element targetGroup=BuildDocument.group(target,group),oldGroup=BuildDocument.group(before,group),newGroup=BuildDocument.group(after,group);
    Element targetGem=gem(targetGroup,index),oldGem=gem(oldGroup,index),newGem=gem(newGroup,index);
    if(oldGem==null)return;
    if(remove) {
      if(targetGem!=null)targetGroup.removeChild(targetGem);
      oldGroup.removeChild(oldGem);
    } else if(newGem!=null) {
      for(String key:new String[]{"gemId","variantId","nameSpec","skillId"}) {
        for(Element element:new Element[]{targetGem,oldGem})if(element!=null) {
          if(newGem.hasAttribute(key))element.setAttribute(key,newGem.getAttribute(key));
          else element.removeAttribute(key);
        }
      }
    }
  }

  private static Element gem(Element group,int index) {
    return group==null||index<1?null:(Element)group.getElementsByTagName("Gem").item(index-1);
  }

  private static String identity(Element element) {
    String result=element.getTagName();
    for(String key:new String[]{"id","name","stat","gemId"})if(element.hasAttribute(key)) {
      result+="|"+key+"="+element.getAttribute(key);
      if(key.equals("gemId"))result+="|variant="+element.getAttribute("variantId");
      return result;
    }
    return result;
  }

  private static LinkedHashMap<String,Element> children(Element parent) {
    LinkedHashMap<String,Element> result=new LinkedHashMap<>();
    if(parent==null)return result;
    HashMap<String,Integer> occurrences=new HashMap<>();
    NodeList nodes=parent.getChildNodes();
    for(int i=0;i<nodes.getLength();i++)if(nodes.item(i) instanceof Element) {
      Element child=(Element)nodes.item(i);String key=identity(child);
      int index=occurrences.containsKey(key)?occurrences.get(key):0;
      occurrences.put(key,index+1);result.put(key+"#"+index,child);
    }
    return result;
  }

  private static String directText(Element element) {
    StringBuilder text=new StringBuilder();NodeList nodes=element.getChildNodes();
    for(int i=0;i<nodes.getLength();i++) {
      Node node=nodes.item(i);
      if(node.getNodeType()==Node.TEXT_NODE||node.getNodeType()==Node.CDATA_SECTION_NODE)text.append(node.getNodeValue());
    }
    return text.toString();
  }

  private static boolean precedes(Node node,Node sibling) {
    for(Node next=node.getNextSibling();next!=null;next=next.getNextSibling())if(next==sibling)return true;
    return false;
  }

  private static ArrayList<Element> tagged(Element parent,String tag) {
    ArrayList<Element> result=new ArrayList<>();
    for(Element child:children(parent).values())if(child.getTagName().equals(tag))result.add(child);
    return result;
  }

  private static void migrateInlineSkills(Element target,Element after) {
    if(!target.getTagName().equals("Skills")||!tagged(target,"SkillSet").isEmpty())return;
    ArrayList<Element> inline=tagged(target,"Skill"),sets=tagged(after,"SkillSet");
    if(inline.isEmpty()||sets.isEmpty())return;
    Element active=sets.get(0);
    for(Element set:sets)if(set.getAttribute("id").equals(after.getAttribute("activeSkillSet")))active=set;
    Element migrated=(Element)target.getOwnerDocument().importNode(active,false);
    for(Element skill:inline)migrated.appendChild(skill.cloneNode(true));
    target.appendChild(migrated);
    if(tagged(after,"Skill").isEmpty())for(Element skill:inline)target.removeChild(skill);
  }

  private static LinkedHashMap<String,Element> normalizedChildren(Element target,Element after) {
    migrateInlineSkills(target,after);
    LinkedHashMap<String,Element> existing=children(target),normalized=children(after);
    // Normalization preserves gem order. Positional correspondence is essential
    // when only some occurrences of an otherwise identical gem have a variant.
    ArrayList<Element> sourceGems=tagged(target,"Gem");
    ArrayList<String> gemKeys=new ArrayList<>();
    for(Map.Entry<String,Element> entry:existing.entrySet())if(entry.getValue().getTagName().equals("Gem"))gemKeys.add(entry.getKey());
    for(String key:gemKeys)existing.remove(key);
    int gemPosition=0;
    for(Map.Entry<String,Element> entry:normalized.entrySet())if(entry.getValue().getTagName().equals("Gem")) {
      if(gemPosition<sourceGems.size()) {
        Element source=sourceGems.get(gemPosition),next=entry.getValue();
        if(!source.getAttribute("variantId").isEmpty()&&!source.getAttribute("variantId").equals(next.getAttribute("variantId")))throw new IllegalArgumentException("This build contains a gem variant that this engine cannot preserve.");
        existing.put(entry.getKey(),source);
      }
      gemPosition++;
    }
    for(int i=gemPosition;i<sourceGems.size();i++) {
      Element source=sourceGems.get(i);
      if(!source.getAttribute("gemId").isEmpty()||!source.getAttribute("skillId").isEmpty()||!source.getAttribute("nameSpec").isEmpty())throw new IllegalArgumentException("This build contains a skill entry that this engine cannot preserve.");
      target.removeChild(source);
    }
    HashSet<Element> assigned=new HashSet<>();
    for(String key:normalized.keySet())if(existing.containsKey(key))assigned.add(existing.get(key));
    for(Map.Entry<String,Element> entry:normalized.entrySet())if(!existing.containsKey(entry.getKey())) {
      Element next=entry.getValue();String tag=next.getTagName();
      if(!tag.equals("SkillSet")&&!tag.equals("ItemSet")&&!tag.equals("ConfigSet"))continue;
      Element candidate=null;
      for(Element current:existing.values())if(!assigned.contains(current)&&current.getTagName().equals(tag)) {
        if(candidate==null)candidate=current;
        if(tag.equals("Gem")&&((!current.getAttribute("gemId").isEmpty()&&current.getAttribute("gemId").equals(next.getAttribute("gemId")))||(!current.getAttribute("nameSpec").isEmpty()&&current.getAttribute("nameSpec").equals(next.getAttribute("nameSpec"))))) {candidate=current;break;}
      }
      if(candidate!=null) {
        if(tag.equals("Gem")&&!candidate.getAttribute("variantId").isEmpty()&&!candidate.getAttribute("variantId").equals(next.getAttribute("variantId")))throw new IllegalArgumentException("This build contains a gem variant that this engine cannot preserve.");
        String oldKey=null;for(Map.Entry<String,Element> old:existing.entrySet())if(old.getValue()==candidate){oldKey=old.getKey();break;}
        existing.remove(oldKey);existing.put(entry.getKey(),candidate);assigned.add(candidate);
      }
    }
    if(target.getTagName().equals("Skill"))for(Map.Entry<String,Element> entry:existing.entrySet())if(entry.getValue().getTagName().equals("Gem")&&!normalized.containsKey(entry.getKey())) {
      Element gem=entry.getValue();
      if(!gem.getAttribute("gemId").isEmpty()||!gem.getAttribute("skillId").isEmpty()||!gem.getAttribute("nameSpec").isEmpty())throw new IllegalArgumentException("This build contains a skill entry that this engine cannot preserve.");
      target.removeChild(gem);
    }
    return existing;
  }

  private static void mergeElement(Element target,Element before,Element after) {
    NamedNodeMap attributes=after.getAttributes();
    if(before!=null)for(int i=0;i<before.getAttributes().getLength();i++) {
      String key=before.getAttributes().item(i).getNodeName();
      if(!after.hasAttribute(key))target.removeAttribute(key);
    }
    for(int i=0;i<attributes.getLength();i++) {
      Node attribute=attributes.item(i);String key=attribute.getNodeName();
      if(before==null||!before.hasAttribute(key)||!before.getAttribute(key).equals(attribute.getNodeValue()))target.setAttribute(key,attribute.getNodeValue());
    }
    LinkedHashMap<String,Element> oldChildren=children(before),newChildren=children(after),targetChildren=before==null?normalizedChildren(target,after):children(target);
    if(newChildren.isEmpty()&&oldChildren.isEmpty()&&(before==null||!directText(before).equals(directText(after)))) {
      ArrayList<Node> textNodes=new ArrayList<>();NodeList nodes=target.getChildNodes();
      for(int i=0;i<nodes.getLength();i++)if(nodes.item(i).getNodeType()==Node.TEXT_NODE||nodes.item(i).getNodeType()==Node.CDATA_SECTION_NODE)textNodes.add(nodes.item(i));
      for(Node node:textNodes)target.removeChild(node);
      target.appendChild(target.getOwnerDocument().createTextNode(directText(after)));
    }
    for(Map.Entry<String,Element> entry:oldChildren.entrySet())if(!newChildren.containsKey(entry.getKey())) {
      Element existing=targetChildren.remove(entry.getKey());
      if(existing!=null)target.removeChild(existing);
    }
    ArrayList<Map.Entry<String,Element>> ordered=new ArrayList<>(newChildren.entrySet());
    Node anchor=null;
    for(int i=ordered.size()-1;i>=0;i--) {
      Map.Entry<String,Element> entry=ordered.get(i);String key=entry.getKey();
      Element existing=targetChildren.get(key);
      if(existing==null) {
        existing=(Element)target.getOwnerDocument().importNode(entry.getValue(),true);
        target.insertBefore(existing,anchor);
      } else {
        mergeElement(existing,oldChildren.get(key),entry.getValue());
        if(anchor!=null&&!precedes(existing,anchor))target.insertBefore(existing,anchor);
      }
      anchor=existing;
    }
  }
}
