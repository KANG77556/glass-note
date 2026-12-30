package kr.glassnote.app;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;

/** Offline HWPX package writer. Uses a licensed empty template; no network or Android dependency. */
final class HwpxWriter {
    private static final String HP="http://www.hancom.co.kr/hwpml/2011/paragraph";
    private static final String HH="http://www.hancom.co.kr/hwpml/2011/head";
    static final int PAGE_WIDTH=42520;
    static final class Block {
        String text; boolean title; String[][] cells; int[] widths, heights; int[][] rowSpans,colSpans;
        static Block text(String text,boolean title){Block b=new Block();b.text=text;b.title=title;return b;}
        static Block table(String[][] cells,int[] widths,int[] heights){Block b=new Block();b.cells=cells;b.widths=widths;b.heights=heights;return b;}
        static Block table(String[][] cells,int[] widths,int[] heights,int[][] rowSpans,int[][] colSpans){Block b=table(cells,widths,heights);b.rowSpans=rowSpans;b.colSpans=colSpans;return b;}
    }
    private int next=1, titlePara,titleChar,border,cellPara,densePara,denseChar;
    private final Document section,header;
    private HwpxWriter(Document section,Document header){this.section=section;this.header=header;}
    static void write(InputStream template,OutputStream destination,List<Block> blocks)throws IOException{
        Map<String,byte[]> files=new LinkedHashMap<>();
        try(ZipInputStream in=new ZipInputStream(template)){
            for(ZipEntry e;(e=in.getNextEntry())!=null;){ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){bytes.write(b,0,n);if(bytes.size()>5_000_000)throw new IOException("template entry too large");}files.put(e.getName(),bytes.toByteArray());}
        }
        if(!Arrays.equals(files.get("mimetype"),"application/hwp+zip".getBytes(StandardCharsets.UTF_8)))throw new IOException("HWPX template invalid");
        try{
            DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setNamespaceAware(true);
            DocumentBuilder p=f.newDocumentBuilder();
            Document sec=parseTemplate(p,files.get("Contents/section0.xml"));
            Document head=parseTemplate(p,files.get("Contents/header.xml"));
            HwpxWriter w=new HwpxWriter(sec,head);w.prepare();
            StringBuilder summary=new StringBuilder();
            for(Block b:blocks){if(b.cells!=null){w.table(b);for(String[] row:b.cells){for(String cell:row)summary.append(cell).append('\t');summary.append('\n');}}
                else {sec.getDocumentElement().appendChild(w.paragraph(b.text,b.title));summary.append(b.text).append('\n');}}
            files.put("Contents/section0.xml",xml(sec));files.put("Contents/header.xml",xml(head));
            files.put("Preview/PrvText.txt",summary.toString().getBytes(StandardCharsets.UTF_8));
            Document meta=parseTemplate(p,files.get("Contents/content.hpf"));
            String opf="http://www.idpf.org/2007/opf/";
            Element mt=(Element)meta.getElementsByTagNameNS(opf,"title").item(0);
            if(mt!=null)mt.setTextContent(blocks.isEmpty()||blocks.get(0).cells!=null?"업무 노트":clean(blocks.get(0).text));
            NodeList fields=meta.getElementsByTagNameNS(opf,"meta");
            for(int i=0;i<fields.getLength();i++){
                Element e=(Element)fields.item(i);String name=e.getAttribute("name");
                if(name.equals("creator")||name.equals("lastsaveby"))e.setTextContent("업무 노트");
                if(name.equals("CreatedDate")||name.equals("ModifiedDate"))e.setTextContent(java.time.Instant.now().toString());
                if(name.equals("date"))e.setTextContent("");
            }
            files.put("Contents/content.hpf",xml(meta));
        } catch(ParserConfigurationException|org.xml.sax.SAXException|TransformerException|RuntimeException e){throw new IOException("문서 작성 실패",e);}
        try(ZipOutputStream out=new ZipOutputStream(destination)){
            byte[] mime=files.remove("mimetype");CRC32 crc=new CRC32();crc.update(mime);ZipEntry entry=new ZipEntry("mimetype");entry.setMethod(ZipEntry.STORED);entry.setSize(mime.length);entry.setCompressedSize(mime.length);entry.setCrc(crc.getValue());out.putNextEntry(entry);out.write(mime);out.closeEntry();
            for(Map.Entry<String,byte[]> f:files.entrySet()){out.putNextEntry(new ZipEntry(f.getKey()));out.write(f.getValue());out.closeEntry();}
        }
    }
    /** Bundled template XML only. Android's DOM factory does not support
     * Xerces disallow-doctype-decl. Reject DTD/entity declarations before parsing
     * and reject any external resolution; decode strictly as UTF-8 to prevent
     * encoding-based bypass of the lexical check. */
    private static Document parseTemplate(DocumentBuilder p,byte[] bytes)throws IOException,org.xml.sax.SAXException{
        if(bytes==null)throw new IOException("HWPX 템플릿 구성 파일 없음");
        String xml=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        if(xml.startsWith("\uFEFF"))xml=xml.substring(1);
        if(xml.contains("<!DOCTYPE")||xml.contains("<!ENTITY")||xml.indexOf(0)>=0)throw new IOException("HWPX 템플릿 DTD 금지");
        p.setEntityResolver((publicId,systemId)->{throw new org.xml.sax.SAXException("외부 엔티티 금지");});
        return p.parse(new org.xml.sax.InputSource(new StringReader(xml)));
    }
    private static byte[] xml(Document d)throws TransformerException{
        Transformer t=TransformerFactory.newInstance().newTransformer();t.setOutputProperty(OutputKeys.ENCODING,"UTF-8");
        ByteArrayOutputStream b=new ByteArrayOutputStream();t.transform(new DOMSource(d),new StreamResult(b));return b.toByteArray();
    }
    private static Element el(Document d,String ns,String name,String...attrs){Element e=d.createElementNS(ns,name);for(int i=0;i<attrs.length;i+=2)e.setAttribute(attrs[i],attrs[i+1]);return e;}
    private Element hp(String name,String...attrs){return el(section,HP,"hp:"+name,attrs);}
    private static Element append(Element parent,Element child){parent.appendChild(child);return child;}
    private static void remove(NodeList list){
        // Works for both Android snapshot lists and desktop live lists.
        List<Node> nodes=new ArrayList<>();for(int i=0;i<list.getLength();i++)nodes.add(list.item(i));
        for(Node n:nodes)if(n!=null&&n.getParentNode()!=null)n.getParentNode().removeChild(n);
    }
    private Element cloneStyle(String type,String parentType,int source){
        Element owner=(Element)header.getElementsByTagNameNS(HH,parentType).item(0);
        NodeList list=owner.getElementsByTagNameNS(HH,type);
        int max=-1;Element old=null;for(int i=0;i<list.getLength();i++){Element e=(Element)list.item(i);int id=Integer.parseInt(e.getAttribute("id"));max=Math.max(max,id);if(id==source)old=e;}
        if(old==null)throw new IllegalStateException(type);
        int count=list.getLength();Element copy=(Element)old.cloneNode(true);copy.setAttribute("id",String.valueOf(max+1));owner.appendChild(copy);owner.setAttribute("itemCnt",String.valueOf(count+1));return copy;
    }
    private void prepare(){
        remove(section.getElementsByTagNameNS(HP,"linesegarray"));
        Element para=cloneStyle("paraPr","paraProperties",0);titlePara=Integer.parseInt(para.getAttribute("id"));
        ((Element)para.getElementsByTagNameNS(HH,"align").item(0)).setAttribute("horizontal","CENTER");
        Element ch=cloneStyle("charPr","charProperties",0);titleChar=Integer.parseInt(ch.getAttribute("id"));ch.setAttribute("height","1600");
        Element cp=cloneStyle("paraPr","paraProperties",0);cellPara=Integer.parseInt(cp.getAttribute("id"));
        ((Element)cp.getElementsByTagNameNS(HH,"align").item(0)).setAttribute("horizontal","LEFT");
        Element dp=cloneStyle("paraPr","paraProperties",0);densePara=Integer.parseInt(dp.getAttribute("id"));
        ((Element)dp.getElementsByTagNameNS(HH,"align").item(0)).setAttribute("horizontal","LEFT");
        dp.setAttribute("snapToGrid","0");
        NodeList spacing=dp.getElementsByTagNameNS(HH,"lineSpacing");
        for(int i=0;i<spacing.getLength();i++)((Element)spacing.item(i)).setAttribute("value","130");
        Element dc=cloneStyle("charPr","charProperties",0);denseChar=Integer.parseInt(dc.getAttribute("id"));dc.setAttribute("height","800");
        Element fill=cloneStyle("borderFill","borderFills",1);border=Integer.parseInt(fill.getAttribute("id"));
        for(String edge:new String[]{"leftBorder","rightBorder","topBorder","bottomBorder"})((Element)fill.getElementsByTagNameNS(HH,edge).item(0)).setAttribute("type","SOLID");
    }
    private Element paragraph(String text,boolean title){return paragraph(text,title?titlePara:0,title?titleChar:0);}
    private Element paragraph(String text,int para,int ch){
        Element p=hp("p","id",String.valueOf(next++),"paraPrIDRef",String.valueOf(para),"styleIDRef","0","pageBreak","0","columnBreak","0","merged","0");
        Element run=append(p,hp("run","charPrIDRef",String.valueOf(ch)));
        Element t=append(run,hp("t"));t.setTextContent(clean(text));return p;
    }
    private static String clean(String s){StringBuilder b=new StringBuilder();if(s!=null)for(int i=0;i<s.length();){int x=s.codePointAt(i);i+=Character.charCount(x);if(x==9||x==10||x==13||x>=32&&x<=0xD7FF||x>=0xE000&&x<=0xFFFD||x>=0x10000&&x<=0x10FFFF)b.appendCodePoint(x);}return b.toString();}
    private void table(Block b){
        int rows=b.cells.length,cols=b.widths.length;if(rows<1||rows>80||cols<1||cols>30||b.heights.length!=rows)throw new IllegalArgumentException("table dimensions");
        boolean dense=rows>=10&&cols>=4;
        String horizontalMargin=dense?"250":"510",verticalMargin=dense?"100":"141";
        boolean headerRow=dense;for(int c=0;c<cols;c++)if(b.rowSpans!=null&&b.rowSpans[0][c]>1)headerRow=false;
        boolean[][] occupied=new boolean[rows][cols];
        for(int y=0;y<rows;y++){
            if(b.cells[y].length!=cols)throw new IllegalArgumentException("nonrectangular table");
            for(int x=0;x<cols;x++){
                int rs=b.rowSpans==null?1:b.rowSpans[y][x],cs=b.colSpans==null?1:b.colSpans[y][x];
                if(occupied[y][x]){
                    if(rs!=0||cs!=0||!b.cells[y][x].isEmpty())throw new IllegalArgumentException("overlapping or nonempty covered cell");
                    continue;
                }
                if(rs<1||cs<1||rs>rows-y||cs>cols-x)throw new IllegalArgumentException("invalid cell span");
                for(int r=y;r<y+rs;r++)for(int c=x;c<x+cs;c++){
                    if(occupied[r][c])throw new IllegalArgumentException("overlapping spans");
                    occupied[r][c]=true;
                }
            }
        }
        int totalW=0,totalH=0;for(int w:b.widths){if(w<100)throw new IllegalArgumentException("width");totalW+=w;}for(int h:b.heights){if(h<100)throw new IllegalArgumentException("height");totalH+=h;}if(totalW>PAGE_WIDTH)throw new IllegalArgumentException("table too wide");
        Element p=paragraph("",false);section.getDocumentElement().appendChild(p);Element run=(Element)p.getFirstChild();remove(run.getElementsByTagNameNS(HP,"t"));
        String edge=String.valueOf(border);
        Element table=append(run,hp("tbl","id",String.valueOf(100000+next++),"zOrder","0","numberingType","TABLE","textWrap","TOP_AND_BOTTOM","textFlow","BOTH_SIDES","lock","0","dropcapstyle","None","pageBreak","CELL","repeatHeader",headerRow?"1":"0","rowCnt",String.valueOf(rows),"colCnt",String.valueOf(cols),"cellSpacing","0","borderFillIDRef",edge,"noAdjust","0"));
        append(table,hp("sz","width",String.valueOf(totalW),"widthRelTo","ABSOLUTE","height",String.valueOf(totalH),"heightRelTo","ABSOLUTE","protect","0"));
        append(table,hp("pos","treatAsChar","1","affectLSpacing","0","flowWithText","1","allowOverlap","0","holdAnchorAndSO","0","vertRelTo","PARA","horzRelTo","PARA","vertAlign","TOP","horzAlign","LEFT","vertOffset","0","horzOffset","0"));
        append(table,hp("outMargin","left","0","right","0","top","0","bottom","0"));append(table,hp("inMargin","left",horizontalMargin,"right",horizontalMargin,"top",verticalMargin,"bottom",verticalMargin));
        for(int y=0;y<rows;y++){
            if(b.cells[y].length!=cols)throw new IllegalArgumentException("nonrectangular table");
            Element tr=append(table,hp("tr"));
            for(int x=0;x<cols;x++){
                int rs=b.rowSpans==null?1:b.rowSpans[y][x],cs=b.colSpans==null?1:b.colSpans[y][x];
                if(rs==0&&cs==0)continue;
                int sw=0,sh=0;for(int k=x;k<x+cs;k++)sw+=b.widths[k];for(int k=y;k<y+rs;k++)sh+=b.heights[k];
                Element tc=append(tr,hp("tc","name","","header",headerRow&&y==0?"1":"0","hasMargin","0","protect","0","editable","0","dirty","1","borderFillIDRef",edge));
                Element sub=append(tc,hp("subList","id","","textDirection","HORIZONTAL","lineWrap","BREAK","vertAlign","CENTER","linkListIDRef","0","linkListNextIDRef","0","textWidth","0","textHeight","0","hasTextRef","0","hasNumRef","0"));
                append(sub,paragraph(b.cells[y][x],dense?densePara:cellPara,dense?denseChar:0));
                append(tc,hp("cellAddr","colAddr",String.valueOf(x),"rowAddr",String.valueOf(y)));append(tc,hp("cellSpan","colSpan",String.valueOf(cs),"rowSpan",String.valueOf(rs)));append(tc,hp("cellSz","width",String.valueOf(sw),"height",String.valueOf(sh)));append(tc,hp("cellMargin","left",horizontalMargin,"right",horizontalMargin,"top",verticalMargin,"bottom",verticalMargin));
            }
        }
    }
}
