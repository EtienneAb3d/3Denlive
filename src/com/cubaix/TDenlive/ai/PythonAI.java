package com.cubaix.TDenlive.ai;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Vector;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.cubaix.TDenlive.depth.DepthEstimator;
import com.cubaix.TDenlive.depth.DepthModel;
import com.cubaix.TDenlive.depth.Downloader;

/**
 * Base of the generators run by a Python script of res/ai/ (WanGenerator, SoundGenerator).
 * They share one Python environment in ~/3Denlive/Models/Python/: at the first use, uv (Astral) is downloaded,
 * it installs a Python 3.12 and PyTorch (CUDA build when there is an NVIDIA GPU) with diffusers and transformers.
 * The scripts write their messages on stdout, one per line:
 * STATUS key (AI.* language key), STEP done total, PEAK stage bytes, DONE path, ERROR code;
 * the other lines go to handleLine() of the subclass, else to the log.
 * Model kept loaded: one model of the application at a time (Resident: a resident script, ScriptServer, or the
 * LLM of the prompts, PromptExtender) stays in memory after its use, and is unloaded only when another model has
 * to be loaded (beforeLoad(): another resident script, Wan, the depth maps).
 */
public abstract class PythonAI {
	static final String HF = "https://huggingface.co/";
	//Python environment: uv release, Python version, packages
	static final String UV_VERSION = "0.13.7";
	static final String PYTHON_VERSION = "3.12";
	//Changed when the packages change: the environment is installed again
	static final String ENV_VERSION = "1";
	static final String[] PACKAGES = {"torch", "diffusers>=0.35.0", "transformers", "accelerate", "gguf"
			, "sentencepiece", "protobuf", "ftfy", "pillow", "numpy"};
	//Size of the Python environment once installed (PyTorch CUDA with its libraries, else without), for the user
	static final long ENV_SIZE_CUDA = 6L*1024*1024*1024;
	static final long ENV_SIZE = 1536L*1024*1024;

	/**
	 * A Python environment of Models/Python/: its folder, version (changed when the packages change: installed
	 * again) and packages. SHARED is that of most generators; a model whose code needs other versions of the
	 * packages has its own (SoundGenerator.Model.env).
	 */
	public static class Env {
		final String name;
		final String version;
		final String[] packages;
		//Added on an NVIDIA GPU
		final String[] cudaPackages;
		//It holds PyTorch (its build, CUDA or CPU, checked by isEnvInstalled()); false: a light environment (LLAMA_ENV)
		final boolean torch;

		Env(String aName,String aVersion,String[] aPackages,String[] aCudaPackages) {
			this(aName, aVersion, aPackages, aCudaPackages, true);
		}

		Env(String aName,String aVersion,String[] aPackages,String[] aCudaPackages,boolean aTorch) {
			name = aName;
			version = aVersion;
			packages = aPackages;
			cudaPackages = aCudaPackages;
			torch = aTorch;
		}
	}

	//Name of the first use (Wan), kept: the environment is shared by the generators. bitsandbytes: 8 bits text
	//encoder of Wan on the NVIDIA GPU
	public static final Env SHARED = new Env("wan-env", ENV_VERSION, PACKAGES, new String[] {"bitsandbytes"});
	//The AI assistant served by llama.cpp (Assistant, LlamaCpp): its script only drives llama-server (the standard
	//library of Python, Pillow for the captures): Python and Pillow, about 60 MB
	public static final Env LLAMA_ENV = new Env("assistant-env", "1", new String[] {"pillow"}, new String[0], false);
	static final long LLAMA_ENV_SIZE = 64L*1024*1024;

	public interface Progress {
		/** Step (AI.* language key), with a detail (may be null) and a progress aDone/aTotal (aTotal <= 0: none) */
		void status(String aKey,String aDetail,long aDone,long aTotal);
		/** New preview: latent frames side by side in a PNG */
		default void preview(String aPng,int aFrames) {
		}
		boolean isCanceled();
	}

	/**
	 * Error reported by the script: OOM (GPU memory), NOGPU, or a message
	 */
	public static class GenerationException extends Exception {
		private static final long serialVersionUID = 1L;
		public final String code;
		GenerationException(String aCode) {
			super(aCode);
			code = aCode;
		}
	}

	/**
	 * A model kept loaded after its use (see beforeLoad())
	 */
	public interface Resident {
		/** What is loaded (command of the script...) */
		String residentKey();
		/** Which model it is ("sound <id>", "color <id>", "llm") */
		String residentTag();
		/** Its device argument: "auto" (the GPU when there is one) or "cpu" */
		String residentDevice();
		/** Still running */
		boolean residentAlive();
		/** Memory it takes on its device (bytes, estimate of the model) */
		long residentMemory();
		/** Stop it and give its memory back (returns once done) */
		void unload();
	}

	static final Object SLOT = new Object();
	static Resident resident = null;

	static Resident resident() {
		synchronized(SLOT) {
			return resident;
		}
	}

	//Model kept loaded alongside the others (the SAM model while the mask / eraser editor is open: its session
	//keeps the frames tracked; the filling models loaded meanwhile no longer unload it), by its tag prefix
	static String companionTag = null;
	static Resident companion = null;
	//Who asked for it (keepAlongside()): an editor closed late (its work ending in the background) does not end the
	//keeping asked by the editor opened since
	static Object companionOwner = null;

	/**
	 * The model whose tag starts with aTagPrefix stays loaded when another one is loaded (until stopKeeping() with
	 * the owner returned)
	 */
	public static Object keepAlongside(String aTagPrefix) {
		Object aOwner = new Object();
		synchronized(SLOT) {
			companionTag = aTagPrefix;
			companionOwner = aOwner;
		}
		return aOwner;
	}

	/**
	 * End of keepAlongside(): the model kept alongside becomes the model kept loaded if there is none, else it is
	 * unloaded
	 */
	public static void stopKeeping(Object aOwner) {
		Resident aC;
		synchronized(SLOT) {
			if(aOwner != companionOwner) {
				//Asked again since by another one: kept
				return;
			}
			companionOwner = null;
			companionTag = null;
			aC = companion;
			companion = null;
			if(aC == null) {
				return;
			}
			if(resident == null && aC.residentAlive()) {
				resident = aC;
				return;
			}
		}
		System.out.println("AI: model kept alongside unloaded ("+aC.residentKey()+")");
		aC.unload();
	}

	/**
	 * The model kept alongside (keepAlongside()), null if none
	 */
	static Resident companion() {
		synchronized(SLOT) {
			return companion;
		}
	}

	static boolean isCompanion(Resident aR) {
		return aR != null && companionTag != null && aR.residentTag() != null && aR.residentTag().startsWith(companionTag);
	}

	/**
	 * Device argument ("auto" or "cpu") of the model aTag if it is the one kept loaded, else null. A model
	 * already loaded stays on its device, and its own memory is not counted as missing (memory warnings).
	 */
	public static String loadedDevice(String aTag) {
		Resident aR = resident();
		if(aR == null || !aTag.equals(aR.residentTag()) || !aR.residentAlive()) {
			return null;
		}
		return aR.residentDevice();
	}

	public static boolean isLoaded(String aTag) {
		return loadedDevice(aTag) != null;
	}

	/**
	 * GPU memory available for the next model (bytes, -1 if no GPU / unknown): the free memory
	 * (DepthEstimator.bestGpu(): NVIDIA, or free + reclaimable on Apple Silicon) plus the memory of the model kept
	 * loaded on the GPU, which is either the model asked (already in place) or another one (unloaded before);
	 * at most 3/4 of the RAM on Apple Silicon (unified memory)
	 */
	public static long availableGpuMemory() {
		long[] aBest = DepthEstimator.bestGpu();
		if(aBest == null || aBest[1] < 0) {
			return -1;
		}
		long aAvail = aBest[1];
		Resident aR = resident();
		if(aR != null && aR.residentAlive() && "auto".equals(aR.residentDevice()) && hasGpu()) {
			aAvail += aR.residentMemory();
		}
		if(isMac()) {
			try {
				long aRam = ((com.sun.management.OperatingSystemMXBean)java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize();
				if(aRam > 0) {
					aAvail = Math.min(aAvail, aRam*3/4);
				}
			}
			catch(Throwable t) {
			}
		}
		return aAvail;
	}

	/**
	 * The model aKey is going to be loaded: the model kept loaded is unloaded first if it is another one
	 */
	public static void beforeLoad(String aKey) {
		Resident aR;
		Resident aOldC = null;
		synchronized(SLOT) {
			aR = resident;
			if(aR == null || aR.residentKey().equals(aKey)) {
				return;
			}
			resident = null;
			if(isCompanion(aR)) {
				//Kept loaded alongside (a previous companion replaced: unloaded)
				if(companion != null && companion != aR) {
					aOldC = companion;
				}
				companion = aR;
				aR = null;
			}
		}
		if(aOldC != null) {
			aOldC.unload();
		}
		if(aR == null) {
			System.out.println("AI: model kept loaded alongside ("+companion().residentKey()+") to load "+aKey);
			return;
		}
		System.out.println("AI: model unloaded ("+aR.residentKey()+") to load "+aKey);
		aR.unload();
	}

	/**
	 * aR is the model kept loaded now (another one is unloaded first)
	 */
	public static void setResident(Resident aR) {
		beforeLoad(aR.residentKey());
		synchronized(SLOT) {
			resident = aR;
		}
		System.out.println("AI: model kept loaded ("+aR.residentKey()+")");
	}

	/**
	 * aR is no longer loaded (stopped, or ended by itself)
	 */
	public static void residentGone(Resident aR) {
		synchronized(SLOT) {
			if(resident == aR) {
				resident = null;
			}
			if(companion == aR) {
				companion = null;
			}
		}
	}

	interface LineHandler {
		void line(String aL) throws Exception;
	}

	String tdeDir;
	Progress progress;
	volatile Process process = null;
	//Peaks of GPU memory measured by the script (log)
	public String peaks = "";

	PythonAI(String aTdeDir,Progress aProgress) {
		tdeDir = aTdeDir;
		progress = aProgress;
	}

	static String os() {
		return System.getProperty("os.name").toLowerCase();
	}

	static boolean isMac() {
		return os().contains("mac");
	}

	static boolean isArm64() {
		String aArch = System.getProperty("os.arch").toLowerCase();
		return aArch.equals("aarch64") || aArch.equals("arm64");
	}

	static boolean isX64() {
		String aArch = System.getProperty("os.arch").toLowerCase();
		return aArch.equals("amd64") || aArch.equals("x86_64");
	}

	static boolean isWindows() {
		return os().contains("windows");
	}

	/**
	 * A usable GPU for PyTorch: NVIDIA (nvidia-smi found) on Windows / Linux x64, or Apple Silicon
	 */
	public static boolean hasGpu() {
		if(isMac()) {
			return isArm64();
		}
		return DepthEstimator.useGpuRuntime();
	}

	/**
	 * uv and recent PyTorch builds exist: Windows x64, Linux x64 / arm64, macOS Apple Silicon
	 * (no PyTorch for recent Python on Intel Macs)
	 */
	public static boolean hasPython() {
		if(isMac()) {
			return isArm64();
		}
		if(isWindows()) {
			return isX64();
		}
		return os().contains("linux") && (isX64() || isArm64());
	}

	static File getPythonDir(String aTdeDir) {
		return new File(DepthModel.getModelsDir(aTdeDir), "Python");
	}

	static File getEnvDir(String aTdeDir,Env aEnv) {
		return new File(getPythonDir(aTdeDir), aEnv.name);
	}

	static File getEnvMarker(String aTdeDir,Env aEnv) {
		return new File(getEnvDir(aTdeDir, aEnv), "3Denlive-env.txt");
	}

	static File getEnvPython(String aTdeDir,Env aEnv) {
		File aDir = getEnvDir(aTdeDir, aEnv);
		return isWindows() ? new File(aDir, "Scripts\\python.exe") : new File(new File(aDir, "bin"), "python");
	}

	/**
	 * Marker: version, then the PyTorch build installed ("cuda" / "cpu", probed when missing: older markers),
	 * then "driver" if the NVIDIA driver answered at the installation. A CPU PyTorch installed while the
	 * NVIDIA driver did not answer (driver broken by a kernel update...) is installed again once it answers:
	 * --torch-backend=auto only sees the GPU through the driver.
	 */
	public static boolean isEnvInstalled(String aTdeDir,Env aEnv) {
		try {
			File aM = getEnvMarker(aTdeDir, aEnv);
			if(!aM.isFile() || !getEnvPython(aTdeDir, aEnv).isFile()) {
				return false;
			}
			String[] aL = new String(Files.readAllBytes(aM.toPath()), StandardCharsets.UTF_8).trim().split("\\R");
			if(!aEnv.version.equals(aL[0].trim())) {
				return false;
			}
			if(!aEnv.torch || !DepthEstimator.useGpuRuntime()) {
				return true;
			}
			String aBackend = aL.length > 1 ? aL[1].trim() : null;
			if("cuda".equals(aBackend) || (aL.length > 2 && "driver".equals(aL[2].trim()))) {
				return true;
			}
			if(DepthEstimator.bestGpu() == null) {
				//Driver still not answering: nothing better to install
				return true;
			}
			if(aBackend == null) {
				aBackend = torchBackend(aTdeDir, aEnv);
				if(aBackend == null) {
					return true;
				}
				Files.write(aM.toPath(), (aEnv.version+"\n"+aBackend+"\n").getBytes(StandardCharsets.UTF_8));
				if("cuda".equals(aBackend)) {
					return true;
				}
			}
			System.err.println("AI: environment "+aEnv.name+" has a CPU PyTorch and the NVIDIA driver now answers: installed again");
			return false;
		}
		catch(Throwable t) {
			return false;
		}
	}

	/**
	 * "cuda" or "cpu" for the PyTorch of an environment, null if it can't be told
	 */
	static String torchBackend(String aTdeDir,Env aEnv) {
		try {
			Process aP = new ProcessBuilder(getEnvPython(aTdeDir, aEnv).getAbsolutePath(), "-I", "-c"
					, "import torch;print('TORCH', 'cuda' if torch.version.cuda else 'cpu')").redirectErrorStream(true).start();
			String aOut = new String(aP.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			if(!aP.waitFor(120, java.util.concurrent.TimeUnit.SECONDS)) {
				aP.destroyForcibly();
				return null;
			}
			for(String aL : aOut.split("\\R")) {
				if(aL.startsWith("TORCH ")) {
					return aL.substring(6).trim();
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return null;
	}

	/**
	 * Disk size of the Python environment to install (0 if installed)
	 */
	public static long envBytesToInstall(String aTdeDir,Env aEnv) {
		if(isEnvInstalled(aTdeDir, aEnv)) {
			return 0;
		}
		if(!aEnv.torch) {
			return LLAMA_ENV_SIZE;
		}
		return DepthEstimator.useGpuRuntime() ? ENV_SIZE_CUDA : ENV_SIZE;
	}

	public static long envBytesToInstall(String aTdeDir) {
		return envBytesToInstall(aTdeDir, SHARED);
	}

	/**
	 * Environment of this generator (SHARED by default)
	 */
	Env env() {
		return SHARED;
	}

	static boolean isComplete(File aF,long aSize) {
		return aF.isFile() && (aSize <= 0 || aF.length() == aSize);
	}

	/**
	 * Bytes still to download among aFiles (path relative to aDir, size; 0: any) in aDir
	 */
	static long bytesToDownload(File aDir,Object[][] aFiles) {
		long aBytes = 0;
		for(Object[] aF : aFiles) {
			long aSize = (Long)aF[1];
			if(!isComplete(new File(aDir, ((String)aF[0]).replace('/', File.separatorChar)), aSize)) {
				aBytes += aSize;
			}
		}
		return aBytes;
	}

	boolean canceled() {
		return progress != null && progress.isCanceled();
	}

	void status(String aKey,String aDetail,long aDone,long aTotal) {
		if(progress != null) {
			progress.status(aKey, aDetail, aDone, aTotal);
		}
	}

	/**
	 * Copy the script aName of res/ai/ into aDir (at each run: the version of this release)
	 */
	static File copyScript(String aName,File aDir) throws Exception {
		aDir.mkdirs();
		File aScript = new File(aDir, aName);
		try(InputStream aIS = PythonAI.class.getResourceAsStream("/com/cubaix/TDenlive/res/ai/"+aName)) {
			Files.copy(aIS, aScript.toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
		//Resident mode of the scripts, imported by them
		try(InputStream aIS = PythonAI.class.getResourceAsStream("/com/cubaix/TDenlive/res/ai/ai_serve.py")) {
			Files.copy(aIS, new File(aDir, "ai_serve.py").toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
		return aScript;
	}

	/**
	 * Command starting a script with the Python of the environment
	 */
	Vector<String> pythonCommand(File aScript) {
		Vector<String> aCmd = new Vector<String>();
		aCmd.add(getEnvPython(tdeDir, env()).getAbsolutePath());
		aCmd.add("-u");
		aCmd.add("-s");
		aCmd.add(aScript.getAbsolutePath());
		return aCmd;
	}

	/**
	 * Key of the STEP messages (AI.* language key)
	 */
	abstract String stepKey();

	/**
	 * Message of the script not handled by runScript()
	 * @return false to log it
	 */
	boolean handleLine(String aL) {
		return false;
	}

	/**
	 * Run a script with the common protocol (offline, on the NVIDIA GPU with the most free memory)
	 * @return the path of the DONE message, null if canceled
	 */
	String runScript(Vector<String> aCmd) throws Exception {
		//Its own models: the model kept loaded is unloaded first
		beforeLoad(String.join(" ", aCmd));
		ProcessBuilder aPB = scriptProcess(aCmd);
		String[] aResult = {null, null};
		runProcess(aPB, aL -> {
			if(aL.startsWith("DONE ")) {
				aResult[0] = aL.substring(5).trim();
			}
			else if(aL.startsWith("ERROR ")) {
				aResult[1] = aL.substring(6).trim();
			}
			else {
				commonLine(aL);
			}
		});
		if(canceled()) {
			return null;
		}
		if(aResult[1] != null) {
			throw new GenerationException(aResult[1]);
		}
		if(aResult[0] == null) {
			throw new Exception("Nothing produced (see log/3De.log)");
		}
		return aResult[0];
	}

	/**
	 * Run a script in resident mode (ScriptServer): aCmd its command with the arguments of the model (started
	 * only if it is not the model kept loaded), aRequest the arguments of this generation
	 * @return the path of the DONE message, null if canceled
	 */
	String runResident(String aTag,long aMemory,Vector<String> aCmd,Vector<String> aRequest) throws Exception {
		ScriptServer aS = ScriptServer.obtain(this, aTag, aMemory, aCmd);
		if(canceled()) {
			return null;
		}
		return aS.request(this, aRequest);
	}

	/**
	 * Process of a script: offline, on the NVIDIA GPU with the most free memory
	 */
	ProcessBuilder scriptProcess(Vector<String> aCmd) {
		ProcessBuilder aPB = new ProcessBuilder(aCmd);
		Map<String,String> aEnv = aPB.environment();
		long[] aBest = DepthEstimator.bestGpu();
		if(DepthEstimator.useGpuRuntime() && aBest != null) {
			aEnv.put("CUDA_DEVICE_ORDER", "PCI_BUS_ID");
			aEnv.put("CUDA_VISIBLE_DEVICES", ""+aBest[0]);
		}
		aEnv.put("HF_HOME", new File(getPythonDir(tdeDir), "hf").getAbsolutePath());
		aEnv.put("HF_HUB_OFFLINE", "1");
		//No kernels of the Hugging Face hub: transformers loads them by default when the package "kernels" is in the
		//environment, and asks the hub for them; offline, the loading of the models failed ("Version 2 of
		//kernels-community/activation is not available in the local cache")
		aEnv.put("USE_HUB_KERNELS", "0");
		aEnv.put("PYTHONIOENCODING", "utf-8");
		//Apple Silicon: operations missing on MPS run on the CPU
		aEnv.put("PYTORCH_ENABLE_MPS_FALLBACK", "1");
		System.out.println("AI: "+String.join(" ", aCmd));
		return aPB;
	}

	/**
	 * STATUS, STEP, PEAK and the other lines (handleLine(), else the log)
	 */
	void commonLine(String aL) {
		if(aL.startsWith("STATUS ")) {
			status("AI."+aL.substring(7).trim(), null, 0, 0);
		}
		else if(aL.startsWith("STEP ")) {
			String[] aS = aL.split(" ");
			status(stepKey(), null, Long.parseLong(aS[1]), Long.parseLong(aS[2]));
		}
		else if(aL.startsWith("PEAK ")) {
			String[] aS = aL.split(" ");
			String aPeak = aS[1]+" "+DepthModel.gb(Long.parseLong(aS[2]))+" GB";
			peaks += (peaks.isEmpty() ? "" : ", ")+aPeak;
			System.out.println("AI GPU memory peak: "+aPeak);
		}
		else if(!handleLine(aL)) {
			System.out.println("AI: "+aL);
		}
	}

	/**
	 * Run a process: stdout lines to aHandler, stderr to the log; killed when canceled
	 * @return the exit code
	 */
	int runProcess(ProcessBuilder aPB,LineHandler aHandler) throws Exception {
		Process aP = process = aPB.start();
		//The application quits: the script (and its models in memory) stops too
		Thread aHook = new Thread(() -> kill(aP));
		Runtime.getRuntime().addShutdownHook(aHook);
		try {
			return runProcess(aP, aHandler);
		}
		finally {
			try {
				Runtime.getRuntime().removeShutdownHook(aHook);
			}
			catch(Throwable t) {
				//Already quitting
			}
		}
	}

	int runProcess(Process aP,LineHandler aHandler) throws Exception {
		Thread aErr = new Thread(() -> {
			try(BufferedReader aR = new BufferedReader(new InputStreamReader(aP.getErrorStream(), StandardCharsets.UTF_8))) {
				String aL;
				while((aL = aR.readLine()) != null) {
					System.err.println("[AI] "+aL);
				}
			}
			catch(Throwable t) {
			}
		});
		aErr.setDaemon(true);
		aErr.start();
		Thread aWatch = new Thread(() -> {
			while(aP.isAlive()) {
				if(canceled()) {
					kill(aP);
					return;
				}
				try {
					Thread.sleep(300);
				}
				catch(InterruptedException e) {
					return;
				}
			}
		});
		aWatch.setDaemon(true);
		aWatch.start();
		try(BufferedReader aR = new BufferedReader(new InputStreamReader(aP.getInputStream(), StandardCharsets.UTF_8))) {
			String aL;
			while((aL = aR.readLine()) != null) {
				try {
					aHandler.line(aL);
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
				}
			}
		}
		int aCode = aP.waitFor();
		aErr.join(2000);
		process = null;
		return aCode;
	}

	static void kill(Process aP) {
		if(!aP.isAlive()) {
			return;
		}
		long aT0 = System.currentTimeMillis();
		java.util.List<ProcessHandle> aKids = aP.descendants().collect(java.util.stream.Collectors.toList());
		aKids.forEach(ProcessHandle::destroyForcibly);
		aP.destroyForcibly();
		System.out.println("AI: process "+aP.pid()+" killed ("+aKids.size()+" child processes)");
		//Its real end, logged (a process killed during a long GPU operation ends with it)
		Thread aW = new Thread(() -> {
			try {
				boolean aEnded = aP.waitFor(60, java.util.concurrent.TimeUnit.SECONDS);
				for(ProcessHandle aK : aKids) {
					aK.onExit().get(5, java.util.concurrent.TimeUnit.SECONDS);
				}
				System.out.println("AI: process "+aP.pid()+(aEnded ? " ended "+(System.currentTimeMillis()-aT0)+" ms after the kill" : " still running 60 s after the kill"));
			}
			catch(Throwable t) {
				System.out.println("AI: process "+aP.pid()+" end not confirmed: "+t);
			}
		}, "AI kill watch");
		aW.setDaemon(true);
		aW.start();
	}

	/**
	 * Its script is running (or still ending after a kill)
	 */
	public boolean isRunning() {
		Process aP = process;
		return aP != null && aP.isAlive();
	}

	/**
	 * Stop a running generation (the process and its children)
	 */
	public void cancel() {
		Process aP = process;
		if(aP != null) {
			kill(aP);
		}
	}

	/**
	 * uv, then Python and the packages, in Models/Python/
	 * @return false if canceled
	 */
	boolean installEnv() throws Exception {
		Env aE = env();
		if(isEnvInstalled(tdeDir, aE)) {
			return true;
		}
		File aPyDir = getPythonDir(tdeDir);
		File aUv = installUv(aPyDir);
		if(aUv == null) {
			return false;
		}
		File aEnv = getEnvDir(tdeDir, aE);
		status("AI.InstallingPython", null, 0, 0);
		ProcessBuilder aPB = new ProcessBuilder(aUv.getAbsolutePath(), "venv", "--clear", "--python", PYTHON_VERSION, aEnv.getAbsolutePath());
		uvEnv(aPB, aPyDir);
		if(runInstallStep(aPB) != 0 && !canceled()) {
			throw new Exception("Python installation failed (see log/3De.log)");
		}
		if(canceled()) {
			return false;
		}
		status("AI.InstallingPackages", null, 0, 0);
		Vector<String> aCmd = new Vector<String>();
		aCmd.add(aUv.getAbsolutePath());
		aCmd.add("pip");
		aCmd.add("install");
		aCmd.add("--python");
		aCmd.add(getEnvPython(tdeDir, aE).getAbsolutePath());
		//PyTorch built for the CUDA version of the NVIDIA driver, else the standard one (MPS on macOS, CPU)
		aCmd.add("--torch-backend=auto");
		for(String aPkg : aE.packages) {
			aCmd.add(aPkg);
		}
		if(DepthEstimator.useGpuRuntime()) {
			for(String aPkg : aE.cudaPackages) {
				aCmd.add(aPkg);
			}
		}
		aPB = new ProcessBuilder(aCmd);
		uvEnv(aPB, aPyDir);
		if(runInstallStep(aPB) != 0 && !canceled()) {
			throw new Exception("Installation of PyTorch / diffusers failed (see log/3De.log)");
		}
		if(canceled()) {
			return false;
		}
		String aMarker = aE.version+"\n";
		if(aE.torch && DepthEstimator.useGpuRuntime()) {
			String aBackend = torchBackend(tdeDir, aE);
			if(aBackend != null) {
				aMarker += aBackend+"\n"+(DepthEstimator.bestGpu() != null ? "driver\n" : "");
				System.out.println("AI: environment "+aE.name+" installed with PyTorch "+aBackend);
			}
		}
		Files.write(getEnvMarker(tdeDir, aE).toPath(), aMarker.getBytes(StandardCharsets.UTF_8));
		return true;
	}

	/**
	 * Packages added to an environment already installed, for one use (aName: marker
	 * 3Denlive-extra-<aName>.txt), without installing the environment again (the shared one is 1.5 to 6 GB)
	 * @return false if canceled
	 */
	boolean installExtra(Env aE,String[] aPackages,String aName) throws Exception {
		File aMarker = new File(getEnvDir(tdeDir, aE), "3Denlive-extra-"+aName+".txt");
		String aList = String.join(" ", aPackages);
		try {
			if(aMarker.isFile() && aList.equals(new String(Files.readAllBytes(aMarker.toPath()), StandardCharsets.UTF_8).trim())) {
				return true;
			}
		}
		catch(Throwable t) {
		}
		File aPyDir = getPythonDir(tdeDir);
		File aUv = installUv(aPyDir);
		if(aUv == null) {
			return false;
		}
		status("AI.InstallingPackages", null, 0, 0);
		Vector<String> aCmd = new Vector<String>();
		aCmd.add(aUv.getAbsolutePath());
		aCmd.add("pip");
		aCmd.add("install");
		aCmd.add("--python");
		aCmd.add(getEnvPython(tdeDir, aE).getAbsolutePath());
		aCmd.add("--torch-backend=auto");
		for(String aPkg : aPackages) {
			aCmd.add(aPkg);
		}
		ProcessBuilder aPB = new ProcessBuilder(aCmd);
		uvEnv(aPB, aPyDir);
		if(runInstallStep(aPB) != 0 && !canceled()) {
			throw new Exception("Installation of "+aList+" failed (see log/3De.log)");
		}
		if(canceled()) {
			return false;
		}
		Files.write(aMarker.toPath(), aList.getBytes(StandardCharsets.UTF_8));
		return true;
	}

	static void uvEnv(ProcessBuilder aPB,File aPyDir) {
		Map<String,String> aEnv = aPB.environment();
		aEnv.put("UV_PYTHON_INSTALL_DIR", new File(aPyDir, "python").getAbsolutePath());
		aEnv.put("UV_CACHE_DIR", new File(aPyDir, "uv-cache").getAbsolutePath());
		aEnv.put("UV_NO_PROGRESS", "1");
		aEnv.put("UV_PYTHON_PREFERENCE", "only-managed");
		aEnv.put("UV_LINK_MODE", "copy");
	}

	/**
	 * Install command: its output shown as detail, stderr merged
	 */
	int runInstallStep(ProcessBuilder aPB) throws Exception {
		aPB.redirectErrorStream(true);
		String aKey = aPB.command().contains("venv") ? "AI.InstallingPython" : "AI.InstallingPackages";
		System.out.println("AI: "+String.join(" ", aPB.command()));
		//Environment written by a "pip install": its size shows the progress (uv says nothing for minutes
		//while it copies PyTorch and the CUDA libraries, several GB, from its cache)
		File aEnvDir = null;
		int aPy = aPB.command().indexOf("--python");
		if(aPB.command().contains("pip") && aPy >= 0 && aPy+1 < aPB.command().size()) {
			File aPyExe = new File(aPB.command().get(aPy+1));
			if(aPyExe.getParentFile() != null) {
				aEnvDir = aPyExe.getParentFile().getParentFile();
			}
		}
		final File aEnvF = aEnvDir;
		final long aStart = System.currentTimeMillis();
		final String[] aLast = {null};
		final long[] aBase = {aEnvF == null ? 0 : dirSize(aEnvF)};
		final boolean[] aEnded = {false};
		//Elapsed time and size installed shown every second, also while uv is silent
		Thread aTick = new Thread(() -> {
			long aSize = 0;
			long aMeasured = 0;
			while(!aEnded[0]) {
				long aNow = System.currentTimeMillis();
				if(aEnvF != null && aNow-aMeasured >= 2000) {
					aSize = Math.max(0, dirSize(aEnvF)-aBase[0]);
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
		}, "Install progress");
		aTick.setDaemon(true);
		aTick.start();
		try {
			return runProcess(aPB, aL -> {
				System.out.println("[uv] "+aL);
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
	}

	/** "last line of uv - 125 s - 3.2 GB" */
	static String installDetail(String aLine,long aElapsedMS,long aBytes) {
		StringBuilder aSB = new StringBuilder();
		if(aLine != null) {
			aSB.append(aLine).append(" - ");
		}
		long aS = aElapsedMS/1000;
		aSB.append(aS >= 60 ? (aS/60)+" min "+String.format("%02d", aS%60)+" s" : aS+" s");
		if(aBytes > 0) {
			aSB.append(" - ").append(DepthModel.gb(aBytes)).append(" GB");
		}
		return aSB.toString();
	}

	/** Size of the files under a folder (0 when missing / unreadable) */
	static long dirSize(File aDir) {
		if(!aDir.isDirectory()) {
			return 0;
		}
		final long[] aSum = {0};
		try {
			Files.walkFileTree(aDir.toPath(), new java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
				@Override
				public java.nio.file.FileVisitResult visitFile(java.nio.file.Path aF, java.nio.file.attribute.BasicFileAttributes aA) {
					aSum[0] += aA.size();
					return java.nio.file.FileVisitResult.CONTINUE;
				}
				@Override
				public java.nio.file.FileVisitResult visitFileFailed(java.nio.file.Path aF, java.io.IOException aE) {
					return java.nio.file.FileVisitResult.CONTINUE;
				}
			});
		}
		catch(Throwable t) {
			//Partial size
		}
		return aSum[0];
	}

	/**
	 * Download and unpack uv (single executable)
	 * @return the executable, null if canceled
	 */
	File installUv(File aPyDir) throws Exception {
		File aUvDir = new File(aPyDir, "uv-"+UV_VERSION);
		File aExe = new File(aUvDir, isWindows() ? "uv.exe" : "uv");
		if(aExe.isFile()) {
			return aExe;
		}
		String aTarget;
		if(isMac()) {
			aTarget = isArm64() ? "aarch64-apple-darwin" : "x86_64-apple-darwin";
		}
		else if(isWindows()) {
			aTarget = "x86_64-pc-windows-msvc";
		}
		else {
			aTarget = (isArm64() ? "aarch64" : "x86_64")+"-unknown-linux-gnu";
		}
		String aName = "uv-"+aTarget+(isWindows() ? ".zip" : ".tar.gz");
		File aArchive = new File(aPyDir, aName);
		boolean aOk = Downloader.download("https://github.com/astral-sh/uv/releases/download/"+UV_VERSION+"/"+aName, aArchive, 0, new Downloader.Progress() {
			@Override
			public void downloaded(long aDone, long aTotal) {
				status("AI.DownloadingUv", null, aDone, aTotal);
			}
			@Override
			public boolean isCanceled() {
				return canceled();
			}
		});
		if(!aOk) {
			return null;
		}
		File aTmp = new File(aPyDir, "uv-unpack");
		deleteTree(aTmp);
		aTmp.mkdirs();
		if(isWindows()) {
			try(ZipInputStream aZ = new ZipInputStream(Files.newInputStream(aArchive.toPath()))) {
				ZipEntry aE;
				while((aE = aZ.getNextEntry()) != null) {
					File aF = new File(aTmp, aE.getName()).getCanonicalFile();
					if(!aF.getPath().startsWith(aTmp.getCanonicalPath()) || aE.isDirectory()) {
						continue;
					}
					aF.getParentFile().mkdirs();
					Files.copy(aZ, aF.toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
		else {
			Process aP = new ProcessBuilder("tar", "-xzf", aArchive.getAbsolutePath(), "-C", aTmp.getAbsolutePath())
					.redirectErrorStream(true).start();
			System.out.println(new String(aP.getInputStream().readAllBytes()));
			if(aP.waitFor() != 0) {
				throw new Exception("uv: unpacking failed");
			}
		}
		File aFound = find(aTmp, aExe.getName());
		if(aFound == null) {
			throw new Exception("uv: executable not found in "+aName);
		}
		aUvDir.mkdirs();
		Files.move(aFound.toPath(), aExe.toPath(), StandardCopyOption.REPLACE_EXISTING);
		aExe.setExecutable(true);
		deleteTree(aTmp);
		aArchive.delete();
		return aExe;
	}

	static File find(File aDir,String aName) {
		File[] aFs = aDir.listFiles();
		if(aFs == null) {
			return null;
		}
		for(File aF : aFs) {
			if(aF.isFile() && aF.getName().equals(aName)) {
				return aF;
			}
		}
		for(File aF : aFs) {
			if(aF.isDirectory()) {
				File aR = find(aF, aName);
				if(aR != null) {
					return aR;
				}
			}
		}
		return null;
	}

	static void deleteTree(File aF) {
		File[] aFs = aF.listFiles();
		if(aFs != null) {
			for(File aC : aFs) {
				deleteTree(aC);
			}
		}
		aF.delete();
	}

	/**
	 * Download the missing files (resumed file by file) into aDir.
	 * aFiles: {url, path relative to aDir, size (0: any)}
	 * @return false if canceled
	 */
	boolean downloadFiles(File aDir,Vector<String[]> aFiles,String aKey) throws Exception {
		long aTotal = 0;
		for(String[] aF : aFiles) {
			long aSize = Long.parseLong(aF[2]);
			if(!isComplete(new File(aDir, aF[1].replace('/', File.separatorChar)), aSize)) {
				aTotal += aSize;
			}
		}
		final long aAll = aTotal;
		long[] aBefore = {0};
		for(String[] aF : aFiles) {
			File aFile = new File(aDir, aF[1].replace('/', File.separatorChar));
			long aSize = Long.parseLong(aF[2]);
			if(isComplete(aFile, aSize)) {
				continue;
			}
			boolean aOk = Downloader.download(aF[0], aFile, aSize, new Downloader.Progress() {
				@Override
				public void downloaded(long aDone, long aFileTotal) {
					status(aKey, aF[1], aBefore[0]+aDone, Math.max(aAll, aBefore[0]+aFileTotal));
				}
				@Override
				public boolean isCanceled() {
					return canceled();
				}
			});
			if(!aOk) {
				return false;
			}
			aBefore[0] += aSize;
		}
		return true;
	}
}
