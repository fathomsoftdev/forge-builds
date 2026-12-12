package com.forge.builds;

/** A controller keeps the accepted serial active until loading and saving finish. */
public final class ImportRequestState {
  public static final class Request {
    public final long serial;
    public final String input;
    private Request(long serial,String input){this.serial=serial;this.input=input;}
  }
  private long nextSerial;
  private Request latest,running;
  private boolean pending;

  public synchronized long offer(String input){
    if(input==null||input.trim().isEmpty())throw new IllegalArgumentException("Paste a PoB link or build code first.");
    latest=new Request(++nextSerial,input);pending=true;
    return latest.serial;
  }
  public synchronized Request begin(boolean engineReady,boolean busy){
    if(!engineReady||busy||running!=null||!pending)return null;
    running=latest;pending=false;
    return running;
  }
  public synchronized boolean isCurrent(long serial){return latest!=null&&latest.serial==serial;}
  public synchronized boolean finish(long serial,boolean success){
    if(running==null||running.serial!=serial)return false;
    running=null;
    if(!isCurrent(serial))return false;
    if(success)latest=null;
    return true;
  }
  /** Restart requeues unfinished work; an already failed draft requires a user retry. */
  public synchronized void interrupt(){
    boolean unfinished=running!=null||pending;
    running=null;
    if(latest!=null&&unfinished){latest=new Request(++nextSerial,latest.input);pending=true;}
  }
  public synchronized String retainedInput(){return latest==null?"":latest.input;}
  public synchronized boolean hasPending(){return pending;}
  public synchronized boolean isRunning(){return running!=null;}
}
