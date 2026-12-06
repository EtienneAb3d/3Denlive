package com.cubaix.TDenlive.ai;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Vector;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.cubaix.TDenlive.depth.DepthEstimator;
import com.cubaix.TDenlive.depth.DepthModel;

/**
 * Vision language model of the AI assistant of the main window (GUI/AssistantGUI): a Qwen3-VL Instruct model
 * (Apache-2.0, multilingual) chosen at the start of the application for the machine (choose(): the largest of
 * MODELS whose memory fits in the free GPU memory, else the smallest on the CPU when there is enough RAM, else
 * none: the chat is disabled). Run by res/ai/assistant_chat.py (transformers, shared Python environment, bf16 on
 * CUDA / MPS / CPU), kept loaded between the requests (PythonAI.Resident, tag TAG): one JSON line per request on
 * its stdin, RESULT / FAIL lines on its stdout. The 4B model is the one of the prompt rewriting (PromptExtender):
 * same folder, downloaded once.
 */
public class Assistant extends PythonAI implements PythonAI.Resident {
	static final long GB = 1024L*1024*1024;

	/**
	 * A Qwen3-VL model: repository, folder in Models/, files {name, size}, GPU memory wanted (NVIDIA / Apple Silicon),
	 * runs on the CPU (RAM wanted, 0: never)
	 */
	public static class Model {
		public final String id;
		public final String repo;
		final String dir;
		final Object[][] files;
		final long cudaMemory;
		final long macMemory;
		final long cpuRam;

		Model(String aId,String aRepo,String aDir,Object[][] aFiles,long aCuda,long aMac,long aCpuRam) {
			id = aId;
			repo = aRepo;
			dir = aDir;
			files = aFiles;
			cudaMemory = aCuda;
			macMemory = aMac;
			cpuRam = aCpuRam;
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

	static final Object[][] COMMON_FILES = {
		{"chat_template.json", 0L},
		{"config.json", 0L},
		{"generation_config.json", 0L},
		{"merges.txt", 1671839L},
		{"preprocessor_config.json", 0L},
		{"tokenizer.json", 7032403L},
		{"tokenizer_config.json", 0L},
		{"vocab.json", 2776833L},
	};

	static Object[][] files(Object[]... aWeights) {
		Object[][] aF = new Object[COMMON_FILES.length+aWeights.length][];
		System.arraycopy(COMMON_FILES, 0, aF, 0, COMMON_FILES.length);
		System.arraycopy(aWeights, 0, aF, COMMON_FILES.length, aWeights.length);
		return aF;
	}

	//Largest first; memory = bf16 weights + the context of a request (documentation + controls: about 10 k tokens)
	public static final Model[] MODELS = {
		new Model("8B", "Qwen/Qwen3-VL-8B-Instruct", "Qwen3-VL-8B-Instruct", files(
				new Object[] {"model.safetensors.index.json", 0L},
				new Object[] {"model-00001-of-00004.safetensors", 4902275944L},
				new Object[] {"model-00002-of-00004.safetensors", 4915962496L},
				new Object[] {"model-00003-of-00004.safetensors", 4999831048L},
				new Object[] {"model-00004-of-00004.safetensors", 2716270024L}),
				20*GB, 21*GB, 0),
		//The model of PromptExtender (same folder)
		new Model("4B", PromptExtender.REPO, PromptExtender.DIR, PromptExtender.FILES, 10*GB, 11*GB, 0),
		new Model("2B", "Qwen/Qwen3-VL-2B-Instruct", "Qwen3-VL-2B-Instruct", files(
				new Object[] {"model.safetensors", 4255140312L}),
				6*GB, 7*GB, 12*GB),
	};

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

		public Choice(Model aModel,String aReason) {
			model = aModel;
			reason = aReason;
		}

		public boolean onGpu() {
			return model != null && reason == null;
		}
	}

	public static final String NO_PYTHON = "NoPython";
	public static final String NO_MEMORY = "NoMemory";

	static volatile Choice choice = null;

	/**
	 * The model for this machine, chosen once (may call nvidia-smi: not on the UI thread)
	 */
	public static synchronized Choice choose() {
		return choose(null);
	}

	/**
	 * The model of this machine: the largest that fits in the free GPU memory, an installed one first (aTdeDir not
	 * null: a model already downloaded that fits is taken before a larger one to download; the free memory changes
	 * from one start to the next, and the 8B was asked to download while the 4B was there)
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
		if(!hasPython()) {
			aC = new Choice(null, NO_PYTHON);
		}
		else if(aForced != null) {
			aC = new Choice(aForced, hasGpu() ? null : DepthEstimator.CPU_REASON_NO_GPU);
		}
		else {
			aC = null;
			if(hasGpu()) {
				long aFree = availableGpuMemory();
				for(Model aM : MODELS) {
					if(aFree >= aM.gpuMemory()) {
						if(aC == null) {
							aC = new Choice(aM, null);
						}
						if(aTdeDir != null && bytesToDownload(aM.getDir(aTdeDir), aM.files) == 0) {
							aC = new Choice(aM, null);
							break;
						}
					}
				}
			}
			if(aC == null) {
				long aRam = totalRam();
				Model aSmall = MODELS[MODELS.length-1];
				if(aSmall.cpuRam > 0 && aRam >= aSmall.cpuRam) {
					aC = new Choice(aSmall, hasGpu() ? DepthEstimator.CPU_REASON_GPU_MEMORY : DepthEstimator.CPU_REASON_NO_GPU);
				}
				else {
					aC = new Choice(null, NO_MEMORY);
				}
			}
		}
		System.out.println("AI assistant: "+(aC.model == null ? "no model can run here ("+aC.reason+")"
				: aC.model.repo+(aC.onGpu() ? " on the GPU" : " on the CPU ("+aC.reason+")")));
		choice = aC;
		return aC;
	}

	/**
	 * The model of that id (MODELS), null for none / "" (automatic)
	 */
	public static Model byId(String aId) {
		if(aId == null || aId.isEmpty()) {
			return null;
		}
		for(Model aM : MODELS) {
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
	 * The files of that model are all downloaded
	 */
	public static boolean isInstalled(Model aM,String aTdeDir) {
		return bytesToDownload(aM.getDir(aTdeDir), aM.files) == 0;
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
		return bytesToDownload(model.getDir(tdeDir), model.files)+envBytesToInstall(tdeDir, SHARED);
	}

	String key() {
		return "assistant_chat.py "+model.id+" --device "+(cpu ? "cpu" : "auto");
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
		Vector<String[]> aFiles = new Vector<String[]>();
		for(Object[] aF : model.files) {
			aFiles.add(new String[] {HF+model.repo+"/resolve/main/"+aF[0], (String)aF[0], ""+aF[1]});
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
		File aScript = copyScript("assistant_chat.py", aDir);
		Vector<String> aCmd = pythonCommand(aScript);
		aCmd.add("--model-dir"); aCmd.add(aDir.getAbsolutePath());
		aCmd.add("--max-tokens"); aCmd.add(""+MAX_TOKENS);
		aCmd.add("--device"); aCmd.add(cpu ? "cpu" : "auto");
		answers.clear();
		Process aP = scriptProcess(aCmd).start();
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
				if(aNew) {
					File aDir = new File("../log");
					if(!aDir.isDirectory()) {
						aDir = new File(System.getProperty("user.home"), "3Denlive/log");
						aDir.mkdirs();
					}
					logFile = new File(aDir, "Assistant.log");
				}
				try(java.io.Writer aW = new java.io.OutputStreamWriter(new java.io.FileOutputStream(logFile, !aNew), StandardCharsets.UTF_8)) {
					aW.write("\n===== "+new java.text.SimpleDateFormat("HH:mm:ss.SSS").format(new java.util.Date())+" "+aTitle+"\n");
					if(aText != null && !aText.isEmpty()) {
						aW.write(aText);
						aW.write(aText.endsWith("\n") ? "" : "\n");
					}
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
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
