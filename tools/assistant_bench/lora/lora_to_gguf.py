#!/usr/bin/env python3
# The LoRA adapter of the decisions (res/ai/assistant_lora_2b, assistant_lora.py: <module>.lora_A r x in,
# <module>.lora_B out x r, scale alpha / r) as a GGUF LoRA adapter of llama.cpp (general.type "adapter", adapter.type
# "lora", adapter.lora.alpha; <gguf tensor>.lora_a = A, .lora_b = B), for llama-server --lora, on the official GGUF of
# the base (Qwen/Qwen3-VL-2B-Instruct-GGUF): the language model only (llama.cpp applies no adapter to the vision
# projector, mtmd); its vision layers are left out, or given by --mmproj of a projector merged by merge_gguf.py.
#     lora_to_gguf.py <adapter folder> <out.gguf> [--arch qwen3vl] [--outtype f16|f32]
# Run with the python of wan-env (torch, safetensors); gguf-py taken from the sources of the release of llama.cpp
# (~/3Denlive/Models/llama.cpp/src-b13418/gguf-py), as merge_gguf.py.
import argparse, json, os, sys

aSrc = os.path.expanduser("~/3Denlive/Models/llama.cpp/src-b13418/gguf-py")
sys.path.insert(0, aSrc)
import gguf  # noqa: E402
import numpy as np  # noqa: E402
from safetensors import safe_open  # noqa: E402


def write(aAdapter, aOut, aArch="qwen3vl", aOutType="f16"):
	"""Writes the GGUF LoRA adapter of the adapter folder aAdapter (adapter.json + adapter.safetensors) into aOut; returns
	(layers written, layers of the vision encoder left out)"""
	aCfg = json.load(open(os.path.join(aAdapter, "adapter.json"), encoding="utf-8"))
	aR, aAlpha = int(aCfg["r"]), float(aCfg["alpha"])
	aF = safe_open(os.path.join(aAdapter, "adapter.safetensors"), "pt")
	aKeys = list(aF.keys())
	aMods = sorted({k[:-len(".lora_A")] for k in aKeys if k.endswith(".lora_A")})
	aText = [m for m in aMods if m.startswith("model.language_model.")]
	aBlocks = 1 + max(int(m.split(".")[3]) for m in aText)
	aArchId = {v: k for k, v in gguf.MODEL_ARCH_NAMES.items()}[aArch]
	aMap = gguf.get_tensor_name_map(aArchId, aBlocks)
	aDtype = np.float16 if aOutType == "f16" else np.float32
	w = gguf.GGUFWriter(aOut, aArch)
	w.add_string(gguf.Keys.General.TYPE, gguf.GGUFType.ADAPTER)
	w.add_string(gguf.Keys.Adapter.TYPE, "lora")
	w.add_float32(gguf.Keys.Adapter.LORA_ALPHA, aAlpha)
	w.add_string(gguf.Keys.General.NAME, "3Denlive decisions LoRA of " + aCfg.get("base", "?"))
	n = 0
	for m in aText:
		aHf = "model." + m[len("model.language_model."):]
		aName = aMap.get_name(aHf + ".weight", try_suffixes=(".weight",))
		if aName is None:
			raise SystemExit("no GGUF name for " + m)
		aName = aName[:-len(".weight")]
		A = aF.get_tensor(m + ".lora_A").float().numpy()
		B = aF.get_tensor(m + ".lora_B").float().numpy()
		assert A.shape[0] == aR and B.shape[1] == aR, m
		w.add_tensor(aName + ".weight.lora_a", np.ascontiguousarray(A.astype(aDtype)))
		w.add_tensor(aName + ".weight.lora_b", np.ascontiguousarray(B.astype(aDtype)))
		n += 1
	w.write_header_to_file()
	w.write_kv_data_to_file()
	w.write_tensors_to_file()
	w.close()
	return n, len(aMods) - n


def main():
	a = argparse.ArgumentParser()
	a.add_argument("adapter")
	a.add_argument("out")
	a.add_argument("--arch", default="qwen3vl")
	a.add_argument("--outtype", default="f16", choices=["f16", "f32"])
	aArgs = a.parse_args()
	n, aLeft = write(aArgs.adapter, aArgs.out, aArgs.arch, aArgs.outtype)
	print("written", aArgs.out, os.path.getsize(aArgs.out), "bytes,", n, "layers of the language model, left out:", aLeft,
		"layers of the vision encoder")


if __name__ == "__main__":
	main()
