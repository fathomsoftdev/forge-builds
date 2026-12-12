package com.forge.builds;

public final class ForgeIntroTimelineTest {
  static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
  public static void main(String[] args){
    long firstFire=-1,firstWords=-1,firstSmoke=-1,readable=0;
    for(long time=0;time<=5000;time+=50){
      ForgeIntroTimeline.Frame frame=ForgeIntroTimeline.at(time,false);
      for(float value:new float[]{frame.fire,frame.words,frame.smoke,frame.cover})check(value>=0&&value<=1,"Frame opacity/progress must stay bounded");
      if(frame.fire>.05f&&firstFire<0)firstFire=time;
      if(frame.words>.05f&&firstWords<0)firstWords=time;
      if(frame.smoke>.01f&&firstSmoke<0)firstSmoke=time;
      if(frame.words>.98f&&frame.smoke<.01f)readable+=50;
    }
    check(firstFire>=0&&firstFire<firstWords,"Fire must appear before the words");
    check(firstWords<firstSmoke,"Words must appear before dissolving into smoke");
    check(readable>=1200,"The full phrase must remain readable for at least 1.2 seconds");
    check(ForgeIntroTimeline.at(5000,false).finished&&ForgeIntroTimeline.at(5000,false).cover==0,"The intro must finish and uncover the app within five seconds");
    check(ForgeIntroTimeline.at(0,true).finished&&ForgeIntroTimeline.at(0,true).cover==0,"Disabled animations must reach the app immediately");
    check(ForgeIntroTimeline.shouldShow(true,false,false),"Normal fresh launch shows the opening");
    check(!ForgeIntroTimeline.shouldShow(false,false,false),"Restoring an activity must not replay the opening");
    check(!ForgeIntroTimeline.shouldShow(true,true,false),"Shared-build imports bypass the opening");
    check(!ForgeIntroTimeline.shouldShow(true,false,true),"Explicit skip bypasses the opening");
    System.out.println("PASS: fire/text/smoke order, readable hold, bounded handoff, reduced motion and launch policy");
  }
}
