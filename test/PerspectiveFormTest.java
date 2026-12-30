package kr.glassnote.app;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
public class PerspectiveFormTest {
 static final String HP="http://www.hancom.co.kr/hwpml/2011/paragraph";
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 public static void main(String[]args)throws Exception{
   System.setProperty("javax.xml.parsers.DocumentBuilderFactory",AndroidHwpxCompatibilityTest.AndroidLikeFactory.class.getName());
   boolean custom=args.length>0;
   Path input=Paths.get(custom?args[0]:"build/perspective-form-layout.json");
   String layout=Files.readString(input);
   int rows=custom?Integer.parseInt(args[1]):6,cols=3;
   List<HwpxWriter.Block> blocks=FormDocument.blocks("",layout);
   HwpxWriter.Block table=blocks.stream().filter(x->x.cells!=null).findFirst().orElseThrow();
   check(table.cells.length==rows&&table.cells[0].length==cols,"recognized matrix");
   Path output=custom?Paths.get(args[2]):Paths.get("build/perspective-form.hwpx");
   try(OutputStream o=Files.newOutputStream(output)){HwpxWriter.write(Files.newInputStream(Paths.get("assets/hwpx/skeleton.hwpx")),o,blocks);}
   try(ZipFile z=new ZipFile(output.toFile())){
     DocumentBuilderFactory f=DocumentBuilderFactory.newDefaultInstance();f.setNamespaceAware(true);
     Document d=f.newDocumentBuilder().parse(z.getInputStream(z.getEntry("Contents/section0.xml")));
     NodeList tables=d.getElementsByTagNameNS(HP,"tbl"),cells=d.getElementsByTagNameNS(HP,"tc");
     check(tables.getLength()==1,"table exists");
     check(cells.getLength()==rows*cols,"all editable cells");
     if(!custom){check(cells.item(0).getTextContent().contains("시간"),"heading retained");check(cells.item(cols).getTextContent().contains("08:00"),"time retained");}
   }
   System.out.println("Perspective OCR -> Android-compatible HWPX: "+ rows+"x"+cols+" editable cells preserved");
 }
}
