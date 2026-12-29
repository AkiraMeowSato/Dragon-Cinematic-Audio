// Original mono calls for hatchlings and the Light Fury. Run with Node and FFmpeg (or set DCA_FFMPEG).
// node tools/make-voices.cjs [name]   Writes the recordings and registers them in sounds.json.
const fs = require('node:fs'), path = require('node:path');
const { spawnSync } = require('node:child_process');
const rate = 44100, assets = path.join(__dirname, '../src/main/resources/assets/dragon_cinematic_audio');
const ffmpeg = process.env.DCA_FFMPEG || 'ffmpeg';

function randomFor(key) {
  let s = 2166136261;
  for (const c of key) s = Math.imul(s ^ c.charCodeAt(0), 16777619) >>> 0;
  return () => { s ^= s << 13; s ^= s >>> 17; s ^= s << 5; return (s >>> 0) / 4294967296; };
}
const curve = (points, t) => {
  for (let i = 1; i < points.length; i++) if (t <= points[i][0]) {
    const [a, x] = points[i - 1], [b, y] = points[i], k = (t - a) / (b - a || 1);
    return x + (y - x) * k * k * (3 - 2 * k);
  }
  return points.at(-1)[1];
};

/** One breath through a small throat. pitch and level are curves over 0..1; formants are [Hz, width, gain]. */
function call(out, random, at, o) {
  const start = Math.round(at * rate), n = Math.round(o.length * rate), wander = random() * 9;
  let phase = random(), low = 0, band = 0, slow = 0;
  for (let i = 0; i < n && start + i < out.length; i++) {
    const t = i / n, sec = i / rate;
    slow += .004 * (random() * 2 - 1 - slow);
    const f = curve(o.pitch, t) * (1 + (o.vibrato || 0) * Math.sin(2 * Math.PI * (o.rate || 22) * sec + wander) + slow * .6);
    phase += f / rate;
    let tone = 0;
    for (let k = 1; k * f < 9000 && k < 26; k++) {
      let gain = Math.pow(k, -(o.tilt || 1.3)), shape = .12;
      for (const [hz, width, g] of o.formants) shape += g * Math.exp(-(((k * f - hz) / width) ** 2));
      tone += Math.sin(2 * Math.PI * k * phase + k * k * .7) * gain * shape;
    }
    // Rasp opens and closes the throat; breath is noise in the upper formant.
    const rasp = o.rasp ? 1 - o.rasp * (.5 + .5 * Math.sin(2 * Math.PI * (o.flutter || 38) * sec + 3 * slow)) : 1;
    const centre = 2 * Math.sin(Math.PI * Math.min(9000, o.air || 3200) / rate);
    low += centre * band; band += centre * ((random() * 2 - 1) - low - .7 * band);
    const edge = Math.min(1, t * o.length / .012, (1 - t) * o.length / .03);
    out[start + i] += (tone * (1 - (o.breath || .1)) + band * (o.breath || .1) * 1.6) * rasp * curve(o.level, t) * edge * (o.gain || 1);
  }
}

// Hatchlings: base pitch, throat, rasp and breath differ by species, so each one is recognisable.
const hatchlings = {
  night_fury:          { base: 560, formants: [[900, 420, 1], [2300, 700, .7]], rasp: .15, breath: .16, trill: .05 },
  light_fury:          { base: 690, formants: [[1200, 480, 1], [3000, 800, .8]], rasp: .05, breath: .24, trill: .07 },
  deadly_nadder:       { base: 780, formants: [[1500, 420, 1], [3400, 600, .9]], rasp: .30, breath: .12, trill: .10, flutter: 52 },
  monstrous_nightmare: { base: 430, formants: [[800, 340, 1], [1900, 600, .7]], rasp: .45, breath: .20, trill: .04, flutter: 34 },
  gronckle:            { base: 300, formants: [[520, 260, 1], [1300, 420, .6]], rasp: .35, breath: .10, trill: .03, flutter: 27 },
  hideous_zippleback:  { base: 520, formants: [[1000, 400, 1], [2600, 600, .6]], rasp: .20, breath: .34, trill: .05, twin: 1.19 },
  skrill:              { base: 730, formants: [[1700, 500, 1], [3700, 700, 1]], rasp: .50, breath: .22, trill: .06, flutter: 61 },
  whispering_death:    { base: 390, formants: [[1400, 500, .8], [3100, 900, 1]], rasp: .62, breath: .42, trill: .03, flutter: 44 },
  terrible_terror:     { base: 960, formants: [[1900, 520, 1], [3900, 800, .7]], rasp: .10, breath: .10, trill: .12 },
  hobgobbler:          { base: 450, formants: [[700, 300, 1], [1700, 450, .8]], rasp: .08, breath: .12, trill: .09, flutter: 19 },
  speed_stinger:       { base: 840, formants: [[2100, 480, 1], [4200, 800, .8]], rasp: .38, breath: .18, trill: .04, flutter: 70 },
};
function hatchling(name, kind, take) {
  const s = hatchlings[name], random = randomFor(name + kind + take), between = (a, b) => a + (b - a) * random();
  const out = new Float64Array(Math.round(rate * { chirp: .95, squeak: .55, coo: 1.35, growl: .95 }[kind]));
  const f = s.base * between(.95, 1.06), common = { formants: s.formants, rasp: s.rasp, breath: s.breath, flutter: s.flutter, air: s.formants[1][0] };
  const say = (at, o) => {
    call(out, random, at, { ...common, ...o });
    if (s.twin) call(out, random, at + .035, { ...common, ...o, pitch: o.pitch.map(([t, hz]) => [t, hz * s.twin]), gain: (o.gain || 1) * .6 });
  };
  if (kind === 'chirp') {
    const count = 2 + Math.floor(random() * 2);
    for (let i = 0, at = .02; i < count; i++) {
      const length = between(.12, .2), up = between(1.25, 1.6);
      say(at, { length, vibrato: s.trill, rate: between(20, 30), pitch: [[0, f], [.45, f * up], [1, f * between(.95, 1.35)]], level: [[0, .2], [.3, 1], [1, .1]], gain: 1 - i * .16 });
      at += length + between(.05, .11);
    }
  } else if (kind === 'squeak') {
    say(.01, { length: between(.3, .42), breath: s.breath + .1, vibrato: .02, tilt: 1.05, pitch: [[0, f * 1.5], [.18, f * between(2, 2.3)], [1, f * 1.2]], level: [[0, .5], [.12, 1], [.55, .7], [1, .05]] });
  } else if (kind === 'coo') {
    say(.03, { length: between(.85, 1.1), rasp: s.rasp * .4, tilt: 1.9, vibrato: s.trill * .5, rate: 9, pitch: [[0, f * .72], [.3, f * .88], [1, f * .58]], level: [[0, 0], [.35, .8], [1, 0]], breath: s.breath + .15 });
  } else {
    say(.02, { length: between(.55, .75), rasp: Math.min(.8, s.rasp + .4), flutter: (s.flutter || 38) * .8, tilt: 1, vibrato: .015, pitch: [[0, f * .5], [.35, f * .64], [1, f * .45]], level: [[0, .3], [.25, 1], [.7, .8], [1, .05]] });
  }
  return out;
}

const light = { formants: [[760, 340, 1], [1900, 520, .75], [3600, 900, .45]], breath: .24, air: 4200 };
const lightFury = {
  light_fury_friendly(random) {
    const out = new Float64Array(rate * 1.25);
    call(out, random, .03, { ...light, length: .42, vibrato: .035, rate: 17, pitch: [[0, 270], [.5, 390], [1, 345]], level: [[0, 0], [.35, 1], [1, .15]] });
    call(out, random, .5, { ...light, length: .62, vibrato: .055, rate: 24, pitch: [[0, 360], [.3, 540], [1, 410]], level: [[0, .1], [.3, .9], [1, 0]] });
    return out;
  },
  light_fury_warning(random) {
    const out = new Float64Array(rate * 1.3);
    call(out, random, .02, { ...light, length: 1.15, rasp: .7, flutter: 41, breath: .5, air: 5200, tilt: 1, pitch: [[0, 165], [.3, 215], [1, 140]], level: [[0, .1], [.28, 1], [.7, .75], [1, 0]] });
    return out;
  },
  light_fury_sleepy(random) {
    const out = new Float64Array(rate * 1.7);
    call(out, random, .04, { ...light, length: 1.5, tilt: 2, breath: .42, air: 2600, vibrato: .012, rate: 7, pitch: [[0, 250], [.25, 300], [1, 185]], level: [[0, 0], [.35, .9], [1, 0]] });
    return out;
  },
  light_fury_cloak: random => shimmer(random, false),
  light_fury_uncloak: random => shimmer(random, true),
};
/** Air folding shut over the dragon, with a faint glassy ring. Coming back runs the other way. */
function shimmer(random, back) {
  const seconds = back ? 1.1 : 1.6, out = new Float64Array(Math.round(rate * seconds));
  const rings = [1230, 1845, 2590, 3480, 4710].map(hz => ({ hz: hz * (.99 + .02 * random()), at: random() * .35, phase: random() * 6 }));
  let low = 0, band = 0;
  for (let i = 0; i < out.length; i++) {
    const t = i / out.length, k = back ? 1 - t : t, centre = 2 * Math.sin(Math.PI * (380 + 4800 * k * k) / rate);
    low += centre * band; band += centre * (random() * 2 - 1 - low - .45 * band);
    const swell = back ? Math.sin(Math.PI * Math.pow(t, .45)) : Math.sin(Math.PI * Math.pow(t, .8));
    let glass = 0;
    for (const r of rings) if (t > r.at) glass += Math.sin(2 * Math.PI * r.hz * i / rate * (back ? 1 : 1 + .02 * t) + r.phase) * Math.exp(-(t - r.at) * 4.5) * Math.min(1, (t - r.at) * 18);
    out[i] = band * swell * .8 + glass * .1 * Math.min(1, (1 - t) * 6);
  }
  return out;
}

function write(name, samples) {
  // Level by the loud part of the call, so short and long calls match.
  const block = 1024, energy = [];
  for (let i = 0; i + block <= samples.length; i += block) { let e = 0; for (let j = 0; j < block; j++) e += samples[i + j] ** 2; energy.push(e / block); }
  const top = Math.max(...energy), kept = energy.filter(e => e > top / 50), rms = Math.sqrt(kept.reduce((a, b) => a + b, 0) / kept.length);
  let peak = 0; for (const s of samples) peak = Math.max(peak, Math.abs(s));
  const gain = Math.min(.8 / peak, .15 / rms), pcm = Buffer.alloc(samples.length * 2);
  samples.forEach((s, i) => pcm.writeInt16LE(Math.round(32767 * s * gain), i * 2));
  const file = path.join(assets, 'sounds', name + '.ogg');
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const run = spawnSync(ffmpeg, ['-loglevel', 'error', '-y', '-f', 's16le', '-ar', String(rate), '-ac', '1', '-i', 'pipe:0', '-map_metadata', '-1', '-c:a', 'libvorbis', '-q:a', '3', file], { input: pcm });
  if (run.status) throw new Error(String(run.stderr));
}

const jobs = { ...Object.fromEntries(Object.entries(lightFury).map(([n, f]) => [n, () => f(randomFor(n))])) };
const events = {};
for (const n in lightFury) events[n] = [{ name: n, attenuation_distance: 26 }];
for (const s in hatchlings) for (const kind of ['chirp', 'squeak', 'coo', 'growl']) {
  events[`baby/${s}_${kind}`] = [1, 2].map(take => ({ name: `baby/${s}_${kind}_${take}`, attenuation_distance: 20 }));
  for (const take of [1, 2]) jobs[`baby/${s}_${kind}_${take}`] = () => hatchling(s, kind, take);
}
for (const n in jobs) if (!process.argv[2] || process.argv[2] === n) write(n, jobs[n]());
for (const phase of ['loop', 'pullout']) events['dive/light_fury_' + phase] = [{ name: 'dive/light_fury_' + phase, attenuation_distance: 32 }];
const index = path.join(assets, 'sounds.json'), all = JSON.parse(fs.readFileSync(index, 'utf8'));
for (const n in events) all[n] = { sounds: events[n].map(s => ({ ...s, name: 'dragon_cinematic_audio:' + s.name })) };
fs.writeFileSync(index, JSON.stringify(all, null, 2) + '\n');
