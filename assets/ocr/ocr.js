/* 폰 안에서만 도는 글자 읽기. PP-OCRv5(찾기) + 한국어 PP-OCRv5(읽기), Apache 2.0.
   사진은 {data: RGBA, width, height}. 브라우저와 노드에서 똑같이 돈다. */
(function (root) {
  'use strict';
  const LONG = 1280, H = 48;

  /** 색을 섞어 줄이거나 늘린다. 줄일 때는 넓이 평균을 써서 잔글씨가 뭉개지지 않게 한다. */
  function detInput(img, w, h) {
    const out = new Float32Array(3 * w * h), n = w * h, sx = img.width / w, sy = img.height / h, d = img.data;
    const mean = [0.485, 0.456, 0.406], std = [0.229, 0.224, 0.225];
    for (let y = 0; y < h; y++) {
      const y0 = Math.floor(y * sy), y1 = Math.max(y0 + 1, Math.min(img.height, Math.floor((y + 1) * sy)));
      for (let x = 0; x < w; x++) {
        const x0 = Math.floor(x * sx), x1 = Math.max(x0 + 1, Math.min(img.width, Math.floor((x + 1) * sx)));
        let r = 0, g = 0, b = 0, c = 0;
        for (let v = y0; v < y1; v++) for (let u = x0; u < x1; u++) {
          const i = (v * img.width + u) * 4; r += d[i]; g += d[i + 1]; b += d[i + 2]; c++;
        }
        const k = y * w + x, q = c * 255; // 모델은 파랑, 초록, 빨강 순서로 배웠다.
        out[k] = (b / q - mean[0]) / std[0]; out[n + k] = (g / q - mean[1]) / std[1]; out[2 * n + k] = (r / q - mean[2]) / std[2];
      }
    }
    return out;
  }

  function hull(p) {
    p.sort((a, b) => a[0] - b[0] || a[1] - b[1]);
    const cross = (o, a, b) => (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    const half = (q) => { const s = []; for (const c of q) { while (s.length > 1 && cross(s[s.length - 2], s[s.length - 1], c) <= 0) s.pop(); s.push(c); } s.pop(); return s; };
    return half(p).concat(half(p.slice().reverse()));
  }

  /** 점들을 감싸는 가장 작은 기울어진 네모. a는 가로 방향 각도. */
  function minRect(points) {
    const h = hull(points); let best = null;
    for (let i = 0; i < h.length; i++) {
      const p = h[i], q = h[(i + 1) % h.length]; let a = Math.atan2(q[1] - p[1], q[0] - p[0]);
      while (a > Math.PI / 4) a -= Math.PI / 2; while (a <= -Math.PI / 4) a += Math.PI / 2;
      const c = Math.cos(a), s = Math.sin(a); let u0 = 1e9, u1 = -1e9, v0 = 1e9, v1 = -1e9;
      for (const t of h) { const u = t[0] * c + t[1] * s, v = -t[0] * s + t[1] * c; u0 = Math.min(u0, u); u1 = Math.max(u1, u); v0 = Math.min(v0, v); v1 = Math.max(v1, v); }
      const area = (u1 - u0) * (v1 - v0);
      if (!best || area < best.area) { const u = (u0 + u1) / 2, v = (v0 + v1) / 2; best = { area, a, w: u1 - u0, h: v1 - v0, x: u * c - v * s, y: u * s + v * c }; }
    }
    return best;
  }

  /** 글자일 가능성 지도에서 줄마다 네모를 찾는다. */
  function boxes(map, w, h) {
    const seen = new Uint8Array(w * h), out = [], stack = new Int32Array(w * h);
    for (let s = 0; s < w * h; s++) {
      if (seen[s] || map[s] <= 0.3) continue;
      let top = 0, sum = 0, n = 0; const left = new Map(), right = new Map();
      stack[top++] = s; seen[s] = 1;
      while (top) {
        const k = stack[--top], x = k % w, y = (k - x) / w; sum += map[k]; n++;
        if (!(left.get(y) <= x)) left.set(y, x); if (!(right.get(y) >= x)) right.set(y, x);
        for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) {
          const X = x + dx, Y = y + dy; if (X < 0 || Y < 0 || X >= w || Y >= h) continue;
          const t = Y * w + X; if (!seen[t] && map[t] > 0.3) { seen[t] = 1; stack[top++] = t; }
        }
      }
      if (n < 12 || sum / n < 0.55) continue;
      const pts = []; for (const [y, x] of left) { pts.push([x, y], [x, y + 1], [right.get(y) + 1, y], [right.get(y) + 1, y + 1]); }
      const r = minRect(pts); if (!r || Math.min(r.w, r.h) < 3) continue;
      const grow = r.w * r.h * 1.6 / (2 * (r.w + r.h)); // 찾은 것은 글자의 가운데 부분이라 넓혀 준다.
      r.w += 2 * grow; r.h += 2 * grow; out.push(r);
    }
    return out;
  }

  /** 기울어진 네모를 똑바로 펴서 높이 48로 잘라 낸다. */
  function crop(img, b, width) {
    const out = new Float32Array(3 * H * width), n = H * width, d = img.data, c = Math.cos(b.a), s = Math.sin(b.a);
    const real = Math.min(width, Math.max(8, Math.round(H * b.w / b.h))), step = b.w / real, up = b.h / H, k = Math.max(1, Math.round(up));
    for (let y = 0; y < H; y++) for (let x = 0; x < real; x++) {
      let r = 0, g = 0, bl = 0;
      for (let j = 0; j < k; j++) for (let i = 0; i < k; i++) {
        const u = (x + (i + .5) / k) * step - b.w / 2, v = (y + (j + .5) / k) * up - b.h / 2;
        const X = Math.min(img.width - 1.001, Math.max(0, b.x + u * c - v * s - .5)), Y = Math.min(img.height - 1.001, Math.max(0, b.y + u * s + v * c - .5));
        const x0 = X | 0, y0 = Y | 0, fx = X - x0, fy = Y - y0, p = (y0 * img.width + x0) * 4, q = p + img.width * 4;
        const w1 = (1 - fx) * (1 - fy), w2 = fx * (1 - fy), w3 = (1 - fx) * fy, w4 = fx * fy;
        r += d[p] * w1 + d[p + 4] * w2 + d[q] * w3 + d[q + 4] * w4; g += d[p + 1] * w1 + d[p + 5] * w2 + d[q + 1] * w3 + d[q + 5] * w4; bl += d[p + 2] * w1 + d[p + 6] * w2 + d[q + 2] * w3 + d[q + 6] * w4;
      }
      const m = y * width + x, z = k * k * 127.5; out[m] = bl / z - 1; out[n + m] = g / z - 1; out[2 * n + m] = r / z - 1;
    }
    return out;
  }

  function decode(p, steps, size, chars) {
    let text = '', last = 0, sum = 0, n = 0;
    for (let t = 0; t < steps; t++) {
      let k = 0, v = -1; for (let i = 0; i < size; i++) { const q = p[t * size + i]; if (q > v) { v = q; k = i; } }
      if (k && k !== last) { text += chars[k]; sum += v; n++; } last = k;
    }
    return { text: text.trim(), score: n ? sum / n : 0 };
  }

  /** 위에서 아래로, 같은 줄이면 왼쪽부터. 종이가 기울어져 있어도 줄을 맞춘다. */
  function rows(list) {
    if (!list.length) return [];
    const wide = list.filter(b => b.w > 3 * b.h).map(b => b.a).sort((a, b) => a - b), tilt = wide.length ? wide[wide.length >> 1] : 0;
    const c = Math.cos(tilt), s = Math.sin(tilt);
    for (const b of list) { b.u = b.x * c + b.y * s - b.w / 2; b.v = -b.x * s + b.y * c; }
    list.sort((a, b) => a.v - b.v); const out = [];
    for (const b of list) {
      const r = out[out.length - 1];
      if (r && Math.abs(b.v - r.v) < 0.5 * Math.min(b.h, r.h)) r.items.push(b); else out.push({ v: b.v, h: b.h, items: [b] });
    }
    for (const r of out) r.items.sort((a, b) => a.u - b.u);
    return out;
  }

  async function recognize(ort, det, rec, chars, img, progress) {
    const k = Math.min(1, LONG / Math.max(img.width, img.height));
    const w = Math.max(32, Math.round(img.width * k / 32) * 32), h = Math.max(32, Math.round(img.height * k / 32) * 32);
    const found = await det.run({ [det.inputNames[0]]: new ort.Tensor('float32', detInput(img, w, h), [1, 3, h, w]) });
    const list = boxes(found[det.outputNames[0]].data, w, h);
    for (const b of list) { // 찾을 때 줄인 만큼 되돌린다.
      const sx = img.width / w, sy = img.height / h; b.x *= sx; b.y *= sy; b.w *= sx; b.h *= sy;
    }
    let done = 0;
    for (const b of list) {
      const width = Math.min(3200, Math.max(64, Math.ceil(H * b.w / b.h / 32) * 32));
      const got = (await rec.run({ [rec.inputNames[0]]: new ort.Tensor('float32', crop(img, b, width), [1, 3, H, width]) }))[rec.outputNames[0]];
      Object.assign(b, decode(got.data, got.dims[1], got.dims[2], chars)); done++;
      if (progress) progress(done, list.length);
    }
    return list;
  }

  function plain(list) { return rows(list.filter(b => b.text && b.score > 0.5)).map(r => r.items.map(b => b.text).join('  ')).join('\n'); }
  async function read(ort, det, rec, chars, img, progress) {
    return plain(await recognize(ort, det, rec, chars, img, progress));
  }
  async function readPage(ort, det, rec, chars, img, progress, layout) {
    const list = await recognize(ort, det, rec, chars, img, progress);
    const text = plain(list);
    // Layout failure must not discard successful OCR.
    let form = null;
    try { form=layout.structure(img,list); } catch (_) { /* plain text remains available */ }
    return {text, layout:form};
  }
  function dict(text) {
    const c = text.split('\n'); if (c[c.length - 1] === '') c.pop(); c.push(' ');
    return c;
  }
  const api = { read, readPage, dict, boxes, crop, detInput };
  if (typeof module !== 'undefined') module.exports = api; else root.Ocr = api;
})(this);
