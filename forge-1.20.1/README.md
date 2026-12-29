# Dragon Cinematic Audio for Forge

This client-side edition targets Minecraft Java 1.20.1, Java 17, Forge 47.4.x, Book of Dragons 1.4.3 for 1.20.1 and FAUNA Engine 1.4 for Forge.

Install the compatible Book of Dragons and FAUNA Engine files in the Forge client, then add the Dragon Cinematic Audio Forge JAR to its mods folder. For multiplayer, join a server running the matching dragon mods. The audio addon is installed on the client.

F8 opens the audio settings and local library. Settings are stored under config/dragon_cinematic_audio/config. Add songs with + Add songs… or drop files and folders onto the screen, and use the Dragons tab to replace any dragon sound, change its volume, or give one dragon sounds of its own. MP3, OGG and WAV need no extra software. See IMPORTING.md for the full guide. The Controls screen can rebind the audio shortcuts. Book of Dragons and FAUNA Engine are required.

The secondary ability HUD estimates elapsed time from replicated cooldown values and measured latency. It waits for a server update when its estimate expires.

Dragon Cinematic Audio is an unofficial companion addon and has no affiliation with the creators or rights holders of How to Train Your Dragon or Book of Dragons.

Open Mods → Dragon Cinematic Audio → Config → HUD (or press F8 → HUD) to toggle the attack charge bar, ability cooldown timer, track title and debug overlay independently.

## Uninstalling

Close Minecraft and remove the Dragon Cinematic Audio JAR from the mods folder. The mod doesn't change your worlds, dragons, Minecraft settings or Book of Dragons settings. Its own files are all in `config/dragon_cinematic_audio`, which includes any songs and sounds you added. Copy those out first if you want to keep them, then delete the folder.

Riding is quieter afterwards. The rushing wind while flying comes from this mod, so it goes away with it. Book of Dragons keeps its own wing flaps and the Night Fury's dive sound.
