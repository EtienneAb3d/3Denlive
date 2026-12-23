package com.cubaix.TDenlive.ai;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Vector;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.cubaix.TDenlive.depth.DepthEstimator;
import com.cubaix.TDenlive.depth.DepthModel;

/**
 * Vision language model of the AI assistant of the main window (GUI/AssistantGUI): one of the three models offered
 * (MODELS: Qwen3-VL-4B-Instruct Q8_0, Gemma 4 E4B-it Q4_0, Qwen3-VL-2B-Instruct Q4_K_M + its LoRA adapter of the
 * decisions; the other models measured by the benches are in BENCH_MODELS) chosen at the start of the application for
 * the machine (choose(): the model of the settings, else the model advised here, advisedOn(): the best measured on the
 * bench of the tutorials that fits in the free GPU memory (7 / 5 / 4 GB), else DEFAULT_ID = the 2B + LoRA on the CPU
 * when there is enough RAM, else none: the chat is disabled). Its GGUF files (pinned by commit) are served by llama.cpp
 * on every platform (LlamaCpp: the official build of the machine, CUDA / Metal / Vulkan / CPU, with its flash
 * attention), driven by res/ai/assistant_chat.py (llamaMain(), a light Python environment LLAMA_ENV: Python and
 * Pillow), the adapter of the 2B delivered in the jar (a GGUF LoRA adapter, applied to the decisions only). Kept loaded
 * between the requests (PythonAI.Resident, tag TAG): one JSON line per request on its stdin, RESULT / FAIL lines on its
 * stdout.
 */
public class Assistant extends PythonAI implements PythonAI.Resident {
	static final long GB = 1024L*1024*1024;

	/**
	 * A Qwen3-VL model: repository and its revision, folder in Models/, files {name, size}, GPU memory wanted (NVIDIA /
	 * Apple Silicon), runs on the CPU (RAM wanted, 0: never)
	 */
	public static class Model {
		public final String id;
		public final String repo;
		//The commit of the repository the files are downloaded from ("main": the latest)
		final String revision;
		final String dir;
		final Object[][] files;
		final long cudaMemory;
		final long macMemory;
		final long cpuRam;
		//Bits of its weights: a GGUF file Q8_0 (8) / Q4_K_M (4), a model of transformers quantized in 4 bits at its
		//loading (bitsandbytes), 0: bf16
		public final int quant;
		//Its GGUF file and its vision projector (files of the model): served by llama.cpp; null: a model of transformers
		public final String gguf;
		final String mmproj;
		//Quality measured on the regression bench (tools/assistant_bench: requests planned right out of 96, 4B / 2B /
		//...), the order of the advice
		public final int quality;
		//An adapter of the decisions delivered with the application (the folder res/ai/<lora>/ of the jar: adapter.json
		//+ the file of its weights, adapter.gguf for llama.cpp, extracted by loraDir()), trained on this model in 4 bits;
		//null: none. A model of transformers with an adapter: its 4-bit base quantized by bitsandbytes on NVIDIA, else
		//simulated (assistant_chat.py --simulate-quant: the same weights, kept in bf16)
		public final String lora;
		//Name shown without its quantization ("Qwen3-VL-4B-Instruct", "Gemma 4 E4B-it")
		final String title;

		Model(String aId,String aTitle,String aRepo,String aRevision,String aDir,Object[][] aFiles,String aGguf,String aMmproj,long aCuda,long aMac,long aCpuRam,int aQuant,int aQuality,String aLora) {
			lora = aLora;
			id = aId;
			title = aTitle;
			repo = aRepo;
			revision = aRevision;
			dir = aDir;
			files = aFiles;
			gguf = aGguf;
			mmproj = aMmproj;
			cudaMemory = aCuda;
			macMemory = aMac;
			cpuRam = aCpuRam;
			quant = aQuant;
			quality = aQuality;
		}

		/** The model whatever its precision: "4B" for "4B" and "4B-4bit" */
		public String family() {
			return id.replaceFirst("-.*$", "");
		}

		/** Its name shown: the model, "+ LoRA" with its adapter, then its GGUF quantization ("Qwen3-VL-2B-Instruct + LoRA,
		 * Q4_K_M"), as in the tables of the benches */
		public String label() {
			String aName = title != null ? title : repo.replaceAll("^.*/", "").replaceFirst("-GGUF$", "");
			if(gguf != null) {
				return aName+(lora != null ? " + LoRA" : "")+", "+gguf.replaceAll("^.*-(Q\\d[^.]*)\\.gguf$", "$1");
			}
			return aName+(lora != null ? " + LoRA" : quant > 0 ? " "+quant+" bits" : "");
		}

		/** Served by llama.cpp (its GGUF file) */
		public boolean isGguf() {
			return gguf != null;
		}

		/** It can run here: a GGUF model where llama.cpp has a build, a model with an adapter everywhere (its 4-bit base
		 * simulated where bitsandbytes does not run) */
		public boolean runsHere() {
			return gguf != null ? LlamaCpp.variant() != null : (quant == 0 || lora != null || (!isMac() && nvidiaFree() != null));
		}

		public long gpuMemory() {
			return isMac() ? macMemory : cudaMemory;
		}

		public long weights() {
			long aS = 0;
			for(Object[] aF : files) {
				aS += (Long)aF[1];
			}
			return aS;
		}

		public File getDir(String aTdeDir) {
			return new File(DepthModel.getModelsDir(aTdeDir), dir);
		}
	}

	//Qualities: the regression bench (tools/assistant_bench, version 2.0.96, one RTX 3060 12 GB each, the 8B in bf16
	//spread over two): requests planned exactly right out of 96 (verifications out of 17; seconds a request). 4B 79
	//(16; 2.0), 8B 77 (15; 3.6), 4B 4 bits 76 (17; 2.5), 8B 4 bits 72 (17; 4.1), 2B 4 bits 69 (15; 1.6), 2B 62 (15; 1.4): the 4-bit
	//versions lose little (the 2B even scored better, within the noise of the bench), the 8B does not gain (the
	//decisions and prompts were tuned on the 4B). Kept for the GGUF files of llama.cpp (2.0.172) until the real benches
	//measure them: Q8_0 gives the answers of bf16 (441 of 447 decisions of the real benches for the 4B, the mean
	//probability difference 0.009, as vLLM in bf16), Q4_K_M those of the 4 bits of bitsandbytes (423 against 420)
	static final int Q_8B = 77, Q_4B = 79, Q_2B = 62, Q_8B_4 = 72, Q_4B_4 = 76, Q_2B_4 = 69;
	//Qualities of the models offered (MODELS): the steps of the tutorials right out of 50 (the bench of the models since
	//2.0.181, tools/assistant_bench/TUTO_BENCH.md, round 2). The automatic choice takes the largest that fits (advisedOn())
	static final int Q_TUTO_4B = 50, Q_TUTO_GEMMA = 50, Q_TUTO_2B_LORA = 44;
	//The repository of the GGUF files of Gemma 4 E4B-it (ggml-org, Apache-2.0), pinned by commit
	static final String REV_GEMMA_E4B = "8903cb408c7df39cde2ed15fac397e6d7be92951";

	//The repositories of the GGUF files of Qwen (Apache-2.0), pinned by commit; their vision projector in F16 (exact)
	static final String REV_2B = "52d6c8ffea26cc873ac5ad116f8631268d7eb503";
	static final String REV_4B = "1cd86afb9a95c410a6038ab3b40d8b578c892266";
	static final String REV_8B = "f982a07559d4a2f6c8744d840bf6fccab30eea96";

	/**
	 * A GGUF model of Qwen3-VL (aSize "4B", aQuant "Q8_0": 0 bits counted, the precision of the family, or "Q4_K_M":
	 * 4), its file, the vision projector and their sizes; memory = files + the context of LlamaCpp.CONTEXT tokens with
	 * its cache in 8 bits + the buffers of the computation
	 */
	static Model gguf(String aId,String aSize,String aRevision,String aQuant,long aBytes,long aMmprojBytes,long aMemory,long aCpuRam,int aQuality) {
		return gguf(aId, aSize, aRevision, aQuant, aBytes, aMmprojBytes, aMemory, aCpuRam, aQuality, null);
	}

	/** The same with an adapter of the decisions delivered in the jar (res/ai/<aLora>/, loraDir()) */
	static Model gguf(String aId,String aSize,String aRevision,String aQuant,long aBytes,long aMmprojBytes,long aMemory,long aCpuRam,int aQuality,String aLora) {
		String aGguf = "Qwen3VL-"+aSize+"-Instruct-"+aQuant+".gguf";
		String aMmproj = "mmproj-Qwen3VL-"+aSize+"-Instruct-F16.gguf";
		return new Model(aId, "Qwen3-VL-"+aSize+"-Instruct", "Qwen/Qwen3-VL-"+aSize+"-Instruct-GGUF", aRevision, "Qwen3-VL-"+aSize+"-Instruct-GGUF",
				new Object[][] {{aGguf, aBytes}, {aMmproj, aMmprojBytes}}, aGguf, aMmproj, aMemory, aMemory, aCpuRam,
				aQuant.startsWith("Q4") ? 4 : 0, aQuality, aLora);
	}

	//Largest first; memory = the GGUF file + its vision projector + the context of a request (system prompt with the
	//documentation read, the controls, the conversation and the captures: up to CONTEXT_TOKENS) in a cache of 8 bits
	//(about 78 KB a token for the 4B and the 8B, 61 KB for the 2B) + the buffers of the computation, all reserved by
	//llama-server at its start: the peak measured on the card (one RTX 3060 12 GB, nvidia-smi, after a screenshot of
	//1280 px, the options of assistant_chat.py: context 16384, --image-max-tokens 1024, --cache-ram 1024) + at least
	//300 MiB, rounded up to half a GB: 2B Q8_0 4074 MiB (with its adapter 4132), 2B Q4_K_M 3382, 4B Q8_0 6760, 4B
	//Q4_K_M 5058, 8B Q8_0 10838, 8B Q4_K_M 7624 (2B Q8_0 + adapter: language model 1834 MiB with the adapter 33, cache
	//952, its computation 256, vision encoder 781, its computation 156, CUDA). Measured before (one RTX 3060, a context
	//of 32768 tokens): 4B Q8_0 10.1 GB with a cache of 16 bits, 8.1 GB of 8 bits (the same answers: 443 / 447). The model may be spread over several NVIDIA GPUs (choose(): gpus), each GPU then holding a
	//part of the layers. The order of the settings: the 4B first (the best measured), then the 2B with its adapter,
	//then the others, the smallest last (AssistantGUI: the memory of the last one in the message of a machine without
	//enough)
	public static final Model[] MODELS = {
		gguf("4B", "4B", REV_4B, "Q8_0", 4280406144L, 836180256L, 7*GB, 9*GB, Q_TUTO_4B),
		//Gemma 4 E4B-it of Google (Apache-2.0), the GGUF files of ggml-org pinned by commit: Q4_0 and its vision projector
		//in BF16; measured 4484 MiB (log/real/vram.json)
		new Model("Gemma4-E4B", "Gemma 4 E4B-it", "ggml-org/gemma-4-E4B-it-GGUF", REV_GEMMA_E4B, "gemma-4-E4B-it-GGUF",
				new Object[][] {{"gemma-4-E4B-it-Q4_0.gguf", 4590807392L}, {"mmproj-gemma-4-E4B-it-BF16.gguf", 991552288L}},
				"gemma-4-E4B-it-Q4_0.gguf", "mmproj-gemma-4-E4B-it-BF16.gguf", 5*GB, 5*GB, 7*GB, 4, Q_TUTO_GEMMA, null),
		//The 2B Q4_K_M (the files of the model 2B-4bit) with the adapter of its decisions (res/ai/assistant_lora_2b/
		//adapter.gguf: trained in transformers on the 2B in 4 bits on the closed decisions of the real benches,
		//tools/assistant_bench/lora; only its layers of the language model, as a GGUF LoRA adapter of llama.cpp: llama.cpp
		//applies no adapter to the vision projector), every decision with it, the generations without it; measured
		//3360 MiB. The smallest: the model on the CPU too (DEFAULT_ID)
		gguf("2B-4bit-LoRA", "2B", REV_2B, "Q4_K_M", 1107409952L, 819394848L, 4*GB, 5*GB, Q_TUTO_2B_LORA, "assistant_lora_2b"),
	};

	//The models measured by the benches only (tools/assistant_bench: run_real_bench.sh writes their id into the
	//configuration and RealBench / ScenarioMain set -Dtde.assistantBenchModels=on): never offered by the settings nor
	//chosen automatically, an id of the configuration of a user that is one of them = the automatic choice
	static final Model[] BENCH_MODELS = {
		gguf("2B-LoRA", "2B", REV_2B, "Q8_0", 1834427424L, 819394848L, 9*GB/2, 6*GB, 0, "assistant_lora_2b"),
		gguf("8B", "8B", REV_8B, "Q8_0", 8709519456L, 1159029824L, 11*GB, 14*GB, Q_8B),
		gguf("2B", "2B", REV_2B, "Q8_0", 1834427424L, 819394848L, 9*GB/2, 6*GB, Q_2B),
		gguf("8B-4bit", "8B", REV_8B, "Q4_K_M", 5027784800L, 1159029824L, 8*GB, 10*GB, Q_8B_4),
		gguf("4B-4bit", "4B", REV_4B, "Q4_K_M", 2497281664L, 836180256L, 11*GB/2, 7*GB, Q_4B_4),
		gguf("2B-4bit", "2B", REV_2B, "Q4_K_M", 1107409952L, 819394848L, 4*GB, 5*GB, Q_2B_4),
	};

	/** The models an id may name: those offered, and those of the benches when they run (-Dtde.assistantBenchModels=on) */
	static Model[] known() {
		if(!"on".equals(System.getProperty("tde.assistantBenchModels"))) {
			return MODELS;
		}
		Model[] aAll = java.util.Arrays.copyOf(MODELS, MODELS.length+BENCH_MODELS.length);
		System.arraycopy(BENCH_MODELS, 0, aAll, MODELS.length, BENCH_MODELS.length);
		return aAll;
	}


	//Model on the CPU when no model fits on the GPU (the automatic choice is advisedOn(): the largest that fits in
	//the free GPU memory), else its 4-bit version (less RAM)
	public static final String DEFAULT_ID = "2B-4bit-LoRA";
	public static final String SMALLEST_ID = "2B-4bit-LoRA";
	//Tokens of the longest request counted in the memory of the models (MODELS)
	public static final int CONTEXT_TOKENS = 16000;
	//A GPU of less free memory is not used to spread a model over several GPUs
	static final long MIN_SHARE = 2*GB;
	//Kept free on each GPU of a spread model (CUDA context, fragmentation)
	static final long GPU_MARGIN = GB;
	//Tokens generated at most per request (a plan of actions)
	public static final int MAX_TOKENS = 1200;
	//Name of the model kept loaded (PythonAI.Resident)
	public static final String TAG = "assistant";

	/**
	 * Choice of the model for this machine
	 */
	public static class Choice {
		//null: none can run here (reason in cpuReason)
		public final Model model;
		//null: on the GPU, else why on the CPU (DepthEstimator.CPU_REASON_*) or why none (NO_PYTHON, NO_MEMORY)
		public final String reason;

		//NVIDIA GPUs used (nvidia-smi indexes, the first holding the inputs), null: the default device of the script
		public final int[] gpus;
		//Free memory of each of them at the choice (bytes)
		public final long[] gpuFree;
		//The model chosen in the settings when it did not fit in the free memory of the GPUs allowed and its 4-bit
		//version is loaded instead (model), else null
		public Model asked = null;

		public Choice(Model aModel,String aReason) {
			this(aModel, aReason, null, null);
		}

		public Choice(Model aModel,String aReason,int[] aGpus,long[] aFree) {
			model = aModel;
			reason = aReason;
			gpus = aGpus;
			gpuFree = aFree;
		}

		/** "on the GPU 1", "on the GPUs 0 + 1" (log) */
		String gpusText() {
			if(gpus == null) {
				return "";
			}
			StringBuilder aSB = new StringBuilder(gpus.length > 1 ? " (GPUs " : " (GPU ");
			for(int i = 0; i < gpus.length; i++) {
				aSB.append(i > 0 ? " + " : "").append(gpus[i]).append(": ").append(DepthModel.gb(gpuFree[i])).append(" GB free");
			}
			return aSB.append(")").toString();
		}

		public boolean onGpu() {
			return model != null && reason == null;
		}
	}

	public static final String NO_PYTHON = "NoPython";
	//No build of llama.cpp runs here (LlamaCpp.unavailableReason())
	public static final String NO_ENGINE = "NoEngine";
	public static final String NO_MEMORY = "NoMemory";

	static volatile Choice choice = null;

	/**
	 * The model for this machine, chosen once (may call nvidia-smi: not on the UI thread)
	 */
	public static synchronized Choice choose() {
		return choose(null);
	}

	/**
	 * The model of this machine: the model advised (advisedOn()) on the GPU, else DEFAULT_ID (2B) on the CPU
	 */
	public static synchronized Choice choose(String aTdeDir) {
		return choose(aTdeDir, null);
	}

	/**
	 * The model chosen by the user in the settings (aWanted = an id of MODELS, TDConfig.aiAssistantModel), else the
	 * model of this machine (above). A model chosen runs on the GPU when there is one (its memory not checked: the
	 * user's choice; the GPU warns when it is full), else on the CPU (slow).
	 */
	public static synchronized Choice choose(String aTdeDir,String aWanted) {
		if(choice != null) {
			return choice;
		}
		Choice aC;
		Model aForced = byId(aWanted);
		if(aForced != null && aForced.quant > 0 && aForced.lora == null && !aForced.isGguf() && !quantPossible()) {
			//A 4-bit model chosen on a machine without NVIDIA (bitsandbytes): the same model in full precision. On Apple
			//Silicon its 4 bits were ignored by the script, the full model loaded with the memory of the 4 bits (0)
			//checked, and named "4 bits" in the reports
			System.out.println("AI assistant: "+aForced.label()+" needs NVIDIA, "+fullOf(aForced).label()+" instead");
			aForced = fullOf(aForced);
		}
		LlamaCpp.setTdeDir(aTdeDir);
		if(!hasPython()) {
			//No Python of the application
			aC = new Choice(null, NO_PYTHON);
		}
		else if(LlamaCpp.variant() == null) {
			//No build of llama.cpp that runs here (an Intel Mac, Windows arm64, a system too old, every build failed to
			//start: LlamaCpp.unavailableReason())
			aC = new Choice(null, NO_ENGINE);
		}
		else if(aForced != null) {
			if(!hasGpu()) {
				aC = new Choice(aForced, DepthEstimator.CPU_REASON_NO_GPU);
			}
			else {
				long[][] aG = nvidiaFree();
				aC = onGpus(aForced, aG);
				//-Dtde.assistantFull=on (the benches): the full precision kept, spread over the GPUs allowed, whatever the
				//memory declared for its id (a Qwen3.5 of another folder needs less: its cache is mostly a recurrent state)
				boolean aFull = "on".equals(System.getProperty("tde.assistantFull"));
				Model aQ = aC == null && aForced.quant == 0 && !aFull ? quantOf(aForced) : null;
				if(aQ != null && (aC = onGpus(aQ, aG)) != null) {
					//Not enough memory: its 4-bit version (the same files), which fits (the full 4B chosen with one
					//card of 12 GB went out of memory at the first long request: 17000 to 20000 tokens)
					aC.asked = aForced;
				}
				if(aC == null) {
					//Not enough memory: the user's choice all the same, on all the NVIDIA GPUs usable (else the default)
					aC = onAllGpus(aForced, aG);
				}
			}
		}
		else {
			aC = hasGpu() ? advisedOn(nvidiaFree()) : null;
			if(aC == null) {
				long aRam = totalRam();
				Model aSmall = byId(DEFAULT_ID);
				if(aSmall.cpuRam > aRam) {
					aSmall = byId(SMALLEST_ID);
				}
				if(aSmall.cpuRam > 0 && aRam >= aSmall.cpuRam) {
					aC = new Choice(aSmall, hasGpu() ? DepthEstimator.CPU_REASON_GPU_MEMORY : DepthEstimator.CPU_REASON_NO_GPU);
				}
				else {
					aC = new Choice(null, NO_MEMORY);
				}
			}
		}
		System.out.println("AI assistant: "+(aC.model == null ? "no model can run here ("+aC.reason+")"
				: aC.model.label()+(aC.asked != null ? " (instead of "+aC.asked.label()+", which does not fit)" : "")
				+(aC.onGpu() ? " on the GPU"+aC.gpusText() : " on the CPU ("+aC.reason+")")));
		choice = aC;
		return aC;
	}

	/**
	 * The NVIDIA GPUs {index, free bytes}, the most free first; the memory of the model kept loaded counted as free on
	 * the first (unloaded before the assistant loads). null: not NVIDIA (Apple Silicon: availableGpuMemory())
	 */
	//NVIDIA cards the model may use at most, 0 = all (TDConfig.aiAssistantGpus; -Dtde.assistantGpus for the bench)
	public static volatile int maxGpus = Integer.getInteger("tde.assistantGpus", 0);

	static long[][] nvidiaFree() {
		if(isMac()) {
			return null;
		}
		java.util.List<String[]> aL = DepthEstimator.nvidiaGpus();
		if(aL.isEmpty()) {
			return null;
		}
		long[][] aG = new long[aL.size()][];
		for(int i = 0; i < aG.length; i++) {
			aG[i] = new long[] {Long.parseLong(aL.get(i)[0]), Long.parseLong(aL.get(i)[3])};
		}
		java.util.Arrays.sort(aG, (a, b) -> Long.compare(b[1], a[1]));
		if(maxGpus > 0 && aG.length > maxGpus) {
			//The settings (TDConfig.aiAssistantGpus): only the cards with the most free memory (one card, as on most
			//machines, to test it on a machine of several)
			aG = java.util.Arrays.copyOf(aG, maxGpus);
		}
		Resident aR = resident();
		if(aR != null && aR.residentAlive() && "auto".equals(aR.residentDevice())) {
			aG[0][1] += aR.residentMemory();
		}
		return aG;
	}

	/**
	 * The model on the GPU with the most free memory when it fits there, else spread over the GPUs with the most free
	 * memory (at least MIN_SHARE each, GPU_MARGIN kept on each) when their sum is enough; null: it does not fit
	 */
	static Choice onGpus(Model aM,long[][] aGpus) {
		if(aGpus == null || aGpus.length == 0) {
			return null;
		}
		long aNeed = aM.gpuMemory();
		if(aGpus[0][1] >= aNeed) {
			return new Choice(aM, null, new int[] {(int)aGpus[0][0]}, new long[] {aGpus[0][1]});
		}
		long aSum = 0;
		int n = 0;
		while(n < aGpus.length && aGpus[n][1] >= MIN_SHARE) {
			aSum += aGpus[n][1]-GPU_MARGIN;
			n++;
			if(n > 1 && aSum >= aNeed) {
				int[] aI = new int[n];
				long[] aF = new long[n];
				for(int i = 0; i < n; i++) {
					aI[i] = (int)aGpus[i][0];
					aF[i] = aGpus[i][1];
				}
				return new Choice(aM, null, aI, aF);
			}
		}
		return null;
	}

	/** On all the NVIDIA GPUs of at least MIN_SHARE free (a model chosen by the user that does not fit) */
	static Choice onAllGpus(Model aM,long[][] aGpus) {
		int n = 0;
		while(aGpus != null && n < aGpus.length && aGpus[n][1] >= MIN_SHARE) {
			n++;
		}
		if(n == 0) {
			return new Choice(aM, null);
		}
		int[] aI = new int[n];
		long[] aF = new long[n];
		for(int i = 0; i < n; i++) {
			aI[i] = (int)aGpus[i][0];
			aF[i] = aGpus[i][1];
		}
		return new Choice(aM, null, aI, aF);
	}

	/**
	 * The model advised here (the automatic choice), null: none on the GPU (the 2B + LoRA on the CPU then). May call
	 * nvidia-smi.
	 */
	public static Model advised() {
		if(!hasPython() || !hasGpu()) {
			return null;
		}
		Choice aC = advisedOn(nvidiaFree());
		return aC == null ? null : aC.model;
	}

	/**
	 * The largest of the models offered (the memory it needs, whatever the small differences of their scores) that runs
	 * here and fits in the free memory of the GPUs (aGpus: NVIDIA, the most free first, one card or spread as onGpus();
	 * null: Apple Silicon); a model not measured (Model.quality 0) is never advised. null: none fits
	 */
	static Choice advisedOn(long[][] aGpus) {
		Model[] aMs = MODELS.clone();
		java.util.Arrays.sort(aMs, (a, b) -> aGpus != null
				? Long.compare(b.cudaMemory, a.cudaMemory) : Long.compare(b.macMemory, a.macMemory));
		for(Model aM : aMs) {
			if(aM.quality <= 0 || (aM.quant > 0 && aM.lora == null && !aM.isGguf() && aGpus == null)) {
				//Not measured, or quantized by bitsandbytes without NVIDIA
				continue;
			}
			Choice aC = aGpus != null ? onGpus(aM, aGpus)
					: (aM.macMemory > 0 && availableGpuMemory() >= aM.macMemory ? new Choice(aM, null) : null);
			if(aC != null) {
				return aC;
			}
		}
		return null;
	}

	/** The model of full precision of a 4-bit one of transformers (the same files); itself when it is of full precision,
	 * has an adapter (its 4-bit base simulated where bitsandbytes does not run) or is a GGUF file (llama.cpp runs it
	 * everywhere) */
	public static Model fullOf(Model aM) {
		if(aM.quant == 0 || aM.lora != null || aM.isGguf()) {
			return aM;
		}
		for(Model aF : known()) {
			if(aF.quant == 0 && aF.dir.equals(aM.dir)) {
				return aF;
			}
		}
		return aM;
	}

	/**
	 * The 4-bit models can run on this machine: bitsandbytes needs CUDA (an NVIDIA GPU whose driver runs CUDA 12,
	 * DepthEstimator.useGpuRuntime(), cached), never on a Mac
	 */
	public static boolean quantPossible() {
		return !isMac() && DepthEstimator.useGpuRuntime();
	}

	/** The 4-bit version of a model of full precision (the same folder, no adapter: the same files for transformers,
	 * the Q4_K_M file of the Q8_0 one for llama.cpp), null: none */
	static Model quantOf(Model aM) {
		for(Model aQ : known()) {
			if(aQ.quant > 0 && aQ.lora == null && aQ.dir.equals(aM.dir)) {
				return aQ;
			}
		}
		return null;
	}

	/**
	 * The model of that id (MODELS), null for none / "" (automatic)
	 */
	public static Model byId(String aId) {
		if(aId == null || aId.isEmpty()) {
			return null;
		}
		for(Model aM : known()) {
			if(aM.id.equalsIgnoreCase(aId)) {
				return aM;
			}
		}
		return null;
	}

	/**
	 * The choice made again at the next choose() (the model of the settings changed)
	 */
	public static synchronized void reset() {
		choice = null;
	}

	/**
	 * The folder of an adapter delivered with the application (res/ai/<aName>/ of the jar, or of src/ in DEV: adapter.json
	 * + the file of its weights named by its "file", adapter.gguf (llama.cpp) or adapter.safetensors (transformers, the
	 * default), tools/assistant_bench/lora/export_adapter.py), copied into Models/<aName>/ when it is not there or
	 * another one is (its adapter.json differs: another training); the weights checked by their size and their SHA-256
	 * (adapter.json), adapter.json written last. null: not delivered here, or the copy failed
	 */
	public static synchronized File loraDir(String aTdeDir,String aName) {
		String aRes = "/com/cubaix/TDenlive/res/ai/"+aName+"/";
		File aDir = new File(DepthModel.getModelsDir(aTdeDir), aName);
		File aJson = new File(aDir, "adapter.json");
		File aWeights = null;
		File aTmp = null;
		try {
			byte[] aConf;
			try(java.io.InputStream aIS = Assistant.class.getResourceAsStream(aRes+"adapter.json")) {
				if(aIS == null) {
					System.err.println("AI assistant: adapter not delivered: "+aName);
					return null;
				}
				aConf = aIS.readAllBytes();
			}
			String aText = new String(aConf, StandardCharsets.UTF_8);
			java.util.regex.Matcher aB = java.util.regex.Pattern.compile("\"bytes\"\\s*:\\s*(\\d+)").matcher(aText);
			java.util.regex.Matcher aS = java.util.regex.Pattern.compile("\"sha256\"\\s*:\\s*\"([0-9a-f]{64})\"").matcher(aText);
			if(!aB.find() || !aS.find()) {
				System.err.println("AI assistant: adapter.json of "+aName+" without its size and SHA-256");
				return null;
			}
			long aBytes = Long.parseLong(aB.group(1));
			java.util.regex.Matcher aF = java.util.regex.Pattern.compile("\"file\"\\s*:\\s*\"([A-Za-z0-9_.-]+)\"").matcher(aText);
			String aFile = aF.find() ? aF.group(1) : "adapter.safetensors";
			aWeights = new File(aDir, aFile);
			aTmp = new File(aDir, aFile+".part");
			if(aJson.isFile() && java.util.Arrays.equals(java.nio.file.Files.readAllBytes(aJson.toPath()), aConf)
					&& aWeights.isFile() && aWeights.length() == aBytes) {
				return aDir;
			}
			aDir.mkdirs();
			aJson.delete();
			java.security.MessageDigest aMD = java.security.MessageDigest.getInstance("SHA-256");
			try(java.io.InputStream aIS = Assistant.class.getResourceAsStream(aRes+aFile);
					OutputStream aOS = new java.io.FileOutputStream(aTmp)) {
				if(aIS == null) {
					throw new java.io.IOException(aFile+" not delivered: "+aName);
				}
				byte[] aBuf = new byte[1 << 20];
				int n;
				while((n = aIS.read(aBuf)) > 0) {
					aMD.update(aBuf, 0, n);
					aOS.write(aBuf, 0, n);
				}
			}
			String aSha = java.util.HexFormat.of().formatHex(aMD.digest());
			if(aTmp.length() != aBytes || !aSha.equals(aS.group(1))) {
				aTmp.delete();
				System.err.println("AI assistant: adapter "+aName+" damaged ("+aTmp.length()+" bytes, SHA-256 "+aSha+")");
				return null;
			}
			java.nio.file.Files.move(aTmp.toPath(), aWeights.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			java.nio.file.Files.write(aJson.toPath(), aConf);
			System.out.println("AI assistant: adapter "+aName+" copied to "+aDir);
			return aDir;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			if(aTmp != null) {
				aTmp.delete();
			}
			return null;
		}
	}

	/**
	 * The files of that model are all downloaded (and the build of llama.cpp of a GGUF model installed)
	 */
	public static boolean isInstalled(Model aM,String aTdeDir) {
		return bytesToDownload(aM.getDir(aTdeDir), aM.files) == 0 && (!aM.isGguf() || LlamaCpp.isInstalled(aTdeDir));
	}

	/**
	 * Bytes to download for that model: its files, and the build of llama.cpp of a GGUF model (not its Python
	 * environment)
	 */
	public static long bytesToDownload(Model aM,String aTdeDir) {
		return bytesToDownload(aM.getDir(aTdeDir), aM.files) + (aM.isGguf() ? LlamaCpp.bytesToInstall(aTdeDir) : 0);
	}

	static long totalRam() {
		try {
			return ((com.sun.management.OperatingSystemMXBean)java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize();
		}
		catch(Throwable t) {
			return -1;
		}
	}

	final Model model;
	final boolean cpu;
	//NVIDIA GPUs used and their free memory at the choice (Choice.gpus), null: the default device
	final int[] gpus;
	final long[] gpuFree;
	//Answers of the script: {"R", text}, {"E", error code or message}, {"X", null} at its end
	final LinkedBlockingQueue<String[]> answers = new LinkedBlockingQueue<String[]>();
	volatile Process server = null;
	volatile boolean closed = false;
	Thread hook = null;
	//Stop file of the request in progress (stop())
	volatile File stopFile = null;

	public Assistant(String aTdeDir,Choice aChoice,Progress aProgress) {
		super(aTdeDir, aProgress);
		model = aChoice.model;
		cpu = !aChoice.onGpu();
		gpus = cpu ? null : aChoice.gpus;
		gpuFree = cpu ? null : aChoice.gpuFree;
	}

	/** "0,1" (--gpus of the script), null: none given */
	String gpusArg() {
		if(gpus == null) {
			return null;
		}
		StringBuilder aSB = new StringBuilder();
		for(int i = 0; i < gpus.length; i++) {
			aSB.append(i > 0 ? "," : "").append(gpus[i]);
		}
		return aSB.toString();
	}

	public Model getModel() {
		return model;
	}

	public boolean onCpu() {
		return cpu;
	}

	public void setProgress(Progress aProgress) {
		progress = aProgress;
	}

	/**
	 * Model + Python environment still to download / install (0: ready)
	 */
	public long bytesToInstall() {
		boolean aOther = System.getProperty("tde.assistantModelDir") != null;
		return (aOther ? 0 : bytesToDownload(model.getDir(tdeDir), model.files))+envBytesToInstall(tdeDir, env())
				+(usesLlama() ? LlamaCpp.bytesToInstall(tdeDir) : 0);
	}

	/**
	 * Served by llama.cpp: a GGUF model, or the folder of the benches (-Dtde.assistantModelDir) holding a .gguf file
	 * without config.json nor api.json
	 */
	boolean usesLlama() {
		String aOther = System.getProperty("tde.assistantModelDir");
		if(aOther == null) {
			return model.isGguf();
		}
		File aD = new File(aOther);
		if(new File(aD, "config.json").isFile() || new File(aD, "api.json").isFile()) {
			return false;
		}
		String[] aNs = aD.list();
		if(aNs != null) {
			for(String aN : aNs) {
				if(aN.toLowerCase().endsWith(".gguf")) {
					return true;
				}
			}
		}
		return false;
	}

	/** The light environment of the models of llama.cpp (Python and Pillow), the shared one for transformers */
	@Override
	Env env() {
		return usesLlama() ? LLAMA_ENV : SHARED;
	}

	String key() {
		return "assistant_chat.py "+model.id+" --device "+(cpu ? "cpu" : "auto")+(gpusArg() != null ? " --gpus "+gpusArg() : "");
	}

	@Override
	public String residentTag() {
		return TAG;
	}

	@Override
	public String residentDevice() {
		return cpu ? "cpu" : "auto";
	}

	@Override
	public long residentMemory() {
		return model.weights();
	}

	@Override
	public boolean residentAlive() {
		Process aP = server;
		return !closed && aP != null && aP.isAlive();
	}

	@Override
	public String residentKey() {
		return key();
	}

	@Override
	public void unload() {
		close();
		System.out.println("AI assistant: model unloaded");
	}

	@Override
	String stepKey() {
		return "Assistant.Thinking";
	}

	@Override
	void commonLine(String aL) {
		//Its own steps: Assistant.* language entries
		if(aL.startsWith("STATUS ")) {
			status("Assistant."+aL.substring(7).trim(), null, 0, 0);
			return;
		}
		super.commonLine(aL);
	}

	@Override
	boolean canceled() {
		return closed || super.canceled();
	}

	/**
	 * Install what is missing: the Python environment and the model files (resumed file by file)
	 * @return false if closed / canceled
	 */
	public boolean install() throws Exception {
		if(!installEnv() || canceled()) {
			return false;
		}
		if(usesLlama() && !LlamaCpp.install(tdeDir, new Progress() {
			@Override
			public void status(String aKey,String aDetail,long aDone,long aTotal) {
				Assistant.this.status(aKey, aDetail, aDone, aTotal);
			}
			@Override
			public boolean isCanceled() {
				return canceled();
			}
		})) {
			return false;
		}
		if(System.getProperty("tde.assistantModelDir") != null) {
			//The benches: another model, already there
			return !canceled();
		}
		Vector<String[]> aFiles = new Vector<String[]>();
		for(Object[] aF : model.files) {
			aFiles.add(new String[] {HF+model.repo+"/resolve/"+model.revision+"/"+aF[0], (String)aF[0], ""+aF[1]});
		}
		return downloadFiles(model.getDir(tdeDir), aFiles, "Assistant.Downloading") && !canceled();
	}

	/**
	 * The script is running (model loaded)
	 */
	public boolean isStarted() {
		return residentAlive();
	}

	/**
	 * Install what is missing and start the script (model loaded), if not running
	 * @return false if closed / canceled
	 */
	public synchronized boolean start() throws Exception {
		if(server != null && server.isAlive()) {
			return true;
		}
		closed = false;
		if(!install()) {
			return false;
		}
		//The model kept loaded (another one) is unloaded first, so that its memory is free
		beforeLoad(key());
		setResident(this);
		File aDir = model.getDir(tdeDir);
		//The benches: another model of the same precision (a model made for code: -Dtde.assistantModelDir=<folder>)
		if(System.getProperty("tde.assistantModelDir") != null) {
			aDir = new File(System.getProperty("tde.assistantModelDir"));
		}
		File aScript = copyScript("assistant_chat.py", aDir);
		//The LoRA adapters of the decisions (assistant_lora.py, imported by the script when an adapter is given)
		try(java.io.InputStream aIS = Assistant.class.getResourceAsStream("/com/cubaix/TDenlive/res/ai/assistant_lora.py")) {
			java.nio.file.Files.copy(aIS, new File(aDir, "assistant_lora.py").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		}
		Vector<String> aCmd = pythonCommand(aScript);
		aCmd.add("--model-dir"); aCmd.add(aDir.getAbsolutePath());
		aCmd.add("--max-tokens"); aCmd.add(""+MAX_TOKENS);
		aCmd.add("--device"); aCmd.add(cpu ? "cpu" : "auto");
		if(usesLlama()) {
			//llama.cpp: the build installed for this machine, the GGUF file of the model and its vision projector (the
			//benches: -Dtde.assistantGguf / -Dtde.assistantMmproj in their folder, else the script finds them there), the
			//context of CONTEXT_TOKENS (its cache in 8 bits)
			File aServer = LlamaCpp.server(tdeDir);
			if(aServer != null) {
				LlamaCpp.ensureVcRuntime(aServer.getParentFile());
				aCmd.add("--llama-server"); aCmd.add(aServer.getAbsolutePath());
			}
			String aGguf = System.getProperty("tde.assistantGguf");
			String aMmproj = System.getProperty("tde.assistantMmproj");
			if(System.getProperty("tde.assistantModelDir") == null) {
				aGguf = model.gguf;
				aMmproj = model.mmproj;
			}
			if(aGguf != null) {
				aCmd.add("--gguf"); aCmd.add(aGguf);
			}
			if(aMmproj != null) {
				aCmd.add("--mmproj"); aCmd.add(aMmproj);
			}
			aCmd.add("--context"); aCmd.add(""+LlamaCpp.CONTEXT);
		}
		else if(model.lora != null) {
			//The 4-bit base of its adapter: quantized by bitsandbytes on NVIDIA, else simulated (the same weights in bf16)
			aCmd.add("--quant"); aCmd.add(""+model.quant);
			aCmd.add("--simulate-quant");
		}
		else if(model.quant > 0 && !cpu) {
			aCmd.add("--quant"); aCmd.add(""+model.quant);
		}
		//An adapter trained on the decisions (tools/assistant_bench/lora): its folder (-Dtde.assistantLora: the benches), else
		//the adapter delivered with the model (Model.lora, loraDir()); every decision with it (-Dtde.assistantLoraMode=decide,
		//default: the mode measured best) or only those the model alone does not decide (arbitrate, below
		//-Dtde.assistantLoraArbP; transformers only). llama.cpp reads its adapter.gguf
		String aLora = System.getProperty("tde.assistantLora");
		if(aLora == null && model.lora != null) {
			File aLD = loraDir(tdeDir, model.lora);
			if(aLD != null) {
				aLora = aLD.getAbsolutePath();
			}
			else {
				log("LORA ADAPTER", "missing: "+model.lora+" (the model without it)");
			}
		}
		if(aLora != null) {
			aCmd.add("--lora"); aCmd.add(aLora);
			aCmd.add("--lora-mode"); aCmd.add(System.getProperty("tde.assistantLoraMode", "decide"));
			if(System.getProperty("tde.assistantLoraArbP") != null) {
				aCmd.add("--lora-arb-p"); aCmd.add(System.getProperty("tde.assistantLoraArbP"));
			}
			log("LORA ADAPTER", aLora+" ("+System.getProperty("tde.assistantLoraMode", "decide")+")");
		}
		if(gpusArg() != null) {
			aCmd.add("--gpus"); aCmd.add(gpusArg());
			if(gpus.length > 1) {
				//Spread: the part of each GPU (MiB), its free memory less the margin
				StringBuilder aSB = new StringBuilder();
				for(int i = 0; i < gpus.length; i++) {
					aSB.append(i > 0 ? "," : "").append(Math.max(0, gpuFree[i]-GPU_MARGIN)/(1024*1024));
				}
				aCmd.add("--gpu-mem"); aCmd.add(aSB.toString());
			}
		}
		answers.clear();
		ProcessBuilder aPB = scriptProcess(aCmd);
		if(usesLlama() && System.getenv("TDE_LLAMA_LOG") == null) {
			//The log of llama-server next to log/Assistant.log (written again at each start)
			log("LLAMA.CPP", String.join(" ", aCmd));
			File aLog = logFile;
			if(aLog != null) {
				aPB.environment().put("TDE_LLAMA_LOG", new File(aLog.getAbsoluteFile().getParentFile(),
						aLog.getName().replaceFirst("\\.log$", "")+".llama-server.log").getAbsolutePath());
			}
		}
		Process aP = aPB.start();
		server = aP;
		if(closed) {
			server = null;
			kill(aP);
			return false;
		}
		hook = new Thread(() -> kill(aP));
		Runtime.getRuntime().addShutdownHook(hook);
		Thread aErr = new Thread(() -> {
			try(BufferedReader aR = new BufferedReader(new InputStreamReader(aP.getErrorStream(), StandardCharsets.UTF_8))) {
				String aL;
				while((aL = aR.readLine()) != null) {
					System.err.println("[AI] "+aL);
				}
			}
			catch(Throwable t) {
			}
		}, "Assistant stderr");
		aErr.setDaemon(true);
		aErr.start();
		Thread aOut = new Thread(() -> {
			try(BufferedReader aR = new BufferedReader(new InputStreamReader(aP.getInputStream(), StandardCharsets.UTF_8))) {
				String aL;
				while((aL = aR.readLine()) != null) {
					if(aL.startsWith("TIMING ")) {
						lastTiming = aL.substring(7).trim();
					}
					else if(aL.startsWith("RESULT ")) {
						answers.add(new String[] {"R", PromptExtender.unquote(aL.substring(7).trim())});
					}
					else if(aL.startsWith("FAIL ") || aL.startsWith("ERROR ")) {
						answers.add(new String[] {"E", aL.substring(aL.indexOf(' ')+1).trim()});
					}
					else {
						try {
							commonLine(aL);
						}
						catch(Throwable t) {
							t.printStackTrace(System.err);
						}
					}
				}
			}
			catch(Throwable t) {
			}
			//Not for a script replaced since (its end would stop the requests of the new one)
			if(server == aP) {
				answers.add(new String[] {"X", null});
				residentGone(Assistant.this);
			}
		}, "Assistant stdout");
		aOut.setDaemon(true);
		aOut.start();
		return true;
	}

	/**
	 * Error of a request stopped by stop()
	 */
	public static class StoppedException extends Exception {
		private static final long serialVersionUID = 1L;
	}

	/**
	 * Answer of the model to the conversation aMessages ({role "user" | "assistant", text}) after the system prompt
	 * aSystem (starts the script if needed). aImage: a capture shown with the last message (null: none)
	 * @return the text generated, null if closed meanwhile
	 */
	public String chat(String aSystem,List<String[]> aMessages,String aImage,int aMaxTokens) throws Exception {
		return chat(aSystem, aMessages, aImage == null ? null : List.of(aImage), aMaxTokens);
	}

	//Action names allowed at the start of the step lines of the next answer (StepGrammar of assistant_chat.py), null:
	//not constrained; consumed by the next chat()
	volatile List<String> nextSteps = null;

	/** The same, the answer constrained: ANSWER / QUESTION / ACTIONS, then step lines starting with one of aSteps */
	public String chat(String aSystem,List<String[]> aMessages,List<String> aImages,int aMaxTokens,List<String> aSteps) throws Exception {
		nextSteps = aSteps;
		try {
			return chat(aSystem, aMessages, aImages, aMaxTokens);
		}
		finally {
			nextSteps = null;
		}
	}

	//Tools allowed in the line of the next answer of the executor (ExecGrammar of assistant_chat.py), null: not an
	//executor request; consumed by the next chatNow()
	volatile List<String> nextExec = null;
	//The first words allowed to the executor: STEP, DONE, FAIL, ASK, ANSWER (null: all)
	volatile List<String> nextExecHeads = null;

	/**
	 * A turn of the executor (AssistantExecutor): the answer is ONE line, STEP <tool> <parameters> (a tool of aTools),
	 * DONE, FAIL <reason> or ASK <question>; the generation stops at its end
	 */
	public String chatExec(String aSystem,String aUser,List<String> aImages,int aMaxTokens,List<String> aTools,List<String> aHeads) throws Exception {
		nextExec = aTools;
		nextExecHeads = aHeads;
		try {
			List<String[]> aMsgs = new java.util.ArrayList<String[]>();
			aMsgs.add(new String[] {"user", aUser});
			return chat(aSystem, aMsgs, aImages, aMaxTokens);
		}
		finally {
			nextExec = null;
			nextExecHeads = null;
		}
	}

	//Decision of the next request ({"type", "state", "question", "options", "image"} as JSON), null: a generation;
	//consumed by the next chatNow()
	volatile String nextDecide = null;

	/**
	 * A decision without generation (assistant_chat.py, Jevify format: the allowed answers read at the answer cue,
	 * one forward pass): aType "choice" (aOptions = Map key -> description), "noul" (yes / no: aOptions null) or
	 * "score" (aOptions = List of levels from the lowest). aImage: an image looked at (null: none)
	 * @return key -> probability, in the order of the options (noul: "1" = yes, "0" = no); null if closed meanwhile
	 */
	public java.util.LinkedHashMap<String,Double> decide(String aType,String aState,String aQuestion,Object aOptions,String aImage) throws Exception {
		StringBuilder aD = new StringBuilder("{\"type\": \"").append(aType).append("\", \"state\": \"")
			.append(PromptExtender.quote(aState)).append("\", \"question\": \"").append(PromptExtender.quote(aQuestion)).append("\"");
		if(aOptions instanceof Map) {
			aD.append(", \"options\": {");
			int i = 0;
			for(Map.Entry<?,?> aE : ((Map<?,?>)aOptions).entrySet()) {
				aD.append(i++ > 0 ? ", " : "").append("\"").append(PromptExtender.quote(String.valueOf(aE.getKey()))).append("\": \"")
					.append(PromptExtender.quote(aE.getValue() == null ? "" : String.valueOf(aE.getValue()))).append("\"");
			}
			aD.append("}");
		}
		else if(aOptions instanceof List) {
			aD.append(", \"options\": [");
			int i = 0;
			for(Object aO : (List<?>)aOptions) {
				aD.append(i++ > 0 ? ", " : "").append("\"").append(PromptExtender.quote(String.valueOf(aO))).append("\"");
			}
			aD.append("]");
		}
		if(aImage != null) {
			aD.append(", \"image\": \"").append(PromptExtender.quote(aImage)).append("\"");
		}
		aD.append("}");
		long aT0 = System.currentTimeMillis();
		nextDecide = aD.toString();
		String aR = null;
		try {
			aR = chatNow("", List.of(), null, 1);
		}
		finally {
			nextDecide = null;
			//REQUEST: the decision as sent (exact: the options of a Map printed by Java cannot be read back when their texts hold
			//", "), for the training data of the decisions (tools/assistant_bench/lora)
			log("DECISION ("+aType+") in "+(System.currentTimeMillis()-aT0)+" ms: "+aQuestion, "STATE: "+aState+"\nOPTIONS: "
					+aOptions+(aImage != null ? "\nIMAGE: "+aImage : "")+"\nPROBABILITIES: "+aR+"\nREQUEST: "+aD);
		}
		if(aR == null) {
			return null;
		}
		java.util.LinkedHashMap<String,Double> aP = new java.util.LinkedHashMap<String,Double>();
		Object aO = com.cubaix.TDenlive.model3d.Gltf.Json.parse(aR);
		if(aO instanceof Map) {
			for(Map.Entry<?,?> aE : ((Map<?,?>)aO).entrySet()) {
				aP.put(String.valueOf(aE.getKey()), ((Number)aE.getValue()).doubleValue());
			}
		}
		return aP;
	}

	//The items of the next request as a batch (a JSON list), null: not a batch; consumed by the next chatNow()
	volatile String nextBatch = null;

	/**
	 * Several requests read in one pass by the script (runBatch() of assistant_chat.py): each item a decision
	 * ({"decide": {"type", "state", "question", "options", "image"}}) or a generation (the fields of a request: "system",
	 * "messages" [{"role", "text"}], "images", "max_tokens", "exec" / "exec_heads" / "steps", "prefill" (the start of
	 * the answer), "stop" (texts that end it), "code" (the names a code may call), "parse": "python" (the code parsed into
	 * its statements), "temperature", "top_p", "seed"). The start the items share (rules, state, screenshot) is read once.
	 * @return the results in the order of the items: a decision = key -> probability (Map), a generation = its text, or
	 * {"text", "trace", "error"} when parsed; null if closed meanwhile
	 */
	@SuppressWarnings("unchecked")
	public List<Object> batch(List<Map<String,Object>> aItems) throws Exception {
		long aT0 = System.currentTimeMillis();
		String aJ = toJson(aItems);
		nextBatch = aJ;
		String aR = null;
		try {
			aR = chatNow("", List.of(), null, 1);
		}
		finally {
			nextBatch = null;
			log("BATCH of "+aItems.size()+" in "+(System.currentTimeMillis()-aT0)+" ms"+(lastTiming != null ? " ("+lastTiming+")" : ""),
					"ITEMS: "+aJ+"\nRESULTS: "+aR);
		}
		if(aR == null) {
			return null;
		}
		Object aO = com.cubaix.TDenlive.model3d.Gltf.Json.parse(aR);
		return aO instanceof List ? (List<Object>)aO : null;
	}

	/** A value as JSON: Map, List, String, Number, Boolean, null */
	public static String toJson(Object aO) {
		StringBuilder aSB = new StringBuilder();
		toJson(aO, aSB);
		return aSB.toString();
	}

	static void toJson(Object aO,StringBuilder aSB) {
		if(aO == null) {
			aSB.append("null");
		}
		else if(aO instanceof Map) {
			aSB.append("{");
			int i = 0;
			for(Map.Entry<?,?> aE : ((Map<?,?>)aO).entrySet()) {
				aSB.append(i++ > 0 ? ", " : "").append("\"").append(PromptExtender.quote(String.valueOf(aE.getKey()))).append("\": ");
				toJson(aE.getValue(), aSB);
			}
			aSB.append("}");
		}
		else if(aO instanceof List) {
			aSB.append("[");
			int i = 0;
			for(Object aX : (List<?>)aO) {
				aSB.append(i++ > 0 ? ", " : "");
				toJson(aX, aSB);
			}
			aSB.append("]");
		}
		else if(aO instanceof Number || aO instanceof Boolean) {
			aSB.append(aO);
		}
		else {
			aSB.append("\"").append(PromptExtender.quote(String.valueOf(aO))).append("\"");
		}
	}

	/** The same with several images (in their order, with the last message) */
	public String chat(String aSystem,List<String[]> aMessages,List<String> aImages,int aMaxTokens) throws Exception {
		long aT0 = System.currentTimeMillis();
		StringBuilder aIn = new StringBuilder("--- SYSTEM ("+aSystem.length()+" characters)\n").append(aSystem).append("\n");
		for(String[] aM : aMessages) {
			aIn.append("--- ").append(aM[0].toUpperCase()).append("\n").append(aM[1]).append("\n");
		}
		if(aImages != null) {
			for(String aI : aImages) {
				aIn.append("--- IMAGE ").append(aI).append("\n");
			}
		}
		log("MODEL REQUEST ("+(model != null ? model.id : "?")+")", aIn.toString());
		lastTiming = null;
		String aR = null;
		try {
			aR = chatNow(aSystem, aMessages, aImages, aMaxTokens);
			return aR;
		}
		catch(StoppedException e) {
			aR = "(stopped)";
			throw e;
		}
		catch(Exception e) {
			aR = "(failed: "+e.getMessage()+")";
			throw e;
		}
		finally {
			log("MODEL ANSWER in "+String.format("%.1f", (System.currentTimeMillis()-aT0)/1000.0)+" s"
					+(lastTiming != null ? " ("+lastTiming+")" : ""), aR == null ? "(none)" : aR);
		}
	}

	//Last TIMING line of the script: tokens of the prompt (read from the prefix cache), durations
	volatile String lastTiming = null;

	//log/Assistant.log (next to log/3De.log in the development folder, else in <tdeDir>/log), made again at each
	//start of the application: every input and output of the chat, to read the whole process again
	static File logFile = null;
	static final Object LOG_LOCK = new Object();

	/** A section of log/Assistant.log: its title with the time, then its text */
	public static void log(String aTitle,String aText) {
		synchronized(LOG_LOCK) {
			try {
				boolean aNew = logFile == null;
				if(aNew && System.getProperty("tde.assistantLog") != null) {
					//Its own file (two benches at the same time)
					logFile = new File(System.getProperty("tde.assistantLog"));
				}
				else if(aNew) {
					File aDir = new File("../log");
					if(!aDir.isDirectory()) {
						aDir = new File(System.getProperty("user.home"), "3Denlive/log");
						aDir.mkdirs();
					}
					logFile = new File(aDir, "Assistant.log");
				}
				String aImages = imageCopies(aText);
				try(java.io.Writer aW = new java.io.OutputStreamWriter(new java.io.FileOutputStream(logFile, !aNew), StandardCharsets.UTF_8)) {
					aW.write("\n===== "+new java.text.SimpleDateFormat("HH:mm:ss.SSS").format(new java.util.Date())+" "+aTitle+"\n");
					if(aText != null && !aText.isEmpty()) {
						aW.write(aText);
						aW.write(aText.endsWith("\n") ? "" : "\n");
					}
					if(aImages != null) {
						aW.write("IMAGES: "+aImages+"\n");
					}
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
	}

	//The images of the assistant named by a section of the log (screenshots, checks: files of the temporary folder written
	//again at each request) copied into the folder -Dtde.assistantImageLog (the real benches: the images of the case, kept
	//with its log), named by the hash of their content: the exact image of each decision for the training data
	static final java.util.regex.Pattern IMAGE_PATH = java.util.regex.Pattern.compile("(/[^\\s\"]*3De_assistant_[^\\s\"]*\\.png)");

	/** "path=file path=file" of the images named by aText, copied (null: none, or no folder given) */
	static String imageCopies(String aText) {
		String aDir = System.getProperty("tde.assistantImageLog");
		if(aDir == null || aText == null || !aText.contains("3De_assistant_")) {
			return null;
		}
		StringBuilder aSB = new StringBuilder();
		java.util.Set<String> aSeen = new java.util.HashSet<String>();
		java.util.regex.Matcher aM = IMAGE_PATH.matcher(aText);
		while(aM.find()) {
			String aPath = aM.group(1);
			if(!aSeen.add(aPath)) {
				continue;
			}
			try {
				File aF = new File(aPath);
				if(!aF.isFile()) {
					continue;
				}
				byte[] aBytes = java.nio.file.Files.readAllBytes(aF.toPath());
				byte[] aH = java.security.MessageDigest.getInstance("SHA-1").digest(aBytes);
				StringBuilder aName = new StringBuilder();
				for(int i = 0;i < 8;i++) {
					aName.append(String.format("%02x", aH[i]));
				}
				aName.append(".png");
				File aD = new File(aDir);
				aD.mkdirs();
				File aOut = new File(aD, aName.toString());
				if(!aOut.exists()) {
					java.nio.file.Files.write(aOut.toPath(), aBytes);
				}
				aSB.append(aSB.length() > 0 ? " " : "").append(aPath).append('=').append(aName);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		return aSB.length() > 0 ? aSB.toString() : null;
	}

	String chatNow(String aSystem,List<String[]> aMessages,List<String> aImages,int aMaxTokens) throws Exception {
		if(!start()) {
			return null;
		}
		File aStop = File.createTempFile("3De_assistant_", ".stop");
		aStop.delete();
		stopFile = aStop;
		try {
			StringBuilder aReq = new StringBuilder();
			aReq.append("{\"system\": \"").append(PromptExtender.quote(aSystem)).append("\", \"messages\": [");
			for(int i = 0;i < aMessages.size();i++) {
				String[] aM = aMessages.get(i);
				aReq.append(i > 0 ? ", " : "").append("{\"role\": \"").append(aM[0]).append("\", \"text\": \"")
					.append(PromptExtender.quote(aM[1])).append("\"}");
			}
			aReq.append("], \"max_tokens\": ").append(aMaxTokens > 0 ? aMaxTokens : MAX_TOKENS);
			aReq.append(", \"stop_file\": \"").append(PromptExtender.quote(aStop.getAbsolutePath())).append("\"");
			if(nextDecide != null) {
				aReq.append(", \"decide\": ").append(nextDecide);
			}
			if(nextBatch != null) {
				aReq.append(", \"batch\": ").append(nextBatch);
			}
			List<String> aExec = nextExec;
			if(aExec != null && !aExec.isEmpty()) {
				aReq.append(", \"exec\": [");
				for(int i = 0;i < aExec.size();i++) {
					aReq.append(i > 0 ? ", " : "").append("\"").append(PromptExtender.quote(aExec.get(i))).append("\"");
				}
				aReq.append("]");
				List<String> aHeads = nextExecHeads;
				if(aHeads != null && !aHeads.isEmpty()) {
					aReq.append(", \"exec_heads\": [");
					for(int i = 0;i < aHeads.size();i++) {
						aReq.append(i > 0 ? ", " : "").append("\"").append(PromptExtender.quote(aHeads.get(i))).append("\"");
					}
					aReq.append("]");
				}
			}
			List<String> aSteps = nextSteps;
			if(aExec == null && aSteps != null && !aSteps.isEmpty()) {
				aReq.append(", \"steps\": [");
				for(int i = 0;i < aSteps.size();i++) {
					aReq.append(i > 0 ? ", " : "").append("\"").append(PromptExtender.quote(aSteps.get(i))).append("\"");
				}
				aReq.append("]");
			}
			if(aImages != null && !aImages.isEmpty()) {
				aReq.append(", \"images\": [");
				for(int i = 0;i < aImages.size();i++) {
					aReq.append(i > 0 ? ", " : "").append("\"").append(PromptExtender.quote(aImages.get(i))).append("\"");
				}
				aReq.append("]");
			}
			aReq.append("}\n");
			Process aP = server;
			if(aP == null) {
				return null;
			}
			OutputStream aOS = aP.getOutputStream();
			synchronized(aOS) {
				aOS.write(aReq.toString().getBytes(StandardCharsets.UTF_8));
				aOS.flush();
			}
			while(!closed) {
				String[] aA = answers.poll(300, TimeUnit.MILLISECONDS);
				if(aA == null) {
					continue;
				}
				if("R".equals(aA[0])) {
					return aA[1];
				}
				if("E".equals(aA[0])) {
					if("STOPPED".equals(aA[1])) {
						throw new StoppedException();
					}
					throw new GenerationException(aA[1]);
				}
				throw new Exception("The assistant stopped (see log/3De.log)");
			}
			return null;
		}
		finally {
			stopFile = null;
			aStop.delete();
		}
	}

	/**
	 * Stop the request in progress (the model stays loaded)
	 */
	public void stopRequest() {
		File aF = stopFile;
		if(aF != null) {
			try {
				aF.createNewFile();
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
	}

	/**
	 * Stop the script (and free its memory)
	 */
	public void close() {
		closed = true;
		residentGone(this);
		Process aP = server;
		server = null;
		if(aP != null) {
			kill(aP);
			try {
				aP.waitFor(10, TimeUnit.SECONDS);
			}
			catch(InterruptedException e) {
			}
		}
		if(hook != null) {
			try {
				Runtime.getRuntime().removeShutdownHook(hook);
			}
			catch(Throwable t) {
			}
			hook = null;
		}
	}
}
