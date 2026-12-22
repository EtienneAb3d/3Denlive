package com.cubaix.TDenlive.ai;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;

import com.cubaix.TDenlive.depth.DepthEstimator;
import com.cubaix.TDenlive.depth.DepthModel;
import com.cubaix.TDenlive.depth.Downloader;

/**
 * llama.cpp (MIT, github.com/ggml-org/llama.cpp): the engine of the AI assistant (Assistant: its GGUF models served by
 * llama-server, res/ai/assistant_chat.py llamaMain()), on every platform where it has a build: an official release,
 * pinned (TAG; the size and SHA-256 of each archive as GitHub gives them, checked after the download), the build of
 * this machine (variant()): NVIDIA = its CUDA build and the CUDA runtime it needs (CUDA 13 with a driver of 580 or
 * more and a card of compute capability 7.5 or more, else CUDA 12), Apple Silicon = Metal, the other machines = the
 * Vulkan build (any GPU with a Vulkan driver: AMD, Intel, NVIDIA without CUDA; its CPU backends when there is none:
 * the backends are libraries loaded by llama.cpp at its start, those that cannot load skipped). No build for an
 * Intel Mac nor Windows arm64 (no assistant there, as before: no Python of the application).
 * Installed into Models/llama.cpp/<TAG>-<variant>/ (the archives unpacked, their top folder removed, the CUDA
 * runtime next to the programs: they find their libraries in their own folder), the marker MARKER written last.
 * Flash attention: the own kernels of llama.cpp on every backend (-fa on).
 */
public class LlamaCpp {
	public static final String TAG = "b13418";
	static final String BASE = "https://github.com/ggml-org/llama.cpp/releases/download/"+TAG+"/";
	//Written last in the folder of a build: its tag, variant and the SHA-256 of its archives
	static final String MARKER = "3Denlive-llama.txt";
	//Tokens of the context of the assistant (Assistant.CONTEXT_TOKENS, rounded): reserved by llama-server at its start,
	//its cache of keys / values in 8 bits (assistant_chat.py: the same answers as 16 bits, 443 / 447, 2 GB less for the
	//4B at 32768 tokens). The longest requests of the real benches read about 4000 tokens and up to 4 captures
	public static final int CONTEXT = 16384;

	/**
	 * A build of the release: its id (the folder), the GPU backend it brings ("cuda", "metal", "vulkan") and its
	 * archives {name, size, sha256}
	 */
	public static class Variant {
		public final String id;
		public final String backend;
		final Object[][] archives;
		//The oldest system it loads on (version() codes, 0: not checked before the trial of works()): Linux, the glibc
		//of its programs and libraries (GLIBC_x.y of objdump -T: b13418, 2.38 = Ubuntu 24.04 / Debian 13 for every build
		//but Vulkan x64, 2.34 = Ubuntu 22.04; they also need libstdc++ GLIBCXX_3.4.32 / 3.4.30, libssl.so.3, libgomp,
		//libz, libzstd of the system, checked by works() only); macOS, the minos of its binaries (LC_BUILD_VERSION: 13.3)
		int minGlibc = 0;
		int minMacos = 0;

		Variant(String aId,String aBackend,Object[]... aArchives) {
			id = aId;
			backend = aBackend;
			archives = aArchives;
		}

		Variant glibc(String aV) {
			minGlibc = version(aV);
			return this;
		}

		Variant macos(String aV) {
			minMacos = version(aV);
			return this;
		}

		/** Bytes of its archives */
		public long bytes() {
			long aS = 0;
			for(Object[] aA : archives) {
				aS += (Long)aA[1];
			}
			return aS;
		}

		public File getDir(String aTdeDir) {
			return new File(getRoot(aTdeDir), TAG+"-"+id);
		}

		/** The program serving the models */
		public File server(String aTdeDir) {
			return new File(getDir(aTdeDir), PythonAI.isWindows() ? "llama-server.exe" : "llama-server");
		}

		String marker() {
			StringBuilder aSB = new StringBuilder(TAG+" "+id+"\n");
			for(Object[] aA : archives) {
				aSB.append(aA[0]).append(" ").append(aA[2]).append("\n");
			}
			return aSB.toString();
		}

		public boolean isInstalled(String aTdeDir) {
			try {
				File aM = new File(getDir(aTdeDir), MARKER);
				return aM.isFile() && server(aTdeDir).isFile()
						&& marker().equals(new String(Files.readAllBytes(aM.toPath()), StandardCharsets.UTF_8));
			}
			catch(Throwable t) {
				return false;
			}
		}

		/** Bytes still to download (0: installed) */
		public long bytesToInstall(String aTdeDir) {
			return isInstalled(aTdeDir) ? 0 : bytes();
		}
	}

	static Object[] archive(String aName,long aSize,String aSha) {
		return new Object[] {aName, aSize, aSha};
	}

	public static final Variant LINUX_CUDA13_X64 = new Variant("linux-cuda-13.5-x64", "cuda",
			archive("llama-"+TAG+"-bin-ubuntu-cuda-13.5-x64.tar.gz", 227985032L, "99089c40e645f0febda1cb73af43af3e7107ab0482ff60e4164f815c1da09157"),
			archive("cudart-llama-"+TAG+"-bin-ubuntu-cuda-13.5-x64.tar.gz", 444080036L, "811a82df41cb0ce595f9b29fe4eaf8bf77233cd57273cc2ded753c31a3ab3226"))
			.glibc("2.38");
	public static final Variant LINUX_CUDA12_X64 = new Variant("linux-cuda-12.8-x64", "cuda",
			archive("llama-"+TAG+"-bin-ubuntu-cuda-12.8-x64.tar.gz", 243074496L, "120c20e6fe29f2c4424f99da59fd76d33161ac9dcffa6e6b9465a8c67fde47ef"),
			archive("cudart-llama-"+TAG+"-bin-ubuntu-cuda-12.8-x64.tar.gz", 594379717L, "e4c53a51132b2b184cf422610b546908ccb29b2c562e331960195839c01be3ee"))
			.glibc("2.38");
	public static final Variant LINUX_CUDA13_ARM64 = new Variant("linux-cuda-13.5-arm64", "cuda",
			archive("llama-"+TAG+"-bin-ubuntu-cuda-13.5-arm64.tar.gz", 223210905L, "ab76dc66cbd6962ce6337532ecf7286c406ad092062a42f3effdc5692e90d297"),
			archive("cudart-llama-"+TAG+"-bin-ubuntu-cuda-13.5-arm64.tar.gz", 559873925L, "27d770e61225b529af9fb481aa9299bb2f481402e89268ea5ad3ff3bbc930cd7"))
			.glibc("2.38");
	public static final Variant LINUX_VULKAN_X64 = new Variant("linux-vulkan-x64", "vulkan",
			archive("llama-"+TAG+"-bin-ubuntu-vulkan-x64.tar.gz", 29248369L, "07d460140ef88c75309d2052c8bf76c85bad5260976e8b1610e94fd4e31cc7f5"))
			.glibc("2.34");
	public static final Variant LINUX_VULKAN_ARM64 = new Variant("linux-vulkan-arm64", "vulkan",
			archive("llama-"+TAG+"-bin-ubuntu-vulkan-arm64.tar.gz", 24616188L, "e3bd32a5bc79d0a83a261792cb663adf41f9b91f7b144ad6a9789ec96753d89b"))
			.glibc("2.38");
	public static final Variant WIN_CUDA13_X64 = new Variant("windows-cuda-13.5-x64", "cuda",
			archive("llama-"+TAG+"-bin-win-cuda-13.5-x64.zip", 230060563L, "e330e083e2f7087127257dc9e7a96d48accf331c27af24b76f718dd00381817c"),
			archive("cudart-llama-bin-win-cuda-13.5-x64.zip", 426314199L, "c2bf4cc202bfbaaa7a0b75f5082457c3811326947bb216059b72839d844e9cba"));
	public static final Variant WIN_CUDA12_X64 = new Variant("windows-cuda-12.4-x64", "cuda",
			archive("llama-"+TAG+"-bin-win-cuda-12.4-x64.zip", 390178095L, "cf3b381c1ecfa6bbbc8b77b981eb7c2086aec6a9a7db4ed8962a9ec1e2be0e1b"),
			archive("cudart-llama-bin-win-cuda-12.4-x64.zip", 391443627L, "8c79a9b226de4b3cacfd1f83d24f962d0773be79f1e7b75c6af4ded7e32ae1d6"));
	public static final Variant WIN_VULKAN_X64 = new Variant("windows-vulkan-x64", "vulkan",
			archive("llama-"+TAG+"-bin-win-vulkan-x64.zip", 30913214L, "a11727d76da7202156f9f06b46a06b043d09c6071465c590301c45f25cb8ea0a"));
	public static final Variant MAC_ARM64 = new Variant("macos-arm64", "metal",
			archive("llama-"+TAG+"-bin-macos-arm64.tar.gz", 17756043L, "b6e79526234c31dc9f464cc192ef40458c392471823652b1ad437bde417f2b8f"))
			.macos("13.3");
	public static final Variant[] VARIANTS = {LINUX_CUDA13_X64, LINUX_CUDA12_X64, LINUX_CUDA13_ARM64, LINUX_VULKAN_X64,
			LINUX_VULKAN_ARM64, WIN_CUDA13_X64, WIN_CUDA12_X64, WIN_VULKAN_X64, MAC_ARM64};

	static File getRoot(String aTdeDir) {
		return new File(DepthModel.getModelsDir(aTdeDir), "llama.cpp");
	}

	static Variant variant = null;
	static boolean variantDone = false;
	//Why no build runs here (variant() null), for the user: the system too old, every build failed to start
	static String unavailable = null;
	//Builds whose programs did not start here (works()): {variant id -> message of the loader}, this session and
	//FAILED of an earlier one on the same system (systemSignature())
	static final java.util.Map<String,String> failed = new java.util.LinkedHashMap<>();
	static boolean failedRead = false;
	//The builds checked by works() in this session
	static final java.util.Set<String> working = new java.util.HashSet<>();
	//Builds that did not start, one per line: <TAG> <variant> <system signature>\t<message>
	static final String FAILED = "failed.txt";

	/**
	 * The build of this machine (may call nvidia-smi: not on the UI thread), null: none (unavailableReason()).
	 * -Dtde.llamaVariant=<id> forces one (the benches, a test of the Vulkan build on NVIDIA). Else the first of
	 * candidates() that the system can load (minGlibc / minMacos) and that did not fail to start here (works(): the
	 * next one is tried then, CUDA 13 -> CUDA 12 -> Vulkan)
	 */
	public static synchronized Variant variant() {
		if(variantDone) {
			return variant;
		}
		variantDone = true;
		variant = null;
		unavailable = null;
		String aForced = System.getProperty("tde.llamaVariant");
		if(aForced != null) {
			for(Variant aV : VARIANTS) {
				if(aV.id.equals(aForced)) {
					String aF = failedOf(aV);
					if(aF != null) {
						//Forced and failed to start: no other build tried
						unavailable = "llama.cpp does not start here: "+aF;
					}
					else {
						variant = aV;
					}
				}
			}
		}
		else {
			java.util.List<Variant> aCs = candidates();
			int aGlibc = PythonAI.os().contains("linux") ? glibcVersion() : 0;
			int aMacos = PythonAI.isMac() ? version(System.getProperty("os.version")) : 0;
			for(Variant aV : aCs) {
				if(aV.minGlibc > 0 && aGlibc > 0 && aGlibc < aV.minGlibc) {
					unavailable = "glibc "+versionText(aV.minGlibc)+" or later needed, this system has "+versionText(aGlibc);
					System.out.println("AI assistant: llama.cpp "+aV.id+" not used: "+unavailable);
					continue;
				}
				if(aV.minMacos > 0 && aMacos > 0 && aMacos < aV.minMacos) {
					unavailable = "macOS "+versionText(aV.minMacos)+" or later needed, this Mac has "+versionText(aMacos);
					System.out.println("AI assistant: llama.cpp "+aV.id+" not used: "+unavailable);
					continue;
				}
				String aF = failedOf(aV);
				if(aF != null) {
					unavailable = "llama.cpp does not start here: "+aF;
					System.out.println("AI assistant: llama.cpp "+aV.id+" not used: it did not start here ("+aF+")");
					continue;
				}
				variant = aV;
				break;
			}
			if(variant == null && aCs.isEmpty()) {
				unavailable = "no build of llama.cpp for this machine";
			}
		}
		System.out.println("AI assistant: llama.cpp "+TAG+" "+(variant == null ? "has no build for this machine"
				+(unavailable != null ? " ("+unavailable+")" : "") : variant.id));
		return variant;
	}

	/** Why no build of llama.cpp runs here (variant() null), in English; null: one runs */
	public static synchronized String unavailableReason() {
		variant();
		return variant == null ? (unavailable != null ? unavailable : "no build of llama.cpp for this machine") : null;
	}

	/**
	 * The builds of this machine, the best first: NVIDIA = its CUDA builds (13 with a driver of 580 or more and cards of
	 * compute capability 7.5 or more, then 12), then Vulkan; Apple Silicon = Metal; none for an Intel Mac nor Windows
	 * arm64
	 */
	static java.util.List<Variant> candidates() {
		java.util.List<Variant> aL = new java.util.ArrayList<>();
		if(PythonAI.isMac()) {
			if(PythonAI.isArm64()) {
				aL.add(MAC_ARM64);
			}
		}
		else if(PythonAI.isWindows()) {
			if(PythonAI.isX64()) {
				int aCuda = cudaMajor(true);
				if(aCuda >= 13) {
					aL.add(WIN_CUDA13_X64);
				}
				if(aCuda >= 12) {
					aL.add(WIN_CUDA12_X64);
				}
				aL.add(WIN_VULKAN_X64);
			}
		}
		else if(PythonAI.os().contains("linux")) {
			if(PythonAI.isX64()) {
				int aCuda = cudaMajor(false);
				if(aCuda >= 13) {
					aL.add(LINUX_CUDA13_X64);
				}
				if(aCuda >= 12) {
					aL.add(LINUX_CUDA12_X64);
				}
				aL.add(LINUX_VULKAN_X64);
			}
			else if(PythonAI.isArm64()) {
				if(cudaMajor(false) >= 13) {
					aL.add(LINUX_CUDA13_ARM64);
				}
				aL.add(LINUX_VULKAN_ARM64);
			}
		}
		return aL;
	}

	/**
	 * A version "2.38", "13.3.1" as one number (major * 1000 + minor, the rest ignored: 2.4 < 2.38), 0: unknown
	 */
	static int version(String aV) {
		if(aV == null) {
			return 0;
		}
		java.util.regex.Matcher aM = java.util.regex.Pattern.compile("(\\d+)(?:\\.(\\d+))?").matcher(aV);
		if(!aM.find()) {
			return 0;
		}
		return Integer.parseInt(aM.group(1))*1000+(aM.group(2) != null ? Math.min(999, Integer.parseInt(aM.group(2))) : 0);
	}

	static String versionText(int aV) {
		return (aV/1000)+"."+(aV%1000);
	}

	static int glibc = -1;

	/**
	 * The version of the glibc of this Linux system (gnu_get_libc_version() through FFM, else the first line of ldd
	 * --version), 0: unknown (musl, an error: not checked before the trial of works())
	 */
	static synchronized int glibcVersion() {
		if(glibc >= 0) {
			return glibc;
		}
		glibc = 0;
		try {
			java.lang.foreign.Linker aL = java.lang.foreign.Linker.nativeLinker();
			java.util.Optional<java.lang.foreign.MemorySegment> aF = aL.defaultLookup().find("gnu_get_libc_version");
			if(aF.isPresent()) {
				java.lang.invoke.MethodHandle aH = aL.downcallHandle(aF.get(),
						java.lang.foreign.FunctionDescriptor.of(java.lang.foreign.ValueLayout.ADDRESS));
				java.lang.foreign.MemorySegment aS = (java.lang.foreign.MemorySegment)aH.invokeExact();
				glibc = version(aS.reinterpret(64).getString(0));
			}
		}
		catch(Throwable t) {
			glibc = 0;
		}
		if(glibc == 0) {
			try {
				Process aP = new ProcessBuilder("ldd", "--version").redirectErrorStream(true).start();
				String aOut = new String(aP.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
				aP.waitFor();
				String aFirst = aOut.split("\\R", 2)[0];
				if(aFirst.toLowerCase().contains("glibc") || aFirst.toLowerCase().contains("gnu libc")) {
					java.util.regex.Matcher aM = java.util.regex.Pattern.compile("(\\d+\\.\\d+)\\s*$").matcher(aFirst.trim());
					if(aM.find()) {
						glibc = version(aM.group(1));
					}
				}
			}
			catch(Throwable t) {
			}
		}
		System.out.println("AI assistant: glibc "+(glibc > 0 ? versionText(glibc) : "unknown"));
		return glibc;
	}

	/** The system a failure of a build is kept for: another version of the system tries it again */
	static String systemSignature() {
		return (System.getProperty("os.name")+"-"+System.getProperty("os.version")+"-"+System.getProperty("os.arch")
				+(PythonAI.os().contains("linux") ? "-glibc"+versionText(glibcVersion()) : "")).replace(' ', '_');
	}

	/** The message of the failure of a build here, null: none */
	static synchronized String failedOf(Variant aV) {
		if(!failedRead) {
			failedRead = true;
			try {
				File aF = new File(getRoot(tdeDirOfFailures), FAILED);
				if(tdeDirOfFailures != null && aF.isFile()) {
					String aSig = systemSignature();
					for(String aL : Files.readAllLines(aF.toPath(), StandardCharsets.UTF_8)) {
						String[] aP = aL.split("\t", 2);
						String[] aK = aP[0].split(" ");
						if(aK.length == 3 && aK[0].equals(TAG) && aK[2].equals(aSig)) {
							failed.put(aK[1], aP.length > 1 ? aP[1] : "");
						}
					}
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		return failed.get(aV.id);
	}

	//The folder of the application (~/3Denlive) whose Models/llama.cpp/failed.txt is read: setTdeDir() (Assistant.choose())
	//or install()
	static String tdeDirOfFailures = null;

	/** The folder of the application, so that the builds that failed here before are not chosen (FAILED) */
	public static synchronized void setTdeDir(String aTdeDir) {
		if(aTdeDir != null && tdeDirOfFailures == null) {
			tdeDirOfFailures = aTdeDir;
			failedRead = false;
			variantDone = false;
		}
	}

	/**
	 * The programs of the installed build start here: llama-server --version must end with 0 within 60 s (a library of
	 * the system missing or too old: glibc / libstdc++ / libssl on Linux, the runtime of Visual C++ on Windows, an older
	 * macOS: the loader stops it at once). Checked once per session; a failure is kept (FAILED, for this system) and the
	 * next build of candidates() is chosen (variant() again)
	 */
	public static synchronized boolean works(String aTdeDir) {
		if(System.getProperty("tde.llamaServer") != null) {
			return true;
		}
		Variant aV = variant();
		if(aV == null) {
			return false;
		}
		if(working.contains(aV.id)) {
			return true;
		}
		File aServer = aV.server(aTdeDir);
		ensureVcRuntime(aServer.getParentFile());
		String aMsg = null;
		try {
			ProcessBuilder aPB = new ProcessBuilder(aServer.getAbsolutePath(), "--version").redirectErrorStream(true);
			aPB.directory(aServer.getParentFile());
			Process aP = aPB.start();
			java.io.ByteArrayOutputStream aOut = new java.io.ByteArrayOutputStream();
			Thread aR = new Thread(() -> {
				try {
					aP.getInputStream().transferTo(aOut);
				}
				catch(Throwable t) {
				}
			}, "llama.cpp version");
			aR.setDaemon(true);
			aR.start();
			if(!aP.waitFor(60, java.util.concurrent.TimeUnit.SECONDS)) {
				aP.destroyForcibly();
				aMsg = "llama-server --version did not end within 60 s";
			}
			else {
				aR.join(2000);
				int aCode = aP.exitValue();
				String aText = aOut.toString(StandardCharsets.UTF_8).trim();
				if(aCode != 0) {
					String[] aLs = aText.split("\\R");
					String aLast = aLs.length > 0 ? aLs[aLs.length-1] : "";
					aMsg = "exit code "+aCode+(aCode == -1073741819 ? " (access violation)" : "")
							+(aLast.isEmpty() ? "" : ": "+(aLast.length() > 300 ? aLast.substring(0, 300) : aLast));
				}
				else {
					System.out.println("AI assistant: llama.cpp "+aV.id+" starts here: "+aText.replace('\n', ' '));
				}
			}
		}
		catch(Throwable t) {
			aMsg = t.toString();
		}
		if(aMsg == null) {
			working.add(aV.id);
			return true;
		}
		System.out.println("AI assistant: llama.cpp "+aV.id+" DOES NOT START here: "+aMsg);
		failed.put(aV.id, aMsg);
		try {
			File aF = new File(getRoot(aTdeDir), FAILED);
			aF.getParentFile().mkdirs();
			Files.write(aF.toPath(), (TAG+" "+aV.id+" "+systemSignature()+"\t"+aMsg.replace('\n', ' ')+"\n").getBytes(StandardCharsets.UTF_8),
					java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		//Its folder removed (up to 1 GB for a CUDA build), the next build chosen
		deleteTree(aV.getDir(aTdeDir));
		variantDone = false;
		return false;
	}

	/**
	 * The CUDA builds the NVIDIA cards of this machine run: 13 (driver 580 or more, every card of compute capability
	 * 7.5 or more: CUDA 13 dropped the older ones), 12 (Windows: driver 551.61 or more, the minimum of CUDA 12.4; Linux:
	 * 570 or more, CUDA 12.8), 0: none (no NVIDIA card, an older driver: the Vulkan build)
	 */
	static int cudaMajor(boolean aWindows) {
		String aOut = DepthEstimator.nvidiaQuery("driver_version,compute_cap");
		if(aOut == null) {
			return 0;
		}
		double aDriver = 0;
		double aCc = 99;
		for(String aL : aOut.split("\\R")) {
			String[] aF = aL.split(",");
			if(aF.length != 2) {
				continue;
			}
			try {
				String[] aP = aF[0].trim().split("\\.");
				aDriver = Double.parseDouble(aP[0]+"."+(aP.length > 1 ? aP[1] : "0"));
				aCc = Math.min(aCc, Double.parseDouble(aF[1].trim()));
			}
			catch(Throwable t) {
			}
		}
		int aMajor = aDriver >= 580 && aCc >= 7.5 && aCc < 99 ? 13 : aDriver >= (aWindows ? 551.61 : 570) ? 12 : 0;
		System.out.println("AI assistant: NVIDIA driver "+aDriver+", compute capability "+aCc+": "
				+(aMajor > 0 ? "CUDA "+aMajor : "no CUDA build (Vulkan)"));
		return aMajor;
	}

	/**
	 * The build of this machine is installed (its marker), or its folder given by -Dtde.llamaServer
	 */
	public static boolean isInstalled(String aTdeDir) {
		if(System.getProperty("tde.llamaServer") != null) {
			return true;
		}
		Variant aV = variant();
		return aV != null && aV.isInstalled(aTdeDir);
	}

	/** Bytes still to download for the engine (0: installed or none) */
	public static long bytesToInstall(String aTdeDir) {
		if(System.getProperty("tde.llamaServer") != null) {
			return 0;
		}
		Variant aV = variant();
		return aV == null ? 0 : aV.bytesToInstall(aTdeDir);
	}

	/** The program serving the models (-Dtde.llamaServer: another one), null: none */
	public static File server(String aTdeDir) {
		if(System.getProperty("tde.llamaServer") != null) {
			return new File(System.getProperty("tde.llamaServer"));
		}
		Variant aV = variant();
		return aV == null ? null : aV.server(aTdeDir);
	}

	/**
	 * Download, check and unpack the build of this machine when it is not installed (aProgress: "Assistant.Downloading"
	 * with the name of each archive, then "Assistant.InstallingEngine"). The archives are deleted once unpacked.
	 * @return false if canceled
	 */
	public static boolean install(String aTdeDir,PythonAI.Progress aProgress) throws Exception {
		if(System.getProperty("tde.llamaServer") != null) {
			return true;
		}
		setTdeDir(aTdeDir);
		//The build of this machine installed and started once (works()); one that does not start: the next one
		while(true) {
			Variant aV = variant();
			if(aV == null) {
				throw new Exception("llama.cpp cannot run here: "+unavailableReason());
			}
			if(!aV.isInstalled(aTdeDir) && !installVariant(aV, aTdeDir, aProgress)) {
				return false;
			}
			if(works(aTdeDir)) {
				return true;
			}
		}
	}

	/**
	 * Download, check and unpack a build
	 * @return false if canceled
	 */
	static boolean installVariant(Variant aV,String aTdeDir,PythonAI.Progress aProgress) throws Exception {
		File aRoot = getRoot(aTdeDir);
		File aDl = new File(aRoot, "dl");
		long aAll = aV.bytes();
		long aBefore = 0;
		for(Object[] aA : aV.archives) {
			File aF = new File(aDl, (String)aA[0]);
			long aSize = (Long)aA[1];
			final long aStart = aBefore;
			boolean aOk = Downloader.download(BASE+aA[0], aF, aSize, new Downloader.Progress() {
				@Override
				public void downloaded(long aDone,long aTotal) {
					if(aProgress != null) {
						aProgress.status("Assistant.Downloading", (String)aA[0], aStart+aDone, aAll);
					}
				}
				@Override
				public boolean isCanceled() {
					return aProgress != null && aProgress.isCanceled();
				}
			});
			if(!aOk || (aProgress != null && aProgress.isCanceled())) {
				return false;
			}
			aBefore += aSize;
		}
		if(aProgress != null) {
			aProgress.status("Assistant.InstallingEngine", null, 0, 0);
		}
		for(Object[] aA : aV.archives) {
			File aF = new File(aDl, (String)aA[0]);
			String aSha = sha256(aF);
			if(!aSha.equals(aA[2])) {
				aF.delete();
				throw new Exception("llama.cpp: "+aA[0]+" damaged (SHA-256 "+aSha+"), downloaded again at the next try");
			}
		}
		File aDir = aV.getDir(aTdeDir);
		File aPart = new File(aRoot, aDir.getName()+".part");
		deleteTree(aPart);
		deleteTree(aDir);
		aPart.mkdirs();
		for(Object[] aA : aV.archives) {
			File aTmp = new File(aRoot, aDir.getName()+".unpack");
			deleteTree(aTmp);
			aTmp.mkdirs();
			unpack(new File(aDl, (String)aA[0]), aTmp);
			//The top folder of an archive removed (llama-<tag>/, cudart-.../): every file next to llama-server
			File[] aIn = aTmp.listFiles();
			File aSrc = aIn != null && aIn.length == 1 && aIn[0].isDirectory() ? aIn[0] : aTmp;
			for(File aC : aSrc.listFiles()) {
				Files.move(aC.toPath(), new File(aPart, aC.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			deleteTree(aTmp);
		}
		File aServer = new File(aPart, aV.server(aTdeDir).getName());
		if(!aServer.isFile()) {
			throw new Exception("llama.cpp: no "+aServer.getName()+" in "+aV.id);
		}
		aServer.setExecutable(true);
		ensureVcRuntime(aPart);
		Files.move(aPart.toPath(), aDir.toPath());
		Files.write(new File(aDir, MARKER).toPath(), aV.marker().getBytes(StandardCharsets.UTF_8));
		for(Object[] aA : aV.archives) {
			new File(aDl, (String)aA[0]).delete();
		}
		System.out.println("AI assistant: llama.cpp "+TAG+" "+aV.id+" installed into "+aDir);
		return true;
	}

	//The runtime of Visual C++ the Windows builds of llama.cpp link to (not in their archives)
	static final String[] VC_RUNTIME = {"msvcp140.dll", "vcruntime140.dll", "vcruntime140_1.dll"};

	/**
	 * Windows: the builds of llama.cpp need a recent runtime of Visual C++ (b13418: 14.40 or more); with an older one in
	 * System32 (14.25 of 2020 on an old machine) every program of the build, llama-server --version too, ends at once on
	 * an access violation (0xC0000005), nothing logged. The JRE of the application brings its own (14.40 for Java 27):
	 * each DLL of VC_RUNTIME copied next to the programs (Windows looks for them in the folder of the program before
	 * System32) when the one of the JRE is newer than the one of the system and the one already there. Called after
	 * the installation and at each start of the server (Assistant.start(): the installations made before repaired).
	 */
	public static void ensureVcRuntime(File aDir) {
		if(!PythonAI.isWindows() || aDir == null || !aDir.isDirectory()) {
			return;
		}
		File aJre = new File(System.getProperty("java.home"), "bin");
		File aSys = new File(System.getenv().getOrDefault("SystemRoot", "C:\\Windows"), "System32");
		for(String aName : VC_RUNTIME) {
			try {
				File aOwn = new File(aJre, aName);
				long aOwnV = dllVersion(aOwn);
				if(aOwnV <= 0) {
					continue;
				}
				File aHere = new File(aDir, aName);
				long aSysV = dllVersion(new File(aSys, aName));
				long aHereV = dllVersion(aHere);
				if(aOwnV > aSysV && aOwnV > aHereV) {
					Files.copy(aOwn.toPath(), aHere.toPath(), StandardCopyOption.REPLACE_EXISTING);
					System.out.println("AI assistant: llama.cpp, "+aName+" "+versionText(aOwnV)+" of the JRE copied next to it (system: "
							+(aSysV > 0 ? versionText(aSysV) : "none")+")");
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
	}

	/**
	 * The file version of a DLL (the 4 numbers in one long, 16 bits each), from the VS_FIXEDFILEINFO of its resources
	 * (signature 0xFEEF04BD, then the version of the structure, then the version MS / LS), 0 when missing or unreadable
	 */
	static long dllVersion(File aF) {
		if(!aF.isFile()) {
			return 0;
		}
		try {
			byte[] aB = Files.readAllBytes(aF.toPath());
			for(int i = 0; i+16 <= aB.length; i += 4) {
				if((aB[i] & 0xFF) == 0xBD && (aB[i+1] & 0xFF) == 0x04 && (aB[i+2] & 0xFF) == 0xEF && (aB[i+3] & 0xFF) == 0xFE) {
					long aMS = le32(aB, i+8);
					long aLS = le32(aB, i+12);
					return (aMS << 32) | aLS;
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return 0;
	}

	static long le32(byte[] aB,int aO) {
		return (aB[aO] & 0xFFL) | ((aB[aO+1] & 0xFFL) << 8) | ((aB[aO+2] & 0xFFL) << 16) | ((aB[aO+3] & 0xFFL) << 24);
	}

	static String versionText(long aV) {
		return ((aV >>> 48) & 0xFFFF)+"."+((aV >>> 32) & 0xFFFF)+"."+((aV >>> 16) & 0xFFFF)+"."+(aV & 0xFFFF);
	}

	static String sha256(File aF) throws Exception {
		MessageDigest aMD = MessageDigest.getInstance("SHA-256");
		try(InputStream aIS = new java.io.FileInputStream(aF)) {
			byte[] aBuf = new byte[1 << 20];
			int n;
			while((n = aIS.read(aBuf)) > 0) {
				aMD.update(aBuf, 0, n);
			}
		}
		return java.util.HexFormat.of().formatHex(aMD.digest());
	}

	/**
	 * A .zip unpacked here (Windows: no link inside), a .tar.gz by the tar of the system (macOS, Linux: the links of the
	 * libraries kept, libggml.so.1 -> libggml.so.1.3.0)
	 */
	static void unpack(File aArchive,File aDir) throws Exception {
		if(aArchive.getName().endsWith(".zip")) {
			String aBase = aDir.getCanonicalPath()+File.separator;
			try(java.util.zip.ZipFile aZ = new java.util.zip.ZipFile(aArchive)) {
				java.util.Enumeration<? extends java.util.zip.ZipEntry> aEs = aZ.entries();
				while(aEs.hasMoreElements()) {
					java.util.zip.ZipEntry aE = aEs.nextElement();
					File aF = new File(aDir, aE.getName());
					if(!aF.getCanonicalPath().startsWith(aBase)) {
						throw new Exception("llama.cpp: entry outside its folder: "+aE.getName());
					}
					if(aE.isDirectory()) {
						aF.mkdirs();
						continue;
					}
					aF.getParentFile().mkdirs();
					try(InputStream aIS = aZ.getInputStream(aE); OutputStream aOS = new java.io.FileOutputStream(aF)) {
						aIS.transferTo(aOS);
					}
				}
			}
			return;
		}
		Process aP = new ProcessBuilder("tar", "-xzf", aArchive.getAbsolutePath(), "-C", aDir.getAbsolutePath())
				.redirectErrorStream(true).start();
		String aOut = new String(aP.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
		if(aP.waitFor() != 0) {
			throw new Exception("llama.cpp: tar failed on "+aArchive.getName()+": "+aOut);
		}
	}

	static void deleteTree(File aF) {
		if(!aF.exists() && !Files.isSymbolicLink(aF.toPath())) {
			return;
		}
		if(aF.isDirectory() && !Files.isSymbolicLink(aF.toPath())) {
			File[] aCs = aF.listFiles();
			if(aCs != null) {
				for(File aC : aCs) {
					deleteTree(aC);
				}
			}
		}
		aF.delete();
	}

	/**
	 * Installs the build of this machine (the benches: the folder of the user, before the sandboxes without network):
	 * LlamaCpp <folder of 3Denlive, ~/3Denlive>
	 */
	public static void main(String[] aArgs) throws Exception {
		String aTdeDir = aArgs.length > 0 ? aArgs[0] : System.getProperty("user.home")+File.separator+"3Denlive";
		Variant aV = variant();
		System.out.println("Variant: "+(aV == null ? "none" : aV.id+", "+aV.bytes()+" bytes, installed "+aV.isInstalled(aTdeDir)));
		boolean aOk = install(aTdeDir, new PythonAI.Progress() {
			long last = 0;
			@Override
			public void status(String aKey,String aDetail,long aDone,long aTotal) {
				if(System.currentTimeMillis()-last > 2000 || aTotal <= 0) {
					last = System.currentTimeMillis();
					System.out.println(aKey+" "+(aDetail == null ? "" : aDetail)+" "+aDone+" / "+aTotal);
				}
			}
			@Override
			public boolean isCanceled() {
				return false;
			}
		});
		System.out.println("Installed: "+aOk+", "+server(aTdeDir));
	}
}
