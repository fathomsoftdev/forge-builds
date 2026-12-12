package com.forge.builds;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Level slider model against the headless fixture and PoB2's own numbers (tests/level-plan.mjs writes the oracle). */
public final class LevelPlanTest {
  static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
  public static void main(String[] args)throws Exception{
    String xml=new String(Files.readAllBytes(Paths.get("tests/fixtures/shadow-gas-arrow.xml")),StandardCharsets.UTF_8),xmlBefore=new String(xml.toCharArray());
    List<String> lines=Files.readAllLines(Paths.get("tests/fixtures/level-plan-oracle.txt"),StandardCharsets.UTF_8);
    ArrayList<Integer> actLevels=new ArrayList<>(),actPoints=new ArrayList<>();ArrayList<LevelPlan.Spec> specs=new ArrayList<>();int extra=0,extraWs=0;ArrayList<int[]> budgets=new ArrayList<>();
    for(String line:lines){if(line.startsWith("#"))continue;String[] f=line.split("\\|",-1);
      switch(f[0]){
        case "act":actLevels.add(Integer.parseInt(f[1]));actPoints.add(Integer.parseInt(f[2]));break;
        case "extra":extra=Integer.parseInt(f[1]);extraWs=Integer.parseInt(f[2]);break;
        case "spec":{int[] nodes=f[8].isEmpty()?new int[0]:Arrays.stream(f[8].split(",")).mapToInt(Integer::parseInt).toArray();specs.add(new LevelPlan.Spec(f[1],f[2],nodes,Integer.parseInt(f[3]),Integer.parseInt(f[4]),Integer.parseInt(f[5]),Integer.parseInt(f[6]),Boolean.parseBoolean(f[7])));break;}
        case "budget":budgets.add(new int[]{Integer.parseInt(f[1]),Integer.parseInt(f[2]),Integer.parseInt(f[3])});break;
        default:throw new AssertionError("oracle line "+line);
      }}
    ArrayList<int[]> nodesBefore=new ArrayList<>();for(LevelPlan.Spec s:specs)nodesBefore.add(s.nodes.clone());
    LevelPlan plan=new LevelPlan(specs,BuildDocument.notes(xml),"1_0",actLevels.stream().mapToInt(Integer::intValue).toArray(),actPoints.stream().mapToInt(Integer::intValue).toArray(),extra,extraWs);

    // Checkpoints: authored order, levels from the title or the notes, nothing guessed.
    check(plan.checkpoints.size()==3,"three checkpoints");
    check(plan.checkpoints.get(0).level==1&&plan.checkpoints.get(0).source.equals("notes"),"Dagger start level read from the notes");
    check(plan.checkpoints.get(1).level==22&&plan.checkpoints.get(1).source.equals("title"),"Gas Arrow at 22 from the title");
    check(plan.checkpoints.get(2).level==31&&plan.checkpoints.get(2).source.equals("title"),"Detonating Arrow at 31 from the title");
    check(plan.summary().equals("3 checkpoints in this build"),plan.summary());
    check(LevelPlan.levelIn("Endgame")==null&&LevelPlan.levelInNotes("Endgame is great","Endgame")==null,"no level is guessed");
    check(new LevelPlan(specs,"","1_0",new int[]{1},new int[]{0},0,0).unplaced==1,"a set without a stated level is reported, not placed");
    check(new LevelPlan(specs,BuildDocument.notes(xml),"0_5",new int[]{1},new int[]{0},0,0).otherTree==3,"sets of another tree version are not placed");

    // Hold: the last checkpoint at or below the level stays until the next one.
    check(plan.at(1)==plan.checkpoints.get(0)&&plan.at(21)==plan.checkpoints.get(0),"hold dagger start to 21");
    check(plan.at(22)==plan.checkpoints.get(1)&&plan.at(30)==plan.checkpoints.get(1),"hold Gas Arrow to 30");
    check(plan.at(31)==plan.checkpoints.get(2)&&plan.at(100)==plan.checkpoints.get(2),"hold Detonating Arrow to 100");
    // Snap: each milestone button lands exactly on its checkpoint.
    for(LevelPlan.Checkpoint c:plan.checkpoints)check(plan.at(c.level)==c,"snap to "+c.level);
    // Newly available nodes since the previous checkpoint.
    check(plan.newNodes(plan.checkpoints.get(1)).length==plan.checkpoints.get(1).spec.nodes.length-plan.checkpoints.get(0).spec.nodes.length,"new nodes at 22");
    check(Arrays.stream(plan.newNodes(plan.checkpoints.get(2))).anyMatch(n->n==52001),"Leave No Trace is new at 31");

    // Budgets equal PoB2's (level-plan.mjs: Build.lua estimate inverted; usedMax at 100).
    int[] spent={0,25,38,38};int k=0;
    for(int[] b:budgets){LevelPlan.Budget got=plan.budget(b[0]);
      check(got.available==b[1],"available passives at level "+b[0]+": "+got.available+" vs PoB2 "+b[1]);
      check(got.questPoints==b[2],"quest points at level "+b[0]);
      check(got.weaponSetAvailable==b[2]+extraWs,"weapon set points follow the quest table at level "+b[0]);
      check(got.spent==spent[k++],"spent at level "+b[0]+": "+got.spent);
      check(got.spent<=got.available,"fixture stays within PoB2's budget at "+b[0]);}
    check(plan.budget(31).ascendancy==2&&LevelPlan.ASCENDANCY_MAX==8,"ascendancy points as the build allocates them, max 8");

    // View only: scrubbing every level changes neither the build XML nor the specs.
    for(int level=1;level<=100;level++){plan.budget(level);plan.newNodes(plan.at(level));}
    check(xml.equals(xmlBefore),"the saved build is untouched");
    for(int i=0;i<specs.size();i++)check(Arrays.equals(specs.get(i).nodes,nodesBefore.get(i)),"spec nodes untouched");
    System.out.println("PASS: level slider checkpoints (title/notes), hold, snap, new nodes, PoB2 budgets at 1/22/31/100, view only");
  }
}
