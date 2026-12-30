/* Integration using bundled PP-OCR models. Run from repo root after generating
 * RGBA fixtures with Python/Pillow as documented in docs/SCAN-FORM-PLAN.md. */
const fs=require('node:fs'),path=require('node:path'),ort=require('../assets/ocr/ort.wasm.min.js'),ocr=require('../assets/ocr/ocr.js'),layout=require('../assets/ocr/layout.js'),assert=require('node:assert/strict');
(async()=>{
  ort.env.wasm.numThreads=1;ort.env.wasm.wasmPaths=path.resolve('assets/ocr')+'/';
  const model=async n=>ort.InferenceSession.create(fs.readFileSync('assets/ocr/'+n),{executionProviders:['wasm']});
  const [det,rec]=await Promise.all([model('det.onnx'),model('rec.onnx')]);const dict=ocr.dict(fs.readFileSync('assets/ocr/dict.txt','utf8'));
  const read=(name,width,height)=>ocr.readPage(ort,det,rec,dict,{width,height,data:fs.readFileSync('build/'+name+'.rgba')},null,layout);
  const orig=await read('letter',2048,1536);
  assert.match(orig.text,/겨울방학/);assert.equal(orig.layout.tables.length,0);assert.ok(orig.layout.blocks.length>=10);
  const form=await read('form',1200,1600);
  assert.equal(form.layout.tables.length,1);assert.deepEqual(form.layout.tables[0].rows.map(r=>r.map(c=>c.text)),[['성명',''],['신청일',''],['업무명','자료 정리'],['비고','']]);
  assert.equal(form.layout.blocks[0].role,'title');
  const tilted=await read('form-tilted',1200,1600);
  assert.equal(tilted.layout.tables.length,1);assert.equal(tilted.layout.tables[0].rows[2][1].text.replace(/\s/g,''),'자료정리');
  fs.writeFileSync('build/scan-form-ocr.json',JSON.stringify(form));fs.writeFileSync('build/scan-letter-ocr.json',JSON.stringify(orig));
  for(const name of ['merged-form','merged-form-tilted']){
    const m=await read(name,1200,1600);
    assert.equal(m.layout.tables.length,1,name);
    const rows=m.layout.tables[0].rows;
    assert.equal(rows.length,4);assert.equal(rows[0][0].colSpan,4);assert.match(rows[0][0].text,/업무\s*신청서/);
    assert.equal(rows[1][0].rowSpan,2);assert.match(rows[1][0].text,/신청인/);
    assert.equal(rows[1][2].text,'');assert.match(rows[2][1].text,/연락처/);
    fs.writeFileSync('build/'+name+'-layout.json',JSON.stringify(m.layout));
  }
  const perspective=await read('perspective-form',1200,1600);
  assert.equal(perspective.layout.tables.length,1,'paper perspective');
  const pr=perspective.layout.tables[0].rows;
  assert.equal(pr.length,6);assert.equal(pr[0].length,3);
  assert.match(pr[0][0].text,/시간/);assert.match(pr[0][1].text,/내용/);assert.match(pr[0][2].text,/장소/);
  assert.match(pr[1][0].text,/08:00/);assert.match(pr[1][1].text,/준비/);
  assert.equal(perspective.layout.review,true);
  fs.writeFileSync('build/perspective-form-layout.json',JSON.stringify(perspective.layout));
  const dense=await read('dense-form',1200,1600);
  assert.equal(dense.layout.tables.length,1,'dense perspective department frame');
  const dr=dense.layout.tables[0].rows;
  assert.equal(dr.length,16);assert.equal(dr[0].length,4);
  assert.equal(dr[1][0].rowSpan,4);assert.equal(dr[5][0].rowSpan,2);assert.equal(dr[7][0].rowSpan,5);assert.equal(dr[13][0].rowSpan,3);
  assert.match(dr[0][1].text,/직명/);assert.match(dr[0][2].text,/성명/);assert.match(dr[1][3].text,/가상/);
  fs.writeFileSync('build/dense-form-layout.json',JSON.stringify(dense.layout));
  console.log('Actual bundled OCR model integration: 7 documents (plain, table, rolled table, merged, rolled merged, perspective, dense department form) passed');
})().catch(e=>{console.error(e);process.exit(1)});
