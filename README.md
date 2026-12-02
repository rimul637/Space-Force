# Space Force

Space Force is a portrait-first, offline vertical arcade shooter. The campaign contains 50 individually configured missions, 15 enemy types and five flagships. Campaign progress, credits, upgrades and audio preferences are stored in Android DataStore.

## Controls

| Action | Touch | Mouse and keyboard |
| --- | --- | --- |
| Fly | Drag anywhere in the playfield | Mouse hover, arrows or WASD |
| Shield | Shield control | Q |
| Homing salvo | Special control | E or Space |
| Pause | Pause control or Back | Esc or P |
| Menus | Tap | Click, or focus with Tab and activate with Enter |

## Build

Install JDK 17 and Android SDK Platform 36 with Build Tools 36.0.0. Open the project in Android Studio, or run these commands:

```bash
./gradlew testReleaseUnitTest lintRelease
./gradlew assembleRelease bundleRelease
```

For signing, set `SPACE_FORCE_KEYSTORE` to the absolute path of a PKCS#12 keystore using alias `space-force`. Supply its password through `SPACE_FORCE_PASSWORD`. Keep the keystore and password outside the source tree. Never commit signing material.

The APK and AAB are generated under `app/build/outputs`. R8 mapping is generated at `app/build/outputs/mapping/release/mapping.txt`. The GitHub release workflow reads the encrypted GitHub Actions secrets `SPACE_FORCE_KEYSTORE_B64` and `SPACE_FORCE_PASSWORD` when signing from CI.

See [asset sources](ASSETS.md) and [Play listing copy](store/listing.md).
