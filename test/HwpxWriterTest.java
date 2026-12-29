package kr.glassnote.app;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
public class HwpxWriterTest {
  static final String HP="http://www.hancom.co.kr/hwpml/2011/paragraph";
  static void ok(boolean x,String s){if(!x)throw new AssertionError(s);}
  public static void main(String[] a) throws Exception{
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    HwpxWriter.write(new FileInputStream("assets/hwpx/skeleton.hwpx"),out,Arrays.asList(
      HwpxWriter.Block.text("가상 신청서 <&>",true),
      HwpxWriter.Block.table(new String[][]{{"이름",""},{"연락처","가상 값"}},new int[]{12000,28000},new int[]{2200,2200}),
      HwpxWriter.Block.text("비고",false)));
    byte[] raw=out.toByteArray();ByteArrayInputStream in=new ByteArrayInputStream(raw);
    try(ZipInputStream z=new ZipInputStream(in)){
      ZipEntry e=z.getNextEntry();ok("mimetype".equals(e.getName())&&e.getMethod()==ZipEntry.STORED,"mimetype");
      Map<String,byte[]> files=new HashMap<>();files.put(e.getName(),z.readAllBytes());
      while((e=z.getNextEntry())!=null)files.put(e.getName(),z.readAllBytes());
      DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);
      Document d=f.newDocumentBuilder().parse(new ByteArrayInputStream(files.get("Contents/section0.xml")));
      NodeList tables=d.getElementsByTagNameNS(HP,"tbl"),cell=d.getElementsByTagNameNS(HP,"tc");
      ok(tables.getLength()==1&&cell.getLength()==4,"editable table 2x2");
      ok(cell.item(1).getTextContent().isEmpty(),"blank field preserved");
      ok(cell.item(3).getTextContent().equals("가상 값"),"cell contents");
      ok(d.getElementsByTagNameNS(HP,"t").item(1).getTextContent().equals("가상 신청서 <&>"),"title XML escape");
      ok(d.getElementsByTagNameNS(HP,"secPr").getLength()==1,"section settings");
      for(Map.Entry<String,byte[]> x:files.entrySet())if(x.getKey().endsWith(".xml")||x.getKey().endsWith(".hpf"))f.newDocumentBuilder().parse(new ByteArrayInputStream(x.getValue()));
      Files.createDirectories(Paths.get("build"));Files.write(Paths.get("build/scan-form-sample.hwpx"),raw);
      System.out.println("HWPX 7 checks passed");
    }
  }
}
