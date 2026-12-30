package kr.glassnote.app;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.json.*;
public class MergedFormTest {
 static final String HP="http://www.hancom.co.kr/hwpml/2011/paragraph";
 static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
 static Element child(Element e,String name){return (Element)e.getElementsByTagNameNS(HP,name).item(0);}
 static void write(String layout,Path out)throws Exception{
  try(OutputStream o=Files.newOutputStream(out)){HwpxWriter.write(Files.newInputStream(Paths.get("assets/hwpx/skeleton.hwpx")),o,FormDocument.blocks("원본",layout));}
 }
 public static void main(String[] args)throws Exception{
  String layout=Files.readString(Paths.get(args.length>0?args[0]:"build/merged-layout.json"));
  Path out=Paths.get("build/merged-form.hwpx");write(layout,out);
  try(ZipFile z=new ZipFile(out.toFile())){
   DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);
   Document d=f.newDocumentBuilder().parse(z.getInputStream(z.getEntry("Contents/section0.xml")));
   Element table=(Element)d.getElementsByTagNameNS(HP,"tbl").item(0);
   check(table.getAttribute("rowCnt").equals("4")&&table.getAttribute("colCnt").equals("4"),"4x4 grid");
   NodeList cells=table.getElementsByTagNameNS(HP,"tc");check(cells.getLength()==12,"12 physical editable cells");
   boolean heading=false,label=false,blank=false;
   for(int i=0;i<cells.getLength();i++){
    Element c=(Element)cells.item(i),a=child(c,"cellAddr"),s=child(c,"cellSpan");
    if(a.getAttribute("rowAddr").equals("0")&&a.getAttribute("colAddr").equals("0")){check(s.getAttribute("colSpan").equals("4"),"heading merge");check(c.getTextContent().equals("업무 신청서"),"heading text");heading=true;}
    if(a.getAttribute("rowAddr").equals("1")&&a.getAttribute("colAddr").equals("0")){check(s.getAttribute("rowSpan").equals("2"),"label merge");check(c.getTextContent().equals("신청인"),"label text");label=true;}
    if(a.getAttribute("rowAddr").equals("1")&&a.getAttribute("colAddr").equals("2")){check(c.getTextContent().isEmpty(),"blank editable");blank=true;}
   }
   check(heading&&label&&blank,"three fields");
  }
  JSONObject bad=new JSONObject(layout);
  bad.getJSONArray("tables").getJSONObject(0).getJSONArray("rows").getJSONArray(0).getJSONObject(0).put("colSpan",5);
  try{write(bad.toString(),Paths.get("build/invalid-merge.hwpx"));throw new AssertionError("out-of-bounds merge exported");}catch(IOException expected){}
  JSONObject lost=new JSONObject(layout);
  lost.getJSONArray("tables").getJSONObject(0).getJSONArray("rows").getJSONArray(0).getJSONObject(1).put("text","must not disappear");
  try{write(lost.toString(),Paths.get("build/invalid-merge.hwpx"));throw new AssertionError("covered cell content lost");}catch(IOException expected){}
  System.out.println("Merged HWPX: 10 checks passed");
 }
}
