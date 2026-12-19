"""Halves a voice model's size: stores float32 weights as float16 and casts them back to float32 when the model loads.
The maths still runs in float32, so any onnxruntime version works (a model computing in float16 fails to load on most CPUs).
Usage: python shrink_voice.py <in.onnx> [out.onnx]   (in place when no out is given). Safe to re-run."""
import sys, numpy as np, onnx
from onnx import TensorProto, helper, numpy_helper

src = sys.argv[1]; dst = sys.argv[2] if len(sys.argv) > 2 else src
m = onnx.load(src)
if any(p.key == "weights_fp16" for p in m.metadata_props):
    print("already shrunk"); sys.exit(0)
g = m.graph
casts, kept, n, limit = [], [], 0, np.finfo(np.float16).max
for t in g.initializer:
    a = numpy_helper.to_array(t) if t.data_type == TensorProto.FLOAT else None
    # Small tensors, and any whose values do not survive float16 (overflow), stay as they are.
    if a is None or a.size < 64 or np.abs(a).max() >= limit:
        kept.append(t); continue
    h = numpy_helper.from_array(a.astype(np.float16), t.name + "__fp16")
    kept.append(h)
    casts.append(helper.make_node("Cast", [h.name], [t.name], to=TensorProto.FLOAT, name=t.name + "__cast"))
    n += 1
del g.initializer[:]; g.initializer.extend(kept)
for i in [i for i in g.input if i.name in {c.output[0] for c in casts}]: g.input.remove(i)
nodes = list(g.node); del g.node[:]; g.node.extend(casts + nodes)  # casts first keeps the graph in topological order
e = m.metadata_props.add(); e.key = "weights_fp16"; e.value = "1"
onnx.save(m, dst)
print(f"{n} tensors to float16")
