# Using your own music and dragon sounds

Press **F8** in game.

## Songs

Click **+ Add songs…**, or drag songs or a whole folder onto the screen. That's all you need to do: they join the soundtrack straight away.

Titles with words such as "battle" or "flight" are sorted for you. Everything else plays any time. To change when a song plays, open **Library**, click the song, then **Use as song…** and pick a moment such as Flying fast or Battle. **Don't play this** switches a song off without deleting it.

Once you add songs, they replace the built-in ones. To hear both, turn on **Settings → Music → Mix built-in songs with mine**.

Recordings shorter than 30 seconds are treated as sound effects, so they stay silent until you give them a use.

## Dragon sounds

1. Open **Dragons** and choose a dragon.
2. Click the sound you want to change.
3. Search for any installed sound, or drop an audio file onto the list. **Play** lets you hear it first.

### Several sounds for one call

Click **+** next to a sound to add it to a mix instead of replacing everything. Add as many as you like. The dragon picks one at random each time and never plays the same one twice in a row. **−** takes a sound out again, and clicking a sound's name uses only that one.

You can also drop several files or a folder onto the list. They join the sounds you already picked.

**Whole voice** gives one dragon all the calls of another. **Reset** brings the original back.

This also works for dragons that use vanilla sounds. Changing the Gronckle's roar doesn't change polar bears.

## File types

MP3, OGG and WAV work on their own. FLAC, M4A, AAC, OPUS, WMA and AIFF also need [FFmpeg](https://ffmpeg.org) installed.

## Advanced assignments

The text box beside a selected recording accepts exact event names.

| Sound | Assignment |
| --- | --- |
| Wind while riding | `night_fury.flight.wind` |
| A sustained dive | `night_fury.flight.whistle` |
| Pulling out of a dive | `night_fury.flight.pullout` |
| Holding a plasma charge | `night_fury.attacks.fury_bolt.buildup` |
| Firing plasma | `night_fury.attacks.fury_bolt.release` |
| Nature sounds | `environments.` followed by a name below |

Beds that loop: `mountain_wind`, `cold_wind`, `high_wind`, `desert_wind`, `sea_breeze`, `river_water`, `leaves`, `crickets`, `jungle_insects`, `marsh_night`, `cave_air`.

Single calls: `songbird`, `blackbird`, `lark`, `cuckoo`, `woodpecker`, `dove`, `owl`, `tropical_bird`, `hawk`, `eagle`, `raven`, `gull`, `puffin`, `loon`, `frog`, `cicada`, `wolf_howl`, `whale`, `ice_crack`, `cave_drip`, `cave_rumble`, `bats`, `gust`, `distant_dragon`.

For example, `environments.owl` replaces the owls.
