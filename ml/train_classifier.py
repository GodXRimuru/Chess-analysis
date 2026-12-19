#!/usr/bin/env python3
"""Train the 13-class piece CNN and export an ONNX model and labels.json.

Requires PyTorch, NumPy, Pillow, and ONNX (pip install torch numpy pillow onnx).
"""

from __future__ import annotations

import argparse
import hashlib
import json
import random
from pathlib import Path

import numpy as np
from PIL import Image
import torch
from torch import nn
from torch.utils.data import DataLoader, Dataset


LABELS = ("empty", "wK", "wQ", "wR", "wB", "wN", "wP", "bK", "bQ", "bR", "bB", "bN", "bP")


class SquareDataset(Dataset):
    def __init__(self, root: Path, split: str) -> None:
        self.samples: list[tuple[Path, int]] = []
        for label_index, label in enumerate(LABELS):
            class_dir = root / label
            paths = sorted(class_dir.glob("*.png"))
            if not paths:
                raise ValueError(f"No PNG training images found in {class_dir}")
            for path in paths:
                relative = path.relative_to(root).as_posix()
                bucket = int(hashlib.sha1(relative.encode("utf-8")).hexdigest(), 16) % 10
                is_validation = bucket == 0
                if (split == "val" and is_validation) or (split == "train" and not is_validation):
                    self.samples.append((path, label_index))

    def __len__(self) -> int:
        return len(self.samples)

    def __getitem__(self, index: int) -> tuple[torch.Tensor, int]:
        path, label = self.samples[index]
        pixels = np.asarray(Image.open(path).convert("RGB"), dtype=np.float32) / 255.0
        pixels = (pixels - 0.5) / 0.5
        tensor = torch.from_numpy(pixels).permute(2, 0, 1).contiguous()
        return tensor, label


class PieceClassifier(nn.Module):
    def __init__(self) -> None:
        super().__init__()

        def block(input_channels: int, output_channels: int) -> nn.Sequential:
            return nn.Sequential(
                nn.Conv2d(input_channels, output_channels, kernel_size=3, padding=1),
                nn.BatchNorm2d(output_channels),
                nn.ReLU(inplace=True),
                nn.MaxPool2d(kernel_size=2),
            )

        self.features = nn.Sequential(
            block(3, 32),
            block(32, 64),
            block(64, 128),
            block(128, 128),
        )
        self.classifier = nn.Linear(128, len(LABELS))

    def forward(self, inputs: torch.Tensor) -> torch.Tensor:
        features = self.features(inputs).mean(dim=(2, 3))
        return self.classifier(features)


def evaluate(
    model: nn.Module, loader: DataLoader, device: torch.device
) -> tuple[float, np.ndarray, np.ndarray]:
    model.eval()
    confusion = np.zeros((len(LABELS), len(LABELS)), dtype=np.int64)
    with torch.no_grad():
        for inputs, expected in loader:
            predicted = model(inputs.to(device)).argmax(dim=1).cpu().numpy()
            for truth, guess in zip(expected.numpy(), predicted):
                confusion[truth, guess] += 1
    total = int(confusion.sum())
    if total == 0:
        raise ValueError("Validation split is empty; generate more samples per class.")
    counts = confusion.sum(axis=1)
    per_class = np.divide(
        np.diag(confusion),
        counts,
        out=np.zeros(len(LABELS), dtype=np.float64),
        where=counts != 0,
    )
    return float(np.trace(confusion) / total), per_class, confusion


def write_model_report(
    path: Path, accuracy: float, per_class: np.ndarray, confusion: np.ndarray
) -> None:
    lines = [
        "# Piece classifier training report",
        "",
        f"- Overall validation accuracy: {accuracy:.4f}",
        f"- Validation examples: {int(confusion.sum())}",
        "",
        "## Per-class accuracy",
        "",
        "| Class | Accuracy |",
        "| --- | ---: |",
    ]
    lines.extend(
        f"| `{label}` | {score:.4f} |" for label, score in zip(LABELS, per_class)
    )
    lines.extend(
        [
            "",
            "## Confusion matrix",
            "",
            "Rows are true labels; columns are predicted labels.",
            "",
            "| True / Predicted | "
            + " | ".join(f"`{label}`" for label in LABELS)
            + " |",
            "| --- | " + " | ".join("---:" for _ in LABELS) + " |",
        ]
    )
    lines.extend(
        f"| `{label}` | " + " | ".join(str(int(value)) for value in row) + " |"
        for label, row in zip(LABELS, confusion)
    )
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dataset", type=Path, default=Path("dataset"))
    parser.add_argument("--epochs", type=int, default=30)
    parser.add_argument("--batch-size", type=int, default=128)
    parser.add_argument("--seed", type=int, default=1337)
    parser.add_argument("--output-dir", type=Path, default=Path("."))
    args = parser.parse_args()
    if args.epochs < 1 or args.batch_size < 1:
        parser.error("--epochs and --batch-size must be positive")

    random.seed(args.seed)
    np.random.seed(args.seed)
    torch.manual_seed(args.seed)
    if torch.cuda.is_available():
        torch.cuda.manual_seed_all(args.seed)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    train_data = SquareDataset(args.dataset, "train")
    validation_data = SquareDataset(args.dataset, "val")
    if not train_data or not validation_data:
        raise ValueError("Training and validation splits must both contain images.")
    generator = torch.Generator().manual_seed(args.seed)
    train_loader = DataLoader(
        train_data, batch_size=args.batch_size, shuffle=True, generator=generator, num_workers=0
    )
    validation_loader = DataLoader(validation_data, batch_size=256, shuffle=False, num_workers=0)

    model = PieceClassifier().to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=1e-3, weight_decay=1e-4)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=args.epochs)
    loss_function = nn.CrossEntropyLoss()
    best_accuracy = -1.0
    best_weights: dict[str, torch.Tensor] | None = None

    print(f"train={len(train_data)} val={len(validation_data)} device={device}")
    for epoch in range(1, args.epochs + 1):
        model.train()
        total_loss = 0.0
        for inputs, expected in train_loader:
            inputs, expected = inputs.to(device), expected.to(device)
            optimizer.zero_grad(set_to_none=True)
            loss = loss_function(model(inputs), expected)
            loss.backward()
            optimizer.step()
            total_loss += loss.item() * expected.size(0)
        scheduler.step()
        accuracy, _, _ = evaluate(model, validation_loader, device)
        mean_loss = total_loss / len(train_data)
        print(f"epoch {epoch:02d}/{args.epochs} loss={mean_loss:.4f} val_accuracy={accuracy:.4f}")
        if accuracy > best_accuracy:
            best_accuracy = accuracy
            best_weights = {key: value.detach().cpu().clone() for key, value in model.state_dict().items()}

    if best_weights is None:
        raise RuntimeError("Training did not produce model weights.")
    model.load_state_dict(best_weights)
    model.to(device)
    accuracy, per_class, confusion = evaluate(model, validation_loader, device)
    print(f"Best validation accuracy: {accuracy:.4f}")
    print("Per-class accuracy:")
    for label, score in zip(LABELS, per_class):
        print(f"  {label:5s} {score:.4f}")
    print("Confusion matrix (rows=true, columns=predicted):")
    print(confusion)

    args.output_dir.mkdir(parents=True, exist_ok=True)
    write_model_report(args.output_dir / "model-report.md", accuracy, per_class, confusion)
    np.save(args.output_dir / "confusion.npy", confusion)
    torch.save(best_weights, args.output_dir / "piece_classifier.pt")
    model = model.cpu().eval()
    torch.onnx.export(
        model,
        torch.zeros(1, 3, 80, 80),
        str(args.output_dir / "piece_classifier.onnx"),
        opset_version=17,
        input_names=["input"],
        output_names=["logits"],
        dynamic_axes={"input": {0: "batch"}, "logits": {0: "batch"}},
        dynamo=False,
    )
    (args.output_dir / "labels.json").write_text(
        json.dumps(list(LABELS), indent=2) + "\n", encoding="utf-8"
    )
    print(f"Exported {args.output_dir / 'piece_classifier.onnx'} and labels.json.")


if __name__ == "__main__":
    main()
