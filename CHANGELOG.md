# Changelog

## 1.8.1

### Fixed
- The fury dive whistle starts much sooner. It used to need a long drop of about 55 blocks and stayed silent in dives that were not steep, or with a slower dragon. It now compares the dive with how fast that dragon flies level, and still never plays in level flight.

## 1.8.0

### New
- The Night Fury's dive whistle is back, in its own voice from Book of Dragons. It starts once a fast dive has lasted about two seconds, or right away at top dive speed, and closes when the dragon pulls out. The Light Fury has it too. Turn it off or change its volume under Settings > Flight.
- Dive sounds can be replaced in the Dragons tab: the whistle, the rushing air and the pullout.
- Every dragon sound has its own volume slider, from silent to 200%. Only your own files can go louder than full volume.
- Your own files are matched in loudness, so a quiet recording and a loud one play about equally loud. Turn this off under Settings > Combat.
- Sound packs: save your dragon sounds as one file, share it, and drop someone else's onto the screen to use it. The last pack can be undone.
- One dragon can have its own sounds. Click the dragon's name in the Dragons tab and pick one of yours nearby.
- Breath and ability sounds can have a separate start and end.
- "What did I just hear?" in the Dragons tab lists the last sounds and where they came from. Click one to change it.
- Every species has a baby voice with chirps, squeaks, coos and small growls. Pick it under Whole voice in the Dragons tab, for a species or for one dragon. Book of Dragons has no baby dragons of its own yet.
- The Light Fury has its own friendly, warning, sleepy and dive sounds, and its cloak can be heard.
- Optional: small pitch changes on your own sounds, and the plasma hum and crack under them. Both are off unless you turn them on.

### Fixed
- The Night Fury's own dive sound had been replaced by plain wind since 1.5.0.
- Your own sleeping sounds play at the pitch they were recorded in.

## 1.7.1

### New
- Works with Book of Dragons 1.4.3 and FAUNA Engine 1.4. These versions are required; stay on 1.7.0 if you play with the older ones.
- The Light Fury is supported everywhere the Night Fury is: its own sounds in the Dragons tab, plasma charge and impacts, dives, conversations and the charge bar.
- The Skrill uses its new voice from Book of Dragons instead of polar bear sounds.
- Breath and ability sounds can be replaced. A single sound is held for as long as the attack lasts, and a mix takes turns.

### Fixed
- Original sounds no longer slip in between the ones you picked. This happened when many sounds played at once, when a dragon flew fast, and with some sounds while riding.
- Replacing a charge sound now also removes the plasma hum that played over it. Your sound starts right away and keeps its own pitch.
- Replacing the explosion sound works, and the extra plasma crack no longer plays on top of it.
- Dragons no longer use a built-in sleepy call when you replaced their other calls.
- One plasma shot makes one crack instead of several at once.

## 1.7.0

### New
- Dragon sounds can have several recordings that take turns. Give a dragon three hurt sounds or five growls and it picks a different one each time.
- In the sound list, click **+** to add a sound to the mix and **−** to take it out. The original sound can be part of the mix too.
- Drop several audio files, or a folder, onto a dragon sound to add them all at once.

### Changed
- Dropping a file onto a dragon sound now adds it to the sounds you already picked instead of replacing them. Click a sound's name to use only that one.

### Notes
- Wing flaps playing the whole time while gliding was a bug in 1.4.1 and older. Update if you still hear it.
- The README explains how to uninstall and what to expect.

## 1.6.0

### New
- Every kind of biome has its own sounds. Forests have rustling leaves, songbirds, cuckoos and woodpeckers. Jungles have tropical birds and insects. Swamps have frogs. Deserts have hawks and blowing sand. Rivers, snow, savannas, badlands, coasts and oceans are different again. Modded biomes use the closest match.
- Height matters. Birds and leaves fade as you climb, ravens and eagles take over on mountains, and high in the sky there is only wind and the odd distant dragon.
- Caves have dripping water, bats and deep rumbles that change with depth. Lush caves, dripstone caves and the deep dark each sound different.
- Owls, wolves, crickets and frogs come out at night. Birds are busiest at dawn, rain hushes them, and animals go quiet during a fight.
- 17 new original songs cover exploring, flying, taking off, flying fast, flying high, battle, low health, bonding, resting, talking, night and caves.
- Night and Caves are new moments you can choose for your own songs.
- Choose a song opens a searchable list.
- New sliders for Insects and Cave sounds, and a switch to mix the built-in songs with yours.

### Changed
- Nature sounds now follow the game's Ambient/Environment volume.
- The download is larger, about 19 MB, because of the new songs.

## 1.5.0

### New
- Every dragon has its own voice. There are six types (Classic, Deep, Bright, Husky, Gentle and Keen), plus small differences between individuals. A dragon keeps its voice for life, and other players with this version hear the same one. Adjust or turn it off with Voice variety.
- Mountains have wind, gusts, ravens, eagles and songbirds. Coasts have surf and gulls. Now and then a dragon calls far away. Each has its own volume under Settings, Ambience.
- A Dragons screen swaps any call for another installed sound, one of your own files, another dragon's whole voice, or silence.
- Dragons that use vanilla sounds can be changed without changing the vanilla animal.

### Easier importing
- Add songs with a file window, or drop files and whole folders. Songs play without any setup.
- MP3 and OGG no longer need FFmpeg.
- Choose when a song plays from a plain list instead of typing an event name.
- Files dropped during an import wait their turn instead of being refused.

### Faster
- Unchanged recordings are no longer read again each time the game starts.
- Several songs convert at once, and unused converted copies are cleared after a week.
- Dragons away from water do less work each tick.

### Fixed
- Custom flight and plasma sounds no longer get stuck on the defaults, and new choices apply during the current flight.
- Wingbeats no longer play while a nearby dragon glides.
- Dive and pullout sounds are redone for every flying dragon, with a gentler rise in pitch.

## 1.4.3

- Give sustained dives and pullouts distinct sounds by species, both from the saddle and when a nearby dragon dives past. Personal species-specific imports still take priority.

## 1.4.2

- Silence wingbeat effects during coasting and remove timer-generated flaps. Preserve powered-flight sounds.
- Add a HUD tab with separate switches for the charge bar, cooldown timer, track title and debug overlay.

- Continue importing valid recordings when a dropped file fails.
- Recover from damaged settings, mappings and audio cache files. Report edits that fail without hiding other recordings from the same file.
- Refresh the library after scans and keep title-screen playback, track history and rapid skipping responsive.

## 1.4.1

Suppresses wingbeats during glides, fixes Previous with an idle soundtrack, hardens the Mods-menu configuration screen, and groups missing FFmpeg errors. Unedited PCM WAV imports can use the Java audio decoder.

## 1.4.0

Adds saddle and passing wingbeats, animated wingtip spray, species-specific conversation phrases across moods, distance-delayed plasma impacts and a quieter landing near sleeping dragons. Includes a new mod-list icon.

## 1.3.0

Fast passes change pitch as dragons approach and recede. Water wakes trail the dragon. Plasma impacts layer a crack over a surface-specific tail. Nearby obstacles soften calls and enclosed roars reflect briefly. Music dips for close passes, launches and roars, and holds off near sleeping dragons. Adds ten original synthesized sounds.

## 1.2.0

Adds a layered water wake, a sustained-dive threshold and a smoother dive release. Plasma buildup now follows the attack charge clock. The charge meter sits below the crosshair, and the secondary timer includes a remaining-cooldown strip.

## 1.1.0

First public release. Includes three original contextual themes, fallback dragon calls and dive cues, local soundtrack imports, cinematic flight, sleep, water skimming, combat effects, dragon conversations and both rider HUD indicators. Adds release metadata, installation instructions and licensing notices.

## Open-source release

- License the original project source, documentation, generated audio, and project icon under the MIT License.
- Add source build steps, dependency details, and contribution information to the README.
- Clarify third-party notices and audio provenance.
- Set the NeoForge metadata license to MIT.
