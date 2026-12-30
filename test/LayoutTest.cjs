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
function mergedPage(kind='valid'){
 const width=600,height=800,data=new Uint8ClampedArray(width*height*4).fill(255);
 const ink=(x1,y1,x2,y2)=>{for(let y=y1;y<=y2;y++)for(let x=x1;x<=x2;x++){const i=(y*width+x)*4;data[i]=data[i+1]=data[i+2]=0;}};
 const X=[80,190,300,410,520],Y=[220,280,340,400,460];
 for(const y of [220,280,400,460])ink(80,y,520,y+2);
 ink(190,340,520,342); // label is row-spanned
 for(const x of [80,520])ink(x,220,x+2,460);
 for(const x of [190,300,410])ink(x,280,x+2,460); // title is col-spanned
 if(kind==='ambiguous')ink(300,238,302,265); // partial line, not certain merge
 if(kind==='nonrectangular'){for(let y=280;y<340;y++)for(let x=190;x<=192;x++){const i=(y*width+x)*4;data[i]=data[i+1]=data[i+2]=255;}}
 return {width,height,data};
}
test('ruled Korean form preserves horizontal and vertical merged cells and blank editable fields',()=>{
 const p=structure(mergedPage(),[block('업무 신청서',300,250,140,16),block('신청인',120,340,72,12),block('성명',245,310,55,12),block('연락처',245,370,70,12),block('비고',120,430,50,12)]);
 assert.equal(p.tables.length,1);
 const rows=p.tables[0].rows;
 assert.equal(rows.length,4);assert.equal(rows[0][0].colSpan,4);assert.equal(rows[0][0].text,'업무 신청서');
 assert.equal(rows[0][1].covered,true);assert.equal(rows[1][0].rowSpan,2);assert.equal(rows[1][0].text,'신청인');
 assert.equal(rows[2][0].covered,true);assert.equal(rows[1][2].text,'');assert.equal(rows[2][1].text,'연락처');
 require('fs').mkdirSync('build',{recursive:true});require('fs').writeFileSync('build/merged-layout.json',JSON.stringify(p));
});
test('partially drawn dividing line is rejected rather than invented as a merge',()=>{
 const p=structure(mergedPage('ambiguous'),[block('확인 필요',300,250,100,14)]);
 assert.equal(p.tables.length,0);assert.equal(p.review,true);assert.equal(p.blocks[0].text,'확인 필요');
});

test('L-shaped missing rules do not create nonrectangular merged cells',()=>{
 const p=structure(mergedPage('nonrectangular'),[block('확인 필요',300,250,100,14)]);
 assert.equal(p.tables.length,0);assert.equal(p.review,true);assert.equal(p.blocks[0].text,'확인 필요');
});
test('perspective-distorted shadowed schedule preserves only a fully bounded three-column table',()=>{
 const width=600,height=800,data=new Uint8ClampedArray(width*height*4);
 for(let y=0;y<height;y++)for(let x=0;x<width;x++){const i=(y*width+x)*4;data[i]=data[i+1]=data[i+2]=230-Math.round(x/width*70);data[i+3]=255;}
 const tl=[65,170],tr=[525,155],bl=[85,565],br=[510,590];
 const mix=(a,b,t)=>[a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t];
 function stroke(a,b){const n=Math.ceil(Math.hypot(a[0]-b[0],a[1]-b[1]));for(let i=0;i<=n;i++){const [u,v]=mix(a,b,i/n);for(let dx=-1;dx<=1;dx++)for(let dy=-1;dy<=1;dy++){const k=(Math.round(v)+dy)*width+Math.round(u)+dx;data[k*4]=data[k*4+1]=data[k*4+2]=40;}}}
 for(const t of [0,.11,.25,.48,.62,.86,1])stroke(mix(tl,bl,t),mix(tr,br,t));
 for(const t of [0,.3,.75,1])stroke(mix(tl,tr,t),mix(bl,br,t));
 const p=structure({width,height,data},[]);
 assert.equal(p.tables.length,1);
 assert.equal(p.tables[0].rows.length,6);
 assert.equal(p.tables[0].rows[0].length,3);
 assert.equal(p.review,true);
});
test('dense perspective department form keeps four columns and vertically merged departments',()=>{
 const width=600,height=800,data=new Uint8ClampedArray(width*height*4);
 for(let y=0;y<height;y++)for(let x=0;x<width;x++){const i=(y*width+x)*4;data[i]=data[i+1]=data[i+2]=233-Math.round(x/width*65);data[i+3]=255;}
 const tl=[66,110],tr=[557,117],bl=[32,665],br=[565,684];
 const mix=(a,b,t)=>[a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t];
 const point=(u,v)=>mix(mix(tl,tr,u),mix(bl,br,u),v);
 function stroke(a,b){const n=Math.ceil(Math.hypot(a[0]-b[0],a[1]-b[1]));for(let i=0;i<=n;i++){const [u,v]=mix(a,b,i/n);for(let dx=-1;dx<=1;dx++)for(let dy=-1;dy<=1;dy++){const k=(Math.round(v)+dy)*width+Math.round(u)+dx;data[k*4]=data[k*4+1]=data[k*4+2]=38;}}}
 const cols=[0,.09,.19,.30,1],rows=Array.from({length:17},(_,i)=>i/16);
 const all=new Set([0,1,5,7,12,13,16]);
 for(let r=0;r<rows.length;r++)stroke(point(all.has(r)?0:cols[1],rows[r]),point(1,rows[r]));
 for(const c of cols)stroke(point(c,0),point(c,1));
 const p=structure({width,height,data},[]);
 assert.equal(p.tables.length,1);const t=p.tables[0];
 assert.equal(t.rows.length,16);assert.equal(t.rows[0].length,4);
 assert.equal(t.rows[1][0].rowSpan,4);assert.equal(t.rows[7][0].rowSpan,5);
 assert.equal(t.rows[13][0].rowSpan,3);assert.equal(t.rows[2][0].covered,true);
});
