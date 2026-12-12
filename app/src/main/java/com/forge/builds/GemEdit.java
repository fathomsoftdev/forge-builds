package com.forge.builds;

/** An editor draft belongs to one build revision and one gem position. */
public final class GemEdit {
  private final String buildId;
  private final int revision,group,index;
  public GemEdit(String buildId,int revision,int group,int index){this.buildId=buildId;this.revision=revision;this.group=group;this.index=index;}
  public String apply(String currentBuildId,int currentRevision,String xml,int level,int quality){
    if(!buildId.equals(currentBuildId)||revision!=currentRevision)throw new IllegalStateException("The build changed. Close this editor and reopen the gem before applying changes.");
    String next=BuildDocument.setGem(xml,group,index,"level",String.valueOf(level));
    return BuildDocument.setGem(next,group,index,"quality",String.valueOf(quality));
  }
}
