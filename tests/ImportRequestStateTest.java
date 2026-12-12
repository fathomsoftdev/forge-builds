package com.forge.builds;

/** Request acceptance and completion must never consume a newer shared build. */
public final class ImportRequestStateTest {
  private static int passed,failed;
  private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
  private static void test(String name,Runnable body){
    try{body.run();passed++;System.out.println("PASS: "+name);}
    catch(Throwable error){failed++;System.err.println("FAIL: "+name+": "+error);}
  }
  private static void rejects(Runnable body){try{body.run();}catch(IllegalArgumentException expected){return;}throw new AssertionError("Empty input must be rejected without losing an existing request");}
  private static void startupAndBusy(){
    ImportRequestState state=new ImportRequestState();
    String original="  https://pobb.in/startup\n";
    long serial=state.offer(original);
    check(state.begin(false,false)==null,"Startup defers import instead of consuming it");
    check(state.begin(true,true)==null,"An unrelated calculation defers import instead of consuming it");
    check(original.equals(state.retainedInput())&&state.hasPending(),"Deferred input stays intact and pending");
    ImportRequestState.Request request=state.begin(true,false);
    check(request!=null&&request.serial==serial&&original.equals(request.input),"The accepted request preserves the exact supplied text");
    check(state.isRunning()&&!state.hasPending(),"Accepted work remains running through the controller's full load/save");
    check(original.equals(state.retainedInput()),"Beginning an import does not clear retry text");
    check(state.begin(true,false)==null,"The same import cannot start twice while running");
  }
  private static void latestQueuedWins(){
    ImportRequestState state=new ImportRequestState();
    long first=state.offer("https://pobb.in/first");
    long latest=state.offer("https://pobb.in/latest");
    check(latest>first&&!state.isCurrent(first)&&state.isCurrent(latest),"Each offered intent has its own increasing serial");
    ImportRequestState.Request request=state.begin(true,false);
    check(request!=null&&request.serial==latest&&"https://pobb.in/latest".equals(request.input),"Only the latest deferred intent starts");
  }
  private static void staleCompletionReleasesWithoutClearing(){
    ImportRequestState state=new ImportRequestState();
    long old=state.offer("https://pobb.in/old");state.begin(true,false);
    long current=state.offer("https://pobb.in/new");
    check(!state.isCurrent(old)&&state.isCurrent(current),"A newer intent invalidates the old network result before engine load");
    check(state.begin(true,false)==null,"A newer request does not run alongside an active import");
    check(!state.finish(old,true),"The old success cannot close the latest request's sheet");
    check(!state.isRunning()&&state.hasPending()&&"https://pobb.in/new".equals(state.retainedInput()),"Old completion releases its slot and preserves the new input");
    ImportRequestState.Request next=state.begin(true,false);
    check(next!=null&&next.serial==current,"Controller can drain the latest request after old completion");
    check(!state.finish(old,false)&&state.isRunning(),"Repeated stale callbacks cannot release the new running request");
    check(state.finish(current,true),"Only current success completes the requested import");
    check(!state.isRunning()&&!state.hasPending()&&state.retainedInput().isEmpty(),"Only current success consumes retained text");
  }
  private static void failuresRetainWithoutAutoRetry(){
    ImportRequestState state=new ImportRequestState();String input="  copied code\n";
    long serial=state.offer(input);state.begin(true,false);
    check(state.finish(serial,false),"Current failure belongs to the current visible request");
    check(input.equals(state.retainedInput())&&!state.isRunning()&&!state.hasPending(),"Failure retains text without silently retrying");
    check(state.begin(true,false)==null,"An engine-ready event cannot retry a failed input automatically");
    long retry=state.offer(state.retainedInput());
    check(retry>serial&&state.begin(true,false).serial==retry,"User retry creates a new request with preserved input");
  }
  private static void unknownCompletionCannotConsumePending(){
    ImportRequestState state=new ImportRequestState();long serial=state.offer("pending");
    check(!state.finish(serial,true),"A request that never began cannot complete");
    check(state.hasPending()&&"pending".equals(state.retainedInput()),"Unstarted completion does not consume pending input");
    state.begin(true,false);
    check(!state.finish(serial+1,true)&&state.isRunning(),"Unknown completion cannot release active work");
  }
  private static void interruptionRequeuesAndInvalidates(){
    ImportRequestState state=new ImportRequestState();long previous=state.offer("restart me");state.begin(true,false);
    state.interrupt();
    check(!state.isCurrent(previous)&&!state.isRunning()&&state.hasPending(),"Engine restart invalidates the old serial and requeues its input");
    check("restart me".equals(state.retainedInput()),"Restart retains original input");
    ImportRequestState.Request retry=state.begin(true,false);
    check(retry!=null&&retry.serial>previous,"Restarted work receives a fresh serial");
    check(!state.finish(previous,true)&&state.isRunning(),"Late pre-restart callbacks cannot consume restarted work");
    check(state.finish(retry.serial,true),"Restarted request can succeed normally");
  }
  private static void interruptionRetainsLatestAndFailures(){
    ImportRequestState state=new ImportRequestState();long active=state.offer("old");state.begin(true,false);
    long latest=state.offer("latest");state.interrupt();
    ImportRequestState.Request request=state.begin(true,false);
    check(request!=null&&"latest".equals(request.input)&&request.serial>latest,"Restart retains the latest queued intent, not the interrupted old one");
    check(!state.finish(active,true),"Interrupted old completion is stale");
    state.finish(request.serial,false);state.interrupt();
    check("latest".equals(state.retainedInput())&&!state.hasPending(),"An unrelated engine restart retains a failed draft without retrying it");
    check(state.begin(true,false)==null,"Restart cannot silently schedule a request that already failed");
  }
  private static void emptyInputCannotEraseRequest(){
    ImportRequestState state=new ImportRequestState();long serial=state.offer("keep this");
    rejects(()->state.offer(null));rejects(()->state.offer(" \n\t "));
    check(state.isCurrent(serial)&&"keep this".equals(state.retainedInput())&&state.hasPending(),"Empty clipboard/share attempts cannot replace a supplied input");
    ImportRequestState empty=new ImportRequestState();empty.interrupt();
    check(!empty.hasPending()&&!empty.isRunning()&&empty.retainedInput().isEmpty(),"Restart with no import does not invent one");
  }
  public static void main(String[] args){
    test("startup and busy states preserve exact queued input",ImportRequestStateTest::startupAndBusy);
    test("the latest deferred intent wins",ImportRequestStateTest::latestQueuedWins);
    test("stale completion releases only its slot and cannot consume newer input",ImportRequestStateTest::staleCompletionReleasesWithoutClearing);
    test("failure retains retry text without an automatic loop",ImportRequestStateTest::failuresRetainWithoutAutoRetry);
    test("unknown and unstarted completions cannot consume a request",ImportRequestStateTest::unknownCompletionCannotConsumePending);
    test("engine interruption requeues retained input with a fresh serial",ImportRequestStateTest::interruptionRequeuesAndInvalidates);
    test("engine retry retains the latest input across an interrupted request",ImportRequestStateTest::interruptionRetainsLatestAndFailures);
    test("empty submissions cannot erase a supplied request",ImportRequestStateTest::emptyInputCannotEraseRequest);
    if(failed!=0)throw new AssertionError(failed+" import request regressions failed; "+passed+" passed");
    System.out.println("PASS: all "+passed+" import request regressions");
  }
}
