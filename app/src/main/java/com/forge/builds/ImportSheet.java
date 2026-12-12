package com.forge.builds;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URI;
import java.util.Locale;

/** Native import UI. The controller owns asynchronous work and closes on success. */
public final class ImportSheet {
  public interface Handler {
    void importText(String text);
    void openFile();
  }
  private final Context context;
  private final Handler handler;
  private final Dialog dialog;
  private final EditText input;
  private final TextView detected,status;
  private final LinearLayout statusRow;
  private final ProgressBar progress;
  private final Button submit,paste,file;
  private Runnable onDismiss;
  private boolean working,completed;

  public static ImportSheet show(Context context,Handler handler){return show(context,"",handler);}
  public static ImportSheet show(Context context,String initial,Handler handler){
    ImportSheet sheet=new ImportSheet(context,initial,handler);
    sheet.dialog.show();
    Window window=sheet.dialog.getWindow();
    if(window!=null)window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
    return sheet;
  }
  private ImportSheet(Context context,String initial,Handler handler){
    if(handler==null)throw new IllegalArgumentException("An import handler is required");
    this.context=context;this.handler=handler;
    Ui u=new Ui(context);
    dialog=new Dialog(context,android.R.style.Theme_Material_NoActionBar);
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
    dialog.setCanceledOnTouchOutside(false);
    LinearLayout root=u.column();root.setBackgroundColor(Ui.BG);root.setFitsSystemWindows(true);
    root.setFocusableInTouchMode(true);
    LinearLayout header=u.row();header.setPadding(u.dp(18),u.dp(14),u.dp(14),u.dp(10));
    LinearLayout titles=u.column();
    TextView brand=u.text("FORGE  /  BUILDS",12,Ui.ACCENT);brand.setLetterSpacing(.14f);brand.setTypeface(Typeface.DEFAULT,Typeface.BOLD);u.add(titles,brand);
    TextView title=u.text("Import build",25,Ui.TEXT);title.setTypeface(Typeface.create("serif",Typeface.BOLD));title.setPadding(0,u.dp(5),0,0);u.add(titles,title);
    header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
    Button close=u.button("Close",this::dismiss);close.setContentDescription("Close import; keep the supplied input");header.addView(close);u.add(root,header);
    View divider=new View(context);divider.setBackgroundColor(Ui.EDGE);root.addView(divider,new LinearLayout.LayoutParams(-1,u.dp(1)));

    // All input and actions share the scroll area so they remain reachable above a keyboard.
    ScrollView scroll=new ScrollView(context);scroll.setFillViewport(true);scroll.setClipToPadding(false);
    scroll.setPadding(u.dp(18),u.dp(12),u.dp(18),u.dp(24));
    LinearLayout body=u.column();
    TextView explanation=u.body("Bring a build into your workshop. Paste one PoB share link or a copied build code, or open a build file.");u.add(body,explanation);
    u.gap(body,14);
    input=u.input("PoB link, build code or XML");input.setId(View.generateViewId());
    input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    input.setGravity(Gravity.TOP|Gravity.START);input.setMinLines(4);input.setMaxLines(9);
    input.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    TextView label=u.label("Link or build code");label.setLabelFor(input.getId());u.add(body,label);u.add(body,input);
    detected=u.text("",13,Ui.MUTED);detected.setPadding(0,u.dp(10),0,u.dp(6));
    detected.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);u.add(body,detected);
    u.gap(body,8);

    statusRow=u.row();statusRow.setPadding(0,u.dp(8),0,u.dp(12));statusRow.setVisibility(View.GONE);
    progress=new ProgressBar(context);progress.setIndeterminate(true);progress.setIndeterminateTintList(ColorStateList.valueOf(Ui.ACCENT));
    LinearLayout.LayoutParams spinner=new LinearLayout.LayoutParams(u.dp(24),u.dp(24));spinner.rightMargin=u.dp(12);statusRow.addView(progress,spinner);
    status=u.text("",14,Ui.TEXT);status.setLineSpacing(u.dp(3),1);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    statusRow.addView(status,new LinearLayout.LayoutParams(0,-2,1));u.add(body,statusRow);

    submit=u.primary("Import build",this::submit);u.add(body,submit);u.gap(body,10);
    LinearLayout alternatives=u.row();
    paste=u.button("Paste & import",this::pasteAndImport);file=u.button("Open file",this::openFile);
    LinearLayout.LayoutParams pasteLayout=new LinearLayout.LayoutParams(0,-2,1);pasteLayout.rightMargin=u.dp(5);alternatives.addView(paste,pasteLayout);
    LinearLayout.LayoutParams fileLayout=new LinearLayout.LayoutParams(0,-2,1);fileLayout.leftMargin=u.dp(5);alternatives.addView(file,fileLayout);u.add(body,alternatives);
    u.gap(body,16);u.add(body,u.text("Your input stays here if an import needs another try.",13,Ui.MUTED));
    scroll.addView(body,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    dialog.setContentView(root,new LinearLayout.LayoutParams(-1,-1));
    Window window=dialog.getWindow();
    if(window!=null){
      window.setBackgroundDrawable(new ColorDrawable(Ui.BG));window.setStatusBarColor(Ui.BG);window.setNavigationBarColor(Ui.BG);
      window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    dialog.setOnDismissListener(ignored->{if(!completed&&onDismiss!=null)onDismiss.run();});
    input.addTextChangedListener(new TextWatcher(){
      public void beforeTextChanged(CharSequence text,int start,int count,int after){}
      public void onTextChanged(CharSequence text,int start,int before,int count){updateDetected();if(!working)statusRow.setVisibility(View.GONE);}
      public void afterTextChanged(Editable text){}
    });
    input.setOnEditorActionListener((view,action,event)->{if(action==EditorInfo.IME_ACTION_DONE){submit();return true;}return false;});
    setInput(initial);root.requestFocus();
  }
  public String input(){return input.getText().toString();}
  public void setInput(String value){input.setText(value==null?"":value);input.setSelection(input.length());updateDetected();}
  /** Called for a user dismissal; successful complete() does not restore a finished draft. */
  public void setOnDismiss(Runnable action){onDismiss=action;}
  public boolean isShowing(){return dialog.isShowing();}
  public void dismiss(){dialog.dismiss();}
  public void complete(){completed=true;dialog.dismiss();}
  public void setProgress(String message){
    working=true;setActionsEnabled(false);statusRow.setVisibility(View.VISIBLE);progress.setVisibility(View.VISIBLE);status.setTextColor(Ui.TEXT);
    status.setText(message==null||message.isEmpty()?"Importing build…":message);
  }
  public void setError(String message){
    working=false;setActionsEnabled(true);statusRow.setVisibility(View.VISIBLE);progress.setVisibility(View.GONE);status.setTextColor(Ui.RED);
    status.setText(message==null||message.isEmpty()?"The build could not be imported. Check the link or code and try again.":message);
  }
  private void setActionsEnabled(boolean enabled){
    input.setEnabled(enabled);submit.setEnabled(enabled);paste.setEnabled(enabled);file.setEnabled(enabled);
    submit.setAlpha(enabled?1f:.55f);paste.setAlpha(enabled?1f:.55f);file.setAlpha(enabled?1f:.55f);
  }
  private void submit(){
    if(working)return;
    String supplied=input();
    try{BuildLinks.normalize(supplied);setProgress("Preparing your import…");handler.importText(supplied);}
    catch(Exception error){setError(error.getMessage());}
  }
  private void pasteAndImport(){
    if(working)return;
    try{
      ClipboardManager clipboard=(ClipboardManager)context.getSystemService(Context.CLIPBOARD_SERVICE);
      ClipData clip=clipboard==null?null:clipboard.getPrimaryClip();
      CharSequence text=clip==null||clip.getItemCount()==0?null:clip.getItemAt(0).coerceToText(context);
      if(text==null||text.toString().trim().isEmpty()){setError("The clipboard is empty. Copy a PoB link or build code, then try again.");return;}
      setInput(text.toString());submit();
    }catch(Exception error){setError("The clipboard could not be read. Paste a PoB link or code into the field and try again.");}
  }
  private void openFile(){if(!working)try{handler.openFile();}catch(Exception error){setError(error.getMessage());}}
  private void updateDetected(){
    String supplied=input();
    if(supplied.trim().isEmpty()){detected.setText("PoB share links, copied codes and XML are supported.");return;}
    try{
      String normalized=BuildLinks.normalize(supplied);
      if(normalized.startsWith("<"))detected.setText("Detected: Path of Building XML");
      else if(normalized.regionMatches(true,0,"https://",0,8)||normalized.regionMatches(true,0,"pob2://",0,7)){
        URI uri=new URI(normalized);String host=uri.getHost();
        if("pobbin".equalsIgnoreCase(host))host="pobb.in";else if("poeninja".equalsIgnoreCase(host))host="poe.ninja";
        detected.setText("Detected: "+host.toLowerCase(Locale.ROOT)+" build link");
      }else detected.setText("This input will be read as a PoB build code.");
    }catch(Exception error){detected.setText(error.getMessage()==null?"Paste one complete PoB share link or build code.":error.getMessage());}
  }
}
