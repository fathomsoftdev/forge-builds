package com.forge.builds;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class BuildImporter {
  private BuildImporter(){}
  static String load(String input)throws Exception{
    String value=BuildLinks.normalize(input);
    if(!value.regionMatches(true,0,"https://",0,8)&&!value.regionMatches(true,0,"pob2://",0,7)){
      try{return BuildCodec.decode(value);}catch(IllegalArgumentException error){
        if(value.startsWith("<"))throw error;
        throw new IllegalArgumentException("Could not read this PoB code: "+error.getMessage()+". Copy the complete PoB2 build code and try again.",error);
      }
    }
    String endpoint=BuildLinks.endpoint(value),body=fetch(endpoint);
    if(endpoint.startsWith("https://poe.ninja/")&&!endpoint.contains("/poe2/pob/raw/")){
      Matcher tags=Pattern.compile("<input\\b[^>]*>",Pattern.CASE_INSENSITIVE).matcher(body);
      while(tags.find()){String tag=tags.group();if(tag.toLowerCase(Locale.ROOT).contains("import code for path of building")){
        Matcher m=Pattern.compile("\\bvalue=[\"']([^\"']+)[\"']").matcher(tag);if(m.find())return BuildCodec.decode(m.group(1));}}
      Matcher field=Pattern.compile("\"pathOfBuildingExport\"\\s*:\\s*\"([A-Za-z0-9_+/=\\-]+)\"").matcher(body);
      if(field.find())return BuildCodec.decode(field.group(1));
      throw new IllegalArgumentException("This poe.ninja page did not include a PoB build. Paste its copied PoB code instead.");
    }
    return BuildCodec.decode(body);
  }
  private static String fetch(String url)throws Exception{
    String next=url;
    for(int redirects=0;redirects<4;redirects++){
      URI uri=new URI(next);String host=uri.getHost();
      if(!"https".equals(uri.getScheme())||uri.getUserInfo()!=null||uri.getPort()!=-1||host==null||!(host.equals("pobb.in")||host.equals("pastebin.com")||host.equals("pob.awx.at")||host.equals("poe.ninja")||host.equals("maxroll.gg")||host.equals("poe2db.tw")))throw new IllegalArgumentException("Build link redirected to an unsupported location");
      HttpURLConnection c=(HttpURLConnection)new URL(next).openConnection();
      c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);c.setRequestProperty("User-Agent","Mozilla/5.0 (Android) ForgeBuilds/0.1");
      try{
        int status=c.getResponseCode();
        if(status>=300&&status<400){String location=c.getHeaderField("Location");if(location==null)throw new IllegalArgumentException("Invalid redirect");next=uri.resolve(location).toString();continue;}
        if(status!=200)throw new IllegalArgumentException("Build service returned HTTP "+status);
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
          byte[] chunk=new byte[8192];int n;while((n=in.read(chunk))!=-1){if(out.size()+n>BuildCodec.MAX_XML)throw new IllegalArgumentException("Build response exceeds the size limit");out.write(chunk,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
      }finally{c.disconnect();}
    }
    throw new IllegalArgumentException("Too many redirects in build link");
  }
}
