const {test} = require('node:test');
const assert = require('node:assert/strict');
const {structure} = require('../assets/ocr/layout.js');
const block=(text,x,y,w,h,score=0.99)=>({text,x,y,w,h,a:0,score});
function page(grid=true){
  const width=600,height=800,data=new Uint8ClampedArray(width*height*4).fill(255);
  function line(x1,y1,x2,y2){
    for(let y=y1;y<=y2;y++)for(let x=x1;x<=x2;x++){const p=(y*width+x)*4;data[p]=data[p+1]=data[p+2]=0;}
  }
  if(grid){for(const y of [250,300,350,400])line(100,y,500,y+1); for(const x of [100,220,500])line(x,250,x+1,400);}
  return {width,height,data};
}
test('title and paragraph retained, empty cells and rows preserved',()=>{
 const p=structure(page(),[block('신청서',300,100,100,25),block('제출 안내',180,170,140,14),block('성명',150,275,60,12),block('연락처',150,325,60,12),block('가상 자료',350,325,90,12),block('확인',150,375,60,12),block('비고',140,465,45,14)]);
 assert.equal(p.tables.length,1);
 assert.deepEqual(p.tables[0].rows.map(r=>r.map(c=>c.text)),[['성명',''],['연락처','가상 자료'],['확인','']]);
 assert.equal(p.blocks.find(b=>b.text==='신청서').role,'title');
 assert.deepEqual(p.blocks.map(b=>b.text),['신청서','제출 안내','비고']);
});
test('ordinary aligned text is not invented as a table',()=>{
 const p=structure(page(false),[block('제목',300,100,90,25),block('항목',150,275,60,12),block('내용',350,275,80,12),block('다음 항목',150,325,80,12),block('다음 내용',350,325,80,12)]);
 assert.equal(p.tables.length,0);assert.equal(p.blocks.length,5);
});
test('uncertain OCR is never silently dropped from layout',()=>{
 const p=structure(page(false),[block('확인 필요',200,100,80,15,0.4)]);
 assert.equal(p.blocks[0].text,'확인 필요');assert.equal(p.blocks[0].review,true);
});
test('blank photo makes no fictional content',()=>{
 const p=structure(page(false),[]);assert.deepEqual(p.blocks,[]);assert.deepEqual(p.tables,[]);
});
test('small camera tilt is deskewed from OCR orientation',()=>{
 const raw=page(), {width,height}=raw, data=new Uint8ClampedArray(raw.data.length).fill(255);
 const a=.04,c=Math.cos(a),s=Math.sin(a),cx=width/2,cy=height/2;
 for(let y=0;y<height;y++)for(let x=0;x<width;x++){
   const u=Math.round((x-cx)*c+(y-cy)*s+cx),v=Math.round(-(x-cx)*s+(y-cy)*c+cy);
   if(u>=0&&u<width&&v>=0&&v<height)data.set(raw.data.subarray((v*width+u)*4,(v*width+u)*4+4),(y*width+x)*4);
 }
 function moved(b){return {...b,x:(b.x-cx)*c-(b.y-cy)*s+cx,y:(b.x-cx)*s+(b.y-cy)*c+cy,a};}
 const p=structure({width,height,data},[block('가상 업무 신청서',300,100,220,25),block('항목',150,275,60,12),block('자료',350,325,90,12)].map(moved));
 assert.equal(p.tables.length,1);assert.equal(p.tables[0].rows[0][0].text,'항목');assert.equal(p.tables[0].rows[1][1].text,'자료');
});
