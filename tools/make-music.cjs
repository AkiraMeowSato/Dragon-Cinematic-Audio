// Original default songs. Run with Node and FFmpeg (or set DCA_FFMPEG). Pass song ids to rebuild only those.
const fs = require('node:fs'), path = require('node:path');
const { spawnSync } = require('node:child_process');
const rate = 44100, TAU = Math.PI * 2;
const output = path.join(__dirname, '../src/main/resources/assets/dragon_cinematic_audio/sounds/music');
const ffmpeg = process.env.DCA_FFMPEG || 'ffmpeg';
const MODES = { major: [0, 2, 4, 5, 7, 9, 11], minor: [0, 2, 3, 5, 7, 8, 10], dorian: [0, 2, 3, 5, 7, 9, 10], mixolydian: [0, 2, 4, 5, 7, 9, 10], lydian: [0, 2, 4, 6, 7, 9, 11] };

// Melodies are "degree:beats", with - for a rest. Degree 8 is the octave. Each part is eight bars.
const SONGS = [
  { id: 'fjord_morning', mode: 'dorian', root: 62, bpm: 88, beats: 4, lead: 'flute', plan: 'calm',
    a: '5:1.5 4:.5 3:1 1:1|2:1 3:.5 4:.5 2:2|1:1.5 2:.5 3:1 5:1|4:3 -:1|5:1.5 6:.5 8:1 7:1|5:1 4:.5 3:.5 4:2|3:1 2:.5 1:.5 0:1 2:1|1:3 -:1', ac: '1 7 1 4 1 4 7 1',
    b: '8:2 7:1 5:1|6:1.5 5:.5 4:2|5:1 6:.5 7:.5 8:1 9:1|7:3 -:1|8:2 9:1 7:1|6:1 5:1 4:1 3:1|4:1.5 3:.5 2:1 0:1|1:3 -:1', bc: '3 4 1 7 3 4 7 1' },
  { id: 'moss_and_stone', again: true, mode: 'mixolydian', root: 67, bpm: 104, beats: 3, lead: 'lyre', plan: 'calm',
    a: '1:1 3:1 5:1|6:1.5 5:.5 3:1|4:1 3:1 2:1|3:2 1:1|1:1 3:1 5:1|8:1.5 7:.5 5:1|4:1 2:1 0:1|1:3', ac: '1 4 7 1 1 1 7 1',
    b: '7:2 6:1|5:1 6:1 7:1|8:1.5 7:.5 6:1|5:3|4:1 5:1 6:1|5:1.5 4:.5 3:1|2:1 3:1 0:1|1:3', bc: '7 4 1 5 4 1 7 1' },
  { id: 'the_long_shore', mode: 'minor', root: 57, bpm: 76, beats: 4, lead: 'cello', plan: 'calm',
    a: '1:2 5:1.5 4:.5|3:1 2:1 1:2|3:1.5 4:.5 5:1 7:1|6:3 5:1|8:2 7:1 5:1|6:1 5:.5 4:.5 3:2|4:1 3:.5 2:.5 0:1 2:1|1:4', ac: '1 6 3 4 1 6 7 1',
    b: '5:1 7:1 8:2|7:1.5 6:.5 5:2|6:1 5:1 4:1 6:1|5:4|3:1 4:1 5:1.5 8:.5|7:2 5:2|6:1 4:1 2:1 0:1|1:4', bc: '3 7 4 5 6 3 7 1' },
  { id: 'first_leap', mode: 'major', root: 62, bpm: 100, beats: 4, lead: 'horn', plan: 'rise',
    a: '1:1 2:.5 3:.5 5:2|6:1 5:.5 3:.5 2:2|3:1 5:.5 6:.5 8:2|7:1 6:1 5:2|6:1 8:.5 9:.5 10:2|9:1 8:.5 6:.5 5:2|4:1 6:1 5:1 2:1|1:4', ac: '1 4 1 5 6 1 4 1',
    b: '10:1.5 9:.5 8:1 5:1|9:1.5 8:.5 6:2|8:1.5 6:.5 5:1 3:1|6:2 5:2|10:1.5 11:.5 12:1 10:1|9:1 8:1 6:1 8:1|9:2 7:2|8:4', bc: '6 4 1 5 6 4 5 1' },
  { id: 'above_the_isles', again: true, mode: 'mixolydian', root: 62, bpm: 152, beats: 3, lead: 'flute', plan: 'soar',
    a: '5:2 6:1|8:2 9:1|8:1 6:1 5:1|3:3|4:2 5:1|6:2 8:1|7:1 6:1 4:1|5:3', ac: '1 1 4 1 4 4 7 5',
    b: '10:2 9:1|8:2 6:1|7:1 8:1 9:1|5:3|6:2 8:1|10:1 9:1 8:1|7:2 9:1|8:3', bc: '1 4 7 5 4 1 7 1' },
  { id: 'windward', mode: 'major', root: 65, bpm: 112, beats: 4, lead: 'strings', plan: 'soar',
    a: '3:1.5 2:.5 1:1 5:1|6:3 5:1|4:1.5 3:.5 2:1 6:1|5:4|8:1.5 7:.5 6:1 5:1|6:2 3:2|4:1 5:1 2:1 3:1|1:4', ac: '1 4 2 5 6 4 5 1',
    b: '5:1 6:1 8:2|9:1.5 8:.5 6:2|5:1 6:1 10:2|9:4|10:1 9:1 8:1 6:1|5:1.5 6:.5 8:2|6:1 5:1 2:1 7:1|8:4', bc: '4 5 6 5 4 1 5 1' },
  { id: 'tailwind', mode: 'dorian', root: 64, bpm: 144, beats: 4, lead: 'fiddle', plan: 'drive',
    a: '1:.5 2:.5 3:.5 5:.5 4:1 3:1|5:1.5 4:.5 3:.5 2:.5 1:1|0:.5 1:.5 2:.5 4:.5 3:1 2:1|1:2 5:2|8:.5 7:.5 5:.5 7:.5 8:1 9:1|7:1.5 5:.5 4:.5 3:.5 4:1|5:.5 4:.5 3:.5 2:.5 3:1 0:1|1:4', ac: '1 1 7 1 1 4 7 1',
    b: '8:1.5 9:.5 10:1 8:1|7:1.5 8:.5 9:1 7:1|6:1.5 7:.5 8:1 6:1|5:2 7:2|8:1.5 9:.5 10:1 12:1|11:1 10:1 9:1 7:1|6:1 8:1 7:1 9:1|8:4', bc: '3 7 4 5 3 7 4 1' },
  { id: 'roof_of_the_sky', mode: 'lydian', root: 60, bpm: 66, beats: 4, lead: 'choir', plan: 'vast',
    a: '5:3 4:1|3:2 5:2|7:3 6:1|5:4|8:3 7:1|6:2 4:2|5:2 2:2|3:4', ac: '1 2 1 5 6 2 5 1',
    b: '9:2 8:2|7:2 5:2|6:3 8:1|7:4|10:2 9:2|8:2 6:2|4:2 7:2|8:4', bc: '2 5 6 3 6 2 5 1' },
  { id: 'open_hand', mode: 'major', root: 60, bpm: 78, beats: 3, lead: 'flute', plan: 'tender',
    a: '3:2 2:1|5:2 3:1|6:1 5:1 3:1|2:3|3:2 5:1|8:2 6:1|5:1 3:1 2:1|1:3', ac: '1 6 4 5 1 4 5 1',
    b: '6:2 8:1|7:1 6:1 5:1|4:2 6:1|5:3|6:2 9:1|8:1 7:1 5:1|4:1 3:1 2:1|1:3', bc: '4 3 2 5 4 6 5 1' },
  { id: 'hollow_of_wings', mode: 'dorian', root: 57, bpm: 60, beats: 4, lead: 'choir', plan: 'tender',
    a: '1:3 2:1|4:2 3:2|5:3 4:1|2:4|3:3 5:1|6:2 5:2|4:2 2:2|1:4', ac: '1 4 1 7 3 4 7 1',
    b: '8:2 7:2|5:3 6:1|7:2 5:2|4:4|6:2 5:2|3:3 4:1|2:2 0:2|1:4', bc: '1 3 7 4 4 3 7 1' },
  { id: 'low_embers', mode: 'major', root: 55, bpm: 68, beats: 3, lead: 'lyre', plan: 'tender',
    a: '5:2 3:1|4:1 3:1 2:1|1:2 3:1|2:3|6:2 5:1|3:1 4:1 5:1|2:2 0:1|1:3', ac: '1 4 6 5 4 1 5 1',
    b: '8:2 6:1|5:2 3:1|6:1 5:1 4:1|3:3|4:2 6:1|5:1 3:1 1:1|2:1 3:1 2:1|1:3', bc: '4 1 2 6 4 1 5 1' },
  { id: 'small_talk', mode: 'mixolydian', root: 65, bpm: 116, beats: 4, lead: 'reed', plan: 'play',
    a: '1:.5 3:.5 5:1 3:.5 5:.5 6:1|5:1 3:1 -:2|4:.5 6:.5 8:1 7:.5 6:.5 4:1|5:1 2:1 -:2|1:.5 3:.5 5:1 6:.5 5:.5 8:1|7:1 5:1 -:2|4:.5 5:.5 4:.5 3:.5 2:1 0:1|1:2 -:2', ac: '1 1 4 5 1 7 7 1',
    b: '8:1 7:.5 6:.5 7:1 5:1|6:1 5:.5 4:.5 5:2|4:1 5:.5 6:.5 5:1 3:1|2:2 -:2|8:1 9:.5 8:.5 7:1 5:1|6:.5 7:.5 8:1 5:2|4:.5 3:.5 2:1 3:.5 2:.5 0:1|1:2 -:2', bc: '7 4 1 5 7 4 7 1' },
  { id: 'iron_tide', mode: 'minor', root: 62, bpm: 132, beats: 4, lead: 'horn', plan: 'battle',
    a: '1:1.5 1:.5 3:1 2:1|1:2 5:2|6:1.5 5:.5 4:1 3:1|2:4|1:1.5 1:.5 3:1 5:1|8:2 7:2|6:1 5:1 4:1 2:1|1:4', ac: '1 1 6 7 1 3 4 1',
    b: '8:3 7:1|6:2 5:2|7:3 6:1|5:4|8:2 10:2|9:2 7:2|6:1 7:1 8:1 9:1|8:4', bc: '6 4 7 5 6 7 4 1' },
  { id: 'shield_wall', mode: 'dorian', root: 57, bpm: 108, beats: 4, lead: 'strings', plan: 'battle',
    a: '1:1 0:.5 1:.5 3:1 1:1|4:1.5 3:.5 1:2|1:1 0:.5 1:.5 5:1 4:1|3:2 2:2|1:1 0:.5 1:.5 3:1 5:1|7:1.5 5:.5 4:2|3:1 4:1 2:1 0:1|1:4', ac: '1 4 1 7 1 7 4 1',
    b: '5:2 8:2|7:1 5:1 4:2|5:2 9:2|8:1 7:1 5:2|10:2 9:1 8:1|7:2 5:2|4:1 5:1 3:1 2:1|1:4', bc: '1 7 5 1 3 7 4 1' },
  { id: 'cracked_shield', mode: 'minor', root: 60, bpm: 92, beats: 4, lead: 'cello', plan: 'tense',
    a: '1:3 2:1|3:2 2:2|1:3 0:1|-1:4|1:3 3:1|5:2 4:2|3:1 2:1 0:2|1:4', ac: '1 6 4 5 1 6 5 1',
    b: '5:3 6:1|5:2 3:2|4:3 5:1|2:4|6:3 7:1|8:2 5:2|4:1 3:1 2:1 0:1|1:4', bc: '6 1 4 7 6 3 5 1' },
  { id: 'northern_lights', mode: 'lydian', root: 64, bpm: 62, beats: 4, lead: 'glass', plan: 'vast',
    a: '5:1 7:1 9:2|8:2 5:2|4:1 5:1 7:2|6:4|5:1 7:1 10:2|9:2 7:2|6:1 5:1 2:2|3:4', ac: '1 6 2 5 1 3 5 1',
    b: '10:2 9:1 7:1|8:4|7:2 6:1 4:1|5:4|6:1 7:1 8:2|9:2 5:2|4:2 2:2|1:4', bc: '3 6 2 5 6 3 5 1' },
  { id: 'deep_stone', mode: 'minor', root: 57, bpm: 56, beats: 4, lead: 'glass', plan: 'deep',
    a: '1:3 -:1|5:2 4:2|3:3 -:1|2:4|1:3 -:1|6:2 5:2|3:2 0:2|1:4', ac: '1 4 6 5 1 6 5 1',
    b: '8:3 -:1|7:2 5:2|6:3 -:1|5:4|4:3 -:1|3:2 5:2|2:2 0:2|1:4', bc: '1 3 6 5 4 6 5 1' },
];
// Each plan is a list of sections: melody part (or none), layers, strength, bars.
const S = (part, layers, strength = 1, bars = 8) => ({ part, layers: layers.split(' '), strength, bars });
const PLANS = {
  calm: [S('', 'pad harp', .6, 4), S('a', 'pad harp lead', .8), S('b', 'pad harp lead bass', .9), S('a', 'pad harp lead bass frame counter', 1), S('', 'pad harp', .6, 4)],
  tender: [S('', 'harp', .6, 2), S('a', 'harp lead pad', .8), S('b', 'harp lead pad bass', .95), S('a', 'harp lead pad bass counter', 1), S('', 'harp pad', .5, 2)],
  vast: [S('', 'pad drone', .6, 2), S('a', 'pad drone lead', .8), S('b', 'pad drone lead choirpad harp', 1), S('', 'pad drone harp', .6, 3)],
  deep: [S('', 'drone drips', .7, 3), S('a', 'drone lead drips', .9), S('b', 'drone lead choirpad pulse', 1), S('', 'drone drips', .6, 2)],
  rise: [S('', 'pad harp', .5, 2), S('a', 'pad harp lead', .65), S('b', 'pad harp lead bass ostinato frame', .85), S('a', 'pad lead bass ostinato big counter choirpad', 1), S('b', 'pad lead bass ostinato big choirpad counter', 1.05), S('', 'pad harp', .6, 2)],
  soar: [S('', 'harp pad', .6, 4), S('a', 'harp pad lead bass', .8), S('b', 'harp pad lead bass frame ostinato', .95), S('a', 'harp pad lead bass frame ostinato counter', 1), S('b', 'harp pad lead bass big ostinato choirpad counter', 1.05), S('', 'harp pad', .6, 4)],
  drive: [S('', 'ostinato frame', .7, 4), S('a', 'ostinato frame bass lead', .85), S('a', 'ostinato big bass lead harp', .95), S('b', 'ostinato big bass lead pad counter', 1), S('a', 'ostinato big bass lead pad harp counter', 1), S('b', 'ostinato big bass lead pad choirpad counter', 1.05), S('', 'pad bass big', .8, 2)],
  play: [S('', 'pluck frame', .6, 2), S('a', 'pluck frame lead', .85), S('b', 'pluck frame lead bass pad', .95), S('a', 'pluck frame lead bass harp counter', 1), S('b', 'pluck frame lead bass harp pad', 1), S('', 'pluck', .6, 2)],
  battle: [S('', 'ostinato big', .75, 4), S('a', 'ostinato big bass lead', .9), S('b', 'ostinato big bass lead pad choirpad', 1), S('a', 'ostinato big bass lead pad counter', 1), S('b', 'ostinato big bass lead pad choirpad counter', 1.08), S('', 'pad big bass', .85, 2)],
  tense: [S('', 'drone pulse', .7, 4), S('a', 'drone pulse lead', .85), S('b', 'drone pulse lead pad ostinato', 1), S('a', 'drone pulse lead pad big', 1), S('', 'drone pulse', .7, 2)],
};

function randomFor(key) {
  let s = 2166136261;
  for (const c of key) s = Math.imul(s ^ c.charCodeAt(0), 16777619) >>> 0;
  return () => { s ^= s << 13; s ^= s >>> 17; s ^= s << 5; return (s >>> 0) / 4294967296; };
}
const hz = midi => 440 * Math.pow(2, (midi - 69) / 12);
const phases = 4096, sine = Float64Array.from({ length: phases }, (_, i) => Math.sin(TAU * i / phases));

class Studio {
  constructor(seconds, rnd) {
    const n = Math.ceil(seconds * rate);
    this.l = new Float64Array(n); this.r = new Float64Array(n); this.wetL = new Float64Array(n); this.wetR = new Float64Array(n); this.rnd = rnd;
  }
  put(i, v, pan, wet) {
    if (i < 0 || i >= this.l.length) return;
    const a = v * Math.sqrt((1 - pan) / 2), b = v * Math.sqrt((1 + pan) / 2);
    this.l[i] += a; this.r[i] += b; this.wetL[i] += a * wet; this.wetR[i] += b * wet;
  }
  // Harmonic tone with an envelope, vibrato, optional ensemble detune and breath.
  tone(at, len, midi, gain, o) {
    const n = Math.round((len + o.release) * rate), from = Math.round(at * rate), f = hz(midi), voices = o.voices || 1;
    const top = Math.min(o.harmonics.length, Math.floor(9000 / f));
    for (let u = 0; u < voices; u++) {
      const cents = voices > 1 ? (u / (voices - 1) - .5) * o.spread : 0, step = f * Math.pow(2, cents / 1200) / rate;
      const pan = (o.pan || 0) + (voices > 1 ? (u / (voices - 1) - .5) * 1.1 : 0), late = voices > 1 ? Math.round(this.rnd() * .02 * rate) : 0;
      const vibHz = o.vibHz * (1 + (this.rnd() - .5) * .16), vibAt = this.rnd();
      let phase = this.rnd(), breath = 0;
      for (let i = 0; i < n; i++) {
        const t = i / rate, body = t < len ? Math.min(1, t / o.attack) : Math.max(0, 1 - (t - len) / o.release);
        const held = Math.min(t, len), env = body * body * (3 - 2 * body) * (o.sustain + (1 - o.sustain) * Math.exp(-held / o.decay));
        const vib = 1 + o.vib * Math.min(1, t / .5) * sine[((t * vibHz + vibAt) * phases | 0) % phases];
        phase += step * vib;
        const bright = o.bloom ? .35 + .65 * env : 1;
        let v = 0, lift = 1;
        for (let k = 0; k < top; k++) { v += o.harmonics[k] * lift * sine[(phase * (k + 1) % 1) * phases | 0]; lift *= bright; }
        if (o.breath) { breath += .22 * (this.rnd() * 2 - 1 - breath); v += breath * o.breath; }
        this.put(from + late + i, v * env * gain / Math.sqrt(voices), Math.max(-1, Math.min(1, pan)), o.wet);
      }
    }
  }
  // Karplus-Strong string.
  pluck(at, midi, gain, o) {
    const f = hz(midi), period = rate / f - 1.5, size = Math.floor(period), frac = period - size, line = new Float64Array(size + 1);
    let soft = 0;
    for (let i = 0; i <= size; i++) { soft += o.bright * (this.rnd() * 2 - 1 - soft); line[i] = soft; }
    const mean = line.reduce((a, b) => a + b, 0) / line.length, peak = Math.max(...line.map(v => Math.abs(v - mean)));
    for (let i = 0; i <= size; i++) line[i] = (line[i] - mean) / peak;
    const n = Math.round(o.ring * rate), from = Math.round(at * rate), loss = Math.pow(.001, 1 / (f * o.ring));
    let p = 0, prev = 0, last = 0;
    for (let i = 0; i < n; i++) {
      const q = (p + 1) % (size + 1), cur = line[p];
      const tuned = cur * (1 - frac) + last * frac; last = cur;
      line[p] = (tuned + prev) * .5 * loss; prev = tuned; p = q;
      this.put(from + i, cur * gain * Math.min(1, (n - i) / 2000), o.pan, o.wet);
    }
  }
  drum(at, gain, o) {
    const from = Math.round(at * rate), n = Math.round(o.ring * 5 * rate);
    let phase = 0, skin = 0, low = 0;
    for (let i = 0; i < n; i++) {
      const t = i / rate;
      phase += o.hz * (1 + o.bend * Math.exp(-t / .03)) / rate;
      const w = this.rnd() * 2 - 1; skin += o.snap * (w - skin); low += .03 * (skin - low);
      const v = Math.sin(TAU * phase) * Math.exp(-t / o.ring) + .35 * Math.sin(TAU * phase * 1.59) * Math.exp(-t / (o.ring * .5)) + (skin - low) * o.noise * Math.exp(-t / .028);
      this.put(from + i, v * gain * Math.min(1, i / 40), o.pan, o.wet);
    }
  }
  // Freeverb-style hall.
  reverb(size, damp, level) {
    const run = (input, spread) => {
      const out = new Float64Array(input.length);
      for (const d of [1557, 1617, 1491, 1422, 1277, 1356, 1188, 1116]) {
        const buf = new Float64Array(d + spread); let p = 0, s = 0;
        for (let i = 0; i < input.length; i++) { const y = buf[p]; s = y * (1 - damp) + s * damp; buf[p] = input[i] * .03 + s * size; out[i] += y; p = (p + 1) % buf.length; }
      }
      for (const d of [225, 556, 441, 341]) {
        const buf = new Float64Array(d + spread); let p = 0;
        for (let i = 0; i < out.length; i++) { const b = buf[p], y = b - out[i]; buf[p] = out[i] + b * .5; out[i] = y; p = (p + 1) % buf.length; }
      }
      return out;
    };
    const a = run(this.wetL, 0), b = run(this.wetR, 23);
    for (let i = 0; i < a.length; i++) { this.l[i] += (a[i] * .85 + b[i] * .15) * level; this.r[i] += (b[i] * .85 + a[i] * .15) * level; }
  }
}
const saw = (n, tilt) => Array.from({ length: n }, (_, k) => Math.pow(k + 1, -tilt));
const formant = f0 => Array.from({ length: 24 }, (_, k) => { const f = f0 * (k + 1), at = (c, w, g) => g * Math.exp(-Math.pow((f - c) / w, 2)); return (at(640, 190, 1) + at(1120, 210, .5) + at(2700, 380, .16) + .05) / Math.pow(k + 1, .45); });
const VOICES = {
  flute: { harmonics: [1, .28, .1, .03], attack: .07, release: .16, decay: 1.5, sustain: .85, vib: .0065, vibHz: 5.2, breath: .16, wet: .8, pan: .12, level: .3 },
  horn: { harmonics: [1, .8, .55, .36, .22, .13, .08, .05], bloom: true, attack: .06, release: .2, decay: 1.2, sustain: .8, vib: .002, vibHz: 4.6, voices: 3, spread: 9, wet: .8, pan: -.15, level: .22 },
  strings: { harmonics: saw(14, 1.15), bloom: true, attack: .11, release: .28, decay: 2, sustain: .9, vib: .005, vibHz: 5.4, voices: 5, spread: 17, wet: .7, pan: 0, level: .2 },
  cello: { harmonics: [1, .7, .55, .3, .3, .16, .12, .1, .06, .04], bloom: true, attack: .1, release: .25, decay: 2, sustain: .85, vib: .0055, vibHz: 5, voices: 2, spread: 7, wet: .65, pan: .1, level: .27, shift: -12 },
  fiddle: { harmonics: [.8, 1, .6, .5, .34, .3, .16, .12, .08, .05], bloom: true, attack: .03, release: .09, decay: .8, sustain: .75, vib: .005, vibHz: 5.8, voices: 2, spread: 8, wet: .45, pan: .12, level: .19 },
  reed: { harmonics: [1, .1, .62, .08, .36, .06, .18, .04, .08], attack: .025, release: .08, decay: .6, sustain: .7, vib: .004, vibHz: 5.4, breath: .05, wet: .4, pan: .1, level: .2 },
  glass: { harmonics: [1, 0, .28, 0, .08, .05], attack: .01, release: 1.4, decay: .9, sustain: .16, vib: .002, vibHz: 3.5, voices: 2, spread: 5, wet: 1, pan: 0, level: .36 },
};
function lead(st, name, at, len, midi, gain) {
  if (name === 'lyre') { st.pluck(at, midi, gain * .55, { bright: .55, ring: 2.6, pan: .1, wet: .55 }); st.pluck(at + .004, midi + 12, gain * .16, { bright: .4, ring: 1.6, pan: .2, wet: .55 }); return; }
  if (name === 'choir') { st.tone(at, len, midi, gain * .17, { harmonics: formant(hz(midi)), attack: .24, release: .5, decay: 3, sustain: .9, vib: .006, vibHz: 4.9, voices: 5, spread: 22, breath: .05, wet: 1, pan: 0 }); return; }
  const o = VOICES[name]; st.tone(at, len, midi + (o.shift || 0), gain * o.level, o);
}
function parse(text, beats, where) {
  const bars = text.split('|');
  if (bars.length !== 8) throw new Error(where + ': ' + bars.length + ' bars');
  return bars.flatMap((bar, i) => {
    let at = i * beats; const start = at;
    const notes = bar.split(' ').map(s => { const [d, b] = s.split(':'); const note = { at, len: +b, degree: d === '-' ? null : +d }; at += +b; return note; });
    if (Math.abs(at - start - beats) > 1e-9) throw new Error(`${where} bar ${i + 1} has ${at - start} beats`);
    return notes;
  });
}
function render(song) {
  const rnd = randomFor('music/' + song.id), scale = MODES[song.mode], beat = 60 / song.bpm, base = PLANS[song.plan];
  const plan = song.again ? [...base.slice(0, 3), ...base.slice(1)] : base;
  const pitch = d => { const i = d - 1, o = Math.floor(i / 7); return song.root + o * 12 + scale[i - o * 7]; };
  const parts = { a: parse(song.a, song.beats, song.id + ' a'), b: parse(song.b, song.beats, song.id + ' b') };
  const chords = { a: song.ac.split(' ').map(Number), b: song.bc.split(' ').map(Number) };
  for (const k of 'ab') if (chords[k].length !== 8) throw new Error(song.id + ' chords ' + k);
  const total = plan.reduce((n, s) => n + s.bars, 0) * song.beats * beat + 5.5, st = new Studio(total, rnd);
  const human = () => (rnd() - .5) * .014, fit = (m, low) => { while (m < low) m += 12; while (m >= low + 12) m -= 12; return m; };
  let bar0 = 0;
  plan.forEach((sec, index) => {
    const g = sec.strength, has = x => sec.layers.includes(x), final = index === plan.length - 1;
    const roots = sec.part ? chords[sec.part] : final ? Array.from({ length: sec.bars }, (_, i) => i < sec.bars - 1 ? [4, 5][i % 2] : 1) : chords.a;
    for (let b = 0; b < sec.bars; b++) {
      const at = (bar0 + b) * song.beats * beat, len = song.beats * beat, root = roots[b % roots.length], last = final && b === sec.bars - 1;
      const triad = [root, root + 2, root + 4].map(pitch), closed = triad.map(m => fit(m, 55)).sort((x, y) => x - y);
      if (has('pad')) closed.forEach((m, i) => st.tone(at, len * (last ? 1.4 : 1), m, .05 * g, { harmonics: saw(9, 1.5), attack: .5, release: .9, decay: 4, sustain: .95, vib: .003, vibHz: 4.4, voices: 4, spread: 20, wet: .8, pan: (i - 1) * .3 }));
      if (has('choirpad')) closed.forEach((m, i) => st.tone(at, len, m + 12, .026 * g, { harmonics: formant(hz(m + 12)), attack: .4, release: .8, decay: 4, sustain: .95, vib: .005, vibHz: 4.8, voices: 4, spread: 24, wet: 1, pan: (1 - i) * .4 }));
      if (has('drone')) for (const m of [fit(pitch(1), 36), fit(pitch(5), 43)]) st.tone(at, len, m, .085 * g, { harmonics: saw(10, 1.4), attack: .9, release: 1.1, decay: 5, sustain: 1, vib: .002, vibHz: 3, voices: 3, spread: 12, wet: .6, pan: 0 });
      if (has('bass')) { const m = fit(triad[0], 36), hits = has('big') || has('frame') ? [0, song.beats === 3 ? 2 : 2.5] : [0]; hits.forEach((h, i) => st.tone(at + h * beat, ((hits[i + 1] || song.beats) - h) * beat * .9, m, .19 * g, { harmonics: [1, .55, .25, .12, .06], attack: .03, release: .16, decay: 1.4, sustain: .6, vib: 0, vibHz: 1, wet: .2, pan: 0 })); }
      if (has('harp')) { const steps = last ? 1 : song.beats * 2, shape = song.beats === 3 ? [0, 1, 2, 3, 2, 1] : [0, 1, 2, 3, 4, 3, 2, 1]; const run = [closed[0] - 12, closed[1], closed[2], closed[0] + 12, closed[1] + 12]; for (let i = 0; i < steps; i++) st.pluck(at + i * beat / 2 + human(), run[shape[i % shape.length]], (.12 + (i % 4 ? 0 : .04) + rnd() * .02) * g, { bright: .3, ring: 2.4, pan: -.35 + i / steps * .3, wet: .6 }); }
      if (has('pluck')) for (let i = 0; i < song.beats; i++) (i % 2 ? closed : [closed[0] - 12]).forEach(m => st.pluck(at + i * beat + human(), m, .13 * g, { bright: .45, ring: .5, pan: -.25, wet: .3 }));
      if (has('ostinato')) for (let i = 0; i < song.beats * 2; i++) { const m = closed[[0, 0, 2, 0, 1, 0, 2, 1][i % 8]] - 12; st.tone(at + i * beat / 2 + human() * .5, beat * .2, m, (i % 4 ? .1 : .15) * g, { harmonics: saw(12, 1.05), bloom: true, attack: .012, release: .09, decay: .2, sustain: .5, vib: 0, vibHz: 1, voices: 3, spread: 14, wet: .4, pan: -.1 }); }
      if (has('pulse')) for (const h of [0, .5]) st.drum(at + h * beat, (h ? .16 : .26) * g, { hz: 50, bend: .5, ring: .16, snap: .05, noise: .1, pan: 0, wet: .4 });
      if (has('drips')) for (let i = 0; i < 2; i++) if (rnd() > .35) st.tone(at + rnd() * len, .05, fit(pitch([1, 3, 5][rnd() * 3 | 0]), 84), .035 * g, { ...VOICES.glass, pan: rnd() * 1.4 - .7 });
      if (has('frame')) (song.beats === 3 ? [[0, 1], [1.5, .4], [2, .6]] : [[0, 1], [1.5, .45], [2, .7], [3, .4], [3.5, .5]]).forEach(([h, v]) => st.drum(at + h * beat + human(), v * .25 * g, { hz: 92, bend: .7, ring: .13, snap: .4, noise: .5, pan: .18, wet: .35 }));
      if (has('big')) {
        (last ? [[0, 1]] : song.beats === 3 ? [[0, 1], [2, .6]] : [[0, 1], [.75, .5], [1.5, .7], [2, .9], [3, .6], [3.5, .7]]).forEach(([h, v]) => st.drum(at + h * beat, v * .38 * g, { hz: 58, bend: 1.1, ring: .26, snap: .3, noise: .45, pan: (h % 1) * .5 - .1, wet: .5 }));
        if (b % 4 === 3 && !last) for (let i = 0; i < 4; i++) st.drum(at + (song.beats - 1 + i / 4) * beat, (.12 + i * .06) * g, { hz: 105, bend: .7, ring: .12, snap: .5, noise: .6, pan: .4 - i * .25, wet: .45 });
      }
    }
    if (sec.part) for (const n of parts[sec.part]) if (n.degree !== null) {
      const at = (bar0 * song.beats + n.at) * beat + human(), len = n.len * beat * .94, strong = n.at % song.beats === 0 ? 1.06 : .95;
      lead(st, song.lead, at, len, pitch(n.degree), g * strong);
      if (has('counter') && n.len >= 1) lead(st, song.lead === 'lyre' ? 'flute' : song.lead === 'choir' ? 'strings' : song.lead === 'glass' ? 'choir' : 'strings', at, len, pitch(n.degree - 2), g * .42);
    }
    bar0 += sec.bars;
  });
  const airy = ['vast', 'deep', 'tender'].includes(song.plan);
  st.reverb(airy ? .89 : .83, .32, airy ? 1.5 : 1.05);
  let peak = 0; const n = st.l.length, fade = 3 * rate;
  for (let i = 0; i < n; i++) { if (i > n - fade) { const f = (n - i) / fade; st.l[i] *= f; st.r[i] *= f; } peak = Math.max(peak, Math.abs(st.l[i]), Math.abs(st.r[i])); }
  const pcm = Buffer.alloc(n * 8);
  for (let i = 0; i < n; i++) { pcm.writeFloatLE(st.l[i] / peak * .7, i * 8); pcm.writeFloatLE(st.r[i] / peak * .7, i * 8 + 4); }
  return { pcm, seconds: n / rate };
}
function encode(args, input) {
  const r = spawnSync(ffmpeg, ['-hide_banner', '-nostdin', '-f', 'f32le', '-ar', String(rate), '-ac', '2', '-i', 'pipe:0', ...args], { input, maxBuffer: 1 << 26 });
  if (r.status !== 0) throw new Error(String(r.stderr)); return String(r.stderr);
}
module.exports = { SONGS, Studio, VOICES, hz, rate };
if (require.main === module) {
  fs.mkdirSync(output, { recursive: true });
  const wanted = process.argv.slice(2);
  for (const id of wanted) if (!SONGS.some(s => s.id === id)) throw new Error('Unknown song ' + id);
  for (const song of SONGS) {
    if (wanted.length && !wanted.includes(song.id)) continue;
    const { pcm, seconds } = render(song);
    const even = 'acompressor=threshold=0.05:ratio=2:attack=80:release=900'; // lifts quiet openings
    const heard = encode(['-af', even + ',ebur128', '-f', 'null', '-'], pcm).match(/I:\s+(-?[\d.]+) LUFS\s+Threshold/)[1];
    // Match the level of the earlier themes, with a limiter for the loudest drum hits.
    encode(['-af', `${even},volume=${(-21 - heard).toFixed(2)}dB,alimiter=limit=0.85:level=false`, '-map_metadata', '-1', '-c:a', 'libvorbis', '-q:a', '2', '-ar', String(rate), '-y', path.join(output, song.id + '.ogg')], pcm);
    console.log(song.id, seconds.toFixed(1));
  }
}
