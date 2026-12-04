package com.cubaix.TDenlive.ffmpeg;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;

import com.cubaix.TDenlive.utils.StringUtils;

public class Ffmpeg {
	volatile long duration = -1;
	volatile double fps = -1;
	//Set by the stderr reader: the input has an audio stream / the input description is fully read
	volatile boolean hasAudioStream = false;
	volatile boolean inputParsed = false;
	//Time of the output written so far (ms), from the progress lines of ffmpeg ("time=..."), -1 if none yet
	volatile long progressMS = -1;

	public Ffmpeg() {
	}

	/**
	 * Frame rate of the input read from the ffmpeg output, -1 if not (yet) known
	 */
	public double getFps() {
		return fps;
	}

	/**
	 * Duration of the input (ms) read from the ffmpeg output, -1 if not (yet) known
	 */
	public long getDuration() {
		return duration;
	}
	
	//Folder holding the bundled binaries, relative to the working directory (like lumas/ and frames/)
	//Filled in dev by Install-Dev.sh, shipped next to the launch script in distributions
	static final String FFMPEG_DIR = "ffmpeg";
	static String ffmpegPath = null;

	String getFfmpeg() {
		if(ffmpegPath == null) {
			ffmpegPath = findFfmpeg();
			System.err.println("ffmpeg: " + ffmpegPath);
			//Started for every decoding: its binary (60 to 180 MB) kept in the file cache
			com.cubaix.TDenlive.utils.FileWarmer.warm(ffmpegPath);
		}
		return ffmpegPath;
	}

	static String sharedPath = null;

	/**
	 * Path of ffmpeg for the other programs (see findFfmpeg()), null if not found
	 */
	public static synchronized String ffmpegPath() {
		if(sharedPath == null) {
			sharedPath = findFfmpeg();
			com.cubaix.TDenlive.utils.FileWarmer.warm(sharedPath);
		}
		return sharedPath;
	}

	//Transfer of the HDR videos (hdrTransfer()) by path|size|date: "HLG", "PQ" or "" (SDR / unknown)
	static final java.util.Map<String, String> HDR_TRANSFER = new java.util.concurrent.ConcurrentHashMap<String, String>();
	static volatile Boolean hasZscale = null;

	/**
	 * "HLG" or "PQ" when the first video stream of aPath is HDR (transfer arib-std-b67 / smpte2084 in the description
	 * of ffmpeg -i), else null; cached by path, size and date
	 */
	public static String hdrTransfer(String aPath) {
		if(aPath == null) {
			return null;
		}
		File aF = new File(aPath);
		if(!aF.isFile()) {
			return null;
		}
		String aKey = aF.getAbsolutePath()+"|"+aF.length()+"|"+aF.lastModified();
		String aT = HDR_TRANSFER.get(aKey);
		if(aT == null) {
			aT = "";
			String aFfmpeg = ffmpegPath();
			if(aFfmpeg != null) {
				try {
					Process aP = new ProcessBuilder(aFfmpeg, "-nostdin", "-hide_banner", "-i", aPath).redirectErrorStream(true).start();
					try(BufferedReader aR = new BufferedReader(new InputStreamReader(aP.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
						String aL;
						while((aL = aR.readLine()) != null) {
							if(aT.isEmpty() && aL.contains("Stream #") && aL.contains("Video:")) {
								aT = aL.contains("arib-std-b67") ? "HLG" : aL.contains("smpte2084") ? "PQ" : "";
								//The first video stream only
								if(!aT.isEmpty()) {
									break;
								}
							}
						}
					}
					aP.destroy();
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
				}
			}
			HDR_TRANSFER.put(aKey, aT);
		}
		return aT.isEmpty() ? null : aT;
	}

	/**
	 * Set by the rendering window while it renders an HDR video (HLG / PQ) with the HDR processing (floating point
	 * images): the HDR videos are then decoded in the RENDER mode with their highlights (VideoReader.wantsHdr()),
	 * not tone mapped to SDR
	 */
	public static volatile boolean hdrRendering = false;

	static java.util.Set<String> encoders = null;

	/** The ffmpeg found has the encoder aName (libx265, libaom-av1...): its list read once from `ffmpeg -encoders` */
	public static synchronized boolean hasEncoder(String aName) {
		if(encoders == null) {
			java.util.Set<String> aSet = new java.util.HashSet<String>();
			String aFfmpeg = ffmpegPath();
			if(aFfmpeg != null) {
				try {
					Process aP = new ProcessBuilder(aFfmpeg, "-hide_banner", "-encoders").redirectErrorStream(true).start();
					try(BufferedReader aR = new BufferedReader(new InputStreamReader(aP.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
						String aL;
						while((aL = aR.readLine()) != null) {
							//" V....D libx265              libx265 H.265 / HEVC"
							java.util.regex.Matcher aM = java.util.regex.Pattern.compile("^\\s*[VAS][.A-Z]{5}\\s+(\\S+)\\s.*").matcher(aL);
							if(aM.matches()) {
								aSet.add(aM.group(1));
							}
						}
					}
					aP.waitFor();
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
				}
			}
			encoders = aSet;
		}
		return encoders.contains(aName);
	}

	/** The ffmpeg found has the zscale filter (libzimg), needed by the tone mapping */
	public static boolean hasZscale() {
		if(hasZscale == null) {
			boolean aHas = false;
			String aFfmpeg = ffmpegPath();
			if(aFfmpeg != null) {
				try {
					Process aP = new ProcessBuilder(aFfmpeg, "-hide_banner", "-filters").redirectErrorStream(true).start();
					try(BufferedReader aR = new BufferedReader(new InputStreamReader(aP.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
						String aL;
						while((aL = aR.readLine()) != null) {
							if(aL.matches("^\\s*\\S+\\s+zscale\\s.*")) {
								aHas = true;
							}
						}
					}
					aP.waitFor();
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
				}
			}
			hasZscale = aHas;
			if(!aHas) {
				System.err.println("ffmpeg without zscale: the HDR videos are read without tone mapping");
			}
		}
		return hasZscale;
	}

	/**
	 * Conversion of an HDR video (HLG / PQ, BT.2020) to SDR for the 8-bit images of the application (work / texture
	 * copies, monitor in SDR, SDR renderings, film strips, depth maps...), the same as the HDR compression processor
	 * with its default values, so that adding it changes nothing before its settings are changed: linear light
	 * (1 = 203 nits, as hdrLinearFilter()), BT.2020 -> BT.709 in linear light (as the HDR decoding: for an anaglyph
	 * the conversion of the whole image, Anaglyph.bt2020To709(); the negative results clipped by the table), the
	 * sigmoid of HdrCompression with its default values by a 1D table (sigmoidLut(): linear light -> value on the sRGB
	 * curve, the encoding of the images of the application), then RGB 8 bits at full color resolution (gbrp, no
	 * matrix: the anaglyph layers kept apart). Before: the Mobius curve of ffmpeg (an anaglyph: its HLG signal shown
	 * as it is), another image than with the processor. Null for an SDR video (or without zscale / the table). To
	 * put first in the -vf of a decoding of aPath
	 */
	public static String sdrFilter(String aPath) {
		if(hdrTransfer(aPath) == null || !hasZscale()) {
			return null;
		}
		String aLut = sigmoidLut();
		if(aLut == null) {
			return null;
		}
		return "zscale=t=linear:npl=203,format=gbrpf32le,zscale=p=bt709,format=gbrpf32le,lut1d=file="+aLut+",format=gbrp";
	}

	/**
	 * sdrFilter() resized to aW x aH in its linear float part, before the table (as the HDR decoding resized by zscale
	 * before the processor: the same image; resized after the table, by -s in 8 bits, the strong edges differed by up
	 * to 113 / 255); null as sdrFilter()
	 */
	public static String sdrFilter(String aPath,int aW,int aH) {
		String aF = sdrFilter(aPath);
		if(aF == null || aW <= 0 || aH <= 0) {
			return aF;
		}
		return aF.replace(",lut1d=", ",zscale=w="+aW+":h="+aH+":f=bilinear,format=gbrpf32le,lut1d=");
	}

	//Domain of the table of the sigmoid in linear light (x the SDR white): 32 = 6500 nits, the values above at its end
	static final double LUT_DOMAIN = 32;
	static final int LUT_SIZE = 65536;
	static String sigmoidLutPath = null;

	/**
	 * A value (a file path) put in an option of a filter of a -vf / -filter_complex graph: escaped for the options of
	 * the filter ('\\', ':', '\''), then for the graph ('\\', '\'', ',', ';', '[', ']')
	 */
	public static String escapeFilterValue(String aV) {
		StringBuilder aSB = new StringBuilder();
		for(char aC : aV.toCharArray()) {
			if("\\:'".indexOf(aC) >= 0) {
				aSB.append('\\');
			}
			aSB.append(aC);
		}
		String aOpt = aSB.toString();
		aSB.setLength(0);
		for(char aC : aOpt.toCharArray()) {
			if("\\',;[]".indexOf(aC) >= 0) {
				aSB.append('\\');
			}
			aSB.append(aC);
		}
		return aSB.toString();
	}

	/**
	 * 1D table (.cube) of the default sigmoid of HdrCompression: linear light 0..LUT_DOMAIN -> value on the sRGB curve,
	 * written once per set of default values in the temporary folder; its path escaped for a filter graph of ffmpeg,
	 * null on failure
	 */
	static synchronized String sigmoidLut() {
		if(sigmoidLutPath != null) {
			return sigmoidLutPath;
		}
		try {
			double[] aV = com.cubaix.TDenlive.processors.HdrCompression.defaultValues();
			com.cubaix.TDenlive.processors.HdrCompression.Sigmoid aS = new com.cubaix.TDenlive.processors.HdrCompression.Sigmoid(aV);
			String aKey = Integer.toHexString(java.util.Arrays.toString(aV).hashCode());
			File aF = new File(System.getProperty("java.io.tmpdir"), "3De_hdr_sigmoid_"+aKey+".cube");
			if(!aF.isFile() || aF.length() == 0) {
				File aTmp = new File(aF.getPath()+".tmp");
				try(java.io.PrintWriter aW = new java.io.PrintWriter(aTmp, "US-ASCII")) {
					aW.println("TITLE \"3Denlive HDR sigmoid\"");
					aW.println("LUT_1D_SIZE "+LUT_SIZE);
					aW.println("DOMAIN_MIN 0 0 0");
					aW.println("DOMAIN_MAX "+LUT_DOMAIN+" "+LUT_DOMAIN+" "+LUT_DOMAIN);
					for(int i = 0;i < LUT_SIZE;i++) {
						double aO = com.cubaix.TDenlive.processors.HdrCompression.toValue(aS.map(i*LUT_DOMAIN/(LUT_SIZE-1)));
						String aT = String.format(java.util.Locale.ROOT, "%.6f", aO);
						aW.println(aT+" "+aT+" "+aT);
					}
				}
				aF.delete();
				if(!aTmp.renameTo(aF)) {
					return null;
				}
			}
			//'/' everywhere, then escaped for the two levels of ffmpeg: the options of the filter (':' of "C:"), then
			//the filter graph (which removes one level of '\' first): escaped once, "C:" split the option on Windows
			sigmoidLutPath = escapeFilterValue(aF.getAbsolutePath().replace('\\', '/'));
			return sigmoidLutPath;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
	}

	//Videos imported as anaglyphs (absolute paths, StereoImage.loadImageLR()): their color layers are views, kept apart
	static final java.util.Set<String> ANAGLYPHS = java.util.concurrent.ConcurrentHashMap.newKeySet();

	public static void markAnaglyph(String aPath) {
		if(aPath != null) {
			ANAGLYPHS.add(new File(aPath).getAbsolutePath());
		}
	}

	public static boolean isAnaglyph(String aPath) {
		return aPath != null && ANAGLYPHS.contains(new File(aPath).getAbsolutePath());
	}

	static String findFfmpeg() {
		//The ffmpeg of the delivery first: the one of the machine may lack features (ffmpeg 8 of Ubuntu decodes only
		//the first 512 x 512 tile of a HEIC tile grid)
		String os = System.getProperty("os.name").toLowerCase();
		boolean isWindows = os.contains("windows");
		boolean isMac = os.contains("mac");

		//Bundled binary: ffmpeg-amd64(.exe), ffmpeg-x86_64-osx, ffmpeg-aarch64-osx, ...
		String suffix = isWindows ? ".exe" : (isMac ? "-osx" : "");
		String arch = System.getProperty("os.arch");
		File aBundled = new File(FFMPEG_DIR, "ffmpeg-" + arch + suffix);
		if(aBundled.isFile()) {
			if(!isWindows && !aBundled.canExecute()) {
				aBundled.setExecutable(true);
			}
			return aBundled.getAbsolutePath();
		}

		//Installed ffmpeg (PATH, then usual package manager locations not always in the PATH of a GUI app)
		String aExe = isWindows ? "ffmpeg.exe" : "ffmpeg";
		String aPath = System.getenv("PATH");
		if(aPath != null) {
			for(String aDir : aPath.split(File.pathSeparator)) {
				File aF = new File(aDir, aExe);
				if(aF.isFile() && aF.canExecute()) {
					return aF.getAbsolutePath();
				}
			}
		}
		for(String aCandidate : new String[] {"/usr/bin/ffmpeg", "/opt/homebrew/bin/ffmpeg", "/usr/local/bin/ffmpeg"}) {
			if(new File(aCandidate).canExecute()) {
				return aCandidate;
			}
		}

		System.err.println("ffmpeg not found: run Install-Dev.sh, or put " + aBundled.getAbsolutePath() + " in place, or install ffmpeg");
		return null;
	}
	
	/**
	 * Read the next BMP image of a stream of concatenated BMPs (ffmpeg image2pipe), null at the end.
	 * Each file is first cut with the size of its header: ImageIO alone may leave the padding
	 * of the last row (width*3 not multiple of 4) in the stream, and then misread all the next images.
	 */
	/** Filter of an HDR video for hdrDecode: linear light (1 = SDR white at 203 nits, BT.2408), BT.709 primaries */
	public static String hdrLinearFilter() {
		return "zscale=t=linear:npl=203,format=gbrpf32le,zscale=p=bt709,format=gbrpf32le";
	}

	/**
	 * hdrLinearFilter() for the file aPath: an anaglyph is only linearized, layer by layer, its BT.2020 primaries
	 * kept, then converted as a whole by Anaglyph.bt2020To709() before the views are separated: BT.2020 -> BT.709 mixed the layers, the views
	 * (Anaglyph.view(), separated at the loading) would take light from each other
	 */
	public static String hdrLinearFilter(String aPath) {
		if(isAnaglyph(aPath)) {
			return "zscale=t=linear:npl=203,format=gbrpf32le";
		}
		return hdrLinearFilter();
	}

	//Linear light -> value of the float images (sRGB curve, extended above 1), indexed by the square root of the
	//linear value: SQRT_MAX^2 = 64 x the SDR white (13000 nits, above the 10000 of PQ)
	public static final int ENC_SIZE = 1 << 16;
	public static final double SQRT_MAX = 8;
	static float[] ENC = null;

	/** The table: value of the linear light l at the index (int)(min(SQRT_MAX, sqrt(l)) * ENC_SIZE / SQRT_MAX + 0.5) */
	public static synchronized float[] encodeTable() {
		if(ENC == null) {
			float[] aT = new float[ENC_SIZE+1];
			for(int i = 0;i <= ENC_SIZE;i++) {
				double s = i*SQRT_MAX/ENC_SIZE, l = s*s;
				aT[i] = (float)(l <= 0.0031308 ? 12.92*l : 1.055*Math.pow(l, 1/2.4)-0.055);
			}
			ENC = aT;
		}
		return ENC;
	}

	/**
	 * Next image of a PFM stream (ffmpeg -vcodec pfm, gbrpf32le of hdrLinearFilter(): linear light, lines bottom to
	 * top) as a float image of the application (ImageUtils.createHdr(): values on the sRGB curve, 1 = SDR white,
	 * the highlights above 1, negative values of colors out of BT.709 clamped to 0, opaque); null at the end
	 */
	public static java.awt.image.BufferedImage readPfm(InputStream aIS) throws IOException {
		String aMagic = pfmToken(aIS);
		if(aMagic == null) {
			return null;
		}
		if(!aMagic.equals("PF")) {
			throw new IOException("Not a color PFM stream: "+aMagic);
		}
		int aW = Integer.parseInt(pfmToken(aIS));
		int aH = Integer.parseInt(pfmToken(aIS));
		double aScale = Double.parseDouble(pfmToken(aIS));
		boolean aLE = aScale < 0;
		byte[] aData = new byte[aW*aH*12];
		new java.io.DataInputStream(aIS).readFully(aData);
		java.awt.image.BufferedImage aBI = com.cubaix.TDenlive.utils.ImageUtils.createHdr(aW, aH);
		final float[] aD = ((java.awt.image.DataBufferFloat)aBI.getRaster().getDataBuffer()).getData();
		final float[] aT = encodeTable();
		final java.nio.FloatBuffer aFB = java.nio.ByteBuffer.wrap(aData).order(aLE ? java.nio.ByteOrder.LITTLE_ENDIAN : java.nio.ByteOrder.BIG_ENDIAN).asFloatBuffer();
		com.cubaix.TDenlive.utils.Par.rows(aH, (aY0, aY1) -> {
			for(int y = aY0;y < aY1;y++) {
				int i = (aH-1-y)*aW*3;
				int o = y*aW*4;
				for(int x = 0;x < aW;x++) {
					for(int c = 0;c < 3;c++) {
						float l = aFB.get(i++);
						double s = l <= 0 ? 0 : Math.min(SQRT_MAX, Math.sqrt(l));
						aD[o++] = aT[(int)(s*(ENC_SIZE/SQRT_MAX)+0.5)];
					}
					aD[o++] = 1f;
				}
			}
		});
		return aBI;
	}

	/** Next token of a PFM header (ends at a white space, one consumed), null at the end of the stream */
	static String pfmToken(InputStream aIS) throws IOException {
		StringBuilder aSB = new StringBuilder();
		int c;
		while((c = aIS.read()) >= 0) {
			if(Character.isWhitespace(c)) {
				if(aSB.length() > 0) {
					return aSB.toString();
				}
				continue;
			}
			aSB.append((char)c);
		}
		if(aSB.length() > 0) {
			throw new IOException("Truncated PFM header");
		}
		return null;
	}

	public static java.awt.image.BufferedImage readBmp(InputStream aIS) throws IOException {
		java.io.DataInputStream aDIS = new java.io.DataInputStream(aIS);
		byte[] aHeader = new byte[14];
		try {
			aDIS.readFully(aHeader);
		}
		catch(java.io.EOFException e) {
			return null;
		}
		if(aHeader[0] != 'B' || aHeader[1] != 'M') {
			throw new IOException("Not a BMP stream");
		}
		int aSize = (aHeader[2] & 0xFF) | (aHeader[3] & 0xFF) << 8 | (aHeader[4] & 0xFF) << 16 | (aHeader[5] & 0xFF) << 24;
		byte[] aFile = new byte[aSize];
		System.arraycopy(aHeader, 0, aFile, 0, 14);
		aDIS.readFully(aFile, 14, aSize-14);
		java.awt.image.BufferedImage aBI = decodeBmp24(aFile);
		return aBI != null ? aBI : javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(aFile));
	}

	/**
	 * A BMP of 24 bits without compression (what the decoders ask ffmpeg for: bgr24) read straight into a TYPE_INT_RGB
	 * image, null for any other kind (read by ImageIO). The BMP reader of ImageIO took about 30 ms for a 1024 x 576
	 * image on an i5-6200U (against 2 ms for ffmpeg to decode it), and gave a TYPE_3BYTE_BGR image converted again to
	 * int pixels afterwards: a video read forward at 15 images per second spent half a second per second in it
	 */
	static java.awt.image.BufferedImage decodeBmp24(byte[] aB) {
		if(aB.length < 54) {
			return null;
		}
		int aOffset = le32(aB, 10);
		int aDib = le32(aB, 14);
		int aW = le32(aB, 18);
		int aH = le32(aB, 22);
		int aBits = (aB[28] & 0xFF) | (aB[29] & 0xFF) << 8;
		int aCompression = le32(aB, 30);
		if(aDib < 40 || aBits != 24 || aCompression != 0 || aW <= 0 || aH == 0) {
			return null;
		}
		boolean aBottomUp = aH > 0;
		int aAbsH = Math.abs(aH);
		int aStride = (aW*3+3)/4*4;
		if(aOffset < 0 || (long)aOffset+(long)aStride*aAbsH > aB.length) {
			return null;
		}
		java.awt.image.BufferedImage aBI = new java.awt.image.BufferedImage(aW, aAbsH, java.awt.image.BufferedImage.TYPE_INT_RGB);
		int[] aPix = ((java.awt.image.DataBufferInt)aBI.getRaster().getDataBuffer()).getData();
		for(int y = 0;y < aAbsH;y++) {
			int aSrc = aOffset+(aBottomUp ? aAbsH-1-y : y)*aStride;
			int aDst = y*aW;
			for(int x = 0;x < aW;x++, aSrc += 3) {
				aPix[aDst+x] = (aB[aSrc+2] & 0xFF) << 16 | (aB[aSrc+1] & 0xFF) << 8 | (aB[aSrc] & 0xFF);
			}
		}
		return aBI;
	}

	static int le32(byte[] aB, int aI) {
		return (aB[aI] & 0xFF) | (aB[aI+1] & 0xFF) << 8 | (aB[aI+2] & 0xFF) << 16 | (aB[aI+3] & 0xFF) << 24;
	}
	
	static final java.util.regex.Pattern PROGRESS_TIME = java.util.regex.Pattern.compile("time=(\\d+:\\d\\d:\\d\\d[.]\\d+)");

	class StreamReader implements Runnable {

	    protected final InputStream inputStream;

	    StreamReader(InputStream inputStream) {
	        this.inputStream = inputStream;
	    }

	    private BufferedReader getBufferedReader(InputStream is) {
	        return new BufferedReader(new InputStreamReader(is));
	    }

	    @Override
	    public void run() {
	        BufferedReader aBr = getBufferedReader(inputStream);
	        String aLine = "";
	        try {
	            while ((aLine = aBr.readLine()) != null) {
	                System.out.println(aLine);
	            	aLine = aLine.trim();
	            	if(aLine.matches("Duration: [0-9][0-9]:[0-9][0-9]:[0-9][0-9][.][0-9][0-9],.*")) {
	            		String aDuration = aLine.substring("Duration: ".length());
	            		aDuration = aDuration.substring(0, aDuration.indexOf(","));
	            		duration = StringUtils.ffmpeg2Time(aDuration);
	            	}
	            	if(aLine.matches(".*, [0-9.]+ fps,.*")) {
	            		String aFps = aLine.substring(0, aLine.indexOf("fps,"));
	            		aFps = aFps.substring(aFps.lastIndexOf(",")+1).trim();
	            		fps = Double.parseDouble(aFps);
	            	}
	            	if(aLine.startsWith("frame=") || aLine.startsWith("size=")) {
	            		java.util.regex.Matcher aM = PROGRESS_TIME.matcher(aLine);
	            		if(aM.find()) {
	            			try {
	            				progressMS = StringUtils.ffmpeg2Time(aM.group(1));
	            			}
	            			catch(Throwable t) {
	            			}
	            		}
	            	}
	            	if(aLine.matches("Stream #.*: Audio: .*")) {
	            		hasAudioStream = true;
	            	}
	            	if(aLine.startsWith("Output #") || aLine.startsWith("Stream mapping:")
	            			|| aLine.matches(".*matches no streams.*")) {
	            		inputParsed = true;
	            	}
	            }
	        } catch (IOException e) {
//	            e.printStackTrace();
	        }
	    }
	}
}
