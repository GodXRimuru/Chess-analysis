#!/usr/bin/env python3
import tempfile
import unittest
from pathlib import Path

import numpy as np
import torch
from PIL import Image

from ml.train_classifier import LABELS, PieceClassifier, SquareDataset, write_model_report


class SquareDatasetTest(unittest.TestCase):
    def test_hash_split_is_stable_and_disjoint(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            root = Path(temporary_directory)
            for label in LABELS:
                class_dir = root / label
                class_dir.mkdir()
                for index in range(20):
                    Image.new("RGB", (80, 80), (index, index, index)).save(
                        class_dir / f"{index:02}.png"
                    )

            training = SquareDataset(root, "train")
            validation = SquareDataset(root, "val")
            training_paths = {path for path, _ in training.samples}
            validation_paths = {path for path, _ in validation.samples}

            self.assertFalse(training_paths & validation_paths)
            self.assertEqual(len(training_paths | validation_paths), len(LABELS) * 20)
            self.assertEqual(
                training_paths,
                {path for path, _ in SquareDataset(root, "train").samples},
            )


class PieceClassifierTest(unittest.TestCase):
    def test_returns_one_logit_per_label(self) -> None:
        model = PieceClassifier().eval()
        with torch.no_grad():
            output = model(torch.zeros(2, 3, 80, 80))

        self.assertEqual(tuple(output.shape), (2, len(LABELS)))


class ModelReportTest(unittest.TestCase):
    def test_writes_per_class_accuracy_and_confusion_matrix(self) -> None:
        with tempfile.TemporaryDirectory() as temporary_directory:
            report_path = Path(temporary_directory) / "model-report.md"
            confusion = np.zeros((len(LABELS), len(LABELS)), dtype=np.int64)
            confusion[0, 0] = 3

            write_model_report(report_path, 0.75, np.zeros(len(LABELS)), confusion)

            report = report_path.read_text(encoding="utf-8")
            self.assertIn("| `empty` | 0.0000 |", report)
            self.assertIn("Rows are true labels; columns are predicted labels.", report)
            self.assertIn("| `empty` | 3 |", report)


if __name__ == "__main__":
    unittest.main()
