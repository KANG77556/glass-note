package kr.glassnote.app;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.json.*;
public class FormDocumentTest {
 static final String HP="http://www.hancom.co.kr/hwpml/2011/paragraph";
 static void check(boolean x,String msg){if(!x)throw new AssertionError(msg);}
 public static void main(String[] args)throws Exception{
  JSONObject scan=new JSONObject(new String(Files.readAllBytes(Paths.get("build/scan-form-ocr.json")),"UTF-8"));
  String layout=scan.getJSONObject("layout").toString();
  check(FormDocument.hasTable(layout),"table found");
  List<HwpxWriter.Block> b=FormDocument.blocks(scan.getString("text"),layout);
  boolean title=false;HwpxWriter.Block table=null;
  for(HwpxWriter.Block x:b){if(x.title&&x.text.contains("신청서"))title=true;if(x.cells!=null)table=x;}
  check(title,"recognized title");check(table!=null&&table.cells.length==4&&table.cells[0].length==2,"4x2 table");
  check(table.cells[0][0].equals("성명")&&table.cells[0][1].isEmpty()&&table.cells[2][1].equals("자료 정리"),"cell structure");
  try(OutputStream file=Files.newOutputStream(Paths.get("build/업무노트-스캔양식-예시.hwpx"))){
    HwpxWriter.write(Files.newInputStream(Paths.get("assets/hwpx/skeleton.hwpx")),file,b);
  }
  try(ZipFile z=new ZipFile("build/업무노트-스캔양식-예시.hwpx")){
    DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);
    Document d=f.newDocumentBuilder().parse(z.getInputStream(z.getEntry("Contents/section0.xml")));
    check(d.getElementsByTagNameNS(HP,"tc").getLength()==8,"native HWPX cells");
    check(d.getElementsByTagNameNS(HP,"tc").item(1).getTextContent().isEmpty(),"blank preserved");
    check(d.getDocumentElement().getTextContent().contains("자료 정리"),"real OCR content preserved");
  }
  List<HwpxWriter.Block> corrected=FormDocument.blocks("고친 글자","");check(corrected.size()==1&&corrected.get(0).text.equals("고친 글자"),"corrected text fallback");
  try{FormDocument.blocks("원본","invalid");throw new AssertionError("invalid JSON must not export");}catch(IOException expected){}
  System.out.println("FormDocument actual OCR -> HWPX: 9 checks passed");
 }
}
