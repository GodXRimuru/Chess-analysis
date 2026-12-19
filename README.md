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
- Build Stockfish from `.github/workflows/stockfish.yml` in GitHub Actions.
- Train the model with `ml/train_classifier.py` in Colab.
