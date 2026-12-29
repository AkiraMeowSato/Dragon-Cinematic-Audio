// Original mono dive foley. Run with Node and FFmpeg (or set DCA_FFMPEG).
const fs = require('node:fs');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const rate = 44100;
const output = path.join(__dirname, '../src/main/resources/assets/dragon_cinematic_audio/sounds/dive');
const ffmpeg = process.env.DCA_FFMPEG || 'ffmpeg';

// Each entry describes a different wake and the shorter gestures that pass through it.
// Frequencies are the edges of broad noise bands, not pitched notes.
const dragons = {
  deadly_nadder:       { length: 5.2, tail: 0.94, body: [135, 760], detail: [640, 2800], shape: 'quills' },
  night_fury:          { length: 6.1, tail: 1.12, body: [56, 440], detail: [230, 1250], shape: 'slipstream' },
  light_fury:          { length: 5.6, tail: 0.98, body: [120, 720], detail: [900, 3600], shape: 'veil' },
  monstrous_nightmare: { length: 6.8, tail: 1.52, body: [55, 460], detail: [320, 1660], shape: 'fray' },
  gronckle:            { length: 5.7, tail: 1.30, body: [43, 320], detail: [95, 690], shape: 'buffet' },
  hideous_zippleback:  { length: 6.6, tail: 1.46, body: [78, 530], detail: [350, 1440], shape: 'twinned' },
  skrill:              { length: 5.8, tail: 1.00, body: [84, 640], detail: [850, 3000], shape: 'static' },
  whispering_death:    { length: 6.4, tail: 1.48, body: [56, 380], detail: [430, 2120], shape: 'scales' },
  terrible_terror:     { length: 4.7, tail: 0.64, body: [210, 1150], detail: [940, 3200], shape: 'flick' },
  hobgobbler:          { length: 5.4, tail: 0.88, body: [96, 600], detail: [210, 1030], shape: 'puff' },
  speed_stinger:       { length: 4.8, tail: 0.72, body: [150, 880], detail: [630, 2420], shape: 'slice' },
};

function randomFor(key) {
  let state = 2166136261;
  for (const c of key) state = Math.imul(state ^ c.charCodeAt(0), 16777619) >>> 0;
  return () => {
    state ^= state << 13;
    state ^= state >>> 17;
    state ^= state << 5;
    return (state >>> 0) / 4294967296;
  };
}

function render(species, phase) {
  const d = dragons[species];
  const loop = phase === 'loop';
  const seconds = loop ? d.length : d.tail;
  const samples = new Float64Array(Math.round(seconds * rate));
  const random = randomFor(species + '/' + phase);
  const between = (min, max) => min + (max - min) * random();

  // A finite gust of filtered air. The two-pole upper rolloff keeps the top soft.
  // Writing across the loop boundary preserves both the envelope and filter history.
  function gust(start, duration, gain, band, sweep = 0.55, attack = 0.42) {
    const count = Math.max(2, Math.round(duration * rate));
    const offset = Math.round(start * rate);
    const highpass = 1 - Math.exp(-2 * Math.PI * band[0] / rate);
    let bass = 0, mid = 0, top = 0, lowpass = 0;
    for (let i = 0; i < count; i++) {
      const t = i / (count - 1);
      const idx = offset + i;
      if (!loop && (idx < 0 || idx >= samples.length)) continue;
      const white = random() * 2 - 1;
      bass += highpass * (white - bass);
      if (i % 32 === 0) lowpass = 1 - Math.exp(-2 * Math.PI * band[1] * (1 + (sweep - 1) * t) / rate);
      mid += lowpass * (white - bass - mid);
      top += lowpass * (mid - top);
      const edge = t < attack ? t / attack : (1 - t) / (1 - attack);
      const envelope = edge * edge * (3 - 2 * edge);
      samples[((idx % samples.length) + samples.length) % samples.length] +=
        top * envelope * gain * Math.sqrt(1400 / band[1]);
    }
  }

  // Distinct silhouettes: clustered quills, a long soft pressure wave, frayed hide,
  // rolling buffets, two displaced wakes, short discharges, and individual skitters.
  function detail(at, size, gain) {
    function stroke(delay, span, strength, band = d.detail, sweep = 0.46, attack = 0.28) {
      gust(at + delay * size, span * size, strength * gain, band, sweep, attack);
    }
    switch (d.shape) {
      case 'quills':
        stroke(0, .30, .68); stroke(.14, .15, .55); stroke(.22, .10, .38);
        break;
      case 'slipstream':
        stroke(0, .98, .78, d.detail, .32, .62);
        stroke(.38, .68, 1.12, d.body, .45, .32);
        break;
      case 'veil':
        stroke(0, .90, .84, d.detail, 1.5, .55);
        stroke(.30, .74, .80, d.body, .60, .40);
        break;
      case 'fray':
        stroke(0, .95, .96, d.body);
        for (let i = 0; i < 7; i++) stroke(between(.18, .72), between(.07, .19), between(.28, .58));
        break;
      case 'buffet':
        stroke(0, .48, 1.45, d.body, .38, .21);
        stroke(.29, .68, .69, d.detail, .40, .52);
        break;
      case 'twinned':
        stroke(0, .49, .94, d.body, .63, .34);
        stroke(.24, .60, .85, d.detail, .38, .47);
        break;
      case 'static':
        stroke(0, .68, .83, d.body);
        for (let i = 0; i < 8; i++) stroke(between(.12, .43), between(.009, .036), between(.47, .83));
        break;
      case 'scales':
        stroke(0, .85, .92, d.body);
        for (let i = 0; i < 6; i++) stroke(.08 + i * .058 + between(0, .024), between(.05, .12), .56 - i * .045);
        break;
      case 'flick':
        stroke(0, .21, .94, d.detail, .42, .62);
        stroke(.19, .29, .62, d.body);
        break;
      case 'puff':
        stroke(0, .28, 1.24, d.body, .34, .18);
        stroke(.23, .42, .69, d.detail, .55, .28);
        break;
      case 'slice':
        stroke(0, .42, .86, d.detail, .28, .73);
        stroke(.28, .36, .64, d.body, .54, .24);
        break;
    }
  }

  if (loop) {
    const count = 8;
    for (let i = 0; i < count; i++) {
      gust((i + between(-.17, .17)) * seconds / count, between(1.25, 2.45),
        between(.48, 1), d.body, between(.48, 1.15), between(.23, .72));
    }
    const marks = d.shape === 'slipstream' || d.shape === 'buffet' ? 3 : 5;
    for (let i = 0; i < marks; i++)
      detail((i + between(.05, .86)) * seconds / marks, between(.62, 1.18), between(.82, 1.22));
  } else {
    // One close pass: a fast leading edge, a deeper pressure peak, then dispersing air.
    gust(0, seconds * .71, .86, d.detail, .34, .27);
    gust(seconds * .08, seconds * .92, 1.52, d.body, .31, .29);
    detail(seconds * .09, seconds * .76, .93);
  }
  let peak = 0, energy = 0;
  for (const s of samples) { peak = Math.max(peak, Math.abs(s)); energy += s * s; }
  const gain = Math.min(.76 / peak, (loop ? .105 : .135) / Math.sqrt(energy / samples.length));
  const pcm = Buffer.alloc(samples.length * 2);
  for (let i = 0; i < samples.length; i++) pcm.writeInt16LE(Math.round(32767 * samples[i] * gain), i * 2);
  return pcm;
}

fs.mkdirSync(output, { recursive: true });
for (const species of Object.keys(dragons)) {
  for (const phase of ['loop', 'pullout']) {
    const name = species + '_' + phase;
    if (process.argv[2] && process.argv[2] !== name) continue;
    execFileSync(ffmpeg, ['-loglevel', 'error', '-y', '-f', 's16le', '-ar', String(rate), '-ac', '1',
      '-i', 'pipe:0', '-c:a', 'libvorbis', '-q:a', '4', path.join(output, name + '.ogg')],
      { input: render(species, phase) });
  }
}
