/* Offline document geometry. A grid is claimed only when continuous, crossing rules
 * enclose every cell; partial/merged/skewed rules remain reviewable text. */
(function(root){
'use strict';
function scan(img, horizontal){
  const {width:w,height:h,data}=img, length=horizontal?w:h, count=horizontal?h:w;
  const min=Math.max(25,Math.round(length*(horizontal?.14:.05))), out=[];
  const dark=(t,p)=>{const i=4*(horizontal?p*w+t:t*w+p);return (data[i]+data[i+1]+data[i+2])/3<135&&data[i+3]>127;};
  for(let p=0;p<count;p++){
    let from=-1;
    for(let t=0;t<=length;t++){
      if(t<length&&dark(t,p)){if(from<0)from=t;continue;}
      if(from>=0&&t-from>=min){
        let old=null;for(let i=out.length-1;i>=0;i--){const r=out[i];if(p-r.last<=3&&Math.min(r.to,t-1)-Math.max(r.from,from)+1>=.7*Math.min(r.to-r.from+1,t-from)){old=r;break;}}
        if(old){old.last=p;old.pos=(old.first+p)/2;old.from=Math.min(old.from,from);old.to=Math.max(old.to,t-1);}
        else out.push({pos:p,first:p,last:p,from,to:t-1});
      }
      from=-1;
    }
  }
  return out;
}
function grid(img){
  const hs=scan(img,true),vs=scan(img,false), result=[];
  const intersects=(a,b)=>a.from-4<=b.pos&&b.pos<=a.to+4&&b.from-4<=a.pos&&a.pos<=b.to+4;
  const remaining=new Set(hs);
  for(const h of hs){
    if(!remaining.has(h))continue;
    const H=new Set([h]),V=new Set();
    for(let changed=true;changed;){
      const old=H.size+V.size;
      for(const a of H)for(const b of vs)if(intersects(a,b))V.add(b);
      for(const b of V)for(const a of hs)if(intersects(a,b))H.add(a);
      changed=H.size+V.size!==old;
    }
    for(const a of H)remaining.delete(a);
    const y=[...H].map(x=>x.pos).sort((a,b)=>a-b),x=[...V].map(x=>x.pos).sort((a,b)=>a-b);
    if(x.length<2||y.length<2||x.length+y.length<5||x.length>31||y.length>81)continue;
    if(x.some((v,i)=>i&&v-x[i-1]<8)||y.some((v,i)=>i&&v-y[i-1]<8))continue;
    if(![...H].every(a=>[...V].every(b=>intersects(a,b))))continue;
    result.push({x,y,rows:y.slice(1).map(()=>x.slice(1).map(()=>({text:'',items:[],review:false})))});
  }
  return result;
}
function structure(img,detected){
  const {width,height}=img;
  const boxes=detected.filter(b=>typeof b.text==='string'&&b.text.trim()&&[b.x,b.y,b.w,b.h,b.score].every(Number.isFinite)&&b.w>0&&b.h>0)
    .map(b=>({text:b.text.trim(),x:b.x,y:b.y,w:b.w,h:b.h,angle:Number.isFinite(b.a)?b.a:0,confidence:b.score,review:b.score<=.5,role:'paragraph'}));
  const median=(a)=>a.length?a.sort((a,b)=>a-b)[Math.floor(a.length/2)]:0;
  // Correct modest camera roll from the same long text boxes used by OCR.
  const long=boxes.filter(b=>b.w>3*b.h&&b.confidence>.5);
  const tilt=median(long.map(b=>b.angle));let source=img;
  if(Math.abs(tilt)>.008&&Math.abs(tilt)<.25&&width*height<=12_000_000){
    const c=Math.cos(tilt),s=Math.sin(tilt),cx=width/2,cy=height/2;
    const data=new Uint8ClampedArray(img.data.length).fill(255);
    for(let y=0;y<height;y++)for(let x=0;x<width;x++){
      const u=Math.round((x-cx)*c-(y-cy)*s+cx),v=Math.round((x-cx)*s+(y-cy)*c+cy);
      if(u>=0&&u<width&&v>=0&&v<height){const i=(v*width+u)*4,k=(y*width+x)*4;data[k]=img.data[i];data[k+1]=img.data[i+1];data[k+2]=img.data[i+2];data[k+3]=img.data[i+3];}
    }
    source={width,height,data};
    for(const b of boxes){const x=b.x-cx,y=b.y-cy;b.x=x*c+y*s+cx;b.y=-x*s+y*c+cy;b.angle-=tilt;}
  }
  const tables=grid(source);const blocks=[];
  for(const b of boxes){
    const t=tables.find(g=>b.x>g.x[0]&&b.x<g.x.at(-1)&&b.y>g.y[0]&&b.y<g.y.at(-1));
    if(t){
      const row=t.y.findIndex(y=>y>b.y)-1,col=t.x.findIndex(x=>x>b.x)-1;
      if(row>=0&&col>=0){
        const c=t.rows[row][col];c.items.push(b);
        c.review ||= b.review||b.x-b.w/2<t.x[col]-3||b.x+b.w/2>t.x[col+1]+3||b.y-b.h/2<t.y[row]-3||b.y+b.h/2>t.y[row+1]+3;
        continue;
      }
    }
    blocks.push(b);
  }
  const typical=median(blocks.map(b=>b.h));
  for(const b of blocks)if(b.y<height*.25&&Math.abs(b.x-width/2)<width*.16&&b.h>typical*1.28)b.role='title';
  const order=(a,b)=>Math.abs(a.y-b.y)<Math.min(a.h,b.h)*.45?a.x-b.x:a.y-b.y;
  blocks.sort(order);
  for(const t of tables)for(const r of t.rows)for(const c of r){c.items.sort(order);c.text=c.items.map(b=>b.text).join(' ');}
  return {width,height,blocks,tables,review:boxes.some(b=>b.review)||tables.some(t=>t.rows.some(r=>r.some(c=>c.review)))};
}
const api={structure};if(typeof module!=='undefined')module.exports=api;else root.FormLayout=api;
})(this);
