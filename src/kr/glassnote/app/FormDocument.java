package kr.glassnote.app;

import org.json.*;
import java.io.IOException;
import java.util.*;

/** Adapts the on-device OCR layout to editable HWPX blocks, never sends it to a service. */
final class FormDocument {
    private static final class Positioned {
        final double y,x; final HwpxWriter.Block block;
        Positioned(double y,double x,HwpxWriter.Block block){this.y=y;this.x=x;this.block=block;}
    }
    static boolean hasTable(String layout){
        try{return new JSONObject(layout).getJSONArray("tables").length()>0;}catch(JSONException e){return false;}
    }
    static String summary(String layout){
        if(layout.isEmpty())return "이전 기록 또는 글자만 수정한 기록입니다. 사진을 다시 읽으면 양식 복원 정보를 만들 수 있어요.";
        try{
            JSONObject p=new JSONObject(layout);JSONArray grids=p.getJSONArray("tables");int n=0,merged=0;
            for(int i=0;i<grids.length();i++){JSONArray rows=grids.getJSONObject(i).getJSONArray("rows");for(int j=0;j<rows.length();j++){JSONArray row=rows.getJSONArray(j);for(int c=0;c<row.length();c++){JSONObject cell=row.getJSONObject(c);if(!cell.optBoolean("covered")){n++;if(cell.optInt("rowSpan",1)>1||cell.optInt("colSpan",1)>1)merged++;}}}}
            return "표 "+grids.length()+"개 · 셀 "+n+"개 · 병합 "+merged+"개 · 문단/글자 영역 "+p.getJSONArray("blocks").length()+"개"
              +(p.optBoolean("review")?"\n확인이 필요한 글자 또는 표 경계가 있습니다.":"")+(grids.length()==0?"\n표가 보이는 문서라면 정면에서 다시 찍어 주세요. 글자는 그대로 내보낼 수 있습니다.":"")+"\n병합표와 빈 칸을 원본과 대조하세요. 불명확한 선, 글꼴, 직인·손글씨는 정확히 복원되지 않을 수 있습니다.";
        }catch(JSONException e){return "양식 정보를 읽을 수 없습니다. 사진을 다시 읽어 주세요.";}
    }
    static List<HwpxWriter.Block> blocks(String text,String layout)throws IOException{
        if(layout.isEmpty()){
            List<HwpxWriter.Block> out=new ArrayList<>();
            for(String line:text.split("\\n",-1))out.add(HwpxWriter.Block.text(line,false));
            return out;
        }
        try{
            JSONObject form=new JSONObject(layout);double width=form.getDouble("width");if(width<=0||!Double.isFinite(width))throw new IOException("양식 너비 오류");
            JSONArray bs=form.getJSONArray("blocks"),ts=form.getJSONArray("tables");
            if(bs.length()>3000||ts.length()>50)throw new IOException("너무 복잡한 양식");
            List<Positioned> order=new ArrayList<>();
            List<JSONObject> words=new ArrayList<>();
            for(int i=0;i<bs.length();i++)words.add(bs.getJSONObject(i));
            // Existing OCR reading order is restored for fragments belonging to one text line.
            words.sort(Comparator.comparingDouble(b->b.optDouble("y")));
            for(int i=0;i<words.size();){
                JSONObject first=words.get(i++);List<JSONObject> row=new ArrayList<>();row.add(first);
                boolean title="title".equals(first.optString("role"));
                while(i<words.size()){
                    JSONObject next=words.get(i);
                    if(title!="title".equals(next.optString("role"))||Math.abs(next.optDouble("y")-first.optDouble("y"))>=.45*Math.min(first.optDouble("h"),next.optDouble("h")))break;
                    row.add(next);i++;
                }
                row.sort(Comparator.comparingDouble(b->b.optDouble("x")));
                StringBuilder line=new StringBuilder();for(JSONObject b:row){if(line.length()>0)line.append("  ");line.append(b.getString("text"));}
                order.add(new Positioned(first.getDouble("y"),row.get(0).getDouble("x"),HwpxWriter.Block.text(line.toString(),title)));
            }
            for(int t=0;t<ts.length();t++){
                JSONObject g=ts.getJSONObject(t);JSONArray xs=g.getJSONArray("x"),ys=g.getJSONArray("y"),rr=g.getJSONArray("rows");
                int rows=ys.length()-1,cols=xs.length()-1;if(rows<1||rows>80||cols<1||cols>30||rr.length()!=rows)throw new IOException("표 구조 오류");
                String[][] cells=new String[rows][cols];int[][] rowSpans=new int[rows][cols],colSpans=new int[rows][cols];int[] w=new int[cols],h=new int[rows];
                double gridW=xs.getDouble(cols)-xs.getDouble(0);if(gridW<=0||!Double.isFinite(gridW))throw new IOException("표 너비 오류");
                boolean dense=rows>=10&&cols>=4;int tw=dense?HwpxWriter.PAGE_WIDTH:Math.min(HwpxWriter.PAGE_WIDTH,Math.max(9000,(int)Math.round(HwpxWriter.PAGE_WIDTH*gridW/width)));
                int used=0;for(int c=0;c<cols;c++){double ratio=(xs.getDouble(c+1)-xs.getDouble(c))/gridW;if(ratio<=0||!Double.isFinite(ratio))throw new IOException("셀 너비 오류");w[c]=c==cols-1?tw-used:Math.max(100,(int)Math.floor(tw*ratio));used+=w[c];}
                for(int r=0;r<rows;r++){
                    JSONArray a=rr.getJSONArray(r);if(a.length()!=cols)throw new IOException("셀 수 오류");
                    h[r]=Math.max(dense?1600:2200,Math.min(dense?8000:12000,(int)Math.round(tw*(ys.getDouble(r+1)-ys.getDouble(r))/gridW)));
                    if(ys.getDouble(r+1)<=ys.getDouble(r))throw new IOException("셀 높이 오류");
                    for(int c=0;c<cols;c++){
                        JSONObject cell=a.getJSONObject(c);cells[r][c]=cell.getString("text");
                        if(cell.optBoolean("covered")){rowSpans[r][c]=0;colSpans[r][c]=0;if(!cells[r][c].isEmpty())throw new IOException("병합 셀에 숨은 글자");}
                        else{rowSpans[r][c]=cell.optInt("rowSpan",1);colSpans[r][c]=cell.optInt("colSpan",1);if(rowSpans[r][c]<1||colSpans[r][c]<1)throw new IOException("잘못된 병합 범위");}
                    }
                }
                order.add(new Positioned(ys.getDouble(0),xs.getDouble(0),HwpxWriter.Block.table(cells,w,h,rowSpans,colSpans)));
            }
            order.sort(Comparator.comparingDouble((Positioned v)->v.y).thenComparingDouble(v->v.x));
            List<HwpxWriter.Block> out=new ArrayList<>();for(Positioned p:order)out.add(p.block);return out;
        }catch(JSONException e){throw new IOException("양식 구조 오류",e);}
    }
}
