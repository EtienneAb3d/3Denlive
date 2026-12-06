# AI assistant of 3Denlive (run by com.cubaix.TDenlive.ai.Assistant).
#
# A Qwen3-VL Instruct model (2B, 4B or 8B, Apache-2.0, multilingual vision language model, transformers
# Qwen3VLForConditionalGeneration) chosen by 3Denlive for the GPU of the machine. Generic chat completion: the
# application builds the system prompt (rules, documentation of the Assistant folder, controls of the windows) and
# the conversation, the model answers (a JSON object the application reads). bf16 on CUDA, MPS or the CPU
# (--device cpu forces it). The model files are downloaded by 3Denlive before (no network access here).
# No torchvision in the environment: the image (optional, a capture of the window) goes through the PIL image
# processor and the image tokens are expanded here, as Qwen3VLProcessor does.
#
# Protocol on stdout, one line per message:
#  STATUS <key>              step (key of the AI.* language entries)
#  DEVICE <cuda|mps|cpu>     device used
#  STEP <done> <total>       generated tokens
#  PEAK <stage> <bytes>      peak GPU memory reserved (CUDA)
#  TIMING <text>             tokens of the prompt (cached = read from the prefix cache), durations
#  RESULT <json string>      answer of a request (one JSON line per request on stdin)
#  FAIL <OOM|STOPPED|text>   failure of a request (the server goes on)
#  ERROR <OOM|text>          failure
# Request: {"system": text, "messages": [{"role": "user"|"assistant", "text": text}...], "images": [paths] or absent,
#  "max_tokens": n, "stop_file": path or absent (created by 3Denlive: the generation stops at once)}
import argparse
import json
import os
import re
import sys
import traceback

os.environ.setdefault("HF_HUB_OFFLINE", "1")
os.environ.setdefault("TRANSFORMERS_OFFLINE", "1")

# Longest side of the image given to the model
IMAGE_SIDE = 1280


def out(*aArgs):
	print(*aArgs, flush=True)


class Stopped(Exception):
	pass


def main():
	aP = argparse.ArgumentParser()
	aP.add_argument("--model-dir", required=True)
	aP.add_argument("--max-tokens", type=int, default=1200)
	aP.add_argument("--device", default="auto")
	aArgs = aP.parse_args()

	out("STATUS Starting")
	import torch

	if aArgs.device != "cpu" and torch.cuda.is_available():
		aDevice = torch.device("cuda", 0)
	elif aArgs.device != "cpu" and getattr(torch.backends, "mps", None) is not None and torch.backends.mps.is_available():
		aDevice = torch.device("mps")
	else:
		aDevice = torch.device("cpu")
	aCuda = aDevice.type == "cuda"
	out("DEVICE " + aDevice.type)
	print("Device: " + str(aDevice) + (" " + torch.cuda.get_device_name(0) if aCuda else ""), file=sys.stderr, flush=True)
	if aDevice.type == "cpu":
		torch.set_num_threads(max(1, os.cpu_count() or 1))

	from transformers import AutoTokenizer, Qwen3VLForConditionalGeneration
	from transformers import LogitsProcessor, LogitsProcessorList, StoppingCriteria, StoppingCriteriaList
	try:
		from transformers import Qwen2VLImageProcessorPil as ImageProcessor
	except ImportError:
		from transformers import Qwen2VLImageProcessor as ImageProcessor
	from PIL import Image

	torch.manual_seed(0)
	out("STATUS LoadingAssistant")
	aTok = AutoTokenizer.from_pretrained(aArgs.model_dir)
	aImageProc = ImageProcessor.from_pretrained(aArgs.model_dir)
	with open(os.path.join(aArgs.model_dir, "chat_template.json"), encoding="utf-8") as aF:
		aTemplate = json.load(aF)["chat_template"]
	aModel = Qwen3VLForConditionalGeneration.from_pretrained(aArgs.model_dir, dtype=torch.bfloat16)
	aModel.to(aDevice)
	aModel.eval()

	import time

	class Progress(LogitsProcessor):
		def __init__(self, aMax):
			self.n = 0
			self.max = aMax
			# Time of the first token: the end of the reading of the prompt (prefill)
			self.first = None

		def __call__(self, aIds, aScores):
			self.n += 1
			if self.first is None:
				# The GPU computes asynchronously: synchronized to time the reading of the prompt
				if aDevice.type == "mps":
					torch.mps.synchronize()
				elif aCuda:
					torch.cuda.synchronize()
				self.first = time.time()
			if self.n % 10 == 0:
				out("STEP " + str(min(self.n, self.max)) + " " + str(self.max))
			return aScores

	class StopFile(StoppingCriteria):
		def __init__(self, aPath):
			self.path = aPath
			self.n = 0
			self.stopped = False

		def __call__(self, aIds, aScores, **aKw):
			self.n += 1
			if self.path and self.n % 4 == 0 and os.path.exists(self.path):
				self.stopped = True
			return self.stopped

	class Loop(StoppingCriteria):
		"""A greedy small model may repeat the same step until the maximum ({"do": "click", "id": "c20"}, ... x 100):
		stopped once the last tokens are the same block of 4 to 60 tokens repeated LOOP_TIMES times (the application
		reads the steps given so far and drops the repeats)"""
		LOOP_TIMES = 4

		def __init__(self, aStart):
			self.start = aStart
			self.n = 0
			self.looped = False

		def __call__(self, aIds, aScores, **aKw):
			self.n += 1
			if self.n % 8 != 0:
				return False
			aT = aIds[0][self.start:].tolist()
			for k in range(4, 61):
				if len(aT) < k * self.LOOP_TIMES:
					break
				aB = aT[-k:]
				if all(aT[-k * (i + 1):len(aT) - k * i] == aB for i in range(1, self.LOOP_TIMES)):
					self.looped = True
					return True
			return False

	# Prefix cache: the keys / values of the last prompt read (the rules and the documentation of the system prompt
	# stay the same from one round of a request to the next, and between requests): a new prompt starting with the
	# same tokens reads only the rest (an image comes in the last message, after the cached part). Only for the prompts
	# of at least PREFIX_MIN tokens (the routing of the documentation, small, keeps the cache of the chat).
	PREFIX_MIN = 2000
	aPrefix = {"ids": None, "cache": None}

	def commonPrefix(aA, aB):
		n = min(aA.shape[0], aB.shape[0])
		if n == 0:
			return 0
		aEq = (aA[:n] == aB[:n]).to(torch.int8)
		aDiff = (aEq == 0).nonzero()
		return int(aDiff[0][0]) if aDiff.numel() > 0 else n

	def generate(aReq):
		aMax = int(aReq.get("max_tokens") or aArgs.max_tokens)
		aStopPath = aReq.get("stop_file")
		# The images (captures of the window, of the monitor, checks), in their order, with the last message
		aPaths = list(aReq.get("images") or [])
		if aReq.get("image"):
			aPaths = [aReq["image"]] + aPaths
		aImgs = []
		for aPath in aPaths:
			aI = Image.open(aPath).convert("RGB")
			# Several images: each smaller (the tokens of the prompt)
			aSide = IMAGE_SIDE if len(aPaths) == 1 else max(640, IMAGE_SIDE * 2 // (len(aPaths) + 1))
			aI.thumbnail((aSide, aSide))
			aImgs.append(aI)
		aMessages = [{"role": "system", "content": [{"type": "text", "text": aReq.get("system", "")}]}]
		aMsgs = aReq.get("messages", [])
		for i, m in enumerate(aMsgs):
			aContent = [{"type": "text", "text": m.get("text", "")}]
			# The image goes with the last message of the user
			if aImgs and i == len(aMsgs) - 1 and m.get("role") == "user":
				aContent = [{"type": "image"} for _ in aImgs] + aContent
			aMessages.append({"role": m.get("role", "user"), "content": aContent})
		# Reasoning as low as possible: the Instruct models of Qwen3-VL do not reason (no thinking in their template);
		# a template with a thinking mode (a Thinking model) gets it disabled (Qwen3 has no "low" level)
		aThink = {"enable_thinking": False} if "enable_thinking" in aTemplate else {}
		aText = aTok.apply_chat_template(aMessages, chat_template=aTemplate, tokenize=False, add_generation_prompt=True, **aThink)
		aExtra = {}
		if aImgs and "<|image_pad|>" in aText:
			aPix = aImageProc(images=aImgs, return_tensors="pt")
			# Each <|image_pad|> expanded to the tokens of its image, in order
			for k in range(len(aImgs)):
				aN = int(aPix["image_grid_thw"][k].prod()) // (aImageProc.merge_size ** 2)
				aText = aText.replace("<|image_pad|>", "<|placeholder|>" * aN, 1)
			aText = aText.replace("<|placeholder|>", "<|image_pad|>")
			aExtra = {"pixel_values": aPix["pixel_values"].to(aDevice, dtype=torch.bfloat16), "image_grid_thw": aPix["image_grid_thw"].to(aDevice)}
		aIn = aTok([aText], return_tensors="pt").to(aDevice)
		if aExtra:
			# Which tokens are those of the image (1) or of the text (0): the M-RoPE positions of the image (its rows
			# and columns) are computed from them; without them the image tokens were placed as a line of text
			aExtra["mm_token_type_ids"] = (aIn.input_ids == aTok.convert_tokens_to_ids("<|image_pad|>")).to(torch.int32)
		print("Assistant request: " + str(aIn.input_ids.shape[1]) + " tokens" + ((", " + str(len(aImgs)) + " image(s)") if aExtra else ""), file=sys.stderr, flush=True)
		aStop = StopFile(aStopPath)
		aLoop = Loop(aIn.input_ids.shape[1])
		aProg = Progress(aMax)
		aLen = aIn.input_ids.shape[1]
		aUseCache = aLen >= PREFIX_MIN
		aCache = None
		aCached = 0
		if aUseCache and aPrefix["cache"] is not None:
			# The common start, less one token (the model needs at least one token to read)
			aCached = min(commonPrefix(aPrefix["ids"], aIn.input_ids[0]), aPrefix["cache"].get_seq_length(), aLen - 1)
			if aCached >= 512:
				aCache = aPrefix["cache"]
				# crop(-n): the last n tokens removed (transformers 5)
				aRemove = aCache.get_seq_length() - aCached
				if aRemove > 0:
					aCache.crop(-aRemove)
			else:
				aCached = 0
		if aUseCache:
			# The cache is changed by the generation: forgotten until it ends well
			aPrefix["cache"] = None
			aPrefix["ids"] = None
			if aCache is None:
				from transformers import DynamicCache
				aCache = DynamicCache(config=aModel.config)
			# Text only: the positions of M-RoPE are those of the text. With an image (in the last message, after the
			# cached part): computed again on the whole prompt (the cached tokens before the image are text: the same)
			aModel.model.rope_deltas = None if aExtra else torch.zeros((1, 1), dtype=torch.long, device=aDevice)
		t0 = time.time()
		with torch.no_grad():
			# Greedy: the answer is read by the application
			aKw = {"past_key_values": aCache} if aCache is not None else {}
			# use_cache: the KV cache of the generation (each token reads only itself, not the whole prompt again)
			aIds = aModel.generate(**aIn, **aExtra, **aKw, max_new_tokens=aMax, do_sample=False, use_cache=True
				, logits_processor=LogitsProcessorList([aProg])
				, stopping_criteria=StoppingCriteriaList([aStop, aLoop]))
		t1 = time.time()
		if aStop.stopped:
			raise Stopped()
		if aUseCache:
			aPrefix["cache"] = aCache
			aPrefix["ids"] = aIds[0].detach()
		aOut = aIds.shape[1] - aLen
		aPre = (aProg.first or t1) - t0
		out("TIMING kv=" + ("on" if aModel.generation_config.use_cache is not False else "off") + " prompt=" + str(aLen) + " cached=" + str(aCached) + " read=" + ("%.1f" % aPre) + "s output=" + str(aOut)
			+ " generated=" + ("%.1f" % (t1 - t0 - aPre)) + "s" + ((" images=" + str(len(aImgs))) if aExtra else "") + (" looped" if aLoop.looped else ""))
		if aCuda:
			out("PEAK assistant " + str(torch.cuda.max_memory_reserved(aDevice)))
		aR = aTok.decode(aIds[0][aIn.input_ids.shape[1]:], skip_special_tokens=True).strip()
		aR = re.sub(r"<think>.*?</think>", "", aR, flags=re.S).strip()
		if aLoop.looped:
			print("Assistant: generation stopped, the same tokens repeated", file=sys.stderr, flush=True)
		print("Assistant answer: " + aR.replace("\n", " ")[:2000], file=sys.stderr, flush=True)
		return aR

	out("STATUS AssistantReady")
	for aLine in sys.stdin:
		aLine = aLine.strip()
		if not aLine:
			continue
		try:
			aR = generate(json.loads(aLine))
			out("RESULT " + json.dumps(aR))
		except Stopped:
			out("FAIL STOPPED")
		except Exception as e:
			traceback.print_exc()
			aOom = "out of memory" in str(e).lower() or type(e).__name__ == "OutOfMemoryError"
			out("FAIL " + ("OOM" if aOom else (type(e).__name__ + ": " + str(e)).replace("\n", " ")))
			aPrefix["cache"] = None
			aPrefix["ids"] = None
			if aCuda:
				torch.cuda.empty_cache()
		out("STATUS AssistantReady")
	return 0


if __name__ == "__main__":
	try:
		sys.exit(main())
	except Exception as e:
		traceback.print_exc()
		aOom = "out of memory" in str(e).lower() or type(e).__name__ == "OutOfMemoryError"
		out("ERROR " + ("OOM" if aOom else (type(e).__name__ + ": " + str(e)).replace("\n", " ")))
		sys.exit(1)
