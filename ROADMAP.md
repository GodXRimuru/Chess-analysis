# Roadmap

Implement one focused module per issue:

1. Gradle skeleton
2. Capture + overlay permissions
3. Board detection + FEN
4. ONNX inference wrapper
5. Stockfish + UCI
6. Classifier
7. PGN review
8. Overlay UI

For later move classification, normalize centipawn evaluation with
`win%(cp) = 1 / (1 + exp(-0.00368208 * cp))`, yielding a value in the range 0..1.
Do not use `2 / (1 + exp(...))`.
