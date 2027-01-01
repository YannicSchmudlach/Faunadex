"""Builds the on-device recognition assets for Recognizer.kt from BioCLIP (MIT, see assets/LICENSE-BioCLIP.txt).

  python tools/build_recognition.py --weights PATH/open_clip_pytorch_model.bin [--cache DIR]

Weights: https://huggingface.co/imageomics/bioclip. Run after build_species.py (same --cache).
Built with Python 3.8, torch 2.4.1 (CPU), torchvision 0.19.1, open_clip_torch, onnx 1.17.0,
numpy 1.24.4.

Writes into app/src/main/assets:
  bioclip.onnx        image encoder, weights stored int8, computes in float, output normalised; input N x 3 x 224 x 224
  bioclip-labels.bin  little endian: int32 n, int32 dim, n int32 ids (species id, 0 = reject label),
                      n x dim int8 text vectors (each scaled to its own maximum, so only the direction counts)
"""
import argparse, hashlib, json, os, shutil, sqlite3, tempfile

import numpy as np
import onnx  # import before torch
import open_clip
import torch
from onnx import helper, numpy_helper

import build_species as species_data

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets")
MODEL, LABELS = os.path.join(ASSETS, "bioclip.onnx"), os.path.join(ASSETS, "bioclip-labels.bin")
REJECT = ["an insect", "a butterfly", "a moth", "a beetle", "a bee", "a dragonfly", "a fly", "a spider",
          "a plant", "a flower", "a tree", "a mushroom", "a person", "a land snail", "a garden snail", "a slug",
          "a woodlouse", "an earthworm", "a fish", "a landscape",
          "a building", "a caterpillar", "a grasshopper", "a car"]
RANKS = ("phylum", "class", "order", "family")


class ImageEncoder(torch.nn.Module):
    def __init__(self, model):
        super().__init__()
        self.visual = model.visual

    def forward(self, x):
        return torch.nn.functional.normalize(self.visual(x), dim=-1)


def shrink(path):
    """Stores the large weight matrices as int8 (one scale per channel); the computation itself stays float.

    Quantising the activations too (quantize_dynamic) is faster, but this model then reacts chaotically to rounding:
    other CPUs gave different answers, and accuracy was 3 points lower.
    """
    model = onnx.load(path)
    graph, weights = model.graph, {i.name: i for i in model.graph.initializer}
    restore = []
    for node in graph.node:
        if node.op_type not in ("MatMul", "Gemm"):
            continue
        for name in node.input[:2]:
            if name not in weights or len(weights[name].dims) != 2 or np.prod(weights[name].dims) < 10000:
                continue
            w = numpy_helper.to_array(weights[name])
            axis = 0 if any(a.name == "transB" and a.i for a in node.attribute) else 1  # the output channels
            scale = np.abs(w).max(1 - axis) / 127
            scale[scale == 0] = 1
            small = np.round(w / np.expand_dims(scale, 1 - axis)).astype(np.int8)
            graph.initializer.remove(weights.pop(name))
            graph.initializer.extend([numpy_helper.from_array(small, name + "_q"),
                                      numpy_helper.from_array(scale.astype(np.float32), name + "_s"),
                                      numpy_helper.from_array(np.zeros(len(scale), np.int8), name + "_z")])
            restore.append(helper.make_node("DequantizeLinear", [name + "_q", name + "_s", name + "_z"], [name],
                                            axis=axis))
    nodes = restore + list(graph.node)
    del graph.node[:]
    graph.node.extend(nodes)
    onnx.checker.check_model(model)
    onnx.save(model, path)


def export(model):
    torch.backends.mha.set_fastpath_enabled(False)  # the fast path cannot be exported
    with tempfile.TemporaryDirectory() as tmp:
        path = os.path.join(tmp, "model.onnx")
        with torch.no_grad():
            torch.onnx.export(ImageEncoder(model).eval(), torch.randn(1, 3, 224, 224), path, input_names=["x"],
                              output_names=["e"], dynamic_axes={"x": {0: "b"}, "e": {0: "b"}}, opset_version=17)
        shrink(path)
        assert os.path.getsize(path) < 100e6, "over the GitHub file limit"
        shutil.copyfile(path, MODEL)


def labels(cache):
    """[(species id, label text)] for every species in species.db."""
    db = sqlite3.connect(species_data.OUT)
    species = db.execute("SELECT id, sci FROM species ORDER BY nr").fetchall()
    db.close()
    taxa = {}
    for grp in species_data.GROUPS:
        taxa.update((i, r["taxon"]) for i, r in species_data.query(cache, grp, None).items())
    # ancestor names: the cached photo lookups hold many of them, the rest is requested
    names = {}
    for file in os.listdir(cache) if cache else []:
        if file.startswith("taxa_") and file.endswith(".json"):
            with open(os.path.join(cache, file), encoding="utf-8") as f:
                for t in json.load(f)["results"]:
                    for a in [t] + t.get("ancestors", []):
                        names[a["id"]] = (a["rank"], a["name"])
    missing = sorted({a for i, _ in species for a in taxa[i]["ancestor_ids"][:-1]} - set(names))
    for start in range(0, len(missing), 30):
        ids = ",".join(map(str, missing[start:start + 30]))
        data = species_data.get(cache, "taxa_" + hashlib.md5(ids.encode()).hexdigest(), "taxa/" + ids)
        names.update((t["id"], (t["rank"], t["name"])) for t in data["results"])
        print("taxa", min(start + 30, len(missing)), "/", len(missing), flush=True)
    result = []
    for i, sci in species:
        lineage = dict(names[a] for a in taxa[i]["ancestor_ids"] if a in names)
        words = ["Animalia"] + [lineage.get(r, "") for r in RANKS] + [sci.split()[0], sci.split()[-1]]
        text = "a photo of " + " ".join(w for w in words if w)
        english = taxa[i].get("english_common_name")
        result.append((i, text + (" with common name %s." % english if english else ".")))
    assert sum("Mammalia" in t or "Aves" in t for _, t in result) > 14000, "ancestor names missing"
    return result


def encode(model, entries):
    tokenize = open_clip.get_tokenizer("ViT-B-16")
    vectors = []
    with torch.no_grad():
        for start in range(0, len(entries), 128):
            tokens = tokenize([text for _, text in entries[start:start + 128]])
            vectors.append(torch.nn.functional.normalize(model.encode_text(tokens), dim=-1).numpy())
            if start % 3200 == 0:
                print("text", start, "/", len(entries), flush=True)
    return np.concatenate(vectors)


def write(entries, vectors):
    small = np.round(vectors * (127 / np.abs(vectors).max(1, keepdims=True))).astype(np.int8)
    with open(LABELS, "wb") as f:
        f.write(np.array(vectors.shape, "<i4").tobytes())
        f.write(np.array([i for i, _ in entries], "<i4").tobytes())
        f.write(small.tobytes())
    back = small / np.linalg.norm(small.astype("f4"), axis=1, keepdims=True)
    assert (back * vectors).sum(1).min() > 0.999, "int8 text vectors too coarse"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--weights", required=True, help="BioCLIP open_clip_pytorch_model.bin")
    parser.add_argument("--cache", help="folder for raw API responses, as for build_species.py")
    args = parser.parse_args()
    model = open_clip.create_model_and_transforms("ViT-B-16", pretrained=args.weights)[0].eval()
    export(model)
    entries = labels(args.cache) + [(0, "a photo of %s." % name) for name in REJECT]
    write(entries, encode(model, entries))
    print("OK", os.path.getsize(MODEL), "bytes model,", os.path.getsize(LABELS), "bytes labels,", len(entries))
