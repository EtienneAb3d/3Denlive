package com.cubaix.TDenlive.processors;

import java.awt.image.BufferedImage;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.utils.Par;

/**
 * HDR compression ("Colors" folder): the light of an HDR image (linear values, 1 = the SDR white = REF_NITS 203
 * nits; the float images of the application hold values on the sRGB curve extended above 1, decoded by toLinear()
 * and encoded back by toValue()) brought into the SDR range by a sigmoid of the logarithm of the light (`Sigmoid`,
 * Hill curve h(v) = v^n / (v^n + m^n)), the same on each layer R, G, B: `contrast` n = slope of the S, `mid` m = the
 * light at the middle of the S (nits), `white` = the light brought exactly to the SDR white (nits; the sigmoid alone
 * only tends to the white: f(v) = h(v) / h(white), cut above). Defaults fitted pixel by pixel on the SDR display of an
 * HLG anaglyph by macOS (YouTube on an SDR screen): n 0.90, m 715 nits, white 1000 nits, mean error 0.040 (without the
 * white point: 0.051, its brightest light at 79 % of the white, the image veiled). Only an HDR image (floating point)
 * is changed: an 8 bits image is already clipped at the SDR white. Its panel (GUI/processors/HdrCompressionGUI)
 * shows the distributions of the layers before and after (both views, `Stats`), computed only while it is shown
 * (isWatched()), in the work and full screen modes
 */
public class HdrCompression extends ImageParamProcessor {
	static final Param[] PARAMS = {
			Param.range("contrast", 0.5, 0.9, 2, 100),
			Param.range("mid", 50, 715, 4000, 1),
			Param.range("white", 203, 1000, 10000, 1),
	};
	public static final int CONTRAST = 0, MID = 1, WHITE = 2;

	/**
	 * The default values of the settings: also the HDR -> SDR conversion of the HDR videos without this processor
	 * (Ffmpeg.sdrFilter(), the same sigmoid by a 1D table): adding the processor gives the same image
	 */
	public static double[] defaultValues() {
		double[] aV = new double[PARAMS.length];
		for(int p = 0;p < PARAMS.length;p++) {
			aV[p] = PARAMS[p].def;
		}
		return aV;
	}
	/** SDR white in nits in the HDR renderings (Renderer.REF_NITS): the settings are given in nits */
	public static final double REF_NITS = 203;

	/** Distributions of the linear values on a fixed fine axis: bins of enc(l) = l^(1/2.4) from 0 to enc(AXIS_MAX) */
	public static final int FINE = 4096;
	public static final double AXIS_MAX = 64;
	public static final double ENC_MAX = enc(AXIS_MAX);
	/** Pixels analysed at most per view (subsampled above) */
	static final int MAX_SAMPLES = 400000;
	/** How long an analysis goes on after the last sign of its panel (polled every 40 ms) */
	static final long WATCH_MS = 2000;

	/** Distributions of the layers R, G, B of both views, before (in) and after (out) the compression */
	public static class Stats {
		public final long[][] in = new long[3][FINE], out = new long[3][FINE];
		/** Values analysed (per layer), pixels whose largest layer is above the SDR white before / after */
		public long total = 0, inAbove = 0, outAbove = 0;
		/** Largest linear values before / after (x the SDR white) */
		public double inPeak = 0, outPeak = 0;
		/** True: floating point images (HDR computation), else 8 bits (clipped at the SDR white) */
		public boolean hdr = false;

		void add(Stats aS) {
			for(int c = 0;c < 3;c++) {
				for(int b = 0;b < FINE;b++) {
					in[c][b] += aS.in[c][b];
					out[c][b] += aS.out[c][b];
				}
			}
			total += aS.total;
			inAbove += aS.inAbove;
			outAbove += aS.outAbove;
			inPeak = Math.max(inPeak, aS.inPeak);
			outPeak = Math.max(outPeak, aS.outPeak);
			hdr |= aS.hdr;
		}
	}

	/** Last analysis (null: none yet) */
	public volatile Stats stats = null;
	/** Last time a panel of this processor was shown (set by its polling) */
	public volatile long watchedMS = 0;
	/** Incremented at each new analysis: the panel redraws when it changes */
	public volatile long version = 0;

	public HdrCompression(TDenlive aTDe, Media aTargetMedia) {
		super(aTDe, aTargetMedia);
	}

	@Override
	public String getClassName() {return "HdrCompression";}

	@Override
	void setDescr() {
		super.setDescr();
		icon = "colorPalette.gif";
	}

	@Override
	public Param[] params() {return PARAMS;}

	@Override
	public boolean needsHdrSource() {
		return true;
	}

	public boolean isWatched() {
		return System.currentTimeMillis()-watchedMS < WATCH_MS;
	}

	/** Linear light (1 = SDR white) of a value of the float images (sRGB curve, extended above 1) */
	public static double toLinear(double aV) {
		if(aV <= 0.04045) {
			return aV <= 0 ? 0 : aV/12.92;
		}
		if(aV < LIN_MAX) {
			return LIN[(int)(aV*LIN_STEPS+0.5)];
		}
		return Math.pow((aV+0.055)/1.055, 2.4);
	}

	/** Value of the float images of a linear light (inverse of toLinear()) */
	public static double toValue(double aL) {
		if(aL <= 0.0031308) {
			return aL <= 0 ? 0 : 12.92*aL;
		}
		return 1.055*Math.pow(aL, 1/2.4)-0.055;
	}

	static final int LIN_STEPS = 4096;
	static final double LIN_MAX = 8;
	static final float[] LIN = new float[(int)(LIN_MAX*LIN_STEPS)+2];
	static {
		for(int i = 0;i < LIN.length;i++) {
			double v = i/(double)LIN_STEPS;
			LIN[i] = (float)(v <= 0.04045 ? v/12.92 : Math.pow((v+0.055)/1.055, 2.4));
		}
	}

	public static double enc(double aV) {
		return aV <= 0 ? 0 : Math.pow(aV, 1/2.4);
	}

	public static double dec(double aE) {
		return aE <= 0 ? 0 : Math.pow(aE, 2.4);
	}

	/** Bin of the linear value aV */
	static int fineBin(double aV) {
		if(aV <= 0) {
			return 0;
		}
		int aB = (int)(Math.pow(aV, 1/2.4)/ENC_MAX*(FINE-1)+0.5);
		return aB > FINE-1 ? FINE-1 : aB;
	}

	/**
	 * The sigmoid of the values aV (linear values: 1 = the SDR white): f(v) = h(v) / h(white), h(v) = v^n / (v^n + m^n),
	 * cut at the white
	 */
	public static class Sigmoid {
		final double n, m, hWhite;
		/** Middle and white, linear */
		public final double mid, white;

		public Sigmoid(double[] aV) {
			n = Math.max(0.1, aV[CONTRAST]);
			m = mid = Math.max(1, aV[MID])/REF_NITS;
			white = Math.max(1, aV[WHITE])/REF_NITS;
			hWhite = h(white);
		}

		double h(double aV) {
			double aVn = Math.pow(aV, n);
			return aVn/(aVn+Math.pow(m, n));
		}

		public double map(double aV) {
			return aV <= 0 ? 0 : Math.min(1, h(aV)/hWhite);
		}

		/** Table of mapValue() on the values 0..TAB_MAX (made at its first use) */
		float[] tab = null;
		static final int TAB_N = 1 << 15;
		static final double TAB_MAX = 8;

		/**
		 * The compression of a value of the float images (sRGB curve extended above 1) to a value: toValue(map(toLinear(aV))),
		 * interpolated in a table of TAB_N steps up to TAB_MAX (x 64 the SDR white; above: computed). Error at most 1.1e-4 (0.03 / 255)
		 * (3 pow per value and layer took 60 ms the 720p pair)
		 */
		public float mapValue(float aV) {
			if(aV <= 0) {
				return 0;
			}
			float[] aT = tab;
			if(aT == null) {
				aT = new float[TAB_N+2];
				for(int i = 0;i < aT.length;i++) {
					aT[i] = (float)toValue(map(toLinear(i*TAB_MAX/TAB_N)));
				}
				tab = aT;
			}
			double aX = aV*(TAB_N/TAB_MAX);
			if(aX >= TAB_N) {
				return (float)toValue(map(toLinear(aV)));
			}
			int i = (int)aX;
			float f = (float)(aX-i);
			return aT[i]+(aT[i+1]-aT[i])*f;
		}

		boolean same(double[] aV) {
			return Math.max(0.1, aV[CONTRAST]) == n && Math.max(1, aV[MID])/REF_NITS == m && Math.max(1, aV[WHITE])/REF_NITS == white;
		}
	}

	/** Sigmoid of the default values (the default compression) */
	static volatile Sigmoid defaultSigmoid = null;

	/**
	 * Set while the RENDER mode makes an HDR still image (TDeGUI: instant image, snapshot as HDR AVIF): an HDR output,
	 * as the HDR video renderings (Ffmpeg.hdrRendering)
	 */
	public static volatile boolean hdrStillRendering = false;

	/**
	 * True when the images of the mode go to an SDR output: the monitor (SWT, 8 bits) in every mode but RENDER, and
	 * RENDER but for an HDR output (HLG / PQ video, HDR still image). The clips that are HDR (Clip.isHdrClip()) without an
	 * active compression get the default one at the end of their processors (Clip.defaultCompression())
	 */
	/** Processing mode of the monitor while it is shown in HDR (MonitorGUI, utils.HdrSurface), -1 otherwise */
	public static volatile int hdrMonitorMode = -1;
	/** Set while the monitor is copied (GUI.ScreenCopyGUI): true SDR, false HDR; null otherwise */
	public static volatile Boolean monitorCopySdr = null;

	public static boolean sdrOutput(int aProcessingMode) {
		if(aProcessingMode != TDConfig.PROCESSING_MODE_RENDER) {
			//A copy of the monitor in SDR or HDR (GUI.ScreenCopyGUI, under the lock of the monitor)
			Boolean aCopy = monitorCopySdr;
			if(aCopy != null) {
				return aCopy;
			}
			//The monitor shown in HDR (utils.HdrSurface): its mode keeps the values above the SDR white
			return aProcessingMode != hdrMonitorMode;
		}
		return !(com.cubaix.TDenlive.ffmpeg.Ffmpeg.hdrRendering || hdrStillRendering);
	}

	/**
	 * A float image compressed by the sigmoid of the default values (the HDR videos read in SDR: Ffmpeg.sdrFilter()):
	 * a new float image, alpha kept; an 8 bits image as it is (already clipped at the SDR white)
	 */
	//Inverse of the default sigmoid per 8-bit code (expandDefault())
	static volatile float[] expandTable = null;

	/**
	 * Value of the float images (sRGB curve extended above 1) whose default compression (mapValue()) is each 8-bit code
	 * c / 255, found by bisection on the table of the sigmoid (monotonic): its exact inverse but for the clipping above
	 * its white (code 255 = the white, 1000 nits)
	 */
	static float[] expandTable() {
		float[] aT = expandTable;
		if(aT != null) {
			return aT;
		}
		Sigmoid aS = defaultSigmoid;
		if(aS == null) {
			defaultSigmoid = aS = new Sigmoid(defaultValues());
		}
		float aWhite = (float)toValue(aS.white);
		aT = new float[256];
		for(int c = 1;c < 256;c++) {
			float aTarget = c/255f;
			float aLo = 0, aHi = aWhite;
			for(int i = 0;i < 40;i++) {
				float aMid = (aLo+aHi)/2;
				if(aS.mapValue(aMid) < aTarget) {
					aLo = aMid;
				}
				else {
					aHi = aMid;
				}
			}
			aT[c] = c == 255 ? aWhite : (aLo+aHi)/2;
		}
		expandTable = aT;
		return aT;
	}

	/**
	 * An 8-bit image tone mapped by the default sigmoid (the SDR work copy of an HDR video, Ffmpeg.sdrFilter()) given
	 * back as a float image of HDR values (VideoReader.hdrFromSdr(): a machine without HDR screen), by the inverse of
	 * the sigmoid per layer (expandTable()); the default compression at the end of the clip gives the same 8-bit image
	 * again. Null for null
	 */
	public static BufferedImage expandDefault(BufferedImage aBI) {
		if(aBI == null) {
			return null;
		}
		final float[] aT = expandTable();
		final int aW = aBI.getWidth(), aH = aBI.getHeight();
		BufferedImage aOut = com.cubaix.TDenlive.utils.ImageUtils.createHdr(aW, aH);
		final float[] aD = ((java.awt.image.DataBufferFloat)aOut.getRaster().getDataBuffer()).getData();
		final java.awt.image.Raster aR = aBI.getRaster();
		final int[] aSrc = aBI.getType() == BufferedImage.TYPE_INT_RGB && aR.getParent() == null
				&& aR.getDataBuffer() instanceof java.awt.image.DataBufferInt && aR.getDataBuffer().getSize() == aW*aH
				? ((java.awt.image.DataBufferInt)aR.getDataBuffer()).getData() : null;
		com.cubaix.TDenlive.utils.Par.rows(aH, (aY0, aY1) -> {
			int[] aLine = aSrc == null ? new int[aW] : null;
			for(int y = aY0;y < aY1;y++) {
				int i = y*aW;
				if(aSrc == null) {
					aBI.getRGB(0, y, aW, 1, aLine, 0, aW);
				}
				int o = y*aW*4;
				for(int x = 0;x < aW;x++) {
					int p = aSrc != null ? aSrc[i+x] : aLine[x];
					aD[o++] = aT[(p >> 16) & 0xFF];
					aD[o++] = aT[(p >> 8) & 0xFF];
					aD[o++] = aT[p & 0xFF];
					aD[o++] = 1f;
				}
			}
		});
		return aOut;
	}

	public static BufferedImage compressDefault(BufferedImage aBI) {
		if(aBI == null || !(aBI.getRaster().getDataBuffer() instanceof java.awt.image.DataBufferFloat)) {
			return aBI;
		}
		Sigmoid aS = defaultSigmoid;
		if(aS == null) {
			defaultSigmoid = aS = new Sigmoid(defaultValues());
		}
		final Sigmoid aSig = aS;
		final int aW = aBI.getWidth(), aH = aBI.getHeight();
		final java.awt.image.Raster aR = aBI.getRaster();
		final int aB = aR.getNumBands();
		BufferedImage aOut = com.cubaix.TDenlive.utils.ImageUtils.createHdr(aW, aH);
		final float[] aD = ((java.awt.image.DataBufferFloat)aOut.getRaster().getDataBuffer()).getData();
		//Interleaved RGBA of ImageUtils.createHdr(): the array directly, else by lines
		final float[] aSrc = aB == 4 && aR.getParent() == null && aR.getDataBuffer().getSize() == aW*aH*4
				? ((java.awt.image.DataBufferFloat)aR.getDataBuffer()).getData() : null;
		Par.rows(aH, (aY0, aY1) -> {
			float[] aRow = aSrc == null ? new float[aW*aB] : null;
			for(int y = aY0;y < aY1;y++) {
				if(aRow != null) {
					aR.getPixels(0, y, aW, 1, aRow);
				}
				for(int x = 0;x < aW;x++) {
					int o = (y*aW+x)*4;
					for(int c = 0;c < 3;c++) {
						aD[o+c] = aSig.mapValue(aSrc != null ? aSrc[o+c] : aRow[x*aB+Math.min(c, aB-1)]);
					}
					aD[o+3] = aSrc != null ? aSrc[o+3] : aB > 3 ? aRow[x*aB+3] : 1f;
				}
			}
		});
		return aOut;
	}

	/** The last sigmoid used (its table kept while the settings are the same) */
	volatile Sigmoid lastSigmoid = null;

	Sigmoid sigmoidFor(double[] aV) {
		Sigmoid aS = lastSigmoid;
		if(aS == null || !aS.same(aV)) {
			aS = new Sigmoid(aV);
			lastSigmoid = aS;
		}
		return aS;
	}

	/** True while the montage plays: the analysis of the panel is frozen (computed again at the pause / stop) */
	boolean isPlaying() {
		return tde != null && tde.gui != null && tde.gui.playerControlGUI != null && tde.gui.playerControlGUI.isPlaying();
	}

	@Override
	public void process2Awt(Media aMedia, int aProcessingMode, long aTime) {
		try {
			final double[] aV = valuesAt(aTime);
			//Not while playing: the panel keeps the analysis of the image where the play started, made again at the pause
			final boolean aAnalyse = isWatched() && !isPlaying()
					&& (aProcessingMode == TDConfig.PROCESSING_MODE_WORK || aProcessingMode == TDConfig.PROCESSING_MODE_FULLSCREEN);
			final Stats[] aS = new Stats[2];
			Par.Task aThL = new Par.Task(() -> aS[0] = compressView(aMedia, aProcessingMode, aTime, aV, true, aAnalyse));
			Par.Task aThR = new Par.Task(() -> aS[1] = compressView(aMedia, aProcessingMode, aTime, aV, false, aAnalyse));
			aThL.start();
			aThR.start();
			aThL.join();
			aThR.join();
			if(aAnalyse && (aS[0] != null || aS[1] != null)) {
				Stats aAll = new Stats();
				for(Stats aOne : aS) {
					if(aOne != null) {
						aAll.add(aOne);
					}
				}
				stats = aAll;
				version++;
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	/** Compresses a view (HDR only), its statistics when aAnalyse */
	/**
	 * Not active: the graphs of the panel measured on its input, unchanged (the output = the input)
	 */
	@Override
	public void analyseInactive(Media aMedia, int aProcessingMode, long aTime) {
		if(!isWatched() || isPlaying()
				|| !(aProcessingMode == TDConfig.PROCESSING_MODE_WORK || aProcessingMode == TDConfig.PROCESSING_MODE_FULLSCREEN)) {
			return;
		}
		try {
			Stats aAll = null;
			for(int v = 0;v < 2;v++) {
				BufferedImage aBI = v == 0 ? aMedia.getWorkLeft(aProcessingMode,aTime) : aMedia.getWorkRight(aProcessingMode,aTime);
				if(aBI == null) {
					continue;
				}
				Planes aP = Planes.of(aBI);
				int aStep = Math.max(1, (int)Math.ceil(Math.sqrt(aP.w*(double)aP.h/MAX_SAMPLES)));
				Stats aS = new Stats();
				aS.hdr = aP.hdr;
				measure(aP, aStep, aS, true);
				measure(aP, aStep, aS, false);
				if(aAll == null) {
					aAll = new Stats();
				}
				aAll.add(aS);
			}
			if(aAll != null) {
				stats = aAll;
				version++;
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	Stats compressView(Media aMedia,int aProcessingMode,long aTime,double[] aV,boolean aLeft,boolean aAnalyse) {
		try {
			BufferedImage aBI = aLeft ? aMedia.getWorkLeft(aProcessingMode,aTime) : aMedia.getWorkRight(aProcessingMode,aTime);
			if(aBI == null) {
				return null;
			}
			Planes aP = Planes.of(aBI);
			Stats aS = null;
			int aStep = Math.max(1, (int)Math.ceil(Math.sqrt(aP.w*(double)aP.h/MAX_SAMPLES)));
			if(aAnalyse) {
				aS = new Stats();
				aS.hdr = aP.hdr;
				measure(aP, aStep, aS, true);
			}
			if(aP.hdr) {
				process(aP, aV, aLeft, aP.h/REF_H, aProcessingMode, aTime);
				if(aLeft) {
					aMedia.setWorkLeft(aP.toImage());
				}
				else {
					aMedia.setWorkRight(aP.toImage());
				}
			}
			if(aS != null) {
				measure(aP, aStep, aS, false);
			}
			return aS;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
	}

	static void measure(Planes aP,int aStep,Stats aS,boolean aIn) {
		long[][] aH = aIn ? aS.in : aS.out;
		long aAbove = 0, aTotal = 0;
		double aPeak = 0;
		for(int y = 0;y < aP.h;y += aStep) {
			for(int x = 0;x < aP.w;x += aStep) {
				int p = y*aP.w+x;
				if(aP.a[p] <= 0) {
					//Transparent: not seen
					continue;
				}
				double r = toLinear(aP.r[p]), g = toLinear(aP.g[p]), b = toLinear(aP.b[p]);
				aH[0][fineBin(r)]++;
				aH[1][fineBin(g)]++;
				aH[2][fineBin(b)]++;
				double aM = Math.max(r, Math.max(g, b));
				//Above the SDR white (a margin for the roundings of the values brought exactly to it)
				if(aM > 1.0005) {
					aAbove++;
				}
				aPeak = Math.max(aPeak, aM);
				aTotal++;
			}
		}
		if(aIn) {
			aS.inAbove = aAbove;
			aS.inPeak = aPeak;
			aS.total = aTotal;
		}
		else {
			aS.outAbove = aAbove;
			aS.outPeak = aPeak;
		}
	}

	@Override
	protected void process(Planes aP, double[] aV, boolean aLeft, double aScale, int aProcessingMode, long aTime) {
		final Sigmoid aS = sigmoidFor(aV);
		Par.rows(aP.h, (aY0, aY1) -> {
			for(int p = aY0*aP.w;p < aY1*aP.w;p++) {
				aP.r[p] = aS.mapValue(aP.r[p]);
				aP.g[p] = aS.mapValue(aP.g[p]);
				aP.b[p] = aS.mapValue(aP.b[p]);
			}
		});
	}
}
