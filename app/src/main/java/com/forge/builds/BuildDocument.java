package com.forge.builds;
import java.io.StringWriter;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Native editing changes only selected XML fields; the rest of the build survives. */
public final class BuildDocument {
  private BuildDocument(){}
  public interface Edit{void apply(Document document);}
  public static Element first(Document d,String tag){return (Element)d.getElementsByTagName(tag).item(0);}
  public static String edit(String xml,Edit edit){
    try{
      Document d=BuildCodec.parse(xml);edit.apply(d);
      StringWriter out=new StringWriter();javax.xml.transform.Transformer t=TransformerFactory.newInstance().newTransformer();
      t.setOutputProperty(OutputKeys.ENCODING,"UTF-8");t.transform(new DOMSource(d),new StreamResult(out));return out.toString();
    }catch(IllegalArgumentException ex){throw ex;}catch(Exception ex){throw new IllegalArgumentException("Unable to update build",ex);}
  }
  public static String notes(String xml){Element e=first(BuildCodec.parse(xml),"Notes");return e==null?"":e.getTextContent();}
  public static String setNotes(String xml,String text){return edit(xml,d->{Element e=first(d,"Notes");if(e==null){e=d.createElement("Notes");d.getDocumentElement().appendChild(e);}e.setTextContent(text);});}
  public static String attribute(String xml,String name,String fallback){Element e=first(BuildCodec.parse(xml),"Build");String v=e.getAttribute(name);return v.isEmpty()?fallback:v;}
  /** Tree version of the active passive spec (PoB's activeSpec is a 1-based position). */
  public static String treeVersion(String xml,String fallback){
    Element tree=first(BuildCodec.parse(xml),"Tree");if(tree==null)return fallback;NodeList specs=tree.getElementsByTagName("Spec");if(specs.getLength()==0)return fallback;
    int active=1;try{active=Integer.parseInt(tree.getAttribute("activeSpec"));}catch(Exception ignored){}
    Element spec=(Element)specs.item(Math.max(0,Math.min(specs.getLength()-1,active-1)));String v=spec.getAttribute("treeVersion");return v.isEmpty()?fallback:v;
  }
  public static String setGem(String xml,int groupIndex,int gemIndex,String key,String value){
    if(!key.equals("level")&&!key.equals("quality")&&!key.equals("enabled"))throw new IllegalArgumentException("Unsupported gem setting");
    return edit(xml,d->{Element group=group(d,groupIndex);if(group==null)throw new IllegalArgumentException("Skill group not found");
      Element gem=(Element)group.getElementsByTagName("Gem").item(gemIndex-1);if(gem==null)throw new IllegalArgumentException("Gem not found");gem.setAttribute(key,value);});
  }
  public static Element skillsContainer(Document d){Element skills=first(d,"Skills");if(skills==null){skills=d.createElement("Skills");d.getDocumentElement().appendChild(skills);}NodeList sets=skills.getElementsByTagName("SkillSet");if(sets.getLength()>0){String active=skills.getAttribute("activeSkillSet");for(int i=0;i<sets.getLength();i++){Element set=(Element)sets.item(i);if(set.getAttribute("id").equals(active))return set;}return (Element)sets.item(0);}return skills;}
  public static Element group(Document d,int index){return (Element)skillsContainer(d).getElementsByTagName("Skill").item(index-1);}
  public static String addGroup(String xml,String id,String name){return addGroup(xml,id,name,"");}
  public static String addGroup(String xml,String gameId,String name,String variant){return edit(xml,d->{Element skills=skillsContainer(d);Element group=d.createElement("Skill");group.setAttribute("enabled","true");group.setAttribute("includeInFullDPS","true");group.setAttribute("label",name);Element gem=d.createElement("Gem");gem.setAttribute("gemId",gameId);if(variant!=null&&!variant.isEmpty())gem.setAttribute("variantId",variant);gem.setAttribute("nameSpec",name);gem.setAttribute("level","1");gem.setAttribute("quality","0");gem.setAttribute("enabled","true");group.appendChild(gem);skills.appendChild(group);});}
  public static String normalizeRoot(String xml){Document d=BuildCodec.parse(xml);return d.getDocumentElement().getTagName().equals("PathOfBuilding")?edit(xml,doc->doc.renameNode(doc.getDocumentElement(),null,"PathOfBuilding2")):xml;}
  public static String setGroupAttribute(String xml,int index,String key,String value){return edit(xml,d->{Element group=group(d,index);if(group==null)throw new IllegalArgumentException("Skill group not found");group.setAttribute(key,value);});}
  public static String activeAttribute(String section){switch(section){case "Tree":return "activeSpec";case "Skills":return "activeSkillSet";case "Items":return "activeItemSet";case "Config":return "activeConfigSet";default:throw new IllegalArgumentException("Unknown build set");}}
  public static String setActive(String xml,String section,String id){String attr=activeAttribute(section);return edit(xml,d->{Element owner=first(d,section);if(owner==null)throw new IllegalArgumentException("Build section not found");owner.setAttribute(attr,id);});}
  /** Select an authored tree and its unambiguous linked loadouts in one XML transaction. */
  public static final class LinkedSelection {
    public final String xml, notice;
    LinkedSelection(String xml,String notice){this.xml=xml;this.notice=notice;}
  }
  public static LinkedSelection selectTree(String xml,String id){
    final int index;
    try{index=Integer.parseInt(id)-1;}catch(NumberFormatException e){throw new IllegalArgumentException("Invalid tree set");}
    final boolean[] changed={false};final java.util.ArrayList<String> unresolved=new java.util.ArrayList<>();
    String next=edit(xml,d->{
      Element tree=first(d,"Tree");
      Element spec=tree==null||index<0?null:(Element)tree.getElementsByTagName("Spec").item(index);
      if(spec==null)throw new IllegalArgumentException("Tree set not found");
      changed[0]|=selectAttribute(tree,"activeSpec",id);
      String title=spec.getAttribute("title");Integer level=LevelPlan.levelIn(title);
      if(level==null){Element notes=first(d,"Notes");if(notes!=null)level=LevelPlan.levelInNotes(notes.getTextContent(),title);}
      String[][] sections={{"Skills","SkillSet","skill"},{"Items","ItemSet","equipment"}};
      for(String[] section:sections){
        Element owner=first(d,section[0]);if(owner==null)continue;
        NodeList sets=owner.getElementsByTagName(section[1]);if(sets.getLength()==0)continue;
        Element match=linkedSet(sets,title,level);
        if(match==null){if(sets.getLength()>1)unresolved.add(section[2]);continue;}
        String setId=match.getAttribute("id");
        if(setId.isEmpty()){unresolved.add(section[2]);continue;}
        changed[0]|=selectAttribute(owner,activeAttribute(section[0]),setId);
      }
    });
    return new LinkedSelection(changed[0]?next:xml,unresolved.isEmpty()?"":"No unique authored "+String.join(" or ",unresolved)+" set; existing selection kept.");
  }
  private static boolean selectAttribute(Element owner,String attr,String id){
    if(id.equals(owner.getAttribute(attr)))return false;
    owner.setAttribute(attr,id);return true;
  }
  /** Exact title wins; otherwise use a unique latest explicitly numbered stage, never list order. */
  private static Element linkedSet(NodeList sets,String title,Integer level){
    if(sets.getLength()==1)return (Element)sets.item(0);
    Element exact=null;int exactCount=0;
    for(int i=0;i<sets.getLength();i++){
      Element set=(Element)sets.item(i);String candidate=set.getAttribute("title");
      if(!title.trim().isEmpty()&&title.trim().equalsIgnoreCase(candidate.trim())){exact=set;exactCount++;}
    }
    if(exactCount!=0)return exactCount==1?exact:null;
    if(level==null)return null;
    Element best=null;int bestLevel=-1;boolean ambiguous=false;
    for(int i=0;i<sets.getLength();i++){
      Element set=(Element)sets.item(i);Integer n=LevelPlan.levelIn(set.getAttribute("title"));
      if(n==null||n<1||n>100||n>level)continue;
      if(n>bestLevel){best=set;bestLevel=n;ambiguous=false;}else if(n==bestLevel)ambiguous=true;
    }
    return ambiguous?null:best;
  }
  public static String weaponSet(String xml,boolean second){return edit(xml,d->{Element items=first(d,"Items");if(items==null)return;String value=String.valueOf(second);items.setAttribute("useSecondWeaponSet",value);NodeList sets=items.getElementsByTagName("ItemSet");for(int i=0;i<sets.getLength();i++){Element set=(Element)sets.item(i);if(set.getAttribute("id").equals(items.getAttribute("activeItemSet")))set.setAttribute("useSecondWeaponSet",value);}});}
  public static String duplicateActive(String xml,String section,String tag,String title){String active=activeAttribute(section);return edit(xml,d->{Element owner=first(d,section);if(owner==null)throw new IllegalArgumentException("Build section is missing");NodeList sets=owner.getElementsByTagName(tag);if(sets.getLength()==0)throw new IllegalArgumentException("No set is available to duplicate");Element original=null;int next=1;for(int i=0;i<sets.getLength();i++){Element set=(Element)sets.item(i);String id=tag.equals("Spec")?String.valueOf(i+1):set.getAttribute("id");try{next=Math.max(next,Integer.parseInt(id)+1);}catch(Exception ignored){}if(id.equals(owner.getAttribute(active)))original=set;}if(original==null)original=(Element)sets.item(0);Element copy=(Element)original.cloneNode(true);copy.setAttribute("title",title);if(!tag.equals("Spec"))copy.setAttribute("id",String.valueOf(next));owner.appendChild(copy);owner.setAttribute(active,String.valueOf(next));});}
  public static String mergePreserved(String original,String exported){
    if(original==null||original.isEmpty())return exported;
    return dropFoldedGrantedGroups(BuildXmlMerge.merge(original,null,exported,"",0,0,false),exported);
  }
  public static String mergeChanges(String original,String before,String after,String action,int group,int gem,boolean removeGem){return dropFoldedGrantedGroups(BuildXmlMerge.merge(original,before,after,action,group,gem,removeGem),after);}
  /** 1.0 PREVIEW (PoB2 dev): PoB folds a duplicate item/tree-granted skill group (same source, slot
   *  and granted skill as an earlier group) into the earlier one and no longer exports it. Keeping
   *  such a duplicate would make PoB keep the bare copy and drop the supports of the real group, so
   *  duplicates the engine export no longer has are removed from the preserved XML. */
  static String dropFoldedGrantedGroups(String merged,String exported){
    Document engine=BuildCodec.parse(exported);
    java.util.HashMap<String,Integer> engineCounts=new java.util.HashMap<>();
    for(Element container:skillContainers(engine))engineCounts.put(container.getAttribute("id"),directSkills(container).size());
    boolean[] changed={false};
    String result=edit(merged,d->{for(Element container:skillContainers(d)){
      Integer limit=engineCounts.get(container.getAttribute("id"));java.util.List<Element> skills=directSkills(container);if(limit==null||skills.size()<=limit)continue;
      java.util.HashSet<String> seen=new java.util.HashSet<>();java.util.ArrayList<Element> folded=new java.util.ArrayList<>();
      for(Element s:skills){NodeList g=s.getElementsByTagName("Gem");if(s.getAttribute("source").isEmpty()||g.getLength()==0)continue;
        String key=s.getAttribute("source")+"\u0000"+s.getAttribute("slot")+"\u0000"+((Element)g.item(0)).getAttribute("skillId");if(!seen.add(key))folded.add(s);}
      for(int i=folded.size()-1;i>=0&&skills.size()>limit;i--){container.removeChild(folded.get(i));skills.remove(folded.get(i));changed[0]=true;}
    }});
    return changed[0]?result:merged;
  }
  private static java.util.List<Element> skillContainers(Document d){java.util.ArrayList<Element> list=new java.util.ArrayList<>();Element skills=first(d,"Skills");if(skills==null)return list;NodeList sets=skills.getElementsByTagName("SkillSet");if(sets.getLength()==0)list.add(skills);else for(int i=0;i<sets.getLength();i++)list.add((Element)sets.item(i));return list;}
  private static java.util.List<Element> directSkills(Element container){java.util.ArrayList<Element> list=new java.util.ArrayList<>();for(org.w3c.dom.Node n=container.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element&&((Element)n).getTagName().equals("Skill"))list.add((Element)n);return list;}
}
