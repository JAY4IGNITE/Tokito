"""Turns a Piper voice (model.onnx + model.onnx.json) into the form sherpa-onnx loads: the model gets the metadata
sherpa reads, and tokens.txt is written from the phoneme map. Same as sherpa-onnx's scripts/piper/ helpers."""
import json, sys, onnx

src, out_dir = sys.argv[1], sys.argv[2]
cfg = json.load(open(src + ".json", encoding="utf-8"))
m = onnx.load(src)
meta = {
    "model_type": "vits",
    "comment": "piper",
    "language": cfg["language"]["name_english"],
    "voice": cfg["espeak"]["voice"],
    "has_espeak": "1",
    "n_speakers": str(cfg["num_speakers"]),
    "sample_rate": str(cfg["audio"]["sample_rate"]),
}
for k, v in meta.items():
    e = m.metadata_props.add(); e.key = k; e.value = v
onnx.save(m, out_dir + "/model.onnx")
with open(out_dir + "/tokens.txt", "w", encoding="utf-8") as f:
    for sym, ids in cfg["phoneme_id_map"].items():
        f.write(f"{sym} {ids[0]}\n")
print("ok", meta)
