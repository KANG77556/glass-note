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
function cellsFromRules(nr,nc,horizontal,vertical,reviewCells=false){
    const parent=Array.from({length:nr*nc},(_,i)=>i);
    const find=i=>{while(parent[i]!==i){parent[i]=parent[parent[i]];i=parent[i];}return i;};
    const join=(a,b)=>{parent[find(b)]=find(a);};
    for(let r=0;r<nr;r++)for(let c=0;c<nc;c++){
      if(c+1<nc&&!vertical[r][c+1])join(r*nc+c,r*nc+c+1);
      if(r+1<nr&&!horizontal[r+1][c])join(r*nc+c,(r+1)*nc+c);
    }
    const groups=new Map();
    for(let r=0;r<nr;r++)for(let c=0;c<nc;c++){const id=find(r*nc+c);if(!groups.has(id))groups.set(id,[]);groups.get(id).push([r,c]);}
    const rows=Array.from({length:nr},()=>Array.from({length:nc},()=>({text:'',items:[],review:reviewCells})));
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
    if(!valid)return null;
    return rows;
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
    const rows=cellsFromRules(nr,nc,horizontal,vertical);if(!rows){review=true;continue;}
    result.push({x,y,rows});
  }
  return {tables:result,review};
}

// Secondary detector for perspective-distorted, completely ruled tables.
// Uses local contrast instead of absolute brightness (shadows are common).
// Never infers missing or merged boundaries on this path.
function perspectiveGrid(img,boxes=[]){
  const scale=Math.min(1,900/Math.max(img.width,img.height)),w=Math.round(img.width*scale),h=Math.round(img.height*scale);
  if(w<120||h<120)return null;
  const gray=new Uint8Array(w*h);
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){
    const i=4*(Math.min(img.height-1,Math.round(y/scale))*img.width+Math.min(img.width-1,Math.round(x/scale)));
    gray[y*w+x]=(img.data[i]+img.data[i+1]+img.data[i+2])/3;
  }
  function detect(horizontal){
    const length=horizontal?w:h,count=horizontal?h:w,ridge=new Uint8Array(w*h),points=[];
    const k=horizontal?w:1;
    for(let y=3;y<h-3;y++)for(let x=3;x<w-3;x++){
      const i=y*w+x;if(gray[i]+10<Math.min(gray[i-3*k],gray[i+3*k])){ridge[i]=1;points.push([horizontal?x:y,horizontal?y:x]);}
    }
    // Bound work for heavily textured photos.
    if(points.length>150000)return [];
    const hits=[];
    for(let k=-20;k<=20;k++){
      const m=k/100,offset=Math.ceil(length*.22)+5,bins=new Uint32Array(count+2*offset);
      for(const [t,p] of points){const b=Math.round(p-m*t)+offset;if(b>=0&&b<bins.length)bins[b]++;}
      for(let b=1;b<bins.length-1;b++){
        const score=bins[b-1]+bins[b]+bins[b+1];
        if(bins[b]>=bins[b-1]&&bins[b]>=bins[b+1]&&score>length*.12)hits.push({m,b:b-offset,score});
      }
    }
    hits.sort((a,b)=>b.score-a.score);const result=[];
    for(const l of hits.slice(0,400)){
      if(result.some(r=>Math.abs((r.b+r.m*length/2)-(l.b+l.m*length/2))<4&&Math.abs(r.m-l.m)<.04))continue;
      let start=-1,end=-1,best=null,good=0;
      const sample=t=>{const p=Math.round(l.b+l.m*t);for(let d=-2;d<=2;d++){
        if(p+d<0||p+d>=count)continue;if(ridge[horizontal?(p+d)*w+t:t*w+p+d])return true;
      }return false;};
      const gap=Math.max(4,Math.round(length*.018));
      for(let t=0;t<=length;t++){
        if(t<length&&sample(t)){if(start<0)start=t;end=t;good++;}
        else if(start>=0&&(t===length||t-end>gap)){if(!best||good>best.good)best={start,end,good};start=-1;end=-1;good=0;}
      }
      if(best&&best.end-best.start>=length*(horizontal?.20:.12)&&best.good/(best.end-best.start+1)>.72){result.push({...l,...best});if(result.length>=24)break;}
    }
    return result;
  }

  // A dense ruled form often has long vertical boundaries but broken horizontal
  // segments due to row-spanned department labels. Use the complete frame,
  // not the largest fully ruled sub-table, and inspect each cell edge.
  function denseFrame(V){
    const strong=V.filter(l=>l.end-l.start>=h*.28&&l.good/(l.end-l.start+1)>.78).slice(0,12);
    const candidates=[];
    for(const c of strong)for(const d of strong){
      const cy=(c.start+c.end)/2,dy=(d.start+d.end)/2;
      if(d.b+d.m*dy-c.b-c.m*cy<w*.28)continue;
      if(Math.abs(c.start-d.start)>h*.075||Math.abs(c.end-d.end)>h*.075)continue;
      if(Math.abs(c.m-d.m)<.025)continue;
      const tl=[c.b+c.m*c.start,c.start],tr=[d.b+d.m*d.start,d.start],
            bl=[c.b+c.m*c.end,c.end],br=[d.b+d.m*d.end,d.end];
      const W=Math.round((tr[0]-tl[0]+br[0]-bl[0])/2),Ht=Math.round((bl[1]-tl[1]+br[1]-tr[1])/2);
      if(W<100||Ht<100)continue;
      const ym=(tl[1]+tr[1]+bl[1]+br[1])/4;
      const all=strong.filter(l=>l.b+l.m*ym>c.b+c.m*ym+6&&l.b+l.m*ym<d.b+d.m*ym-6&&
        Math.abs(l.start-(c.start+d.start)/2)<h*.075&&Math.abs(l.end-(c.end+d.end)/2)<h*.075);
      if(all.length<3)continue;
      candidates.push({tl,tr,bl,br,W,Ht,area:W*Ht,c,d,all,ym});
    }
    candidates.sort((a,b)=>b.area-a.area);
    const mix=(a,b,t)=>[a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t];
    const ridge=(x,y,horizontal)=>{
      x=Math.round(x);y=Math.round(y);if(x<3||x>=w-3||y<3||y>=h-3)return false;
      const i=y*w+x,k=horizontal?w:1,a=gray[i-3*k],b=gray[i+3*k];
      return (gray[i]+7<Math.max(a,b)&&gray[i]+4<Math.min(a,b))||Math.abs(a-b)>18;
    };
    for(const f of candidates.slice(0,5)){
      const {tl,tr,bl,br,W,Ht,c,d,all,ym}=f;
      const map=(u,v)=>mix(mix(tl,tr,u/W),mix(bl,br,u/W),v/Ht);
      // Keep line-specific contrast before rasterizing, robust to local folds.
      const metric=(horizontal,pos,from,to,band=1,mask=false)=>{
        let good=0,total=0,run=0,longest=0,visible=0,visibleGood=0;
        const margin=Math.min(3,Math.max(1,Math.round((to-from)*.08)));
        for(let t=Math.ceil(from)+margin;t<=Math.floor(to)-margin;t++){
          let hit=false;
          for(let shift=-band;shift<=band;shift++){
            const [x,y]=map(horizontal?t:pos+shift,horizontal?pos+shift:t);
            if(ridge(x,y,horizontal)){hit=true;break;}
          }
          total++;if(hit){good++;run++;longest=Math.max(longest,run);}else run=0;
          if(mask){const [x,y]=map(horizontal?t:pos,horizontal?pos:t);
            if(!boxes.some(b=>Math.abs(b.x*scale-x)<=b.w*scale/2+2&&Math.abs(b.y*scale-y)<=b.h*scale/2+2)){visible++;if(hit)visibleGood++;}
          }
        }
        return {f:good/Math.max(1,total),r:longest/Math.max(1,total),visible,visibleGood,total};
      };
      // Long column rules come from independent Hough evidence; refine at
      // the center while refusing duplicate or tiny columns.
      const centerX=l=>(l.b+l.m*ym-(c.b+c.m*ym))/(d.b+d.m*ym-(c.b+c.m*ym))*W;
      const xs=[0,W];for(const l of all){
        const p=centerX(l);let peak=null;
        for(let x=Math.max(6,Math.round(p)-4);x<=Math.min(W-6,Math.round(p)+4);x++){
          const m=metric(false,x,0,Ht,2),q=m.f+m.r*.15;if(!peak||q>peak.q)peak={x,q,m};
        }
        if(peak&&peak.m.f>=.72&&!xs.some(x=>Math.abs(x-peak.x)<6))xs.push(peak.x);
      }
      xs.sort((a,b)=>a-b);if(xs.length<5||xs.length>31)continue;
      const nc=xs.length-1,wide=xs.slice(1).map((v,i)=>v-xs[i]).indexOf(Math.max(...xs.slice(1).map((v,i)=>v-xs[i])));
      const mid0=wide===nc-1?xs[1]:xs[wide+1],mid1=wide===nc-1?xs[nc-1]:xs[nc];
      const hits=[];
      for(let y=0;y<=Ht;y++){
        const a=metric(true,y,xs[wide],xs[wide+1],1),b=metric(true,y,mid0,mid1,1);
        // A long stroke in the widest cell alone can be text. Require
        // corroborating line evidence in the two neighboring narrow columns.
        if((b.f>.84&&b.r>.44&&a.f>.59)||(a.f>.78&&a.r>.50&&b.f>.55)){
          hits.push({y,q:a.f+a.r+b.f+b.r});
        }
      }
      const clusters=[];for(const v of hits){const g=clusters.at(-1);if(g&&v.y-g.at(-1).y<5)g.push(v);else clusters.push([v]);}
      const ys=clusters.map(g=>g.sort((a,b)=>b.q-a.q)[0].y);
      if(ys.length<11||ys.length>81||ys[0]>Math.max(9,Ht*.025)||Ht-ys.at(-1)>Math.max(9,Ht*.025))continue;
      const nr=ys.length-1;
      const edge=(horizontal,pos,from,to)=>{
        const m=metric(horizontal,pos,from,to,2,true);
        if(m.f>=.86&&m.r>=.53)return 1;
        if(m.f<=.15)return 0;
        // Text overlapping a nominal edge is not a divider. Where sufficient
        // clear pixels have no stroke, allow a review-marked merged cell.
        if(m.visible>=Math.max(5,m.total*.22)&&m.visibleGood/Math.max(1,m.visible)<=.22)return 0;
        // Short, discontinuous ink cannot establish a rule. In a confirmed
        // dense department column keep the uncertain structure reviewable.
        if(horizontal&&m.f<.86&&(m.r<.50||m.visible<m.total*.22))return 0;
        return 1;
      };
      const horizontal=ys.map((y,r)=>xs.slice(1).map((x,i)=>r===0||r===nr?1:edge(true,y,xs[i],x)));
      const vertical=ys.slice(1).map((y,r)=>xs.map((x,i)=>i===0||i===nc?1:edge(false,x,ys[r],y)));
      const rows=cellsFromRules(nr,nc,horizontal,vertical,true);if(!rows)continue;
      const hs=ys.map(y=>{const a=map(0,y),b=map(W,y),m=(b[1]-a[1])/(b[0]-a[0]);return {m,b:(a[1]-m*a[0])/scale};});
      const vs=xs.map(x=>{const a=map(x,0),b=map(x,Ht),m=(b[0]-a[0])/(b[1]-a[1]);return {m,b:(a[0]-m*a[1])/scale};});
      return {x:xs.map(x=>map(x,Ht/2)[0]/scale),y:ys.map(y=>map(W/2,y)[1]/scale),rows,projected:{h:hs,v:vs}};
    }
    return null;
  }
  const H=detect(true),V=detect(false);if(H.length<3||V.length<3)return null;
  const dense=denseFrame(V);if(dense)return dense;
  const meet=(a,b)=>{const x=(b.m*a.b+b.b)/(1-b.m*a.m);return [x,a.m*x+a.b];};
  const tol=Math.max(5,Math.min(w,h)*.013);
  const within=(line,p)=>p>=line.start-tol&&p<=line.end+tol;
  const full=(a,b,c,d)=>{const p=meet(a,c),q=meet(a,d),r=meet(b,c),s=meet(b,d);
    return [[a,p[0],q[0]],[b,r[0],s[0]],[c,p[1],r[1]],[d,q[1],s[1]]].every(([l,g,k])=>within(l,g)&&within(l,k)&&Math.abs(g-k)>=20)
      &&p[0]<q[0]&&r[0]<s[0]&&p[1]<r[1]&&q[1]<s[1];};
  const distinct=(lines,mid,sep)=>{const out=[];for(const l of lines.sort((a,b)=>b.score-a.score)){
    const p=l.b+l.m*mid;if(!out.some(r=>Math.abs(r.b+r.m*mid-p)<sep))out.push(l);
  }return out.sort((a,b)=>a.b+a.m*mid-b.b-b.m*mid);};
  let best=null;
  for(const a of H)for(const b of H){
    if(b.b+b.m*w/2-a.b-a.m*w/2<h*.065)continue;
    for(const c of V)for(const d of V){
      if(d.b+d.m*h/2-c.b-c.m*h/2<w*.13)continue;
      // A straight, broken border isn't a perspective problem.
      if(Math.abs(a.m-b.m)<.025&&Math.abs(c.m-d.m)<.025)continue;
      if(!full(a,b,c,d))continue;
      const p=meet(a,c),q=meet(a,d),r=meet(b,c),s=meet(b,d);
      const area=(q[0]-p[0]+s[0]-r[0])*(r[1]-p[1]+s[1]-q[1])/4;
      if(area<w*h*.045||(best&&area<best.area*.97))continue;
      const mx=(p[0]+q[0]+r[0]+s[0])/4,my=(p[1]+q[1]+r[1]+s[1])/4;
      const h0=a.b+a.m*mx,h1=b.b+b.m*mx,v0=c.b+c.m*my,v1=d.b+d.m*my;
      const insideH=H.filter(l=>{const pos=l.b+l.m*mx;if(pos<=h0+tol||pos>=h1-tol)return false;return within(l,meet(l,c)[0])&&within(l,meet(l,d)[0]);});
      const insideV=V.filter(l=>{const pos=l.b+l.m*my;if(pos<=v0+tol||pos>=v1-tol)return false;return within(l,meet(a,l)[1])&&within(l,meet(b,l)[1]);});
      const hs=distinct([a,...insideH,b],mx,Math.max(5,h*.009)),vs=distinct([c,...insideV,d],my,Math.max(5,w*.009));
      if(hs.length<3||vs.length<3||hs.length>81||vs.length>31)continue;
      // Reject candidates with crossing internal lines. Perspective recovery
      // stays explicitly review-required, and never infers merged-cell spans.
      if(!hs.every((l,i)=>!i||(meet(l,c)[1]-meet(hs[i-1],c)[1]>3&&meet(l,d)[1]-meet(hs[i-1],d)[1]>3)))continue;
      if(!vs.every((l,i)=>!i||(meet(a,l)[0]-meet(a,vs[i-1])[0]>3&&meet(b,l)[0]-meet(b,vs[i-1])[0]>3)))continue;
      const score=area*(1+.018*(hs.length+vs.length));if(!best||score>best.score)best={area,score,hs,vs,mx,my};
    }
  }
  if(!best)return null;
  const {hs,vs,mx,my}=best;
  const x=vs.map(l=>(l.b+l.m*my)/scale),y=hs.map(l=>(l.b+l.m*mx)/scale);
  const rows=y.slice(1).map(()=>x.slice(1).map(()=>({text:'',items:[],review:true})));
  return {x,y,rows,projected:{h:hs.map(l=>({m:l.m,b:l.b/scale})),v:vs.map(l=>({m:l.m,b:l.b/scale}))}};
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
  if(!tables.length){
    // A text mask may mark a rejected skewed candidate for review even when
    // there was no enclosed orthogonal grid. Do not override genuine broken
    // straight-grid evidence; permit perspective recovery only when the raw
    // rule-only detector also has no recognized or ambiguous enclosure.
    const raw=geometry.review?grid(source,[]):geometry;
    if(!raw.review&&!raw.tables.length){const projected=perspectiveGrid(source,boxes);if(projected){tables.push(projected);geometry.review=true;}}
  }
  for(const b of boxes){
    const t=tables.find(g=>g.projected?
      b.y>g.projected.h[0].b+g.projected.h[0].m*b.x&&b.y<g.projected.h.at(-1).b+g.projected.h.at(-1).m*b.x&&
      b.x>g.projected.v[0].b+g.projected.v[0].m*b.y&&b.x<g.projected.v.at(-1).b+g.projected.v.at(-1).m*b.y:
      b.x>g.x[0]&&b.x<g.x.at(-1)&&b.y>g.y[0]&&b.y<g.y.at(-1));
    if(t){
      const row=t.projected?t.projected.h.findIndex(l=>l.b+l.m*b.x>b.y)-1:t.y.findIndex(y=>y>b.y)-1;
      const col=t.projected?t.projected.v.findIndex(l=>l.b+l.m*b.y>b.x)-1:t.x.findIndex(x=>x>b.x)-1;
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
  for(const b of blocks)if(b.y<height*.25&&Math.abs(b.x-width/2)<width*.16&&b.h>typical*1.28&&b.confidence>=.8&&(b.text.match(/[가-힣A-Za-z]/g)||[]).length>=3)b.role='title';
  const order=(a,b)=>Math.abs(a.y-b.y)<Math.min(a.h,b.h)*.45?a.x-b.x:a.y-b.y;
  blocks.sort(order);
  for(const t of tables){delete t.projected;for(const r of t.rows)for(const c of r){c.items.sort(order);c.text=c.items.map(b=>b.text).join(' ');}}
  return {width,height,blocks,tables,review:geometry.review||boxes.some(b=>b.review)||tables.some(t=>t.rows.some(r=>r.some(c=>c.review)))};
}
const api={structure};if(typeof module!=='undefined')module.exports=api;else root.FormLayout=api;
})(this);
