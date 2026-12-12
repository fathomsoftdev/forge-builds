package com.forge.builds;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Searchable native replacement/add picker with the same offline artwork. */
final class GemPicker {
  interface Choice {void select(JSONObject gem);}
  static void show(Context context,GemIcons icons,String title,JSONArray gems,boolean supports,Choice choice){
    Ui ui=new Ui(context);Dialog dialog=new Dialog(context,android.R.style.Theme_Material_NoActionBar);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
    LinearLayout box=ui.column();box.setPadding(ui.dp(16),ui.dp(8),ui.dp(16),ui.dp(8));ui.add(box,ui.title(title));
    box.setOnApplyWindowInsetsListener((view,insets)->{box.setPadding(ui.dp(16)+insets.getStableInsetLeft(),ui.dp(8)+insets.getStableInsetTop(),ui.dp(16)+insets.getStableInsetRight(),ui.dp(8)+insets.getStableInsetBottom());return insets;});
    EditText search=ui.input("Search gems");search.setSingleLine(true);ui.add(box,search);ui.gap(box,8);
    ArrayList<JSONObject> all=new ArrayList<>(),filtered=new ArrayList<>();
    for(int i=0;i<gems.length();i++){JSONObject gem=gems.optJSONObject(i);if(gem!=null)all.add(gem);}filtered.addAll(all);
    ListView list=new ListView(context);list.setDividerHeight(ui.dp(1));
    BaseAdapter adapter=new BaseAdapter(){
      public int getCount(){return filtered.size();}public JSONObject getItem(int position){return filtered.get(position);}public long getItemId(int position){return position;}
      public View getView(int position,View recycled,ViewGroup parent){
        JSONObject gem=getItem(position);LinearLayout row=ui.row();row.setPadding(ui.dp(6),ui.dp(8),ui.dp(6),ui.dp(8));row.setMinimumHeight(ui.dp(64));
        Bitmap bitmap=icons.get(gem.optString("iconName",gem.optString("name")));
        if(bitmap!=null){ImageView image=new ImageView(context);image.setImageBitmap(bitmap);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(image,new LinearLayout.LayoutParams(ui.dp(44),ui.dp(44)));}
        else{TextView missing=ui.text(gem.optString("symbol","?"),22,Ui.MUTED);missing.setGravity(Gravity.CENTER);missing.setBackground(ui.shape(Ui.BG,8));row.addView(missing,new LinearLayout.LayoutParams(ui.dp(44),ui.dp(44)));}
        LinearLayout text=ui.column();text.setPadding(ui.dp(12),0,0,0);ui.add(text,ui.text(gem.optString("name"),16,Ui.TEXT));
        ui.add(text,ui.text(gem.optString("subtitle",supports?"Support gem":"Active skill"),12,Ui.MUTED));row.addView(text,new LinearLayout.LayoutParams(0,-2,1));return row;
      }
    };
    list.setAdapter(adapter);FrameLayout frame=new FrameLayout(context);frame.addView(list,new FrameLayout.LayoutParams(-1,-1));
    TextView empty=ui.text("No gems match your search.",16,Ui.MUTED);empty.setGravity(Gravity.CENTER);frame.addView(empty,new FrameLayout.LayoutParams(-1,-1));list.setEmptyView(empty);
    box.addView(frame,new LinearLayout.LayoutParams(-1,0,1));ui.gap(box,8);ui.add(box,ui.button("Cancel",dialog::dismiss));dialog.setContentView(box);
    list.setOnItemClickListener((parent,view,position,id)->{JSONObject gem=filtered.get(position);dialog.dismiss();choice.select(gem);});
    search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){String query=s.toString().trim().toLowerCase(Locale.ROOT);filtered.clear();for(JSONObject gem:all)if(gem.optString("name").toLowerCase(Locale.ROOT).contains(query))filtered.add(gem);adapter.notifyDataSetChanged();}public void afterTextChanged(Editable value){}});
    dialog.show();dialog.getWindow().setLayout(-1,-1);dialog.getWindow().setBackgroundDrawable(new ForgeBackdrop());dialog.getWindow().setStatusBarColor(Ui.BG);dialog.getWindow().setNavigationBarColor(Ui.BG);dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
  }
}
