package kr.glassnote.app;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
public class DenseFormTest {
 static final String HP="http://www.hancom.co.kr/hwpml/2011/paragraph",HH="http://www.hancom.co.kr/hwpml/2011/head";
 static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
 static Element child(Element e,String ns,String name){return (Element)e.getElementsByTagNameNS(ns,name).item(0);}
 static Element style(Document d,String type,String id){NodeList n=d.getElementsByTagNameNS(HH,type);for(int i=0;i<n.getLength();i++){Element e=(Element)n.item(i);if(id.equals(e.getAttribute("id")))return e;}throw new AssertionError("style missing");}
 public static void main(String[] args)throws Exception{
  final int rows=16,cols=4;
  String[][] cells=new String[rows][cols];int[][] rs=new int[rows][cols],cs=new int[rows][cols];
  for(int r=0;r<rows;r++)for(int c=0;c<cols;c++){cells[r][c]="";rs[r][c]=cs[r][c]=1;}
  cells[0]=new String[]{"부서","직명","성명","업무 분장"};
  for(int r=1;r<rows;r++){cells[r][1]="담당";cells[r][2]="가상 "+r;cells[r][3]="가상 업무 일정 관리, 교육 자료 준비, 행사 지원, 시설 점검, 회의 자료 정리, 관련 문서 작성과 협의, 운영 계획 및 진행 상황 확인";}
  int[][] groups={{1,4},{5,2},{7,5},{12,1},{13,3}};
  for(int[] g:groups){cells[g[0]][0]="부서 "+g[0];rs[g[0]][0]=g[1];for(int r=g[0]+1;r<g[0]+g[1];r++)rs[r][0]=cs[r][0]=0;}
  int[] heights=new int[rows];Arrays.fill(heights,2400);
  Path p=Paths.get("build/dense-form.hwpx");try(OutputStream o=Files.newOutputStream(p)){HwpxWriter.write(Files.newInputStream(Paths.get("assets/hwpx/skeleton.hwpx")),o,Arrays.asList(HwpxWriter.Block.text("가상 업무 분장",false),HwpxWriter.Block.table(cells,new int[]{3900,4300,5000,29320},heights,rs,cs)));}
  try(ZipFile z=new ZipFile(p.toFile())){
   DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);
   Document d=f.newDocumentBuilder().parse(z.getInputStream(z.getEntry("Contents/section0.xml")));Document h=f.newDocumentBuilder().parse(z.getInputStream(z.getEntry("Contents/header.xml")));
   Element table=(Element)d.getElementsByTagNameNS(HP,"tbl").item(0);
   check(table.getAttribute("rowCnt").equals("16")&&table.getAttribute("colCnt").equals("4"),"16x4");
   NodeList n=table.getElementsByTagNameNS(HP,"tc");check(n.getLength()==54,"merged cells"); // 64 minus 10 covered
   Element body=(Element)n.item(5);
   Element para=child(body,HP,"p"),run=child(body,HP,"run");
   Element ch=style(h,"charPr",run.getAttribute("charPrIDRef")),pp=style(h,"paraPr",para.getAttribute("paraPrIDRef"));
   check(Integer.parseInt(ch.getAttribute("height"))<=850,"compact cell type");
   check(child(pp,HH,"align").getAttribute("horizontal").equals("LEFT"),"body left aligned");
   check(table.getAttribute("repeatHeader").equals("1"),"repeat header if paginated");
   check(((Element)n.item(0)).getAttribute("header").equals("1"),"header row marked");
  }
  System.out.println("Dense HWPX 6 checks passed");
 }
}
