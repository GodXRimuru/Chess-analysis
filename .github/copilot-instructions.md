# Project instructions

This is an Android chess analysis app using Kotlin, Jetpack Compose, minSdk 29, targetSdk 34, MediaProjection, OpenCV, ONNX Runtime, Stockfish (arm64-v8a), chesslib, Room, and DataStore.

## Build commands

- `./gradlew assembleDebug`
- `./gradlew testDebugUnitTest`
- `./gradlew lintDebug`

## Rules

- Never commit `build/` or `local.properties`.
- Never edit `app/src/main/jniLibs/` or `app/src/main/assets/piece_classifier.onnx`.
- Every FEN must pass chesslib validation.
- Add a unit test for every new class.
- Run `assembleDebug` and `testDebugUnitTest` before opening a PR.
- Put packages under `app/src/main/java/com/nigei/chessanalyzer/`.
