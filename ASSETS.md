# Asset sources

- The developer supplied the 512 × 512 launcher icon. The original bytes are preserved in the Play icon and launcher artwork resource. Android applies its adaptive icon mask on compatible launchers.
- The developer supplied the mechanical interface concept board as art direction.
- Spacecraft, enemies, bosses, backgrounds, interface shells, effects and feature art were generated for this project. The app uses individual WebP sprite exports. `tools/split_art.py` documents the export process.
- Music and sound effects were composed and synthesized for this project. `tools/create_audio.py` regenerates the Ogg files with Python, NumPy and FFmpeg.
- No assets from a previous game were imported.

The release build excludes the optional DataStore multiprocess counter and AndroidX path iterator JNI payloads. This game uses single-process DataStore and does not iterate graphics paths. R8 discard checks guard the native entry points used by those features.
