package com.forge.builds;
import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.UUID;
import org.json.JSONObject;

final class BuildStore {
  private final File root;private final Context c;
  BuildStore(Context c){this.c=c;root=new File(c.getFilesDir(),"builds");root.mkdirs();}
  String newId(){return UUID.randomUUID().toString();}
  private File file(String id){if(!id.matches("[0-9a-f-]{36}"))throw new IllegalArgumentException("Invalid saved-build ID");return new File(root,id+".json");}
  void save(String id,String name,String xml,String source)throws Exception{
    BuildCodec.parse(xml);JSONObject j=new JSONObject();j.put("id",id);j.put("name",name);j.put("xml",xml);j.put("source",source);j.put("savedAt",System.currentTimeMillis());
    AtomicFile f=new AtomicFile(file(id));FileOutputStream out=null;
    try{out=f.startWrite();out.write(j.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}catch(Exception e){if(out!=null)f.failWrite(out);throw e;}
    c.getSharedPreferences("builds",0).edit().putString("last",id).apply();
  }
  JSONObject read(String id)throws Exception{return new JSONObject(new String(Files.readAllBytes(file(id).toPath()),StandardCharsets.UTF_8));}
  String last(){return c.getSharedPreferences("builds",0).getString("last",null);}
  ArrayList<JSONObject> list(){ArrayList<JSONObject> out=new ArrayList<>();File[] files=root.listFiles((d,n)->n.endsWith(".json"));if(files==null)return out;Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());for(File f:files)try{out.add(new JSONObject(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8)));}catch(Exception ignored){}return out;}
}
