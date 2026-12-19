# chess-analyzer

An Android chess analysis app that reads a board from the screen and provides on-device analysis.

## Modules

- [ ] gradle skeleton
- [ ] capture + overlay permissions
- [ ] board detection + FEN
- [ ] ONNX inference wrapper
- [ ] stockfish + UCI
- [ ] classifier
- [ ] PGN review
- [ ] overlay UI

## Build

- Build the Android app with `./gradlew assembleDebug`.
- GitHub Actions automatically builds Stockfish and trains the piece classifier; the outputs are committed to `app/src/main/jniLibs/arm64-v8a/` and `app/src/main/assets/`.
- Run `.github/workflows/stockfish.yml` or `.github/workflows/train-model.yml` manually from the Actions tab when needed.
