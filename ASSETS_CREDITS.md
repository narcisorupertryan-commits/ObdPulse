# Asset sources and licenses

None of the images in OBD Pulse are AI-generated.

## Vehicle photo and 3D model

The 3D car model (removed in v2.7.0) and the vehicle photo (removed in v2.8.0)
are not part of the app any more. No vehicle image or model is bundled.

## Dashboard background photo

- The user can import any picture from the phone as the dashboard background
  (Settings > Display & background). The picture is copied into the app data
  on the phone and is not bundled with the app.
- Built-in background options (Default, Ocean, Sunset, Forest) are plain code
  gradients.

## Start button

- The start button on the opening screen is drawn by code (Canvas). It is not
  a photo. The earlier Pexels photo 14782541 was removed in v2.8.0.

## Fault code data

- Offline generic fault codes: OBDex generic set (CC0 license), stored in
  `app/src/main/assets/obdex_generic.json`. That asset is built from
  https://foerbsnavi.github.io/OBDex/generic.json by `tools/build_dtc_asset.py`
  and is not stored in git (about 5.7 MB). The GitHub workflow builds it before
  the APK build.
