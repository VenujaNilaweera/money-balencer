"""Builds the files the category sorter needs, into app/src/main/assets/sorter.

  model.onnx    all-MiniLM-L6-v2 (Apache 2.0), a small language model that turns a note into 384
                numbers, so that notes with a similar meaning get similar numbers. Stored in 8 bits.
  vocab.txt     the word pieces the model reads
  examples.txt  one "CATEGORY<tab>note" per line, from examples.txt in this folder
  examples.bin  the 384 numbers for each of those notes, one signed byte each

Run after changing examples.txt:
  pip install numpy onnx onnxruntime tokenizers
  python tools/sorter/build_sorter.py
"""
import tarfile, tempfile, urllib.request
from pathlib import Path

import numpy as np
import onnxruntime
from tokenizers import Tokenizer

HERE = Path(__file__).parent
OUT = HERE.parents[1] / "app/src/main/assets/sorter"
SOURCE = "https://chroma-onnx-models.s3.amazonaws.com/all-MiniLM-L6-v2/onnx.tar.gz"


def fetch_model():
    from onnxruntime.quantization import QuantType, quantize_dynamic
    with tempfile.TemporaryDirectory() as tmp:
        archive = Path(tmp) / "model.tar.gz"
        urllib.request.urlretrieve(SOURCE, archive)
        with tarfile.open(archive) as tar:
            tar.extractall(tmp, filter="data")
        quantize_dynamic(f"{tmp}/onnx/model.onnx", OUT / "model.onnx", weight_type=QuantType.QInt8)
        (OUT / "vocab.txt").write_bytes(Path(f"{tmp}/onnx/vocab.txt").read_bytes())
        (HERE / "tokenizer.json").write_bytes(Path(f"{tmp}/onnx/tokenizer.json").read_bytes())


def read_examples():
    for line in (HERE / "examples.txt").read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.startswith("#"):
            category, notes = line.split(":", 1)
            for note in notes.split("|"):
                yield category.strip(), note.strip().lower()


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    if not (OUT / "model.onnx").exists() or not (HERE / "tokenizer.json").exists():
        fetch_model()
    session = onnxruntime.InferenceSession(OUT / "model.onnx")
    tokenizer = Tokenizer.from_file(str(HERE / "tokenizer.json"))
    tokenizer.no_padding()

    def embed(note):
        ids = np.array([tokenizer.encode(note).ids])
        ones = np.ones_like(ids)
        words = session.run(None, {"input_ids": ids, "attention_mask": ones, "token_type_ids": ones * 0})[0]
        meaning = words[0].mean(axis=0)
        return meaning / np.linalg.norm(meaning)

    examples = list(dict.fromkeys(read_examples()))
    vectors = np.array([embed(note) for _, note in examples])
    # The largest number in a unit vector of this size is well under 0.5, so 254 uses the full byte.
    np.clip(np.round(vectors * 254), -127, 127).astype(np.int8).tofile(OUT / "examples.bin")
    (OUT / "examples.txt").write_text("\n".join(f"{c}\t{n}" for c, n in examples), encoding="utf-8")
    print(f"{len(examples)} examples, largest number {np.abs(vectors).max():.2f}")


if __name__ == "__main__":
    main()
