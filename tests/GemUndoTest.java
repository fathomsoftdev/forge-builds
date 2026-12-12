package com.forge.builds;

public final class GemUndoTest {
  static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
  public static void main(String[] args){
    String before="<PathOfBuilding2><Build/><Notes>original notes</Notes></PathOfBuilding2>";
    String after=before.replace("<Build/>","<Build gemMove=\"done\"/>");
    GemUndo undo=new GemUndo("saved",9,before,after);
    check(undo.isCurrent("saved",9,after),"A fresh move offers Undo");
    String savedNotes=BuildDocument.setNotes(after,"new notes written after moving a gem");
    check(!undo.isCurrent("saved",9,savedNotes),"Saving notes after a gem move must invalidate Undo even when generation is unchanged");
    try{undo.restore("saved",9,savedNotes);throw new AssertionError("Undo overwrote later saved notes");}catch(IllegalStateException expected){}
    check(!undo.isCurrent("saved",10,after)&&!undo.isCurrent("imported",9,after),"Other revisions and builds cannot be undone");
    check(undo.restore("saved",9,after).equals(before),"A current snapshot restores the preceding complete build");
    System.out.println("PASS: Undo preserves later notes/build edits and restores only the current transfer snapshot");
  }
}
