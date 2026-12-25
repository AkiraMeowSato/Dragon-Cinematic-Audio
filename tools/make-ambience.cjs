// Original synthesized ambience. Run with Node and FFmpeg (or set DCA_FFMPEG).
// Pass names such as gull_1 to rebuild only those files.
const fs = require('node:fs');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const rate = 44100, TAU = Math.PI * 2;
const output = path.join(__dirname, '../src/main/resources/assets/dragon_cinematic_audio/sounds/ambience');
const ffmpeg = process.env.DCA_FFMPEG || 'ffmpeg';

function randomFor(key) {
  let s = 2166136261;
  for (const c of key) s = Math.imul(s ^ c.charCodeAt(0), 16777619) >>> 0;
  return () => { s ^= s << 13; s ^= s >>> 17; s ^= s << 5; return (s >>> 0) / 4294967296; };
}
const smooth = t => t * t * (3 - 2 * t);
const bell = (t, attack) => t <= 0 || t >= 1 ? 0 : smooth(t < attack ? t / attack : (1 - t) / (1 - attack));

// Band-limited noise written across the loop seam when wrap is set.
function air(out, rnd, start, seconds, gain, low, high, attack, wrap, sweep = 1) {
  const n = Math.round(seconds * rate), at = Math.round(start * rate);
  const a = 1 - Math.exp(-TAU * low / rate);
  let bass = 0, m = 0, t2 = 0, b = 0;
  for (let i = 0; i < n; i++) {
    const t = i / n, w = rnd() * 2 - 1;
    if (i % 32 === 0) b = 1 - Math.exp(-TAU * high * (1 + (sweep - 1) * Math.sin(Math.PI * t)) / rate);
    bass += a * (w - bass); m += b * (w - bass - m); t2 += b * (m - t2);
    let k = at + i;
    if (wrap) k = ((k % out.length) + out.length) % out.length; else if (k < 0 || k >= out.length) continue;
    out[k] += t2 * bell(t, attack) * gain * Math.sqrt(1400 / high);
  }
}
// A voiced syllable: pitch curve, harmonic weights, optional roughness and breath.
function syllable(out, rnd, start, seconds, gain, pitch, harmonics, rough = 0, roughRate = 70, breath = 0, attack = .2) {
  const n = Math.round(seconds * rate), at = Math.round(start * rate);
  let phase = 0, drift = 0, hiss = 0;
  for (let i = 0; i < n && (out.wrap || at + i < out.length); i++) {
    const t = i / n;
    drift += .002 * (rnd() * 2 - 1 - drift);
    const f = pitch(t) * (1 + drift * .35);
    phase += TAU * f / rate;
    let v = 0;
    harmonics.forEach((h, k) => { if (f * (k + 1) < 15000) v += h * Math.sin(phase * (k + 1)); });
    hiss += .35 * (rnd() * 2 - 1 - hiss);
    v = v * (1 - rough * (.5 + .5 * Math.sin(TAU * roughRate * i / rate + 3 * drift))) + hiss * breath;
    out[(at + i) % out.length] += v * bell(t, attack) * gain;
  }
}
const glide = (...p) => t => { const x = t * (p.length - 1), i = Math.min(p.length - 2, x | 0); return p[i] + (p[i + 1] - p[i]) * smooth(x - i); };

// Valley echo: a few darkening reflections and a short diffuse tail.
function distance(dry, rnd, wet, cutoff) {
  const out = Float64Array.from(dry), taps = [];
  for (let i = 0; i < 26; i++) taps.push([Math.round((.05 + 1.15 * Math.pow(rnd(), 1.4)) * rate), rnd() < .5 ? -1 : 1]);
  for (const [d, sign] of taps) {
    const g = sign * wet * Math.exp(-2.6 * d / rate) * .42;
    for (let i = d; i < out.length; i++) out[i] += dry[i - d] * g;
  }
  const c = 1 - Math.exp(-TAU * cutoff / rate);
  let a = 0, b = 0;
  for (let i = 0; i < out.length; i++) { a += c * (out[i] - a); b += c * (a - b); out[i] = b; }
  return out;
}
const blank = s => new Float64Array(Math.round(s * rate));
const looped = s => Object.assign(blank(s), { wrap: true });
// A short resonant knock, drip or crack.
function knock(out, at, hz, gain, decay, drop = 1) {
  const from = Math.round(at * rate), n = Math.round(decay * 6 * rate);
  let phase = 0;
  for (let i = 0; i < n && (out.wrap || from + i < out.length); i++) {
    const t = i / rate;
    phase += TAU * hz * (1 + (drop - 1) * Math.min(1, t / decay)) / rate;
    out[(from + i) % out.length] += Math.sin(phase) * Math.exp(-t / decay) * Math.min(1, i / 30) * gain;
  }
}

const make = {
  mountain_wind(r) {
    const o = blank(18);
    for (let i = 0; i < 9; i++) air(o, r, i * 2 + r() * .8, 4.4 + r() * 2, .55 + r() * .5, 60, 330 + r() * 240, .45, true, 1.7);
    for (let i = 0; i < 5; i++) air(o, r, i * 3.6 + r() * 1.6, 3 + r() * 2.2, .16 + r() * .16, 420, 1100 + r() * 700, .5, true, 1.6);
    return o;
  },
  sea_breeze(r) {
    const o = blank(21);
    for (let i = 0; i < 7; i++) air(o, r, i * 3 + r(), 6, .4, 90, 480, .5, true, 1.2);
    for (let i = 0; i < 3; i++) { // rolling surf: the break, then the wash drawing back
      const at = i * 7 + r() * 1.2;
      air(o, r, at, 4.2, 1.05, 70, 700, .42, true, 2.1);
      air(o, r, at + 1.6, 4.4, .42, 600, 3000, .22, true, .7);
    }
    return o;
  },
  gust(r) {
    const o = blank(4.6);
    air(o, r, 0, 4.4, 1, 80, 520 + r() * 200, .4 + r() * .15, false, 2.2);
    air(o, r, .5, 3.2, .35, 500, 1700, .45, false, 1.8);
    return o;
  },
  gull(r) {
    const o = blank(4.6), calls = 3 + (r() * 3 | 0), base = 1010 + r() * 180;
    for (let i = 0, at = .05; i < calls; i++) {
      const len = i ? .30 + r() * .12 : .62, p = base * (1 - i * .025);
      syllable(o, r, at, len, 1 - i * .11, glide(p * .86, p * 1.32, p * 1.18, p * .8), [.55, 1, .62, .34, .2, .1], .28, 88, .12, .16);
      at += len + .07 + r() * .06;
    }
    return distance(o, r, .55, 5200);
  },
  eagle(r) {
    const o = blank(4.4), p = 2500 + r() * 350;
    syllable(o, r, .05, 1.25 + r() * .3, 1, glide(p * .9, p * 1.1, p, p * .86, p * .7), [1, .42, .2, .08], .22, 54, .3, .08);
    if (r() > .4) syllable(o, r, 1.75, .7, .6, glide(p * .92, p, p * .74), [1, .4, .16], .22, 58, .28, .1);
    return distance(o, r, .85, 4300);
  },
  raven(r) {
    const o = blank(3.8), n = 2 + (r() * 2 | 0), p = 410 + r() * 90;
    for (let i = 0, at = .04; i < n; i++) {
      const len = .30 + r() * .1;
      syllable(o, r, at, len, .9, glide(p * .92, p * 1.08, p * .84), [.35, .62, 1, .92, .7, .42, .25, .14], .62, 47 + r() * 14, .5, .14);
      at += len + .17 + r() * .14;
    }
    return distance(o, r, .6, 3900);
  },
  songbird(r) {
    const o = blank(3.4), base = 3000 + r() * 900;
    for (let i = 0, at = .03; at < 2.1; i++) {
      const p = base * [1, 1.26, .84, 1.5, 1.12][(r() * 5) | 0], len = .06 + r() * .16;
      const reps = r() > .65 ? 3 : 1;
      for (let k = 0; k < reps; k++, at += len + .035)
        syllable(o, r, at, len, .65 + r() * .35, r() > .5 ? glide(p * .88, p * 1.08, p) : glide(p * 1.14, p * .92), [1, .11, .03], 0, 0, .02, .3);
      at += .05 + r() * .17;
    }
    return distance(o, r, .4, 7500);
  },
  distant_dragon(r) {
    const o = blank(6.4), p = 92 + r() * 46;
    const h = [.5, .9, 1, .82, .66, .5, .36, .27, .2, .14, .1, .07];
    syllable(o, r, .05, 1.9 + r() * .7, 1, glide(p * .8, p * 1.75, p * 1.5, p * 1.1, p * .7), h, .42, 27 + r() * 9, .9, .24);
    syllable(o, r, .12, 1.8, .4, glide(p * 1.7, p * 3.2, p * 2.6, p * 1.4), [1, .5, .22], .3, 34, .4, .3);
    if (r() > .35) syllable(o, r, 2.7, 1.1, .5, glide(p * .9, p * 1.3, p * .72), h, .5, 24, .8, .3);
    return distance(o, r, 1.05, 1150);
  },
  // Beds: seamless loops for each kind of place.
  leaves(r) {
    const o = looped(17);
    for (let i = 0; i < 6; i++) air(o, r, i * 2.9 + r(), 5, .34, 120, 700, .5, true, 1.3);
    for (let i = 0; i < 26; i++) air(o, r, r() * 17, .7 + r() * 1.6, .16 + r() * .2, 1300, 3400 + r() * 1800, .4, true, 1.4);
    return o;
  },
  crickets(r) {
    const o = looped(12);
    for (let c = 0; c < 6; c++) {
      const hz = 3900 + r() * 1000, gap = [.5, .6, .75, 1, .5, .6][c], loud = .16 + r() * .34, late = r() * gap;
      for (let at = late; at < 12 + late - .001; at += gap) for (let k = 0; k < 3; k++)
        syllable(o, r, (at + k * .032) % 12, .024, loud, () => hz, [1, .12], 0, 0, 0, .3);
    }
    for (let i = 0; i < 4; i++) air(o, r, i * 3, 5, .06, 100, 600, .5, true);
    return o;
  },
  jungle_insects(r) {
    const o = looped(14);
    for (let c = 0; c < 5; c++) {
      const hz = 2900 + c * 640 + r() * 200;
      for (let i = 0; i < 4; i++) syllable(o, r, (i * 3.5 + r() * 2) % 14, 4 + r() * 2, .12 + r() * .1, () => hz, [1, .2], .9, 22 + c * 9, .06, .5);
    }
    for (let i = 0; i < 5; i++) air(o, r, i * 2.8 + r(), 4.6, .22, 200, 1500, .5, true);
    return o;
  },
  marsh_night(r) {
    const o = looped(15);
    for (let c = 0; c < 5; c++) {
      const hz = 620 + r() * 900, gap = [1, 1.25, 1.5, 1.875, 2.5][c], late = r() * gap, loud = .16 + r() * .2;
      for (let at = late; at < 15 + late - .001; at += gap) if (r() > .22)
        syllable(o, r, at % 15, .13, loud, glide(hz * .9, hz * 1.1, hz), [1, .5, .25, .1], .8, 58, .05, .2);
    }
    for (let i = 0; i < 5; i++) air(o, r, i * 3, 5, .09, 100, 700, .5, true);
    return o;
  },
  river_water(r) {
    const o = looped(13);
    for (let i = 0; i < 8; i++) air(o, r, i * 1.63 + r() * .5, 3.4, .36, 260, 1500 + r() * 900, .5, true, 1.2);
    for (let i = 0; i < 230; i++) { const hz = 420 + r() * 1300; knock(o, r() * 13, hz, .035 + r() * .07, .012 + r() * .03, 1.35); }
    return o;
  },
  desert_wind(r) {
    const o = looped(18);
    for (let i = 0; i < 8; i++) air(o, r, i * 2.25 + r(), 4.8, .42 + r() * .3, 140, 620 + r() * 260, .5, true, 1.6);
    for (let i = 0; i < 9; i++) air(o, r, r() * 18, 2.4 + r() * 2, .12, 2300, 5200, .5, true, 1.3); // sliding sand
    return o;
  },
  cold_wind(r) {
    const o = looped(18);
    for (let i = 0; i < 8; i++) air(o, r, i * 2.25 + r(), 5, .4 + r() * .35, 80, 420 + r() * 200, .5, true, 1.5);
    for (let i = 0; i < 6; i++) { // a thin whistle where wind crosses ice
      const p = 560 + r() * 380;
      syllable(o, r, (i * 3 + r()) % 18, 3 + r() * 1.6, .05, glide(p, p * 1.18, p * .94), [1, .16], .15, 5, 1.3, .5);
    }
    return o;
  },
  high_wind(r) {
    const o = looped(16);
    for (let i = 0; i < 9; i++) air(o, r, i * 1.78 + r() * .6, 4.6, .6 + r() * .3, 45, 260 + r() * 120, .5, true, 1.4);
    for (let i = 0; i < 6; i++) air(o, r, i * 2.7 + r(), 4, .2, 900, 2300, .5, true, 1.5);
    return o;
  },
  cave_air(r) {
    const o = looped(19);
    for (let i = 0; i < 7; i++) air(o, r, i * 2.7 + r(), 6, .7, 38, 170 + r() * 70, .5, true, 1.2);
    for (let i = 0; i < 4; i++) { const p = 96 + r() * 60; syllable(o, r, (i * 4.7 + r()) % 19, 5.5, .06, glide(p, p * 1.06, p * .97), [1, .3], .1, 3, .3, .5); }
    return o;
  },
  // Callers.
  blackbird(r) {
    const o = blank(3.6), base = 1750 + r() * 350;
    for (let i = 0, at = .03; i < 6; i++) {
      const p = base * [1, 1.19, 1.33, .89, 1.5][(r() * 5) | 0], len = .13 + r() * .17;
      syllable(o, r, at, len, .9, glide(p, p * (.9 + r() * .25), p * (.92 + r() * .16)), [1, .16, .05], 0, 0, .02, .25);
      at += len + .02 + r() * .05;
    }
    for (let i = 0; i < 7; i++) syllable(o, r, 1.75 + i * .055, .045, .35, glide(4300 + r() * 900, 3500), [1, .1], 0, 0, .05, .3);
    return distance(o, r, .5, 6500);
  },
  lark(r) {
    const o = blank(4.2);
    for (let at = .02; at < 3.1;) {
      const p = 2900 + r() * 1700, reps = 2 + (r() * 4 | 0), len = .035 + r() * .045;
      for (let k = 0; k < reps; k++, at += len + .014) syllable(o, r, at, len, .5 + r() * .3, glide(p, p * 1.16, p * .93), [1, .08], 0, 0, .02, .3);
    }
    return distance(o, r, .3, 7800);
  },
  cuckoo(r) {
    const o = blank(4.4), p = 640 + r() * 60;
    for (let i = 0; i < 3; i++) {
      syllable(o, r, .05 + i * 1.12, .2, 1, glide(p * .97, p), [1, .1, .05], 0, 0, .05, .2);
      syllable(o, r, .38 + i * 1.12, .3, .9, glide(p * .8, p * .79), [1, .1, .05], 0, 0, .05, .2);
    }
    return distance(o, r, .75, 2600);
  },
  woodpecker(r) {
    const o = blank(2.8), hz = 900 + r() * 500, n = 13 + (r() * 7 | 0);
    for (let i = 0; i < n; i++) { const at = .03 + i * .052 - i * i * .0004; knock(o, at, hz, 1 - i / n * .6, .008, .7); air(o, r, at, .012, .5, 900, 4000, .1, false); }
    return distance(o, r, .8, 4200);
  },
  owl(r) {
    const o = blank(4.6), p = 345 + r() * 60;
    syllable(o, r, .04, .42, .8, glide(p * .95, p * 1.02, p * .96), [1, .22, .06], 0, 0, .1, .3);
    syllable(o, r, 1.02, .16, .55, () => p, [1, .2], 0, 0, .1, .3);
    syllable(o, r, 1.32, 1.05, 1, glide(p * .97, p * 1.05, p * .92), [1, .22, .06], .35, 9, .1, .2);
    return distance(o, r, .85, 1700);
  },
  dove(r) {
    const o = blank(3.6), p = 430 + r() * 50;
    [[.03, .2, .6], [.34, .55, 1], [1.02, .28, .7], [1.42, .26, .6]].forEach(([at, len, g]) =>
      syllable(o, r, at, len, g, glide(p * .93, p * 1.08, p * .95), [1, .3, .06], .25, 24, .08, .3));
    return distance(o, r, .45, 1900);
  },
  hawk(r) {
    const o = blank(3.8), p = 2050 + r() * 300;
    syllable(o, r, .04, 1.5, 1, glide(p, p * 1.12, p * .98, p * .8, p * .62), [1, .5, .3, .12], .38, 64, .55, .07);
    return distance(o, r, .8, 4300);
  },
  puffin(r) {
    const o = blank(2.9), p = 165 + r() * 40;
    for (let i = 0, at = .03; i < 2; i++) { const len = .55 + r() * .3; syllable(o, r, at, len, 1, glide(p, p * 1.28, p * 1.1, p * .8), [.4, .7, 1, .8, .5, .4, .2], .55, 31, .3, .25); at += len + .16; }
    return distance(o, r, .4, 2700);
  },
  loon(r) {
    const o = blank(5.4), p = 620 + r() * 80;
    syllable(o, r, .04, 2.1, 1, glide(p, p * 1.02, p * 1.5, p * 1.49, p * 1.46, p * 1.02), [1, .14, .07], 0, 0, .04, .14);
    if (r() > .4) syllable(o, r, 2.4, 1.2, .55, glide(p * 1.2, p * 1.52, p * 1.08), [1, .14, .07], .4, 8, .04, .2);
    return distance(o, r, 1.05, 2500);
  },
  wolf_howl(r) {
    const o = blank(7.5), p = 330 + r() * 70;
    syllable(o, r, .05, 3.4, 1, glide(p * .72, p * 1.25, p * 1.3, p * 1.27, p * 1.2, p * .82), [1, .5, .26, .12, .06], .05, 6, .1, .16);
    syllable(o, r, 1.3, 3.3, .5, glide(p * .9, p * 1.5, p * 1.53, p * 1.4, p), [1, .42, .2, .08], .05, 5, .1, .2);
    return distance(o, r, 1.1, 1300);
  },
  frog(r) {
    const o = blank(2.4), p = 190 + r() * 120, n = 2 + (r() * 3 | 0);
    for (let i = 0; i < n; i++) syllable(o, r, .03 + i * .42, .24, 1, glide(p * .9, p * 1.12, p), [.7, 1, .8, .55, .3, .15], .85, 74, .1, .25);
    return distance(o, r, .25, 2600);
  },
  tropical_bird(r) {
    const o = blank(3.8), p = 1100 + r() * 1100;
    const n = 3 + (r() * 4 | 0);
    for (let i = 0; i < n; i++) syllable(o, r, .03 + i * .27, .2, .6 + i / n * .4, glide(p * (.8 + i * .05), p * (1.5 + i * .05), p * 1.1), [1, .42, .2, .1], r() * .5, 70, .1, .2);
    return distance(o, r, .7, 5200);
  },
  cicada(r) {
    const o = blank(5.2), hz = 4100 + r() * 900;
    syllable(o, r, .02, 4.8, .7, () => hz, [1, .3], .92, 44 + r() * 20, .4, .4);
    return distance(o, r, .2, 7000);
  },
  whale(r) {
    const o = blank(9), p = 150 + r() * 70;
    syllable(o, r, .05, 3.2, 1, glide(p, p * 1.7, p * 1.5, p * 2.3), [1, .3, .12], 0, 0, .02, .35);
    syllable(o, r, 3.7, 2.9, .75, glide(p * 1.9, p * 1.2, p * .8), [1, .3, .12], .15, 11, .02, .3);
    return distance(o, r, 1.2, 800);
  },
  ice_crack(r) {
    const o = blank(3.6);
    for (let i = 0; i < 5; i++) { const at = .02 + Math.pow(r(), 2) * .9; knock(o, at, 1500 + r() * 1700, .4 + r() * .6, .035 + r() * .05, .28); }
    knock(o, .03, 130, .7, .16, .6);
    return distance(o, r, 1, 3600);
  },
  cave_drip(r) {
    const o = blank(3.2), n = 1 + (r() * 3 | 0);
    for (let i = 0; i < n; i++) knock(o, .02 + i * (.35 + r() * .3), 900 + r() * 900, .9 - i * .2, .03, 1.7);
    return distance(o, r, 1.3, 4200);
  },
  cave_rumble(r) {
    const o = blank(6.2);
    air(o, r, 0, 5.6, 1, 30, 150, .35, false, 1.5);
    for (let i = 0; i < 7; i++) knock(o, .8 + r() * 2.6, 180 + r() * 260, .05 + r() * .1, .03, .7);
    return distance(o, r, .9, 500);
  },
  bats(r) {
    const o = blank(2.6);
    for (let i = 0; i < 16; i++) { const p = 5200 + r() * 2600; syllable(o, r, .02 + r() * 1.7, .028 + r() * .03, .25 + r() * .5, glide(p * 1.2, p * .8), [1, .2], 0, 0, .1, .25); }
    for (let i = 0; i < 18; i++) air(o, r, .02 + i * .1, .06, .32, 300, 1500, .3, false);
    return distance(o, r, .7, 8500);
  },
};
const counts = { mountain_wind: 1, sea_breeze: 1, gust: 2, gull: 3, eagle: 2, raven: 3, songbird: 4, distant_dragon: 3,
  leaves: 1, crickets: 1, jungle_insects: 1, marsh_night: 1, river_water: 1, desert_wind: 1, cold_wind: 1, high_wind: 1, cave_air: 1,
  blackbird: 3, lark: 2, cuckoo: 2, woodpecker: 2, owl: 3, dove: 2, hawk: 2, puffin: 2, loon: 2, wolf_howl: 3, frog: 3,
  tropical_bird: 4, cicada: 2, whale: 2, ice_crack: 2, cave_drip: 3, cave_rumble: 2, bats: 2 };

fs.mkdirSync(output, { recursive: true });
for (const [name, count] of Object.entries(counts)) for (let i = 1; i <= count; i++) {
  const file = count === 1 ? name : name + '_' + i;
  if (process.argv[2] && !process.argv.includes(file)) continue;
  const s = make[name](randomFor('ambience/' + file));
  const loop = count === 1; // every single-take sound is a bed
  let peak = 0, power = 0;
  if (!loop) for (let i = 0; i < 2205; i++) s[s.length - 1 - i] *= i / 2205;
  for (const v of s) { peak = Math.max(peak, Math.abs(v)); power += v * v; }
  const gain = Math.min(.78 / peak, loop ? .12 / Math.sqrt(power / s.length) : 9);
  const pcm = Buffer.alloc(s.length * 2);
  for (let i = 0; i < s.length; i++) pcm.writeInt16LE(Math.round(32767 * s[i] * gain), i * 2);
  execFileSync(ffmpeg, ['-loglevel', 'error', '-y', '-f', 's16le', '-ar', String(rate), '-ac', '1', '-i', 'pipe:0',
    '-map_metadata', '-1', '-c:a', 'libvorbis', '-q:a', '4', path.join(output, file + '.ogg')], { input: pcm });
}
