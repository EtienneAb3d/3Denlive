# 3D object from one photo by FLiTo of Apple (Chan et al. 2026, "FLiTo: Fast High-Fidelity 3D Generation via Image
# Supervision", https://github.com/apple-aiml-research/ml-flito, weights apple/FLiTo, Apple Machine Learning Research
# Model licence), run by com.cubaix.TDenlive.ai.ObjectGenerator in the pixi environment "infer" of its repository.
#
# The functions of its own demo (demos/flito/fastapi_flito_demo.py, imported as a module, its server not started) do
# every step, so that the result is the one of the demo: background removed (rembg, BRIA RMBG-2.0 by default), the
# object cropped and centred at the size of the generator (518 x 518), LiTo tokens sampled by the generator (1 step for
# flito_1step), its 3D Gaussians decoded (a 3DGS PLY), then its "SDF mesh" (the mesh decoder of the tokenizer, with the
# voxel decoder fine-tuned on mesh occupancy, FlexiCubes, colours of the vertices from the Gaussians) written as a GLB.
#
# Messages on stdout (PythonAI): STATUS <key of AI.*>, STEP done total, DEVICE <device>, PEAK stage bytes, DONE <glb>.
# Resident (ai_serve): the model, its tokenizer and the mesh decoder stay loaded between two objects.
import argparse
import importlib
import os
import shutil
import sys
import time


def out(*aArgs):
	print(*aArgs, flush=True)


def load_demo(aCodeDir):
	"""The demo of FLiTo as a module (its FastAPI application built, not served)"""
	aDemoDir = os.path.join(aCodeDir, "demos", "flito")
	if aDemoDir not in sys.path:
		sys.path.insert(0, aDemoDir)
	# Its relative paths (artifacts/, results/) from the repository
	os.chdir(aCodeDir)
	return importlib.import_module("fastapi_flito_demo")


def to_y_up(aPath, aYawDeg):
	"""The GLB of FLiTo is in the LiTo frame, Z up (sdf_mesh.glb_bytes()), glTF is Y up: a rotation on its node,
	-90 degrees around X, then aYawDeg around Y so that the side seen on the photo faces the front (+Z)"""
	import json as _json, math, struct
	with open(aPath, "rb") as f:
		aB = f.read()
	aMagic, aVer, aLen = struct.unpack_from("<III", aB, 0)
	aJLen, aJType = struct.unpack_from("<II", aB, 12)
	aJ = _json.loads(aB[20:20 + aJLen].decode("utf-8"))
	aRest = aB[20 + aJLen:]
	aH = math.radians(-90) / 2
	aQx = (math.sin(aH), 0.0, 0.0, math.cos(aH))  # x y z w
	aH = math.radians(aYawDeg) / 2
	aQy = (0.0, math.sin(aH), 0.0, math.cos(aH))
	def mul(a, b):
		ax, ay, az, aw = a
		bx, by, bz, bw = b
		return (aw*bx + ax*bw + ay*bz - az*by, aw*by - ax*bz + ay*bw + az*bx, aw*bz + ax*by - ay*bx + az*bw, aw*bw - ax*bx - ay*by - az*bz)
	aQ = mul(aQy, aQx)
	for aN in aJ.get("nodes", []):
		aN["rotation"] = [float(v) for v in aQ]
	aJs = _json.dumps(aJ, separators=(",", ":")).encode("utf-8")
	aJs += b" " * ((4 - len(aJs) % 4) % 4)
	aOut = struct.pack("<II", len(aJs), aJType) + aJs + aRest
	with open(aPath, "wb") as f:
		f.write(struct.pack("<III", aMagic, aVer, 12 + len(aOut)) + aOut)


def main(aArgv):
	aP = argparse.ArgumentParser()
	aP.add_argument("--code-dir", required=True)
	aP.add_argument("--checkpoint", required=True)
	aP.add_argument("--voxel-decoder", required=True)
	aP.add_argument("--device", default="auto")
	aP.add_argument("--rembg-model", default="bria-rmbg")
	aP.add_argument("--input", required=True)
	aP.add_argument("--out", required=True)
	aP.add_argument("--ply", default=None)
	aP.add_argument("--keep-background", action="store_true")
	aArgs = aP.parse_args(aArgv)

	import ai_serve
	import torch

	out("STATUS ObjectLoading")
	demo = ai_serve.cached(("flito demo", aArgs.code_dir), lambda: load_demo(aArgs.code_dir))
	demo.rembg_model_name = aArgs.rembg_model
	if aArgs.device == "cpu":
		aDevice = torch.device("cpu")
	else:
		aDevice = demo._auto_device()
	out("DEVICE " + aDevice.type)
	# On CUDA the background is removed on the CPU (onnxruntime, a thread per core): the model takes most of a card of
	# 12 GB and BRIA RMBG-2.0 asked 0.8 GB more there (out of memory at 11.3 GB). A Mac keeps its Apple GPU
	if aDevice.type == "cuda":
		demo.rembg_device = "cpu"

	def load():
		aT0 = time.time()
		aSlot = demo.load_model_slot(
			model_id="a",
			checkpoint_url=aArgs.checkpoint,
			device=aDevice,
			gs_decoder_backend_arg="auto",
			dino_backend_arg="auto",
			download_dir_root=os.path.abspath(os.path.join("artifacts", "checkpoints")),
			# No torch.compile: its first run takes minutes, the generator samples in 1 to 4 steps
			compile_model=False,
		)
		demo.model_slots.clear()
		demo.model_slots["a"] = aSlot
		demo.setup_sdf_mesh(argparse.Namespace(
			sdf_mesh="auto",
			voxel_decoder_checkpoint_url=aArgs.voxel_decoder,
			sdf_mesh_conv_backend="auto",
			sdf_mesh_flexicubes_device="cpu",  # the same mesh bit for bit, 1 to 1.5 s; on a card of 12 GB the
			# box extraction on CUDA ran out of memory with the generator loaded (a game controller: 11.1 GB)
		))
		print(f"FLiTo loaded in {time.time() - aT0:.1f} s on {aDevice}", file=sys.stderr, flush=True)
		return aSlot

	aSlot = ai_serve.cached(("flito", aArgs.checkpoint, aArgs.voxel_decoder, str(aDevice)), load)
	if demo.sdf["decoder"] is None:
		raise RuntimeError("FLiTo: no mesh decoder for this checkpoint")
	if torch.cuda.is_available():
		torch.cuda.reset_peak_memory_stats()

	# 1) The object of the photo: background removed (a photo with transparency keeps its own), cropped and centred
	out("STATUS ObjectPreparing")
	from PIL import Image
	aT0 = time.time()
	aImg = Image.open(aArgs.input)
	if aImg.mode not in ("RGB", "RGBA"):
		aImg = aImg.convert("RGBA" if "A" in aImg.mode or "transparency" in aImg.info else "RGB")
	aCond = demo.preprocess_image(aImg, remove_bg=not aArgs.keep_background, img_resolution=aSlot.cond_px)["rgba"]
	print(f"FLiTo: image prepared in {time.time() - aT0:.1f} s", file=sys.stderr, flush=True)
	aPrepared = os.path.splitext(aArgs.out)[0] + "_input.png"
	try:
		import numpy as np
		Image.fromarray((aCond.numpy() * 255).astype(np.uint8)).save(aPrepared)
	except Exception:
		aPrepared = None

	# 2) The tokens and their Gaussians (4 steps of the demo: preprocessing done, sampling, decoding, saving)
	out("STATUS ObjectComputing")
	aDone = None
	aStep = 0
	for aU in demo.generate_3d_with_progress(
		slot=aSlot,
		sampling_steps=aSlot.default_sampling_steps,
		cfg_scale=aSlot.default_cfg_scale,
		cond_rgba=aCond,
		compress_spz=False,
		inference_mode=aSlot.default_inference_mode,
		ode_sampling_method=aSlot.default_ode_sampling_method,
	):
		if aU["type"] == "progress" and aU.get("progress") == 100:
			aStep += 1
			out(f"STEP {aStep} 7")
		elif aU["type"] == "error":
			raise RuntimeError(aU["message"])
		elif aU["type"] == "complete":
			aDone = aU
	if aDone is None:
		raise RuntimeError("FLiTo: no result")
	aPly = os.path.join(demo.ASSETS_DIR, aDone["ply_filename"])
	if torch.cuda.is_available():
		out(f"PEAK generation {torch.cuda.max_memory_allocated()}")

	# 3) The SDF mesh of the same tokens, coloured from the Gaussians
	out("STATUS ObjectMeshing")
	aMesh = None
	for aU in demo.decode_sdf_mesh_with_progress(result_id=aDone["result_id"], model_id="a"):
		if aU["type"] == "progress" and aU.get("progress") == 100:
			aStep = min(6, aStep + 1)
			out(f"STEP {aStep} 7")
		elif aU["type"] == "error":
			raise RuntimeError(aU["message"])
		elif aU["type"] == "complete":
			aMesh = aU
	if aMesh is None:
		raise RuntimeError("FLiTo: no mesh")
	if torch.cuda.is_available():
		out(f"PEAK mesh {torch.cuda.max_memory_allocated()}")
	print(f"FLiTo: mesh {aMesh.get('stats')}, {aMesh.get('timings')}", file=sys.stderr, flush=True)

	# The files of the demo moved next to the result (its folders would grow at each object)
	os.makedirs(os.path.dirname(os.path.abspath(aArgs.out)), exist_ok=True)
	shutil.move(os.path.join(demo.ASSETS_DIR, aMesh["glb_filename"]), aArgs.out)
	# Y up, the side of the photo in front (+Z): checked on a profile photo, the object seen as on it
	to_y_up(aArgs.out, -90)
	if aArgs.ply:
		shutil.move(aPly, aArgs.ply)
	else:
		os.remove(aPly)
	shutil.rmtree(demo.RESULTS_DIR, ignore_errors=True)
	os.makedirs(demo.RESULTS_DIR, exist_ok=True)
	demo.sdf["glbs"].clear()
	out("STEP 7 7")
	if aPrepared:
		out("PREPARED " + aPrepared)
	out("DONE " + aArgs.out)
	return 0


if __name__ == "__main__":
	sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
	import ai_serve
	ai_serve.run(main)
