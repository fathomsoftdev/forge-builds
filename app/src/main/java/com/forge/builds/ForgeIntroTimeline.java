package com.forge.builds;

/** Small, platform-independent launch policy and visual sequence. */
public final class ForgeIntroTimeline {
  public static final long DURATION_MS=4600;
  public static final class Frame {
    public final float fire,words,smoke,cover;
    public final boolean finished;
    Frame(float fire,float words,float smoke,float cover,boolean finished){this.fire=fire;this.words=words;this.smoke=smoke;this.cover=cover;this.finished=finished;}
  }
  private ForgeIntroTimeline(){}
  public static boolean shouldShow(boolean fresh,boolean importing,boolean skip){return fresh&&!importing&&!skip;}
  public static Frame at(long elapsed,boolean reducedMotion){
    if(reducedMotion||elapsed>=DURATION_MS)return new Frame(0,0,1,0,true);
    float time=Math.max(0,elapsed);
    float fire=ease(time,0,650)*(1-ease(time,2900,4050));
    float words=ease(time,750,1500);
    float smoke=ease(time,2850,4200);
    float cover=1-ease(time,4200,DURATION_MS);
    return new Frame(fire,words,smoke,cover,false);
  }
  private static float ease(float value,float start,float end){float t=Math.max(0,Math.min(1,(value-start)/(end-start)));return t*t*(3-2*t);}
}
