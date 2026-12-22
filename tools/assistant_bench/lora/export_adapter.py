# The adapter delivered with 3Denlive (src/com/cubaix/TDenlive/res/ai/assistant_lora_2b/, in Git and in the jar of the
# deliveries, extracted into ~/3Denlive/Models/ by ai/Assistant.loraDir()): an adapter of train_lora.py (fp32) written
# in fp16, half the size (the error on B A of each layer 3e-4 of its value), and an adapter.json without the paths of
# this machine, with the name, the size and the SHA-256 of the file of the weights (checked by the extraction).
# Since 2.0.172 (the assistant served by llama.cpp): adapter.gguf, a GGUF LoRA adapter of llama.cpp of its layers of the
# language model (lora_to_gguf.py: 35 MB for the 2B; llama.cpp applies no adapter to the vision projector, its 104
# layers of the vision encoder left out: measured on the 447 decisions of the real benches, 431 the same answers as the
# whole adapter in transformers, 404 against 408 the same as the 4B bf16, 372 without adapter); --safetensors: the
# adapter.safetensors of the transformers path instead (49 MB, every layer).
#
#   ~/3Denlive/Models/Python/wan-env/bin/python tools/assistant_bench/lora/export_adapter.py \
#     assistant_train_data/adapters/final/foldnone src/com/cubaix/TDenlive/res/ai/assistant_lora_2b 2.0.168
import hashlib
import json
import os
import sys

import torch
from safetensors.torch import load_file, save_file

# The fields of adapter.json kept (what the loading needs, and what the adapter was trained with)
KEPT = ["r", "alpha", "base", "quant", "targets_spec", "fold", "lr", "epochs", "warmup", "batch", "train_samples",
	"decisions", "arb_p"]


def main():
	aArgv = [a for a in sys.argv[1:] if a != "--safetensors"]
	aSafe = "--safetensors" in sys.argv[1:]
	if len(aArgv) < 2:
		print("export_adapter.py <adapter folder> <output folder> [the version of the code of its training data] [--safetensors]")
		sys.exit(1)
	aSrc, aOut = aArgv[0], aArgv[1]
	with open(os.path.join(aSrc, "adapter.json"), encoding="utf-8") as aF:
		aConf = json.load(aF)
	aT = load_file(os.path.join(aSrc, "adapter.safetensors"))
	a16 = {k: v.to(torch.float16).contiguous() for k, v in aT.items()}
	# The largest error on B A (what the adapter adds to each layer), relative to its size
	aWorst = 0.0
	for k in aT:
		if k.endswith(".lora_A"):
			kB = k[:-1] + "B"
			aD = aT[kB].double() @ aT[k].double()
			aD16 = a16[kB].double() @ a16[k].double()
			aWorst = max(aWorst, float((aD16 - aD).norm() / aD.norm().clamp(min=1e-30)))
	os.makedirs(aOut, exist_ok=True)
	for aOld in ("adapter.safetensors", "adapter.gguf"):
		if os.path.exists(os.path.join(aOut, aOld)):
			os.remove(os.path.join(aOut, aOld))
	aJ = {k: aConf[k] for k in KEPT if k in aConf}
	if aSafe:
		aFile = os.path.join(aOut, "adapter.safetensors")
		save_file(a16, aFile)
		aJ["format"] = "safetensors"
		aJ["targets"] = aConf["targets"]
	else:
		sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
		import lora_to_gguf
		aFile = os.path.join(aOut, "adapter.gguf")
		n, aLeft = lora_to_gguf.write(aSrc, aFile)
		aJ["format"] = "gguf"
		aJ["targets"] = [t for t in aConf["targets"] if t.startswith("model.language_model.")]
		if aLeft:
			aJ["left_out"] = "the %d layers of the vision encoder (llama.cpp applies no adapter to the vision projector)" % aLeft
		else:
			aJ["left_out"] = "none: only the layers of the language model were trained (llama.cpp applies no adapter to the vision projector)"
	aSha = hashlib.sha256()
	with open(aFile, "rb") as aF:
		for aChunk in iter(lambda: aF.read(1 << 20), b""):
			aSha.update(aChunk)
	if len(aArgv) > 2:
		aJ["trained_on"] = "the closed decisions of the real benches up to " + aArgv[2]
	aJ["dtype"] = "F16"
	aJ["file"] = os.path.basename(aFile)
	aJ["bytes"] = os.path.getsize(aFile)
	aJ["sha256"] = aSha.hexdigest()
	# The targets last (a long list)
	aJ["targets"] = aJ.pop("targets")
	with open(os.path.join(aOut, "adapter.json"), "w", encoding="utf-8") as aF:
		json.dump(aJ, aF, indent=1, ensure_ascii=False)
		aF.write("\n")
	print("%s: %s, %.1f MB, fp16 error on B A at most %.1e, sha256 %s" % (aOut, aJ["file"], aJ["bytes"] / 1e6, aWorst, aJ["sha256"]))


if __name__ == "__main__":
	main()
