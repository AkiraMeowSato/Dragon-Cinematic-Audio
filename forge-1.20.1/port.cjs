// Regenerates the Forge 1.20.1 source from the NeoForge project. Run: node port.cjs
// Loader and version differences live here, so both editions keep the same features.
const fs = require('node:fs'), path = require('node:path');
const from = path.join(__dirname, '..');
const only = new Set(['Clamp.java', 'ForgeEntrypoint.java']);

const everywhere = [
  [/Math\.clamp\(/g, 'Clamp.value('],
  [/ResourceLocation\.fromNamespaceAndPath\(/g, 'new ResourceLocation('],
  [/ResourceLocation\.parse\(/g, 'new ResourceLocation('],
  [/\.getFirst\(\)/g, '.get(0)'],
];
// Every pattern must match exactly once, so a changed NeoForge source fails here instead of in game.
const files = {
  'CooldownHud.java': [['dragon.level().tickRateManager().millisecondsPerTick()', '50']],
  'Console.java': [
    ['public void renderBackground(GuiGraphics graphics,int mouseX,int mouseY,float partialTick)', 'public void renderBackground(GuiGraphics graphics)'],
    ['        super.render(g,mx,my,dt);\n', '        renderBackground(g);\n        super.render(g,mx,my,dt);\n'],
  ],
  'Picker.java': [
    ['public void renderBackground(GuiGraphics g, int mx, int my, float dt)', 'public void renderBackground(GuiGraphics g)'],
    ['        super.render(g, mx, my, dt);\n', '        renderBackground(g);\n        super.render(g, mx, my, dt);\n'],
  ],
  'DragonClient.java': [
    ['import net.neoforged.api.distmarker.Dist;\n', ''],
    ['import net.neoforged.bus.api.IEventBus;', 'import net.minecraftforge.eventbus.api.IEventBus;'],
    ['import net.neoforged.fml.ModContainer;', 'import net.minecraftforge.fml.ModContainer;'],
    ['import net.neoforged.fml.common.Mod;\n', ''],
    ['import net.neoforged.fml.loading.FMLPaths;', 'import net.minecraftforge.fml.loading.FMLPaths;'],
    ['import net.neoforged.neoforge.common.NeoForge;', 'import net.minecraftforge.common.MinecraftForge;\nimport net.minecraftforge.event.TickEvent;'],
    ['import net.neoforged.neoforge.client.event.*;', 'import net.minecraftforge.client.event.*;'],
    ['import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;', 'import net.minecraftforge.client.event.sound.PlaySoundEvent;'],
    ['import net.neoforged.neoforge.client.gui.IConfigScreenFactory;', 'import net.minecraftforge.client.ConfigScreenHandler;'],
    ['import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;', 'import net.minecraftforge.event.entity.EntityJoinLevelEvent;'],
    ['@Mod(value="dragon_cinematic_audio",dist=Dist.CLIENT)\n', ''],
    ['registerExtensionPoint(IConfigScreenFactory.class,(c,parent)->new Console(this,parent))', 'registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,()->new ConfigScreenHandler.ConfigScreenFactory((client,parent)->new Console(this,parent)))'],
    ['NeoForge.EVENT_BUS;', 'MinecraftForge.EVENT_BUS;'],
    ['void tick(ClientTickEvent.Post ev){\n', 'void tick(TickEvent.ClientTickEvent ev){\n        if(ev.phase!=TickEvent.Phase.END)return;\n'],
    ['e.getPartialTick().getGameTimeDeltaPartialTick(false)', 'e.getPartialTick()'],
  ],
  'Decode.java': [
    ['import net.minecraft.client.sounds.JOrbisAudioStream;', 'import com.mojang.blaze3d.audio.OggAudioStream;'],
    ['new JOrbisAudioStream(', 'new OggAudioStream('],
    ['            while (in.readChunk(out::accept)) if (out.failure != null) throw out.failure;\n',
     '            for (java.nio.ByteBuffer block; (block = in.read(1 << 16)) != null && block.hasRemaining(); ) {\n'
     + '                var pcm = block.order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();\n'
     + '                while (pcm.hasRemaining()) out.accept(pcm.get() / 32768f);\n'
     + '                if (out.failure != null) throw out.failure;\n            }\n'],
  ],
  'TonedSound.java': [['return new Sound(at, ', 'return new Sound(at.toString(), ']],
  'mixin/ToneBufferHook.java': [
    ['import net.minecraft.client.sounds.JOrbisAudioStream;', 'import com.mojang.blaze3d.audio.OggAudioStream;'],
    ['new JOrbisAudioStream(', 'new OggAudioStream('],
    ['Util.nonCriticalIoPool()', 'Util.backgroundExecutor()'],
  ],
};

function port(folder, special) {
  const source = path.join(from, folder), target = path.join(__dirname, folder);
  const walk = d => fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : [path.join(d, e.name)]);
  for (const file of walk(source)) {
    const name = path.relative(source, file).replace(/\\/g, '/');
    let text = fs.readFileSync(file, 'utf8').replace(/\r\n/g, '\n');
    for (const [a, b] of special[name] || []) {
      if (text.split(a).length !== 2) throw new Error(`${name}: expected one match for ${a}`);
      text = text.replace(a, () => b);
    }
    for (const [a, b] of everywhere) text = text.replace(a, b);
    fs.mkdirSync(path.dirname(path.join(target, name)), { recursive: true });
    fs.writeFileSync(path.join(target, name), text);
  }
  const wanted = new Set(walk(source).map(f => path.relative(source, f)));
  for (const f of walk(target)) { const n = path.relative(target, f); if (!wanted.has(n) && !only.has(n)) console.log('Not in NeoForge source:', n); }
}
port('src/main/java/personal/dragonaudio', files);
port('src/test/java/personal/dragonaudio', {});
fs.cpSync(path.join(from, 'src/test/resources'), path.join(__dirname, 'src/test/resources'), { recursive: true });
const hooks = 'src/main/resources/dragon_cinematic_audio.mixins.json';
const mixins = JSON.parse(fs.readFileSync(path.join(from, hooks), 'utf8'));
fs.writeFileSync(path.join(__dirname, hooks), JSON.stringify({ ...mixins, compatibilityLevel: 'JAVA_17', refmap: 'dragon_cinematic_audio.refmap.json' }, null, 2) + '\n');
console.log('Ported');
