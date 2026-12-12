package com.forge.builds;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.util.ArrayDeque;
import java.util.HashMap;
import org.json.JSONObject;

/** Invisible on-device calculation runtime; every visible screen is native. */
public final class EngineBridge {
  public interface Callback {void accept(JSONObject response);}
  public interface Listener {void ready();void progress(String message);void failed(String message);}
  private final WebView view;
  private final Handler ui=new Handler(Looper.getMainLooper());
  private final ArrayDeque<Job> queue=new ArrayDeque<>();
  private Job current;private int sequence;private boolean hostReady,closed;private String failure="";private Runnable watchdog;private final Listener listener;
  private static final class Job{String id;JSONObject request;Callback callback;}
  public EngineBridge(Activity context,Listener listener){
    this.listener=listener;view=new WebView(context);
    view.setAlpha(0);view.setImportantForAccessibility(WebView.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    view.getSettings().setJavaScriptEnabled(true);
    view.getSettings().setAllowFileAccess(false);view.getSettings().setAllowContentAccess(false);
    view.getSettings().setDomStorageEnabled(false);
    view.addJavascriptInterface(new Object(){@JavascriptInterface public void onMessage(String message){ui.post(()->receive(message));}},"NativeEngine");
    view.setWebViewClient(new WebViewClient(){
      @Override public boolean onRenderProcessGone(WebView v,android.webkit.RenderProcessGoneDetail detail){ui.post(()->fault("The calculation runtime stopped. Retry to reopen your saved build."));return true;}
      @Override public void onReceivedError(WebView v,WebResourceRequest request,android.webkit.WebResourceError error){if(request.isForMainFrame())ui.post(()->fault("The on-device calculation runtime could not load."));}
      @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest request){
        try{
          if(!"engine.forge.invalid".equals(request.getUrl().getHost())||!"https".equals(request.getUrl().getScheme()))return denied();
          String path=request.getUrl().getPath();
          if(path==null||path.contains("..")||path.contains("\\"))return denied();
          if(path.startsWith("/"))path=path.substring(1);
          String mime=path.endsWith(".wasm")?"application/wasm":path.endsWith(".js")||path.endsWith(".mjs")?"text/javascript":path.endsWith(".html")?"text/html":path.endsWith(".json")?"application/json":"application/octet-stream";
          return new WebResourceResponse(mime,"UTF-8",context.getAssets().open(path));
        }catch(Exception ex){return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",new HashMap<>(),new ByteArrayInputStream(new byte[0]));}
      }
      @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){return true;}
      private WebResourceResponse denied(){return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",new HashMap<>(),new ByteArrayInputStream(new byte[0]));}
    });
  }
  public WebView runtimeView(){return view;}
  public void start(){arm(180000,"The calculation runtime did not start. Retry, or check that Android System WebView is up to date.");view.loadUrl("https://engine.forge.invalid/engine/index.html");}
  public void call(String type,JSONObject arguments,Callback callback){
    if(closed||!failure.isEmpty())return;
    try{
      Job job=new Job();job.id=String.valueOf(++sequence);job.request=arguments==null?new JSONObject():new JSONObject(arguments.toString());
      if("loadBuild".equals(type)){
        String tree=BuildDocument.treeVersion(job.request.getString("xml"),"1_0");
        job.request.put("ruleset",tree.startsWith("0_")?"legacy":"launch");
      }
      job.request.put("type",type);job.request.put("_id",job.id);job.callback=callback;queue.add(job);pump();
    }catch(Exception ex){fault(ex.getMessage());}
  }
  private void cancelWatchdog(){if(watchdog!=null)ui.removeCallbacks(watchdog);watchdog=null;}
  private void arm(long milliseconds,String message){cancelWatchdog();watchdog=()->fault(message);ui.postDelayed(watchdog,milliseconds);}
  private void fault(String message){if(closed||!failure.isEmpty())return;failure=message==null?"Calculation runtime stopped":message;cancelWatchdog();hostReady=false;current=null;queue.clear();listener.failed(failure);}
  private void pump(){if(closed||!failure.isEmpty()||!hostReady||current!=null||queue.isEmpty())return;current=queue.remove();arm(120000,"The calculation did not finish. Retry to reopen your saved build.");view.evaluateJavascript("window.sendToEngine("+current.request.toString()+")",null);}
  private void receive(String text){
    if(closed||!failure.isEmpty())return;
    try{
      JSONObject r=new JSONObject(text);String type=r.optString("type");
      if(type.equals("hostReady")){cancelWatchdog();hostReady=true;call("init",null,response->{if(response.optBoolean("success"))listener.ready();else fault("The local PoB engine could not start");});return;}
      if(type.equals("log")){listener.progress(r.optString("message"));return;}
      if(type.equals("nodePowerProgress")){listener.progress("Checking passives: "+r.optInt("processed")+" / "+r.optInt("total"));return;}
      if(type.equals("fatal")){fault(r.optString("message"));return;}
      if(current!=null&&current.id.equals(r.optString("_id"))){cancelWatchdog();Job finished=current;current=null;if(finished.callback!=null)finished.callback.accept(r);pump();}
    }catch(Exception ex){fault("Calculation response: "+ex.getMessage());}
  }
  public void close(){if(closed)return;closed=true;hostReady=false;cancelWatchdog();current=null;queue.clear();view.removeJavascriptInterface("NativeEngine");view.stopLoading();view.destroy();}
}
