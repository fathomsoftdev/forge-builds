package com.forge.builds;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import org.json.JSONObject;

/** Offline authentic game artwork, decoded on demand with a bounded cache. */
final class GemIcons {
  private final Context context;
  private JSONObject names=new JSONObject();
  private final LruCache<String,Bitmap> images=new LruCache<String,Bitmap>(3*1024*1024){
    @Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}
  };
  GemIcons(Context context){
    this.context=context;
    try(InputStream in=context.getAssets().open("art/gems/index.json");ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
      byte[] buffer=new byte[4096];int count;while((count=in.read(buffer))!=-1)bytes.write(buffer,0,count);
      names=new JSONObject(bytes.toString("UTF-8"));
    }catch(Exception ignored){}
  }
  Bitmap get(String name){
    String file=names.optString(name,"");if(!file.matches("[A-Za-z0-9_-]+\\.webp"))return null;
    Bitmap existing=images.get(file);if(existing!=null)return existing;
    try(InputStream in=context.getAssets().open("art/gems/"+file)){
      BitmapFactory.Options options=new BitmapFactory.Options();options.inScaled=false;
      Bitmap decoded=BitmapFactory.decodeStream(in,null,options);
      if(decoded!=null)images.put(file,decoded);return decoded;
    }catch(Exception ignored){return null;}
  }
  void clear(){images.evictAll();}
}
