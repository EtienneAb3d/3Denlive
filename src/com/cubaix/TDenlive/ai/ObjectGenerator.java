package com.cubaix.TDenlive.ai;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.Vector;

import com.cubaix.TDenlive.depth.DepthEstimator;
import com.cubaix.TDenlive.depth.DepthModel;
import com.cubaix.TDenlive.depth.Downloader;

/**
 * 3D object (a mesh with the colours of its vertices, GLB) from one photo, by FLiTo of Apple (Chan, Nezakati, Kocabas,
 * Saragadam, Tuzel, Chang, 2026, "FLiTo: Fast High-Fidelity 3D Generation via Image Supervision",
 * https://apple-aiml-research.github.io/ml-flito/): a generator of the tokens of the LiTo tokenizer (surface light
 * field), decoded into 3D Gaussians, then by the mesh decoder of the tokenizer into an SDF mesh (FlexiCubes) coloured
 * from those Gaussians. The GLB is read by model3d.Gltf: the object becomes an object of the 3D modeler
 * (Object3D.ASSET with its meshFile).
 *
 * Its code (repository apple-aiml-research/ml-flito at CODE_COMMIT, with its submodule TRELLIS) needs compiled CUDA
 * extensions and its own pinned environment (pixi.lock): it is not the shared uv environment. At the first use, into
 * ~/3Denlive/Models/FLiTo/: pixi (PIXI_VERSION, its own home and cache there), the code by git, the environment
 * "infer" of the repository (pixi install --frozen: Python 3.11, PyTorch 2.9.1 + CUDA 12.8 on Linux, MLX on a Mac),
 * then the packages its demo imports that its post-install builds (Linux: spz, xformers and open3d as wheels, pytorch3d
 * and kaolin (FlexiCubes) compiled; macOS: spz and pytorch3d) - not flash-attn, gsplat, fused_ssim, torchsparse
 * (training only; flash-attn and gsplat take hours to compile).
 * The CUDA extensions are compiled for the compute capability of the GPU of the machine (TORCH_CUDA_ARCH_LIST written
 * into the pyproject.toml of the copy). The weights (apple/FLiTo pinned by commit: the generator chosen and the
 * tokenizer with its fine-tuned voxel decoder) are downloaded by Java into checkpoints/; DINOv2, the background remover
 * (BRIA RMBG-2.0 by rembg) and the small models of TRELLIS by the script at its first run (cache/).
 *
 * Runs on Linux x64 with an NVIDIA GPU (driver 570 or more: CUDA 12.8) and on macOS 14+ on Apple Silicon (MLX), as its
 * authors support it; not on Windows nor on the CPU.
 * Script: res/ai/flito_object.py (resident: the generator, its tokenizer and the mesh decoder stay loaded), run by
 * "pixi run" in the repository.
 */
public class ObjectGenerator extends PythonAI {
	static final long GB = 1024L*1024*1024;
	static final String DIR = "FLiTo";
	public static final String CODE_REPO = "https://github.com/apple-aiml-research/ml-flito.git";
	public static final String CODE_COMMIT = "8eb704e8fc34c09b86e939cfe105ced95a1cb78c";
	static final String PIXI_VERSION = "0.82.0";
	//pytorch3d 0.7.9 as the post-install of the repository builds it (its demo imports it with plibs)
	static final String PYTORCH3D_COMMIT = "590f1630a5c83e053d7f34af2b2c0b4cb3794282";
	static final String MODEL_REPO = "apple/FLiTo";
	static final String MODEL_COMMIT = "71f2c7acec78052066baf44b5d54f5b305ed76d7";
	//Changed when the installation steps change: installed again
	static final String INSTALL_VERSION = "1";
	//Tokenizer with its voxel decoder fine-tuned on the occupancy of meshes: the cells of the SDF mesh
	static final Object[] TOKENIZER = {"lito_new_ft_voxel.ckpt", 1099264753L};
	//Downloaded by the script at its first run: DINOv2 (1.2 GB), BRIA RMBG-2.0 (about 1 GB), VGG16 (0.55 GB), the
	//sparse structure VAE of TRELLIS (0.25 GB)
	static final long EXTRA_BYTES = 3L*GB;
	//The environment once installed (PyTorch CUDA and its libraries, the code, the extensions built); a Mac: MLX
	static final long ENV_SIZE_CUDA = 18L*GB;
	static final long ENV_SIZE_MAC = 5L*GB;

	/**
	 * A generator of the release: id (AI.ObjectModel<id>), file, size, GPU memory, seconds on the GPU (B200 / M5 Max
	 * of the README, for the order of the models)
	 */
	public static class Model {
		public final String id;
		final String file;
		public final long size;
		public final long gpuMemory;
		public final String tag;

		Model(String aId,String aFile,long aSize,long aGpuMemory) {
			id = aId;
			file = aFile;
			size = aSize;
			gpuMemory = aGpuMemory;
			tag = "object "+aId;
		}

		/** Name shown (AI.ObjectModel<id>) */
		public String key() {
			return "AI.ObjectModel"+id;
		}
	}

	//GPU memory: the peak of the card measured on an RTX 3060 12 GB, 1 step, a game controller (574 000 faces): 10.4 GB
	//1 step, "ours" of the paper (the default of its demo)
	public static final Model ONE_STEP = new Model("1Step", "flito_1step.ckpt", 4061199807L, 11*GB);
	//4 steps, distilled from DMD
	public static final Model FOUR_STEPS = new Model("4Steps", "flito_4step_dmdinit.ckpt", 3609667257L, 11*GB);
	//The flow-matching teacher of LiTo: 25 Heun steps, guidance 3 (the highest quality, about 25 times slower)
	public static final Model TEACHER = new Model("Teacher", "flito_teacher_fm.ckpt", 3609873021L, 11*GB);
	//The default one first
	public static final Model[] MODELS = {ONE_STEP, FOUR_STEPS, TEACHER};

	/** The model of an id ("" or unknown: the advised one) */
	public static Model modelById(String aId) {
		for(Model aM : MODELS) {
			if(aM.id.equalsIgnoreCase(aId)) {
				return aM;
			}
		}
		return MODELS[0];
	}

	static File getRoot(String aTdeDir) {
		return new File(DepthModel.getModelsDir(aTdeDir), DIR);
	}

	static File getCodeDir(String aTdeDir) {
		return new File(getRoot(aTdeDir), "code");
	}

	static File getCheckpointsDir(String aTdeDir) {
		return new File(getRoot(aTdeDir), "checkpoints");
	}

	static File getPixiDir(String aTdeDir) {
		return new File(getRoot(aTdeDir), "pixi");
	}

	static File getPixi(String aTdeDir) {
		return new File(new File(getPixiDir(aTdeDir), "bin"), "pixi");
	}

	static File getMarker(String aTdeDir) {
		return new File(getRoot(aTdeDir), "3Denlive-flito.txt");
	}

	/**
	 * Its authors support Linux x64 with an NVIDIA GPU (CUDA 12.8: driver 570 or more) and macOS 14+ on Apple
	 * Silicon; no CPU path on Linux (its CPU sampling is MLX, Apple only)
	 */
	public static boolean isPlatformSupported() {
		return unsupportedReason() == null;
	}

	/**
	 * Why it can't run here (a language key of AI.*), null when it can
	 */
	public static String unsupportedReason() {
		if(isMac()) {
			if(!isArm64()) {
				return "AI.ObjectNoAppleSilicon";
			}
			try {
				String aV = System.getProperty("os.version", "0");
				int aMajor = Integer.parseInt(aV.split("\\.")[0]);
				return aMajor >= 14 ? null : "AI.ObjectMacOld";
			}
			catch(Throwable t) {
				return null;
			}
		}
		if(isWindows() || !os().contains("linux") || !isX64()) {
			return "AI.ObjectLinuxMacOnly";
		}
		if(!DepthEstimator.useGpuRuntime() || driverMajor() < 570) {
			return "AI.ObjectNeedsNvidia";
		}
		return null;
	}

	/** Major version of the NVIDIA driver (0: none) */
	static int driverMajor() {
		String aOut = DepthEstimator.nvidiaQuery("driver_version");
		if(aOut == null) {
			return 0;
		}
		try {
			return Integer.parseInt(aOut.split("\n")[0].trim().split("\\.")[0]);
		}
		catch(Throwable t) {
			return 0;
		}
	}

	/**
	 * Compute capabilities of the NVIDIA GPUs ("8.6;8.9"), for TORCH_CUDA_ARCH_LIST; null when none is read
	 */
	static String computeCapabilities() {
		String aOut = DepthEstimator.nvidiaQuery("compute_cap");
		if(aOut == null) {
			return null;
		}
		Vector<String> aCaps = new Vector<String>();
		for(String aL : aOut.split("\n")) {
			String aC = aL.trim();
			if(aC.matches("[0-9]+\\.[0-9]+") && !aCaps.contains(aC)) {
				aCaps.add(aC);
			}
		}
		return aCaps.isEmpty() ? null : String.join(";", aCaps);
	}

	/** The code and its environment are installed (with these installation steps) */
	public static boolean isInstalled(String aTdeDir) {
		try {
			File aM = getMarker(aTdeDir);
			return aM.isFile() && new String(Files.readAllBytes(aM.toPath()), StandardCharsets.UTF_8).trim().startsWith(INSTALL_VERSION+" ");
		}
		catch(Throwable t) {
			return false;
		}
	}

	/**
	 * Still to download / install (bytes): the environment, the weights of aModel and of the tokenizer, the models the
	 * script downloads at its first run
	 */
	public static long bytesToDownload(String aTdeDir,Model aModel) {
		long aB = 0;
		if(!isInstalled(aTdeDir)) {
			aB += isMac() ? ENV_SIZE_MAC : ENV_SIZE_CUDA;
		}
		File aC = getCheckpointsDir(aTdeDir);
		aB += PythonAI.bytesToDownload(aC, new Object[][] {{aModel.file, aModel.size}, TOKENIZER});
		if(!new File(getRoot(aTdeDir), "cache").isDirectory()) {
			aB += EXTRA_BYTES;
		}
		return aB;
	}

	/**
	 * Device: null for the GPU, else the reason of the CPU (DepthEstimator.CPU_REASON_*); FLiTo has no CPU path on
	 * Linux: the generation is then refused by the form
	 */
	public static String cpuReason(Model aModel) {
		if("auto".equals(loadedDevice(aModel.tag))) {
			return null;
		}
		if(!hasGpu()) {
			return DepthEstimator.CPU_REASON_NO_GPU;
		}
		if(!isMac()) {
			long aAvail = availableGpuMemory();
			if(aAvail >= 0 && aAvail < aModel.gpuMemory) {
				return DepthEstimator.CPU_REASON_GPU_MEMORY;
			}
		}
		return null;
	}

	//Device used by the script (DEVICE message): cuda or mps
	public volatile String device = null;
	//The photo as the generator saw it (background removed, object cropped and centred), from the PREPARED message
	public volatile String prepared = null;

	final Model model;

	public ObjectGenerator(String aTdeDir,Model aModel,Progress aProgress) {
		super(aTdeDir, aProgress);
		model = aModel;
	}

	@Override
	String stepKey() {
		return "AI.ObjectComputing";
	}

	@Override
	boolean handleLine(String aL) {
		if(aL.startsWith("DEVICE ")) {
			device = aL.substring(7).trim();
			System.out.println("AI 3D object device: "+device);
			return true;
		}
		if(aL.startsWith("PREPARED ")) {
			prepared = aL.substring(9).trim();
			return true;
		}
		return false;
	}

	/**
	 * Install what is missing, then make the 3D object of the photo aInput into the GLB aOut (aPly: its 3D Gaussians
	 * too, else null; aKeepBackground: the whole photo is the object)
	 * @return false if canceled
	 */
	public boolean generate(File aInput,File aOut,File aPly,boolean aKeepBackground) throws Exception {
		String aWhy = unsupportedReason();
		if(aWhy != null) {
			throw new GenerationException(aWhy);
		}
		if(!install() || !downloadModel() || canceled()) {
			return false;
		}
		if(!isLoaded(model.tag)) {
			beforeLoad(model.tag);
		}
		File aRoot = getRoot(tdeDir);
		File aScript = copyScript("flito_object.py", aRoot);
		Vector<String> aCmd = pythonCommand(aScript);
		aCmd.add("--code-dir"); aCmd.add(getCodeDir(tdeDir).getAbsolutePath());
		aCmd.add("--checkpoint"); aCmd.add(new File(getCheckpointsDir(tdeDir), model.file).getAbsolutePath());
		aCmd.add("--voxel-decoder"); aCmd.add(new File(getCheckpointsDir(tdeDir), (String)TOKENIZER[0]).getAbsolutePath());
		aCmd.add("--device"); aCmd.add("auto");
		Vector<String> aReq = new Vector<String>();
		aReq.add("--input"); aReq.add(aInput.getAbsolutePath());
		aReq.add("--out"); aReq.add(aOut.getAbsolutePath());
		if(aPly != null) {
			aReq.add("--ply"); aReq.add(aPly.getAbsolutePath());
		}
		if(aKeepBackground) {
			aReq.add("--keep-background");
		}
		//No smart filling meanwhile: its inpainter would unload the model (one model kept loaded)
		com.cubaix.TDenlive.model3d.SmartFill.held = true;
		String aDone;
		try {
			aDone = runResident(model.tag, model.gpuMemory, aCmd, aReq);
		}
		finally {
			com.cubaix.TDenlive.model3d.SmartFill.held = false;
		}
		if(aDone == null || canceled()) {
			aOut.delete();
			if(aPly != null) {
				aPly.delete();
			}
			return false;
		}
		if(!aOut.isFile()) {
			throw new Exception("No 3D object produced (see log/3De.log)");
		}
		return true;
	}

	/**
	 * The script by "pixi run" in the environment "infer" of the repository (its activation: CUDA, libraries)
	 */
	@Override
	Vector<String> pythonCommand(File aScript) {
		Vector<String> aCmd = new Vector<String>();
		aCmd.add(getPixi(tdeDir).getAbsolutePath());
		aCmd.add("run");
		aCmd.add("--frozen");
		aCmd.add("--manifest-path");
		aCmd.add(new File(getCodeDir(tdeDir), "pyproject.toml").getAbsolutePath());
		aCmd.add("-e");
		aCmd.add("infer");
		aCmd.add("python");
		aCmd.add("-u");
		aCmd.add(aScript.getAbsolutePath());
		return aCmd;
	}

	/**
	 * Online (the script downloads DINOv2, the background remover and the small models of TRELLIS at its first run),
	 * every cache in Models/FLiTo/cache
	 */
	@Override
	ProcessBuilder scriptProcess(Vector<String> aCmd) {
		ProcessBuilder aPB = super.scriptProcess(aCmd);
		Map<String,String> aEnv = aPB.environment();
		aEnv.remove("HF_HUB_OFFLINE");
		pixiEnv(aEnv);
		File aCache = new File(getRoot(tdeDir), "cache");
		aEnv.put("HF_HOME", new File(aCache, "hf").getAbsolutePath());
		aEnv.put("TORCH_HOME", new File(aCache, "torch").getAbsolutePath());
		aEnv.put("U2NET_HOME", new File(aCache, "u2net").getAbsolutePath());
		aEnv.put("LITO_CACHE_DIR", new File(aCache, "lito").getAbsolutePath());
		aEnv.put("XDG_CACHE_HOME", aCache.getAbsolutePath());
		//The sparse attention of TRELLIS (its mesh decoder) by xformers: its default, flash-attn, takes hours to build
		if(!isMac()) {
			aEnv.put("ATTN_BACKEND", "xformers");
		}
		aPB.directory(getCodeDir(tdeDir));
		return aPB;
	}

	/** pixi in its own folder: its home, cache, no update check */
	void pixiEnv(Map<String,String> aEnv) {
		File aPixiDir = getPixiDir(tdeDir);
		aEnv.put("PIXI_HOME", aPixiDir.getAbsolutePath());
		aEnv.put("PIXI_CACHE_DIR", new File(aPixiDir, "cache").getAbsolutePath());
		aEnv.put("PIXI_NO_UPDATE_CHECK", "1");
		aEnv.put("PIP_CACHE_DIR", new File(aPixiDir, "pip-cache").getAbsolutePath());
		//Not those of a Python environment of the user
		aEnv.remove("PYTHONPATH");
		aEnv.remove("PYTHONHOME");
		aEnv.remove("CONDA_PREFIX");
		aEnv.remove("VIRTUAL_ENV");
	}

	/**
	 * Weights of the generator and of the tokenizer (resumed file by file)
	 * @return false if canceled
	 */
	boolean downloadModel() throws Exception {
		Vector<String[]> aFiles = new Vector<String[]>();
		String aBase = HF+MODEL_REPO+"/resolve/"+MODEL_COMMIT+"/";
		aFiles.add(new String[] {aBase+model.file, model.file, ""+model.size});
		aFiles.add(new String[] {aBase+TOKENIZER[0], (String)TOKENIZER[0], ""+TOKENIZER[1]});
		return downloadFiles(getCheckpointsDir(tdeDir), aFiles, "AI.DownloadingObjectModel");
	}

	/**
	 * pixi, the code, the environment and the packages built (see the class)
	 * @return false if canceled
	 */
	synchronized boolean install() throws Exception {
		if(isInstalled(tdeDir)) {
			return true;
		}
		File aRoot = getRoot(tdeDir);
		aRoot.mkdirs();
		if(!installPixi() || canceled()) {
			return false;
		}
		//The code, by git (the submodule TRELLIS, with its own submodule FlexiCubes)
		File aCode = getCodeDir(tdeDir);
		if(!new File(aCode, ".git").isDirectory() || !new File(aCode, "third_party/TRELLIS/trellis/representations/mesh/flexicubes/flexicubes.py").isFile()) {
			if(!hasGit()) {
				throw new GenerationException("AI.ObjectNoGit");
			}
			deleteTree(aCode);
			if(!step("AI.ObjectInstallingCode", aRoot, null, "git", "clone", "--no-checkout", CODE_REPO, aCode.getAbsolutePath())
					|| !step("AI.ObjectInstallingCode", aCode, null, "git", "checkout", "-q", CODE_COMMIT)
					|| !step("AI.ObjectInstallingCode", aCode, null, "git", "submodule", "update", "--init", "--recursive", "--depth", "1", "third_party/TRELLIS")) {
				return false;
			}
		}
		//The CUDA extensions built for the GPUs of this machine
		if(!isMac()) {
			String aCaps = computeCapabilities();
			if(aCaps != null) {
				File aPy = new File(aCode, "pyproject.toml");
				String aT = new String(Files.readAllBytes(aPy.toPath()), StandardCharsets.UTF_8);
				aT = aT.replaceAll("(?m)^TORCH_CUDA_ARCH_LIST = .*$", "TORCH_CUDA_ARCH_LIST = \""+aCaps+"\"");
				Files.write(aPy.toPath(), aT.getBytes(StandardCharsets.UTF_8));
			}
		}
		String aPixi = getPixi(tdeDir).getAbsolutePath();
		String aManifest = new File(aCode, "pyproject.toml").getAbsolutePath();
		if(!step("AI.ObjectInstallingEnv", aCode, new File(aCode, ".pixi"), aPixi, "install", "--manifest-path", aManifest, "-e", "infer", "--frozen")) {
			return false;
		}
		String[][] aSteps = isMac()
				? new String[][] {{"bash", "env/scripts/setup_spz.sh"}, {"pixi", "setup_pytorch3d"}}
				: new String[][] {{"bash", "env/scripts/setup_spz.sh"}
					, {"pip", "install", "xformers==v0.0.33.post2", "--no-build-isolation"}
					, {"pip", "install", "open3d==0.20.0", "--no-build-isolation"}
					//Compiled (CUDA): its parallel jobs as their scripts choose them (memory, cores)
					, {"bash", "-c", "export MAX_JOBS=${MAX_JOBS:-$(bash env/scripts/max_jobs.sh)}; pip install \"git+https://github.com/facebookresearch/pytorch3d.git@"+PYTORCH3D_COMMIT+"\" --no-build-isolation"}
					, {"bash", "env/scripts/setup_trellis.sh"}};
		for(String[] aS : aSteps) {
			Vector<String> aC = new Vector<String>();
			aC.add(aPixi); aC.add("run"); aC.add("--frozen"); aC.add("--manifest-path"); aC.add(aManifest); aC.add("-e"); aC.add("infer");
			for(String aA : aS) {
				if(!"pixi".equals(aA)) {
					aC.add(aA);
				}
			}
			if(!step("AI.ObjectBuilding", aCode, new File(aCode, ".pixi"), aC.toArray(new String[0]))) {
				return false;
			}
		}
		//The caches of the installation (several GB of packages) are no longer needed
		deleteTree(new File(getPixiDir(tdeDir), "cache"));
		deleteTree(new File(getPixiDir(tdeDir), "pip-cache"));
		Files.write(getMarker(tdeDir).toPath(), (INSTALL_VERSION+" "+CODE_COMMIT+"\n").getBytes(StandardCharsets.UTF_8));
		System.out.println("AI: FLiTo installed in "+aRoot);
		return true;
	}

	static boolean hasGit() {
		try {
			Process aP = new ProcessBuilder("git", "--version").redirectErrorStream(true).start();
			aP.getInputStream().readAllBytes();
			return aP.waitFor() == 0;
		}
		catch(Throwable t) {
			return false;
		}
	}

	/**
	 * One installation command in aDir: its last line, the time elapsed and the size of aSized shown
	 * @return false if canceled
	 */
	boolean step(String aKey,File aDir,File aSized,String... aCmd) throws Exception {
		ProcessBuilder aPB = new ProcessBuilder(aCmd);
		aPB.directory(aDir);
		aPB.redirectErrorStream(true);
		pixiEnv(aPB.environment());
		System.out.println("AI: "+String.join(" ", aCmd));
		final long aStart = System.currentTimeMillis();
		final String[] aLast = {null};
		final long aBase = aSized == null ? 0 : dirSize(aSized);
		final boolean[] aEnded = {false};
		Thread aTick = new Thread(() -> {
			long aSize = 0;
			long aMeasured = 0;
			while(!aEnded[0]) {
				long aNow = System.currentTimeMillis();
				if(aSized != null && aNow-aMeasured >= 5000) {
					aSize = Math.max(0, dirSize(aSized)-aBase);
					aMeasured = aNow;
				}
				status(aKey, installDetail(aLast[0], aNow-aStart, aSize), 0, 0);
				try {
					Thread.sleep(1000);
				}
				catch(InterruptedException e) {
					return;
				}
			}
		}, "FLiTo install progress");
		aTick.setDaemon(true);
		aTick.start();
		int aCode;
		try {
			aCode = runProcess(aPB, aL -> {
				System.out.println("[FLiTo install] "+aL);
				String aT = aL.trim();
				if(!aT.isEmpty()) {
					aLast[0] = aT.length() > 80 ? aT.substring(0, 80)+"..." : aT;
				}
			});
		}
		finally {
			aEnded[0] = true;
			aTick.interrupt();
		}
		if(canceled()) {
			return false;
		}
		if(aCode != 0) {
			throw new Exception("FLiTo installation failed: "+String.join(" ", aCmd)+" (see log/3De.log)");
		}
		return true;
	}

	/**
	 * pixi (one executable) into Models/FLiTo/pixi/bin
	 * @return false if canceled
	 */
	boolean installPixi() throws Exception {
		File aExe = getPixi(tdeDir);
		if(aExe.isFile()) {
			return true;
		}
		String aName = "pixi-"+(isMac() ? "aarch64-apple-darwin" : "x86_64-unknown-linux-musl")+".tar.gz";
		File aDir = aExe.getParentFile();
		aDir.mkdirs();
		File aArchive = new File(getPixiDir(tdeDir), aName);
		boolean aOk = Downloader.download("https://github.com/prefix-dev/pixi/releases/download/v"+PIXI_VERSION+"/"+aName, aArchive, 0, new Downloader.Progress() {
			@Override
			public void downloaded(long aDone, long aTotal) {
				status("AI.ObjectDownloadingPixi", null, aDone, aTotal);
			}
			@Override
			public boolean isCanceled() {
				return canceled();
			}
		});
		if(!aOk) {
			return false;
		}
		Process aP = new ProcessBuilder("tar", "-xzf", aArchive.getAbsolutePath(), "-C", aDir.getAbsolutePath())
				.redirectErrorStream(true).start();
		System.out.println(new String(aP.getInputStream().readAllBytes()));
		if(aP.waitFor() != 0 || !aExe.isFile()) {
			throw new Exception("pixi: unpacking failed");
		}
		aExe.setExecutable(true);
		aArchive.delete();
		return true;
	}
}
