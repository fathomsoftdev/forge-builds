package com.forge.builds;

/** A full-build undo snapshot must never replace intervening edits. */
public final class GemUndo {
  private final String buildId,before,after;private final int revision;
  public GemUndo(String buildId,int revision,String before,String after){this.buildId=buildId;this.revision=revision;this.before=before;this.after=after;}
  public boolean isCurrent(String currentBuildId,int currentRevision,String xml){return buildId.equals(currentBuildId)&&revision==currentRevision&&after.equals(xml);}
  public String restore(String currentBuildId,int currentRevision,String xml){if(!isCurrent(currentBuildId,currentRevision,xml))throw new IllegalStateException("The build changed after this edit. Undo is no longer available.");return before;}
}
