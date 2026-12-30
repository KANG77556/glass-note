package kr.glassnote.app;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
/** Optional host test using Robolectric android-all's real AOSP DOM classes.
 * Add the Android-all jar to the runtime classpath, not the packaged APK. */
public class AndroidLibcoreHwpxTest{
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 public static void main(String[] args)throws Exception{
  System.setProperty("javax.xml.parsers.DocumentBuilderFactory","org.apache.harmony.xml.parsers.DocumentBuilderFactoryImpl");
  check(DocumentBuilderFactory.newInstance().getClass().getName().equals("org.apache.harmony.xml.parsers.DocumentBuilderFactoryImpl"),"AOSP DOM factory");
  try{DocumentBuilderFactory.newInstance().setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);throw new AssertionError("unexpected support");}
  catch(ParserConfigurationException expected){System.out.println("AOSP parser reproduces unsupported feature");}
  boolean layout=args.length>0;int expectedCells=layout?Integer.parseInt(args[1]):4;
  Path out=layout?Paths.get(args[2]):Paths.get("build/libcore-platform.hwpx");
  List<HwpxWriter.Block> blocks=layout?FormDocument.blocks("",Files.readString(Paths.get(args[0]))):Arrays.asList(HwpxWriter.Block.text("가상 시험",true),HwpxWriter.Block.table(new String[][]{{"시간",""},{"장소","교실"}},new int[]{14000,28000},new int[]{3000,3000}));
  try(OutputStream o=Files.newOutputStream(out)){
   HwpxWriter.write(Files.newInputStream(Paths.get("assets/hwpx/skeleton.hwpx")),o,blocks);
  }
  try(ZipFile z=new ZipFile(out.toFile())){
   DocumentBuilderFactory f=DocumentBuilderFactory.newDefaultInstance();f.setNamespaceAware(true);
   Document sec=f.newDocumentBuilder().parse(z.getInputStream(z.getEntry("Contents/section0.xml")));
   check(sec.getElementsByTagNameNS("http://www.hancom.co.kr/hwpml/2011/paragraph","tc").getLength()==expectedCells,"AOSP-created cells");
   Document header=f.newDocumentBuilder().parse(z.getInputStream(z.getEntry("Contents/header.xml")));
   String ns="http://www.hancom.co.kr/hwpml/2011/head";
   for(String name:new String[]{"charProperties","paraProperties","borderFills"}){
    Element e=(Element)header.getElementsByTagNameNS(ns,name).item(0);
    int children=0;for(Node n=e.getFirstChild();n!=null;n=n.getNextSibling())if(n.getNodeType()==Node.ELEMENT_NODE)children++;
    check(Integer.parseInt(e.getAttribute("itemCnt"))==children,"snapshot count "+name);
   }
  }
  System.out.println("Actual AOSP Android 17 DOM HWPX compatibility checks passed (host JVM)");
 }
}
