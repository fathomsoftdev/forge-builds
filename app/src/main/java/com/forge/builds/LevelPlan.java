package com.forge.builds;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Level slider model (view only). Checkpoints are the build's own tree sets in authored order; a set's
 * level comes from its title ("Level 22 - Gas Arrow") or, failing that, from a notes line naming the set
 * with a level ("Dagger start - level 1"). Sets with no stated level are not placed. Nothing here edits
 * the build: it reads PoB2's counts and act table (forgeLevelPlan) and returns copies.
 *
 * Point rules are PoB2's (src/Modules/Build.lua, buildMode:EstimatePlayerProgress; acts from
 * Data/QuestRewards.lua): passive points at level L = (L - 1) + quest points of the last act whose area
 * level is at most L + extra points; spent = PointsUsed - min(weapon set 1, weapon set 2); ascendancy
 * maximum 8. tests/level-plan.mjs checks this against PoB2's own estimate at every level 1-100.
 */
final class LevelPlan {
  static final int ASCENDANCY_MAX=8; // Build.lua: ascMax
  static final class Spec{
    final String title,treeVersion;final int[] nodes;final int used,ascendancy,weaponSet1,weaponSet2;final boolean active;
    Spec(String title,String treeVersion,int[] nodes,int used,int ascendancy,int weaponSet1,int weaponSet2,boolean active){this.title=title==null?"":title;this.treeVersion=treeVersion==null?"":treeVersion;this.nodes=nodes.clone();Arrays.sort(this.nodes);this.used=used;this.ascendancy=ascendancy;this.weaponSet1=weaponSet1;this.weaponSet2=weaponSet2;this.active=active;}
    int spentPassives(){return used-Math.min(weaponSet1,weaponSet2);}
  }
  static final class Checkpoint{
    final int level,index;final Spec spec;final String source;
    Checkpoint(int level,int index,Spec spec,String source){this.level=level;this.index=index;this.spec=spec;this.source=source;}
  }
  static final class Budget{
    final int level,spent,available,questPoints,weaponSet1,weaponSet2,weaponSetAvailable,ascendancy;
    Budget(int level,int spent,int available,int questPoints,int weaponSet1,int weaponSet2,int weaponSetAvailable,int ascendancy){this.level=level;this.spent=spent;this.available=available;this.questPoints=questPoints;this.weaponSet1=weaponSet1;this.weaponSet2=weaponSet2;this.weaponSetAvailable=weaponSetAvailable;this.ascendancy=ascendancy;}
  }
  private static final Pattern LEVEL=Pattern.compile("(?i)\\b(?:level|lvl|lv)\\.?\\s*(\\d{1,3})\\b");
  final List<Checkpoint> checkpoints;final int unplaced,otherTree;
  private final int[] actLevels,actQuestPoints;private final int extraPoints,extraWeaponSetPoints;

  LevelPlan(List<Spec> specs,String notes,String treeVersion,int[] actLevels,int[] actQuestPoints,int extraPoints,int extraWeaponSetPoints){
    this.actLevels=actLevels.clone();this.actQuestPoints=actQuestPoints.clone();this.extraPoints=extraPoints;this.extraWeaponSetPoints=extraWeaponSetPoints;
    ArrayList<Checkpoint> list=new ArrayList<>();int none=0,other=0;
    for(int i=0;i<specs.size();i++){Spec s=specs.get(i);
      if(treeVersion!=null&&!treeVersion.isEmpty()&&!treeVersion.equals(s.treeVersion)){other++;continue;}
      Integer level=levelIn(s.title);String source="title";
      if(level==null){level=levelInNotes(notes,s.title);source="notes";}
      if(level==null){none++;continue;}
      list.add(new Checkpoint(Math.max(1,Math.min(100,level)),i,s,source));}
    Collections.sort(list,(a,b)->a.level!=b.level?Integer.compare(a.level,b.level):Integer.compare(a.index,b.index));
    checkpoints=Collections.unmodifiableList(list);unplaced=none;otherTree=other;
  }
  static Integer levelIn(String text){if(text==null)return null;Matcher m=LEVEL.matcher(text);return m.find()?Integer.valueOf(m.group(1)):null;}
  /** A notes line that names the set (case-insensitive) and states a level. */
  static Integer levelInNotes(String notes,String title){
    if(notes==null||title==null||title.trim().length()<3)return null;String t=title.trim().toLowerCase(Locale.ROOT);
    for(String line:notes.split("\\r?\\n"))if(line.toLowerCase(Locale.ROOT).contains(t)){Integer l=levelIn(line.replace(title.trim(),""));if(l!=null)return l;}
    return null;
  }
  /** The last checkpoint at or below {@code level} (held until the next one), or null before the first. */
  Checkpoint at(int level){Checkpoint found=null;for(Checkpoint c:checkpoints)if(c.level<=level)found=c;return found;}
  Checkpoint previous(Checkpoint c){int i=checkpoints.indexOf(c);return i>0?checkpoints.get(i-1):null;}
  /** Nodes of {@code c} that the previous checkpoint did not have. */
  int[] newNodes(Checkpoint c){if(c==null)return new int[0];Checkpoint p=previous(c);HashSet<Integer> old=new HashSet<>();if(p!=null)for(int n:p.spec.nodes)old.add(n);
    int[] out=new int[c.spec.nodes.length];int k=0;for(int n:c.spec.nodes)if(!old.contains(n))out[k++]=n;return Arrays.copyOf(out,k);}
  /** PoB2 act table: quest points of the last act (in act order) whose area level is at most {@code level}. */
  int questPoints(int level){int q=0;for(int i=0;i<actLevels.length;i++)if(actLevels[i]<=level)q=actQuestPoints[i];return q;}
  int availablePassives(int level){return level-1+questPoints(level)+extraPoints;}
  Budget budget(int level){
    level=Math.max(1,Math.min(100,level));Checkpoint c=at(level);Spec s=c==null?null:c.spec;int q=questPoints(level);
    return new Budget(level,s==null?0:s.spentPassives(),availablePassives(level),q,s==null?0:s.weaponSet1,s==null?0:s.weaponSet2,q+extraWeaponSetPoints,s==null?0:s.ascendancy);
  }
  String summary(){
    String s=checkpoints.size()+(checkpoints.size()==1?" checkpoint":" checkpoints")+" in this build";
    if(unplaced>0)s+=" · "+unplaced+" tree set"+(unplaced==1?"":"s")+" without a stated level (not used)";
    if(otherTree>0)s+=" · "+otherTree+" on another tree version";
    return s;
  }
}
