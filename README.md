# Dragon Cinematic Audio

Dragon Cinematic Audio is a client-side companion for Book of Dragons. It adds species-specific flight and dive sounds, dragon conversations, combat audio, sleeping sounds, water-skimming effects, contextual music, individual dragon voices, wildlife and weather for every biome and height, 17 original songs, easy song and sound imports, and optional HUD indicators.

## Supported setup

This folder holds the NeoForge 1.21.1 edition. The Forge 1.20.1 edition has the same features and lives in [forge-1.20.1](forge-1.20.1).

- Minecraft Java Edition 1.21.1
- Java 21
- NeoForge 21.1.264
- Book of Dragons 1.4.3 for Minecraft 1.21.1
- FAUNA Engine 1.4 and the dependencies required by those mods

Install Book of Dragons, FAUNA Engine, and their required dependencies in your client instance. Put the Dragon Cinematic Audio JAR in the same client-side mods folder and restart Minecraft. The addon runs on the client and does not need to be installed on a multiplayer server.

## Settings and custom audio

Press F8 in game to open the soundtrack and audio library. The controls in Minecraft's Controls menu let you rebind the shortcut. Adjust master, channel, and species volumes, dive intensity, conversation frequency, music timing, and HUD indicators there.

Add songs with **+ Add songs…** or drop files and folders onto the screen. Use the **Dragons** tab to replace any dragon sound, change its volume, give it several that take turns, or give one dragon sounds of its own. **Library > Sound packs** saves your dragon sounds as one file to share. MP3, OGG and WAV need no extra software. See IMPORTING.md for the full guide.

## Uninstalling

Close Minecraft and remove the Dragon Cinematic Audio JAR from the mods folder. The mod doesn't change your worlds, dragons, Minecraft settings or Book of Dragons settings. Its own files are all in `config/dragon_cinematic_audio`, which includes any songs and sounds you added. Copy those out first if you want to keep them, then delete the folder.

Riding is quieter afterwards. The rushing wind while flying comes from this mod, so it goes away with it. Book of Dragons keeps its own wing flaps and the Night Fury's dive sound.

## Build from source

Install Java 21 and use the included Gradle wrapper. The normal Gradle build requires network access the first time Gradle downloads its wrapper distribution and dependencies.

    .\gradlew.bat build

The release is client-side NeoForge source. The build references Book of Dragons and FAUNA Engine from the configured local Modrinth profile. Point Gradle at another folder containing those dependency JARs with -PmodsDir=PATH.

To build the Forge edition, install Java 17 and run the wrapper inside its folder. It uses the sounds from the main project, so keep both folders together.

    cd forge-1.20.1
    .\gradlew.bat build

Forge code is ported from the main source by `node port.cjs`, run in the same folder. The sounds and songs can be rebuilt with Node and FFmpeg using the scripts in `tools`.

## License and credits

Original Dragon Cinematic Audio source code, documentation, generated audio, and the supplied project icon are available under the MIT License in LICENSE. Keep the copyright and license notice with copies or substantial portions of the work. Contributions are welcome under the same license.

Third-party mods and software remain the property of their respective creators and must be obtained separately. See THIRD-PARTY-NOTICES.md. This is an unofficial companion addon and is not affiliated with or endorsed by the creators or rights holders of How to Train Your Dragon or Book of Dragons.
