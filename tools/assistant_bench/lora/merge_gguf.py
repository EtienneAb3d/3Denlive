#!/usr/bin/env python3
"""
The 2B with its adapter of the decisions as GGUF files for llama.cpp (2.0.172: the models of the assistant are served by
llama.cpp; the adapter was trained on the model quantized in NF4 by bitsandbytes, applied in fp32 beside it).

    merge_gguf.py <adapter folder> <output folder> [--base <Qwen3-VL-2B-Instruct folder>] [--outtype q8_0,f16]
                  [--llama-src <llama.cpp sources of the release>] [--no-nf4]

1) The base as the application loads it: Qwen3-VL-2B-Instruct in bf16, the layers bitsandbytes quantizes given the
   weights of their NF4 round trip (assistant_lora.simulateNf4(): the same values as bitsandbytes, the vision encoder
   and lm_head kept in bf16); --no-nf4: the base of full precision.
2) The adapter merged into it: W + alpha / r * B A (computed in fp32, then bf16) for each of its layers (the language
   model and the vision encoder).
3) The merged model saved (safetensors, <out>/hf, with the files of the tokenizer and of the processor), then converted
   by convert_hf_to_gguf.py of the sources of the release of llama.cpp (LlamaCpp.TAG): the language model in each
   --outtype (Qwen3VL-2B-Instruct-LoRA-<TYPE>.gguf), the vision projector in F16 (mmproj-Qwen3VL-2B-Instruct-LoRA-F16.gguf).
Run with the Python of the shared environment (torch, transformers, safetensors).
"""
import argparse
import os
import re
import shutil
import subprocess
import sys

import torch

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "src", "com", "cubaix", "TDenlive", "res", "ai"))
import assistant_lora  # noqa: E402

MODELS = os.path.expanduser("~/3Denlive/Models")
KEEP = ["chat_template.json", "generation_config.json", "merges.txt", "preprocessor_config.json", "tokenizer.json",
	"tokenizer_config.json", "vocab.json", "video_preprocessor_config.json"]


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("adapter")
	aP.add_argument("out")
	aP.add_argument("--base", default=os.path.join(MODELS, "Qwen3-VL-2B-Instruct"))
	aP.add_argument("--outtype", default="q8_0")
	aP.add_argument("--llama-src", default=os.path.join(MODELS, "llama.cpp", "src-b13418"))
	aP.add_argument("--no-nf4", action="store_true")
	aP.add_argument("--keep-hf", action="store_true")
	aA = aP.parse_args()
	from transformers import AutoModelForImageTextToText
	aHf = os.path.join(aA.out, "hf")
	os.makedirs(aHf, exist_ok=True)
	print("base", aA.base, flush=True)
	aModel = AutoModelForImageTextToText.from_pretrained(aA.base, dtype=torch.bfloat16)
	aModel.eval()
	if not aA.no_nf4:
		# The modules kept in bf16 by the application (assistant_chat.py: everything but the language model, and lm_head)
		aInner, aPre = (aModel.model, "model.") if hasattr(aModel, "model") else (aModel, "")
		aSkip = ["lm_head"] + [re.escape(aPre + n) for n, _ in aInner.named_children() if n not in ("language_model", "text_model")]
		n = assistant_lora.simulateNf4(aModel, aSkip)
		print("NF4 round trip of", n, "layers (kept in bf16:", ", ".join(aSkip) + ")", flush=True)
	aLayers, aConf = assistant_lora.load(aModel, aA.adapter, torch.float32)
	aMods = dict(aModel.named_modules())
	with torch.no_grad():
		for aName, aL in aLayers.items():
			aW = aL.base.weight
			aD = (aL.lora_B.float() @ aL.lora_A.float()) * aL.scale
			aW.copy_((aW.float() + aD.to(aW.device)).to(aW.dtype))
			aParent, aChild = aName.rsplit(".", 1) if "." in aName else ("", aName)
			setattr(aMods[aParent] if aParent else aModel, aChild, aL.base)
	print("adapter merged:", len(aLayers), "layers, r", aConf.get("r"), "alpha", aConf.get("alpha"), flush=True)
	aModel.save_pretrained(aHf, safe_serialization=True)
	for f in KEEP:
		if os.path.isfile(os.path.join(aA.base, f)):
			shutil.copy(os.path.join(aA.base, f), aHf)
	del aModel
	aConv = os.path.join(aA.llama_src, "convert_hf_to_gguf.py")
	aEnv = dict(os.environ)
	aEnv["PYTHONPATH"] = os.path.join(aA.llama_src, "gguf-py") + (os.pathsep + aEnv["PYTHONPATH"] if aEnv.get("PYTHONPATH") else "")
	for aType in aA.outtype.split(","):
		aOut = os.path.join(aA.out, "Qwen3VL-2B-Instruct-LoRA-" + aType.upper() + ".gguf")
		subprocess.run([sys.executable, aConv, aHf, "--outtype", aType, "--outfile", aOut], check=True, env=aEnv)
		print("written", aOut, os.path.getsize(aOut), flush=True)
	aMm = os.path.join(aA.out, "mmproj-Qwen3VL-2B-Instruct-LoRA-F16.gguf")
	subprocess.run([sys.executable, aConv, aHf, "--mmproj", "--outtype", "f16", "--outfile", aMm], check=True, env=aEnv)
	print("written", aMm, os.path.getsize(aMm), flush=True)
	with open(os.path.join(aA.out, "SOURCE.txt"), "w", encoding="utf-8") as f:
		f.write("Qwen3-VL-2B-Instruct (" + aA.base + ")" + ("" if aA.no_nf4 else ", NF4 round trip") + " + the adapter "
			+ os.path.abspath(aA.adapter) + " merged (tools/assistant_bench/lora/merge_gguf.py), converted by "
			+ aConv + "\n")
	if not aA.keep_hf:
		shutil.rmtree(aHf)


if __name__ == "__main__":
	main()
