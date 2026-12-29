# Third-party notices

Dragon Cinematic Audio runs with Minecraft (Mojang Studios), NeoForge, Book of Dragons, and FAUNA Engine. Obtain those projects separately from their authors. Sound identifiers in this addon can refer to resources supplied by the installed game, mods, and resource packs under their respective terms. The addon does not include or modify the original Book of Dragons JAR.

The Ogg recordings were synthesized for this project from oscillators, seeded noise, filters, and amplitude envelopes. The short musical themes use original note sequences. The species-specific dive loops and pullouts are original procedural foley generated locally from seeded noise by tools/make-dive-audio.cjs. Baby dragon calls and the Light Fury's calls and cloak are synthesized by tools/make-voices.cjs. The dive whistle is played from the installed copy of Book of Dragons and is not included here. All nature sounds, including every animal and distant dragon, are synthesized by tools/make-ambience.cjs. The songs in sounds/music are original compositions rendered by tools/make-music.cjs. FFmpeg is used as a build and optional conversion tool. Its executable and libraries are not shipped. Imported recordings remain local and are the responsibility of the person importing them.

MP3 decoding uses JLayer 1.0.1 by JavaZOOM (http://www.javazoom.net), licensed under the GNU Lesser General Public License. Its unmodified classes are included under the package personal.dragonaudio.javazoom so they cannot clash with another mod. The license is in LICENSE-JLAYER-LGPL-2.1.txt. The build script in the project source shows how to substitute another version.

The project icon was supplied by Akira and, as confirmed by the author, may be distributed under the MIT License in this project.

Dragon Cinematic Audio is an unofficial companion addon. It is not affiliated with or endorsed by the creators or rights holders of How to Train Your Dragon or Book of Dragons.

The original Dragon Cinematic Audio code, documentation, generated audio, and project icon are licensed under the MIT License. Third-party software, names, and materials keep their respective licenses and ownership.
