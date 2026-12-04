package com.cubaix.TDenlive.depth;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.zip.Inflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * ONNX Runtime with DirectML (Direct3D 12) on Windows x64: the GPUs of any vendor (NVIDIA, AMD, Intel, integrated
 * ones too) with the drivers already installed, without CUDA. Used when the CUDA build can't be (no NVIDIA card,
 * or a driver too old for CUDA 12: DepthEstimator.useGpuRuntime()).
 * The Java builds of ONNX Runtime have no DirectML: its Windows natives come from the NuGet packages of Microsoft
 * (Microsoft.ML.OnnxRuntime.DirectML 1.24.4, the last one, and Microsoft.AI.DirectML), only the DLLs needed taken from
 * them by HTTP ranges (the DirectML package holds 200 MB for all the architectures), checked by SHA-256; the Java API
 * is the jar 1.24.3 of Maven Central (its JNI library with the 1.24.4 core: checked), loaded by its own class loader
 * with onnxruntime.native.path = the folder of these DLLs (in the child JVMs of DepthEstimator / Inpainter only:
 * one ONNX Runtime per process). The models go through OnnxFix (constructions DirectML computes wrongly).
 * The device (each DirectML GPU, or the CPU) is chosen per model by a measure at its first loading: the same input
 * computed on the CPU and on each GPU with enough memory, a GPU kept only when its result is the one of the CPU and
 * it is faster (an integrated GPU may be slower than the CPU: Intel HD 520 against an i5-6200U, 5.5 s against 3.7 s
 * for Depth Anything Small, but 680 against 740 ms for a tile of iw3); remembered in devices.properties.
 * Measured (i5-6200U, GeForce 940M 2 GB, driver 388.73 without CUDA 12): iw3 tile 512 740 ms CPU / 360 ms 940M,
 * Depth Anything Small 924 x 518 3.7 s / 2.3 s, results equal to the CPU within 1e-4.
 */
public class OrtDirectML {
	static final String VERSION = "1.24.4";
	static final String JAR_VERSION = "1.24.3";
	static final String JAR_URL = DepthEstimator.MAVEN+"onnxruntime/"+JAR_VERSION+"/onnxruntime-"+JAR_VERSION+".jar";
	static final long JAR_SIZE = 39883073L;
	static final String JAR_SHA = "ca7664d1bec1527606629cdae0803beb124ef47cadd90e2f0201b092141ec107";
	static final String NUGET = "https://api.nuget.org/v3-flatcontainer/";
	static final String ORT_PKG = NUGET+"microsoft.ml.onnxruntime.directml/1.24.4/microsoft.ml.onnxruntime.directml.1.24.4.nupkg";
	static final String DML_PKG = NUGET+"microsoft.ai.directml/1.15.4/microsoft.ai.directml.1.15.4.nupkg";
	/** Natives: file, source (package URL, or null: the jar), entry, size, SHA-256 */
	static final Object[][] NATIVES = {
		{"onnxruntime.dll", ORT_PKG, "runtimes/win-x64/native/onnxruntime.dll", 17328152L, "e7eedec6a6f26dc39dc948276a75ef6d2bee3fff944d874ceed0bbd3b97bff40"},
		{"onnxruntime_providers_shared.dll", ORT_PKG, "runtimes/win-x64/native/onnxruntime_providers_shared.dll", 22040L, "265c8daf29637cb259cac8be9f08f2cd45f3883f0f0e4949cbfddd5b4cbec3b6"},
		{"DirectML.dll", DML_PKG, "bin/x64-win/DirectML.dll", 18527776L, "9c9e6d822561c6c41b90e6994b3e8857cf1d66dbfb1e0c4c799c7c89b4e92da1"},
		{"onnxruntime4j_jni.dll", null, "ai/onnxruntime/native/win-x64/onnxruntime4j_jni.dll", 92704L, "22c101a9c74c5baa0e74ca33150980799f1a76d267ea77a996655c2b1f680b02"},
	};
	//Compressed bytes of the DLLs taken from the packages (about, for the size shown before the download)
	static final long NATIVES_DOWNLOAD = 15L*1024*1024;

	/**
	 * Windows x64 without a usable CUDA: DirectML (-Dtde.directml=off: the standard runtime, CPU only)
	 */
	public static boolean isWanted() {
		String aOs = System.getProperty("os.name").toLowerCase();
		String aArch = System.getProperty("os.arch").toLowerCase();
		return aOs.contains("windows") && (aArch.equals("amd64") || aArch.equals("x86_64"))
				&& !"off".equals(System.getProperty("tde.directml"))
				&& !DepthEstimator.useGpuRuntime();
	}

	public static File dir(String aTdeDir) {
		return new File(DepthModel.getModelsDir(aTdeDir), "OrtDirectML-"+VERSION);
	}

	static File jar(String aTdeDir) {
		return new File(dir(aTdeDir), "onnxruntime-"+JAR_VERSION+".jar");
	}

	public static boolean isInstalled(String aTdeDir) {
		if(!(jar(aTdeDir).isFile() && jar(aTdeDir).length() == JAR_SIZE)) {
			return false;
		}
		for(Object[] aN : NATIVES) {
			File aF = new File(dir(aTdeDir), (String)aN[0]);
			if(!(aF.isFile() && aF.length() == (Long)aN[3])) {
				return false;
			}
		}
		return true;
	}

	/** Bytes to download (about) */
	public static long downloadSize() {
		return JAR_SIZE+NATIVES_DOWNLOAD;
	}

	/**
	 * Download of the jar and of the DLLs (progress over all of them)
	 * @return false if canceled
	 */
	public static boolean install(String aTdeDir,Downloader.Progress aProgress) throws Exception {
		File aDir = dir(aTdeDir);
		aDir.mkdirs();
		long aTotal = downloadSize();
		long[] aDone = {0};
		Downloader.Progress aSub = aProgress == null ? null : new Downloader.Progress() {
			@Override
			public void downloaded(long aD,long aT) {
				aProgress.downloaded(aDone[0]+aD, aTotal);
			}
			@Override
			public boolean isCanceled() {
				return aProgress.isCanceled();
			}
		};
		File aJar = jar(aTdeDir);
		if(!(aJar.isFile() && aJar.length() == JAR_SIZE)) {
			if(!Downloader.download(JAR_URL, aJar, JAR_SIZE, aSub)) {
				return false;
			}
			if(!JAR_SHA.equals(sha256(aJar))) {
				aJar.delete();
				throw new Exception("ONNX Runtime DirectML: unexpected content of "+aJar.getName());
			}
		}
		aDone[0] = JAR_SIZE;
		Map<String,Map<String,long[]>> aDirs = new HashMap<String,Map<String,long[]>>();
		for(Object[] aN : NATIVES) {
			File aF = new File(aDir, (String)aN[0]);
			if(aF.isFile() && aF.length() == (Long)aN[3]) {
				continue;
			}
			File aPart = new File(aDir, aN[0]+".part");
			String aUrl = (String)aN[1];
			if(aUrl == null) {
				try(ZipFile aZ = new ZipFile(aJar)) {
					ZipEntry aE = aZ.getEntry((String)aN[2]);
					if(aE == null) {
						throw new Exception("ONNX Runtime DirectML: "+aN[2]+" missing in the jar");
					}
					try(InputStream aIS = aZ.getInputStream(aE)) {
						Files.copy(aIS, aPart.toPath(), StandardCopyOption.REPLACE_EXISTING);
					}
				}
			}
			else {
				Map<String,long[]> aCD = aDirs.get(aUrl);
				if(aCD == null) {
					aCD = centralDirectory(aUrl);
					aDirs.put(aUrl, aCD);
				}
				long[] aE = aCD.get((String)aN[2]);
				if(aE == null) {
					throw new Exception("ONNX Runtime DirectML: "+aN[2]+" missing in "+aUrl);
				}
				if(!extractRemote(aUrl, aE, aPart, aSub)) {
					aPart.delete();
					return false;
				}
				aDone[0] += aE[1];
			}
			if(aPart.length() != (Long)aN[3] || !aN[4].equals(sha256(aPart))) {
				aPart.delete();
				throw new Exception("ONNX Runtime DirectML: unexpected content of "+aN[0]);
			}
			Files.move(aPart.toPath(), aF.toPath(), StandardCopyOption.REPLACE_EXISTING);
			System.out.println("ONNX Runtime DirectML: "+aN[0]+" installed");
		}
		return true;
	}

	static String sha256(File aF) throws Exception {
		MessageDigest aMD = MessageDigest.getInstance("SHA-256");
		try(InputStream aIS = new FileInputStream(aF)) {
			byte[] aBuf = new byte[1 << 16];
			int aN;
			while((aN = aIS.read(aBuf)) > 0) {
				aMD.update(aBuf, 0, aN);
			}
		}
		StringBuilder aSB = new StringBuilder();
		for(byte aB : aMD.digest()) {
			aSB.append(String.format("%02x", aB & 0xFF));
		}
		return aSB.toString();
	}

	static HttpClient client() {
		return HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(30)).build();
	}

	/** Bytes aFrom..aTo (included) of aUrl */
	static byte[] range(String aUrl,long aFrom,long aTo) throws Exception {
		HttpRequest aReq = HttpRequest.newBuilder(URI.create(aUrl)).header("User-Agent", "3Denlive")
				.header("Range", "bytes="+aFrom+"-"+aTo).GET().build();
		HttpResponse<byte[]> aResp = client().send(aReq, HttpResponse.BodyHandlers.ofByteArray());
		if(aResp.statusCode() != 206) {
			throw new Exception("HTTP "+aResp.statusCode()+" for a range of "+aUrl);
		}
		return aResp.body();
	}

	static long length(String aUrl) throws Exception {
		HttpRequest aReq = HttpRequest.newBuilder(URI.create(aUrl)).header("User-Agent", "3Denlive")
				.method("HEAD", HttpRequest.BodyPublishers.noBody()).build();
		HttpResponse<Void> aResp = client().send(aReq, HttpResponse.BodyHandlers.discarding());
		if(aResp.statusCode() != 200) {
			throw new Exception("HTTP "+aResp.statusCode()+": "+aUrl);
		}
		return aResp.headers().firstValueAsLong("Content-Length").orElseThrow();
	}

	static int u16(byte[] aB,int aP) {
		return (aB[aP] & 0xFF) | (aB[aP+1] & 0xFF) << 8;
	}

	static long u32(byte[] aB,int aP) {
		return (u16(aB, aP) | (long)u16(aB, aP+2) << 16) & 0xFFFFFFFFL;
	}

	/**
	 * Central directory of a remote zip (end record in its last 64 KB): entry name -> {method, compressed size,
	 * size, offset of the local header}
	 */
	static Map<String,long[]> centralDirectory(String aUrl) throws Exception {
		long aLen = length(aUrl);
		long aFrom = Math.max(0, aLen-66000);
		byte[] aTail = range(aUrl, aFrom, aLen-1);
		int aEnd = -1;
		for(int i = aTail.length-22;i >= 0;i--) {
			if(u32(aTail, i) == 0x06054b50L) {
				aEnd = i;
				break;
			}
		}
		if(aEnd < 0) {
			throw new Exception("Not a zip: "+aUrl);
		}
		long aCdSize = u32(aTail, aEnd+12);
		long aCdOff = u32(aTail, aEnd+16);
		byte[] aCd = aCdOff >= aFrom ? java.util.Arrays.copyOfRange(aTail, (int)(aCdOff-aFrom), (int)(aCdOff-aFrom+aCdSize))
				: range(aUrl, aCdOff, aCdOff+aCdSize-1);
		Map<String,long[]> aMap = new HashMap<String,long[]>();
		int aP = 0;
		while(aP+46 <= aCd.length && u32(aCd, aP) == 0x02014b50L) {
			int aMethod = u16(aCd, aP+10);
			long aCSize = u32(aCd, aP+20);
			long aSize = u32(aCd, aP+24);
			int aNL = u16(aCd, aP+28), aEL = u16(aCd, aP+30), aCL = u16(aCd, aP+32);
			long aOff = u32(aCd, aP+42);
			String aName = new String(aCd, aP+46, aNL, java.nio.charset.StandardCharsets.UTF_8);
			aMap.put(aName, new long[] {aMethod, aCSize, aSize, aOff});
			aP += 46+aNL+aEL+aCL;
		}
		return aMap;
	}

	/**
	 * One entry of a remote zip into aOut (stored or deflated)
	 * @return false if canceled
	 */
	static boolean extractRemote(String aUrl,long[] aE,File aOut,Downloader.Progress aProgress) throws Exception {
		byte[] aLocal = range(aUrl, aE[3], aE[3]+29);
		if(u32(aLocal, 0) != 0x04034b50L) {
			throw new Exception("Bad zip entry in "+aUrl);
		}
		long aData = aE[3]+30+u16(aLocal, 26)+u16(aLocal, 28);
		HttpRequest aReq = HttpRequest.newBuilder(URI.create(aUrl)).header("User-Agent", "3Denlive")
				.header("Range", "bytes="+aData+"-"+(aData+aE[1]-1)).GET().build();
		HttpResponse<InputStream> aResp = client().send(aReq, HttpResponse.BodyHandlers.ofInputStream());
		if(aResp.statusCode() != 206) {
			aResp.body().close();
			throw new Exception("HTTP "+aResp.statusCode()+" for a range of "+aUrl);
		}
		Inflater aInf = aE[0] == 8 ? new Inflater(true) : null;
		long aDone = 0, aLast = 0;
		try(InputStream aIS = aResp.body(); OutputStream aOS = new FileOutputStream(aOut)) {
			byte[] aBuf = new byte[1 << 16];
			byte[] aOutBuf = new byte[1 << 18];
			int aN;
			while((aN = aIS.read(aBuf)) > 0) {
				if(aProgress != null && aProgress.isCanceled()) {
					return false;
				}
				aDone += aN;
				if(aInf == null) {
					aOS.write(aBuf, 0, aN);
				}
				else {
					aInf.setInput(aBuf, 0, aN);
					int aM;
					while((aM = aInf.inflate(aOutBuf)) > 0) {
						aOS.write(aOutBuf, 0, aM);
					}
				}
				long aNow = System.currentTimeMillis();
				if(aProgress != null && aNow-aLast > 200) {
					aLast = aNow;
					aProgress.downloaded(aDone, aE[1]);
				}
			}
		}
		finally {
			if(aInf != null) {
				aInf.end();
			}
		}
		return true;
	}

	/**
	 * Class loader of the DirectML runtime (child JVMs): its natives taken from the folder of the DLLs
	 */
	static ClassLoader loader(String aTdeDir) throws Exception {
		System.setProperty("onnxruntime.native.path", dir(aTdeDir).getAbsolutePath());
		return new URLClassLoader(new URL[] {jar(aTdeDir).toURI().toURL()}, OrtDirectML.class.getClassLoader());
	}

	static List<Object[]> windowsGpus = null;

	/**
	 * The graphics cards of Windows (display adapters of the registry, without loading ONNX Runtime): {name, dedicated
	 * memory in bytes (Long, -1 unknown)} each; an integrated GPU reports a small part of the RAM
	 */
	public static synchronized List<Object[]> windowsGpus() {
		if(windowsGpus != null) {
			return windowsGpus;
		}
		List<Object[]> aL = new ArrayList<Object[]>();
		try {
			//Not "/s": the subkeys of the drivers hold hundreds of KB (20 s, minutes on a busy machine); one query per
			//adapter (0000, 0001...), about 0.1 s each
			String aClass = "HKLM\\SYSTEM\\CurrentControlSet\\Control\\Class\\{4d36e968-e325-11ce-bfc1-08002be10318}";
			StringBuilder aSB = new StringBuilder();
			for(String aLine : DepthEstimator.run("reg", "query", aClass).split("\\R")) {
				int aI = aLine.lastIndexOf('\\');
				if(aLine.startsWith("HKEY_") && aI > 0 && aLine.substring(aI+1).matches("\\d{4}")) {
					aSB.append(DepthEstimator.run("reg", "query", aClass+"\\"+aLine.substring(aI+1))).append('\n');
				}
			}
			String aOut = aSB.toString();
			String aName = null;
			long aMem = -1, aQw = -1;
			for(String aLine : (aOut+"\nHKEY_END").split("\\R")) {
				if(aLine.startsWith("HKEY_")) {
					if(aName != null) {
						aL.add(new Object[] {aName, aQw > 0 ? aQw : aMem});
					}
					aName = null;
					aMem = -1;
					aQw = -1;
					continue;
				}
				String[] aF = aLine.trim().split("\\s{2,}|\\t");
				if(aF.length < 3) {
					continue;
				}
				try {
					if(aF[0].equals("DriverDesc")) {
						aName = aF[2].trim();
					}
					else if(aF[0].equals("HardwareInformation.qwMemorySize")) {
						aQw = Long.parseUnsignedLong(aF[2].trim().replaceFirst("^0x", ""), 16);
					}
					else if(aF[0].equals("HardwareInformation.MemorySize")) {
						String aV = aF[2].trim();
						if(aF[1].equals("REG_BINARY")) {
							//Little endian bytes
							long aX = 0;
							for(int i = aV.length()-2;i >= 0;i -= 2) {
								aX = aX << 8 | Long.parseLong(aV.substring(i, i+2), 16);
							}
							aMem = aX;
						}
						else {
							aMem = Long.parseUnsignedLong(aV.replaceFirst("^0x", ""), 16);
						}
					}
				}
				catch(Throwable t) {
					//A value of another form: ignored
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		windowsGpus = aL;
		return aL;
	}

	/** Result of choose(): the session (null: none on a GPU, the caller makes its CPU one), where, why */
	public static class Choice {
		public Object session = null;
		public String device = null;
		public String cpuReason = null;
		public long gpuMemory = -1;
	}

	static Object call(Object aO,String aName,Object... aArgs) throws Exception {
		for(Method aM : aO.getClass().getMethods()) {
			if(!aM.getName().equals(aName) || aM.getParameterCount() != aArgs.length) {
				continue;
			}
			//The overload whose parameters take the arguments (Result.get(int) / get(String)...)
			boolean aOk = true;
			Class<?>[] aTypes = aM.getParameterTypes();
			for(int i = 0;i < aArgs.length && aOk;i++) {
				Class<?> aT = aTypes[i];
				if(aT.isPrimitive()) {
					aT = aT == int.class ? Integer.class : aT == long.class ? Long.class : aT == boolean.class ? Boolean.class
							: aT == float.class ? Float.class : aT == double.class ? Double.class : aT;
				}
				aOk = aArgs[i] == null || aT.isInstance(aArgs[i]);
			}
			if(aOk) {
				return DepthEstimator.invoke(aM, aO, aArgs);
			}
		}
		throw new NoSuchMethodException(aName);
	}

	/** Memory of a DirectML device (DxgiVideoMemory "2020 MB"), -1 if unknown */
	static long videoMemory(Map<?,?> aMeta) {
		Object aV = aMeta.get("DxgiVideoMemory");
		if(aV == null) {
			return -1;
		}
		String aS = aV.toString().trim();
		try {
			long aN = Long.parseLong(aS.replaceAll("[^0-9]", ""));
			return aS.toUpperCase().contains("GB") ? aN << 30 : aS.toUpperCase().contains("KB") ? aN << 10 : aN << 20;
		}
		catch(Throwable t) {
			return -1;
		}
	}

	/**
	 * The device for aModel (in a child JVM whose runtime is loader()): the cached choice, else measured (see the
	 * class). aGpuMemory: GPU memory the model needs; aSide: size of the dynamic dimensions of the measure (the size
	 * of the use: 512 for a tile of the inpainting, 518 for Depth Anything)
	 */
	public static Choice choose(String aTdeDir,Object aEnv,Class<?> aEnvC,Class<?> aOptsC,File aModel,long aGpuMemory,int aSide) throws Exception {
		Choice aC = new Choice();
		List<?> aAll = (List<?>)call(aEnv, "getEpDevices");
		List<Object> aGpus = new ArrayList<Object>();
		List<String> aNames = new ArrayList<String>();
		for(Object aD : aAll) {
			if(!"DmlExecutionProvider".equals(call(aD, "getEpName"))) {
				continue;
			}
			Map<?,?> aMeta = (Map<?,?>)call(call(aD, "getDevice"), "getMetadata");
			String aName = String.valueOf(aMeta.get("Description"));
			int aSame = 0;
			for(String aN : aNames) {
				if(aN.startsWith(aName+"#")) {
					aSame++;
				}
			}
			aGpus.add(aD);
			aNames.add(aName+"#"+aSame);
		}
		System.out.println("DirectML devices: "+aNames);
		if(aGpus.isEmpty()) {
			aC.cpuReason = DepthEstimator.CPU_REASON_NO_GPU;
			return aC;
		}
		File aFixed = OnnxFix.forDirectML(aModel, dir(aTdeDir));
		String aKey = (aModel.getName()+"_"+aModel.length()+"_"+aSide+"_"+String.join("|", aNames)).replaceAll("[^A-Za-z0-9_.|#-]", "_");
		File aCache = new File(dir(aTdeDir), "devices.properties");
		Properties aProps = new Properties();
		if(aCache.isFile()) {
			try(InputStream aIS = new FileInputStream(aCache)) {
				aProps.load(aIS);
			}
		}
		String aChosen = aProps.getProperty(aKey);
		long aRam = -1;
		try {
			aRam = ((com.sun.management.OperatingSystemMXBean)java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize();
		}
		catch(Throwable t) {
		}
		if(aChosen == null) {
			aChosen = measure(aEnv, aEnvC, aOptsC, aModel, aFixed, aGpus, aNames, aGpuMemory, aSide, aRam);
			aProps.setProperty(aKey, aChosen);
			try(OutputStream aOS = new FileOutputStream(aCache)) {
				aProps.store(aOS, "Device chosen per model by its measure (DirectML GPU name, or CPU / CPU:reason)");
			}
		}
		System.out.println("DirectML: "+aModel.getName()+" -> "+aChosen);
		if(aChosen.startsWith("CPU")) {
			aC.cpuReason = aChosen.startsWith("CPU:") ? aChosen.substring(4) : DepthEstimator.CPU_REASON_GPU_SLOWER;
			return aC;
		}
		int aI = aNames.indexOf(aChosen);
		if(aI < 0) {
			aC.cpuReason = DepthEstimator.CPU_REASON_NO_GPU;
			return aC;
		}
		aC.session = session(aEnv, aEnvC, aOptsC, aFixed, aGpus.get(aI));
		aC.device = aChosen;
		aC.gpuMemory = videoMemory((Map<?,?>)call(call(aGpus.get(aI), "getDevice"), "getMetadata"));
		return aC;
	}

	static Object session(Object aEnv,Class<?> aEnvC,Class<?> aOptsC,File aModel,Object aDevice) throws Exception {
		Object aOpts = aOptsC.getConstructor().newInstance();
		if(aDevice != null) {
			call(aOpts, "addExecutionProvider", List.of(aDevice), new HashMap<String,String>());
		}
		return DepthEstimator.invoke(aEnvC.getMethod("createSession", String.class, aOptsC), aEnv, aModel.getAbsolutePath(), aOpts);
	}

	/**
	 * The device chosen by the measure: the name of a GPU (its result the one of the CPU, the fastest), else
	 * "CPU" (the GPUs slower) or "CPU:"+reason (memory, errors)
	 */
	static String measure(Object aEnv,Class<?> aEnvC,Class<?> aOptsC,File aModel,File aFixed,List<Object> aGpus,List<String> aNames
			,long aGpuMemory,int aSide,long aRam) throws Exception {
		Object aCpu = session(aEnv, aEnvC, aOptsC, aModel, null);
		float[] aRef;
		long aCpuMS;
		Map<String,Object> aInputs;
		try {
			aInputs = inputs(aEnv, aEnvC, aCpu, aSide);
			long aT0 = System.currentTimeMillis();
			aRef = run(aCpu, aInputs);
			aCpuMS = System.currentTimeMillis()-aT0;
		}
		finally {
			DepthEstimator.closeQuietly(aCpu);
		}
		System.out.println("DirectML measure "+aModel.getName()+": CPU "+aCpuMS+" ms");
		String aBest = "CPU";
		long aBestMS = aCpuMS;
		boolean aMemory = false, aError = false, aSlower = false;
		try {
			for(int g = 0;g < aGpus.size();g++) {
				long aVM = videoMemory((Map<?,?>)call(call(aGpus.get(g), "getDevice"), "getMetadata"));
				//Integrated GPU (a small dedicated memory): it takes from the RAM, half of it at most
				long aAvail = aVM >= 512L*1024*1024 ? aVM : aRam > 0 ? aRam/2 : -1;
				if(aAvail >= 0 && aAvail < aGpuMemory) {
					System.out.println("DirectML measure: "+aNames.get(g)+" has "+(aAvail >> 20)+" MB, "+(aGpuMemory >> 20)+" MB needed");
					aMemory = true;
					continue;
				}
				Object aS = null;
				try {
					aS = session(aEnv, aEnvC, aOptsC, aFixed, aGpus.get(g));
					//First run: the shaders are compiled
					run(aS, aInputs);
					long aT0 = System.currentTimeMillis();
					float[] aOut = run(aS, aInputs);
					long aMS = System.currentTimeMillis()-aT0;
					double aDiff = 0, aMean = 0;
					for(int i = 0;i < aRef.length;i++) {
						aDiff += Math.abs(aOut[i]-aRef[i]);
						aMean += Math.abs(aRef[i]);
					}
					aDiff /= Math.max(1, aRef.length);
					aMean /= Math.max(1, aRef.length);
					boolean aSame = aOut.length == aRef.length && aDiff <= 0.002*aMean+1e-5;
					System.out.println("DirectML measure: "+aNames.get(g)+" "+aMS+" ms, mean difference with the CPU "+aDiff+" (mean "+aMean+")"
							+(aSame ? "" : ": wrong result, not used"));
					if(!aSame) {
						aError = true;
					}
					else if(aMS < aBestMS) {
						aBest = aNames.get(g);
						aBestMS = aMS;
					}
					else {
						aSlower = true;
					}
				}
				catch(Throwable t) {
					System.err.println("DirectML measure: "+aNames.get(g)+" failed");
					t.printStackTrace(System.err);
					aError = true;
				}
				finally {
					DepthEstimator.closeQuietly(aS);
				}
			}
		}
		finally {
			for(Object aV : aInputs.values()) {
				DepthEstimator.closeQuietly(aV);
			}
		}
		if(!"CPU".equals(aBest)) {
			return aBest;
		}
		return aSlower ? "CPU" : aError ? "CPU:"+DepthEstimator.CPU_REASON_GPU_ERROR : aMemory ? "CPU:"+DepthEstimator.CPU_REASON_GPU_MEMORY : "CPU";
	}

	/**
	 * Inputs of the measure: the dynamic dimensions at aSide, a smooth image for the inputs of 3 channels, a mask
	 * (a band and a disc) for those of 1
	 */
	static Map<String,Object> inputs(Object aEnv,Class<?> aEnvC,Object aSession,int aSide) throws Exception {
		Class<?> aTensorC = aEnvC.getClassLoader().loadClass("ai.onnxruntime.OnnxTensor");
		Method aCreate = aTensorC.getMethod("createTensor", aEnvC, FloatBuffer.class, long[].class);
		Map<String,Object> aIn = new HashMap<String,Object>();
		for(Map.Entry<?,?> aE : ((Map<?,?>)call(aSession, "getInputInfo")).entrySet()) {
			long[] aShape = ((long[])call(call(aE.getValue(), "getInfo"), "getShape")).clone();
			for(int d = 0;d < aShape.length;d++) {
				if(aShape[d] < 0) {
					aShape[d] = d == 0 ? 1 : aSide;
				}
			}
			int aW = (int)aShape[aShape.length-1], aH = aShape.length > 1 ? (int)aShape[aShape.length-2] : 1;
			long aN = 1;
			for(long aS : aShape) {
				aN *= aS;
			}
			int aPlanes = (int)(aN/Math.max(1, (long)aW*aH));
			boolean aMask = aShape.length >= 3 && aShape[aShape.length-3] == 1;
			FloatBuffer aFB = ByteBuffer.allocateDirect((int)aN*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
			for(int p = 0;p < aPlanes;p++) {
				for(int y = 0;y < aH;y++) {
					for(int x = 0;x < aW;x++) {
						float aV;
						if(aMask) {
							double aDX = x-aW*0.75, aDY = y-aH*0.25;
							aV = (x > aW/3 && x < aW/3+aW/12 && y > aH/12 && y < aH-aH/12) || aDX*aDX+aDY*aDY < aW*aH/300.0 ? 1 : 0;
						}
						else {
							aV = (float)(0.5+0.4*Math.sin(x*0.05+p)*Math.cos(y*0.03-p));
						}
						aFB.put(aV);
					}
				}
			}
			aFB.rewind();
			aIn.put((String)aE.getKey(), DepthEstimator.invoke(aCreate, null, aEnv, aFB, aShape));
		}
		return aIn;
	}

	/** First output of a run, as floats */
	static float[] run(Object aSession,Map<String,Object> aInputs) throws Exception {
		Object aR = call(aSession, "run", aInputs);
		try {
			Object aOut = call(aR, "get", 0);
			FloatBuffer aFB = (FloatBuffer)call(aOut, "getFloatBuffer");
			float[] aF = new float[aFB.remaining()];
			aFB.get(aF);
			return aF;
		}
		finally {
			DepthEstimator.closeQuietly(aR);
		}
	}
}
