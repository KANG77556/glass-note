/* Offline document geometry. Confirm an enclosed grid and each individual rule.
 * Only rectangular groups with absent internal rules become merged cells. */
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
function grid(img,boxes){
  const hs=scan(img,true),vs=scan(img,false), result=[];let review=false;
  const {width:w,height:h,data}=img;
  // Coordinates may have several disjoint line segments at the same level.
  const coords=lines=>lines.map(x=>x.pos).sort((a,b)=>a-b).reduce((a,v)=>{if(!a.length||v-a.at(-1)>3)a.push(v);return a;},[]);
  // Measure rule coverage on the actual pixels, excluding intersections.
  function edge(horizontal,pos,from,to){
    let count=0,dark=0,visible=0,visibleDark=0,leading=0,trailing=0;
    const margin=Math.min(5,Math.floor((to-from)/5));
    const obscuring=boxes.filter(b=>b.confidence>.5&&
      (horizontal?Math.abs(b.y-pos)<=b.h/2+3&&b.x+b.w/2+3>=from&&b.x-b.w/2-3<=to:
      Math.abs(b.x-pos)<=b.w/2+3&&b.y+b.h/2+3>=from&&b.y-b.h/2-3<=to));
    for(let t=Math.ceil(from)+margin;t<=Math.floor(to)-margin;t++){
      let hit=false;
      for(let p=Math.round(pos)-2;p<=Math.round(pos)+2;p++){
        const x=horizontal?t:p,y=horizontal?p:t;if(x<0||x>=w||y<0||y>=h)continue;
        const i=(y*w+x)*4;if((data[i]+data[i+1]+data[i+2])/3<135&&data[i+3]>127){hit=true;break;}
      }
      count++;if(hit)dark++;
      const x=horizontal?t:pos,y=horizontal?pos:t;
      if(!obscuring.some(b=>Math.abs(b.x-x)<=b.w/2+3&&Math.abs(b.y-y)<=b.h/2+3)){visible++;if(hit)visibleDark++;if(count===leading+1)leading++;trailing++;}else trailing=0;
    }
    const fraction=count?dark/count:0;
    if(fraction>=.88)return 1;
    if(fraction<=.08)return 0;
    // Printed labels in merged cells can cross a nominal boundary. A missing
    // rule is accepted only if ample unobscured pixels show its absence.
    if(visible>=Math.max(18,count*.35)&&leading>=count*.12&&trailing>=count*.12&&visibleDark/visible<=.08){review=true;return 0;}
    return -1;
  }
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
    const y=coords([...H]),x=coords([...V]);
    if(x.length<2||y.length<2||x.length+y.length<5||x.length>31||y.length>81)continue;
    if(x.some((v,i)=>i&&v-x[i-1]<8)||y.some((v,i)=>i&&v-y[i-1]<8))continue;
    const nr=y.length-1,nc=x.length-1;
    const horizontal=y.map(pos=>x.slice(1).map((to,c)=>edge(true,pos,x[c],to)));
    const vertical=y.slice(1).map((to,r)=>x.map(pos=>edge(false,pos,y[r],to)));
    if(!horizontal[0].every(v=>v===1)||!horizontal[nr].every(v=>v===1)||!vertical.every(row=>row[0]===1&&row[nc]===1))continue;
    if(horizontal.some(row=>row.includes(-1))||vertical.some(row=>row.includes(-1))){review=true;continue;}
    const parent=Array.from({length:nr*nc},(_,i)=>i);
    const find=i=>{while(parent[i]!==i){parent[i]=parent[parent[i]];i=parent[i];}return i;};
    const join=(a,b)=>{parent[find(b)]=find(a);};
    for(let r=0;r<nr;r++)for(let c=0;c<nc;c++){
      if(c+1<nc&&!vertical[r][c+1])join(r*nc+c,r*nc+c+1);
      if(r+1<nr&&!horizontal[r+1][c])join(r*nc+c,(r+1)*nc+c);
    }
    const groups=new Map();
    for(let r=0;r<nr;r++)for(let c=0;c<nc;c++){const id=find(r*nc+c);if(!groups.has(id))groups.set(id,[]);groups.get(id).push([r,c]);}
    const rows=Array.from({length:nr},()=>Array.from({length:nc},()=>({text:'',items:[],review:false})));
    let valid=true;
    for(const group of groups.values()){
      const r0=Math.min(...group.map(a=>a[0])),r1=Math.max(...group.map(a=>a[0])),c0=Math.min(...group.map(a=>a[1])),c1=Math.max(...group.map(a=>a[1]));
      if(group.length!==(r1-r0+1)*(c1-c0+1)){valid=false;break;}
      // A rectangular connected group still cannot contain a confirmed divider.
      for(let r=r0;r<=r1;r++)for(let c=c0;c<=c1;c++){
        if((r>r0&&horizontal[r][c])||(c>c0&&vertical[r][c]))valid=false;
        if(r!==r0||c!==c0)rows[r][c].covered=true;
      }
      const cell=rows[r0][c0];if(r1>r0)cell.rowSpan=r1-r0+1;if(c1>c0)cell.colSpan=c1-c0+1;
      for(const [r,c] of group)if(r!==r0||c!==c0){rows[r][c].anchorRow=r0;rows[r][c].anchorCol=c0;}
    }
    if(!valid){review=true;continue;}
    result.push({x,y,rows});
  }
  return {tables:result,review};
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
  const geometry=grid(source,boxes),tables=geometry.tables;const blocks=[];
  for(const b of boxes){
    const t=tables.find(g=>b.x>g.x[0]&&b.x<g.x.at(-1)&&b.y>g.y[0]&&b.y<g.y.at(-1));
    if(t){
      const row=t.y.findIndex(y=>y>b.y)-1,col=t.x.findIndex(x=>x>b.x)-1;
      if(row>=0&&col>=0){
        const hit=t.rows[row][col],r=hit.covered?hit.anchorRow:row,k=hit.covered?hit.anchorCol:col;
        const c=t.rows[r][k];c.items.push(b);
        c.review ||= b.review||b.x-b.w/2<t.x[k]-3||b.x+b.w/2>t.x[k+(c.colSpan||1)]+3||b.y-b.h/2<t.y[r]-3||b.y+b.h/2>t.y[r+(c.rowSpan||1)]+3;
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
  return {width,height,blocks,tables,review:geometry.review||boxes.some(b=>b.review)||tables.some(t=>t.rows.some(r=>r.some(c=>c.review)))};
}
const api={structure};if(typeof module!=='undefined')module.exports=api;else root.FormLayout=api;
})(this);
