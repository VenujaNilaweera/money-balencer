"""Makes the two files the bill reader uses, in app/src/main/assets/reader.

The models are PP-OCRv6 small by the PaddleOCR authors (Apache 2.0), as packaged by RapidOCR:
    pip install rapidocr==3.10.1 onnx numpy
    python tools/reader/build_reader.py

The recogniser knows 18,708 characters, nearly all Chinese and Japanese. Only the plain English ones
are kept here. That makes it 9 MB smaller, and it can no longer mistake a smudge for a Chinese word.
"""
import importlib.util
import pathlib

import numpy as np
import onnx
from onnx import numpy_helper

models = pathlib.Path(importlib.util.find_spec("rapidocr").origin).parent / "models"
out = pathlib.Path(__file__).parents[2] / "app/src/main/assets/reader"
out.mkdir(parents=True, exist_ok=True)

(out / "find.onnx").write_bytes((models / "PP-OCRv6_det_small.onnx").read_bytes())

model = onnx.load(models / "PP-OCRv6_rec_small.onnx")
known = next(p.value for p in model.metadata_props if p.key == "character").split("\n")
letters = [chr(c) for c in range(33, 127)]
# Class 0 is "no letter" and the last one is the space.
keep = [0] + [known.index(c) + 1 for c in letters] + [len(known) + 1]
for tensor in model.graph.initializer:
    values = numpy_helper.to_array(tensor)
    if values.shape[-1:] == (len(known) + 2,):
        tensor.CopyFrom(numpy_helper.from_array(np.ascontiguousarray(values[..., keep]), tensor.name))
del model.metadata_props[:]
del model.graph.value_info[:]  # notes on sizes inside the model, which no longer hold
model.graph.output[0].type.tensor_type.shape.dim[2].dim_value = len(keep)
onnx.checker.check_model(model)
onnx.save(model, out / "read.onnx")
