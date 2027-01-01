"""Builds the birdsong recognition assets for Sound.kt from BirdNET+ V3.0 (Apache 2.0, see assets/LICENSE-BirdNET.txt).

  python tools/build_sound.py DIR

DIR holds two files from https://zenodo.org/records/24362980 (version 3.0.1):
  BirdNET+_V3.0_Global_12K_FP16_pruned.onnx, BirdNET+_V3.0_Global_12K_Labels.csv
Run again after build_species.py.

Writes into app/src/main/assets:
  birdnet.onnx        unchanged; input N x samples (32 kHz, -1..1), output N x 11725 independent scores (0..1)
  birdnet-labels.bin  little endian int32 per score: the bird's species id, 0 = not a bird or not in species.db
"""
import csv, os, shutil, sqlite3, sys
from array import array

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets")
NAME = "BirdNET+_V3.0_Global_12K_"

db = sqlite3.connect(os.path.join(ASSETS, "species.db"))
birds = {sci: i for i, sci in db.execute("SELECT id, sci FROM species WHERE grp = 'v'")}
german = {i for i, in db.execute("SELECT species_id FROM region WHERE region = 'DE'")} & set(birds.values())
db.close()

with open(os.path.join(sys.argv[1], NAME + "Labels.csv"), encoding="utf-8-sig", newline="") as f:
    rows = list(csv.DictReader(f))
assert [int(r["ix"]) for r in rows] == list(range(11725))
known, ids = set(birds.values()), array("i")
for r in rows:
    inat = int(r["inat_id"] or 0)
    # by name where iNaturalist has changed the id since, e.g. the wren
    ids.append(inat if inat in known else birds.get(r["scientific_name"], 0))
print(len(set(ids) - {0}), "birds,", len(german & set(ids)), "of", len(german), "German ones")
assert len(german & set(ids)) >= 0.98 * len(german)
if sys.byteorder == "big":
    ids.byteswap()
with open(os.path.join(ASSETS, "birdnet-labels.bin"), "wb") as f:
    f.write(ids.tobytes())
shutil.copyfile(os.path.join(sys.argv[1], NAME + "FP16_pruned.onnx"), os.path.join(ASSETS, "birdnet.onnx"))
