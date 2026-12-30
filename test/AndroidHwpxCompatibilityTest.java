package kr.glassnote.app;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
/** Reproduces the Android libcore factory's limited supported features on host JDK.
 *  The delegate does real DOM parsing; only feature support is restricted. */
public class AndroidHwpxCompatibilityTest {
 public static class AndroidLikeFactory extends DocumentBuilderFactory {
  private final DocumentBuilderFactory delegate=DocumentBuilderFactory.newDefaultInstance();
  public DocumentBuilder newDocumentBuilder()throws ParserConfigurationException{
   delegate.setNamespaceAware(isNamespaceAware());return delegate.newDocumentBuilder();
  }
  public void setAttribute(String n,Object v){throw new IllegalArgumentException(n);}
  public Object getAttribute(String n){throw new IllegalArgumentException(n);}
  public boolean getFeature(String n)throws ParserConfigurationException{throw new ParserConfigurationException(n);}
  public void setFeature(String n,boolean v)throws ParserConfigurationException{throw new ParserConfigurationException(n);}
 }
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
 public static void main(String[] args)throws Exception{
  System.setProperty("javax.xml.parsers.DocumentBuilderFactory",AndroidLikeFactory.class.getName());
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  HwpxWriter.write(Files.newInputStream(Paths.get("assets/hwpx/skeleton.hwpx")),out,Arrays.asList(
   HwpxWriter.Block.text("행사 일정 <&>",true),
   HwpxWriter.Block.table(new String[][]{{"시간","내용","장소"},{"","가상 일정","교실"}},new int[]{10000,22000,10000},new int[]{3000,3000})));
  check(out.size()>1000,"nonempty HWPX");
  Map<String,byte[]> files=new LinkedHashMap<>();
  try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))){for(ZipEntry e;(e=z.getNextEntry())!=null;)files.put(e.getName(),z.readAllBytes());}
  check(files.containsKey("Contents/section0.xml"),"section exists");
  DocumentBuilderFactory f=DocumentBuilderFactory.newDefaultInstance();f.setNamespaceAware(true);
  Document d=f.newDocumentBuilder().parse(new ByteArrayInputStream(files.get("Contents/section0.xml")));
  check(d.getElementsByTagNameNS("http://www.hancom.co.kr/hwpml/2011/paragraph","tc").getLength()==6,"table preserved");
  check(d.getDocumentElement().getTextContent().contains("행사 일정 <&>"),"text preserved");
  // Malicious replacement template XML must still be refused; not interpreted.
  files.put("Contents/section0.xml",("<?xml version=\"1.0\"?><!DOCTYPE root [<!ENTITY ext SYSTEM \"file:///etc/passwd\">]><root>&ext;</root>").getBytes("UTF-8"));
  ByteArrayOutputStream bad=new ByteArrayOutputStream();
  try(ZipOutputStream z=new ZipOutputStream(bad)){for(Map.Entry<String,byte[]> e:files.entrySet()){z.putNextEntry(new ZipEntry(e.getKey()));z.write(e.getValue());z.closeEntry();}}
  try{HwpxWriter.write(new ByteArrayInputStream(bad.toByteArray()),new ByteArrayOutputStream(),Collections.singletonList(HwpxWriter.Block.text("x",false)));throw new AssertionError("unsafe DTD accepted");}catch(IOException expected){}
  // Android returns snapshot NodeLists for tag queries, unlike a live Xerces list.
  Document snap=f.newDocumentBuilder().newDocument();Element root=snap.createElement("root");snap.appendChild(root);
  Node n1=root.appendChild(snap.createElement("remove")),n2=root.appendChild(snap.createElement("remove"));
  NodeList fixed=new NodeList(){public int getLength(){return 2;}public Node item(int i){return i==0?n1:i==1?n2:null;}};
  java.lang.reflect.Method m=HwpxWriter.class.getDeclaredMethod("remove",NodeList.class);m.setAccessible(true);m.invoke(null,fixed);
  check(!root.hasChildNodes(),"snapshot nodes removed");
  System.out.println("Android restricted parser, snapshot node removal and DTD rejection: 6 checks passed");
 }
}
