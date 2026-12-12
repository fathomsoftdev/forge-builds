package com.forge.builds;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** PoB's native zlib/base64 format, with bounded decoding and no XML entities. */
public final class BuildCodec {
  public static final int MAX_XML=8*1024*1024;
  public static final int MAX_INPUT=2*1024*1024;
  private BuildCodec() {}
  public static String decode(String value) {
    if(value==null||value.length()>MAX_XML)throw new IllegalArgumentException("Build input is too large");
    String text=value.trim();
    if(text.startsWith("<")){parse(text);return text;}
    if(text.length()>MAX_INPUT)throw new IllegalArgumentException("Build code is too large");
    Inflater inflater=new Inflater();
    try {
      byte[] bytes=Base64.getUrlDecoder().decode(text.replaceAll("\\s+","").replace('+','-').replace('/','_'));
      inflater.setInput(bytes);
      ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] chunk=new byte[8192];
      while(!inflater.finished()){
        int n=inflater.inflate(chunk);
        if(n==0)throw new IllegalArgumentException("Build code is incomplete or invalid");
        if(out.size()+n>MAX_XML)throw new IllegalArgumentException("Expanded build exceeds the size limit");
        out.write(chunk,0,n);
      }
      String xml=new String(out.toByteArray(),StandardCharsets.UTF_8);parse(xml);return xml;
    }catch(IllegalArgumentException ex){throw ex;}catch(Exception ex){throw new IllegalArgumentException("Not a valid PoB2 build code",ex);}
    finally{inflater.end();}
  }
  public static String encode(String xml){
    parse(xml);
    try{
      ByteArrayOutputStream out=new ByteArrayOutputStream();
      try(DeflaterOutputStream stream=new DeflaterOutputStream(out)){stream.write(xml.getBytes(StandardCharsets.UTF_8));}
      return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }catch(Exception ex){throw new IllegalArgumentException("Unable to export build",ex);}
  }
  public static Document parse(String xml){
    if(xml==null||xml.length()>MAX_XML||xml.toUpperCase(Locale.ROOT).contains("<!DOCTYPE"))
      throw new IllegalArgumentException("Invalid or unsafe build XML");
    try{
      DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();
      f.setExpandEntityReferences(false);f.setNamespaceAware(false);
      try{f.setFeature("http://xml.org/sax/features/external-general-entities",false);}catch(Exception ignored){}
      try{f.setFeature("http://xml.org/sax/features/external-parameter-entities",false);}catch(Exception ignored){}
      Document doc=f.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
      String root=doc.getDocumentElement().getTagName();
      if((!"PathOfBuilding".equals(root)&&!"PathOfBuilding2".equals(root))||doc.getElementsByTagName("Build").getLength()==0)
        throw new IllegalArgumentException("This file is not a Path of Building build");
      Element build=(Element)doc.getElementsByTagName("Build").item(0);
      if(build.getAttribute("targetVersion").startsWith("3_"))throw new IllegalArgumentException("This is a PoE1 build; import a PoE2 build instead");
      return doc;
    }catch(IllegalArgumentException ex){throw ex;}catch(Exception ex){throw new IllegalArgumentException("Build XML is malformed",ex);}
  }
}
