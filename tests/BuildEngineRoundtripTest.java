package com.forge.builds;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.charset.StandardCharsets;
import org.w3c.dom.Element;
public final class BuildEngineRoundtripTest {
  public static void main(String[] args)throws Exception {
    String original=new String(Files.readAllBytes(Paths.get(args.length>0?args[0]:"tests/fixtures/reference.xml")),StandardCharsets.UTF_8);
    String exported=new String(Files.readAllBytes(Paths.get(args.length>1?args[1]:"build/engine-reference-export.xml")),StandardCharsets.UTF_8);
    original=BuildDocument.edit(original,d->{d.getDocumentElement().setAttribute("futureExtension","keep");Element gem=(Element)BuildDocument.group(d,1).getElementsByTagName("Gem").item(0);gem.setAttribute("futureGemExtension","keep");});
    String merged=BuildDocument.mergePreserved(original,exported);
    org.w3c.dom.Document complete=BuildCodec.parse(merged),normalized=BuildCodec.parse(exported);
    if(complete.getElementsByTagName("Gem").getLength()!=normalized.getElementsByTagName("Gem").getLength())throw new AssertionError("Normalization changed the real build's gem count: merged "+complete.getElementsByTagName("Gem").getLength()+", engine "+normalized.getElementsByTagName("Gem").getLength());
    if(!complete.getDocumentElement().getAttribute("futureExtension").equals("keep"))throw new AssertionError("Root metadata lost");
    if(!((Element)BuildDocument.group(complete,1).getElementsByTagName("Gem").item(0)).getAttribute("futureGemExtension").equals("keep"))throw new AssertionError("Real gem extension lost");
    if(original.contains("futureTransfer=")){
      if(!((Element)BuildDocument.group(complete,5).getElementsByTagName("Gem").item(2)).getAttribute("futureTransfer").equals("source"))throw new AssertionError("Moved gem lost its unknown metadata during real engine normalization");
      if(!((Element)BuildDocument.group(complete,4).getElementsByTagName("Gem").item(1)).getAttribute("futureTransfer").equals("destination"))throw new AssertionError("Swapped duplicate support lost its unknown metadata");
    }
    Files.write(Paths.get(args.length>2?args[2]:"build/native-preserved.xml"),merged.getBytes(StandardCharsets.UTF_8));
    System.out.println("PASS: actual engine export normalizes through native XML preservation without duplicating gems");
  }
}
