# Dragon Cinematic Audio

Dragon Cinematic Audio is a client-side companion for Book of Dragons. It adds species-specific flight and dive sounds, dragon conversations, combat audio, sleeping sounds, water-skimming effects, contextual music, local audio imports, and optional HUD indicators.

## Supported setup

- Minecraft Java Edition 1.21.1
- Java 21
- NeoForge 21.1.264
- Book of Dragons 1.4.2 for Minecraft 1.21.1
- FAUNA Engine 1.3 and the dependencies required by those mods

Install Book of Dragons, FAUNA Engine, and their required dependencies in your client instance. Put the Dragon Cinematic Audio JAR in the same client-side mods folder and restart Minecraft. The addon runs on the client and does not need to be installed on a multiplayer server.

## Settings and custom audio

Press F8 in game to open the soundtrack and audio library. The controls in Minecraft's Controls menu let you rebind the shortcut. Adjust master, channel, and species volumes, dive intensity, conversation frequency, music timing, and HUD indicators there.

Drag a WAV, OGG, or MP3 onto the Library screen, select the recording, choose an event in Event or music context, then click Assign. For example, assign night_fury.flight.wind for Night Fury flight wind, or night_fury.attacks.fury_bolt.release for the plasma launch. music.flight assigns a song to the flight soundtrack. Assignments are saved locally and survive a restart. FFmpeg is needed for MP3 and OGG conversion and audio editing. Unedited PCM WAV files can use Java's audio decoder. If a clip cannot be converted, check the Library's Import report.

## Build from source

Install Java 21 and use the included Gradle wrapper. The normal Gradle build requires network access the first time Gradle downloads its wrapper distribution and dependencies.

    .\gradlew.bat build

The release is client-side NeoForge source. The build references Book of Dragons and FAUNA Engine from the configured local Modrinth profile. Point Gradle at another folder containing those dependency JARs with -PmodsDir=PATH.

## License and credits

Original Dragon Cinematic Audio source code, documentation, generated audio, and the supplied project icon are available under the MIT License in LICENSE. Keep the copyright and license notice with copies or substantial portions of the work. Contributions are welcome under the same license.

Third-party mods and software remain the property of their respective creators and must be obtained separately. See THIRD-PARTY-NOTICES.md. This is an unofficial companion addon and is not affiliated with or endorsed by the creators or rights holders of How to Train Your Dragon or Book of Dragons.
