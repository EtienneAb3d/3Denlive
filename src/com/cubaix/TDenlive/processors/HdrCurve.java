package com.cubaix.TDenlive.processors;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Vector;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.processors.ImageParamProcessor.Planes;
import com.cubaix.TDenlive.utils.ImageUtils;

/**
 * HDR rendering curve (Monitor > Image folder): the distribution of the light of the layers R, G, B of both views at
 * its place in the stack (linear, 1 = the SDR white, axis enc(v) = v^(1/2.4) as the graphs of HdrCompression, up to a
 * power of 2 above the peak and the largest output), with the curve that the output will apply to it (yellow: source
 * light on x, output light on y relative to the largest output, on the same enc() scale), for the output of mode:
 * <ul>
 * <li>Monitor: shown in HDR (HdrCompression.hdrMonitorMode = the mode of the monitor): identity up to the headroom of
 * the screen of the main window (DisplayHdr), clipped above; in SDR: clipped at the SDR white;</li>
 * <li>Render: SDR, HLG (reference display of 1000 nits) or PQ (up to 10000 nits) of TDConfig.renderOutputHdr, an SDR
 * processing of the rendering (8 bits) clipped at the SDR white.</li>
 * </ul>
 * For an SDR output the clip compresses: by its active HdrCompression placed after this monitor (its sigmoid at the
 * time), else, an HDR clip (Clip.isHdrClip()) without active compression and a mode computed in HDR, by the default
 * sigmoid (Clip.defaultCompression()); an HDR output keeps the values (but an active compression after it). The
 * summary gives the peak of the image, its part above the SDR white and the part clipped by the output. Analysis of
 * the work / full screen images only (as the other monitors), frozen while playing
 */
public class HdrCurve extends MonitorProcessor {
	static final int FINE = HdrCompression.FINE;
	static final double REF_NITS = HdrCompression.REF_NITS;
	static final int MAX_SAMPLES = 400000, MARGIN = 8, DISPLAY_MS = 2000;

	/** Last analysis: distributions of the layers, of the largest layer of each pixel */
	static class Dist {
		final long[][] layers = new long[3][FINE];
		final long[] max = new long[FINE];
		long total = 0;
		double peak = 0;
		boolean hdr = false;
	}

	volatile Dist dist = null;
	/** Time and processing mode of the last analysis */
	volatile long lastTime = 0;
	volatile int lastMode = TDConfig.PROCESSING_MODE_WORK;
	//Headroom of the screen of the main window (UI thread)
	double screenHeadroom = 0;
	String screenName = "";
	long screenCheckMS = 0;

	public HdrCurve(TDenlive aTDe, Media aTargetMedia) {
		super(aTDe, aTargetMedia);
	}

	@Override
	public String getClassName() {return "HdrCurve";}

	@Override
	void setDescr() {
		super.setDescr();
		icon = "colorPalette.gif";
	}

	@Override
	public String[] modes() {return new String[] {"Monitor", "Render"};}

	@Override
	public int drawingHeight() {return 150;}

	String lng(String aKey) {
		return tde.gui.lngs.get("HdrCurve."+aKey);
	}

	boolean isPlaying() {
		return tde != null && tde.gui != null && tde.gui.playerControlGUI != null && tde.gui.playerControlGUI.isPlaying();
	}

	//------------------------------------------------------------------ Analysis

	@Override
	public void process2Awt(Media aMedia, int aProcessingMode, long aTime) {
		if(!isWatched() || isPlaying()
				|| (aProcessingMode != TDConfig.PROCESSING_MODE_WORK && aProcessingMode != TDConfig.PROCESSING_MODE_FULLSCREEN)) {
			return;
		}
		try {
			Dist aD = new Dist();
			BufferedImage aBL = aMedia.getWorkLeft(aProcessingMode, aTime);
			BufferedImage aBR = aMedia.getWorkRight(aProcessingMode, aTime);
			if(aBL == null) {
				return;
			}
			measure(Planes.of(aBL), aD);
			if(aBR != null && aBR != aBL) {
				measure(Planes.of(aBR), aD);
			}
			lastTime = aTime;
			lastMode = aProcessingMode;
			dist = aD;
			updated();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	static void measure(Planes aP,Dist aD) {
		aD.hdr |= aP.hdr;
		int aStep = Math.max(1, (int)Math.ceil(Math.sqrt(aP.w*(double)aP.h/MAX_SAMPLES)));
		for(int y = 0;y < aP.h;y += aStep) {
			for(int x = 0;x < aP.w;x += aStep) {
				int p = y*aP.w+x;
				if(aP.a[p] <= 0) {
					continue;
				}
				double r = HdrCompression.toLinear(aP.r[p]), g = HdrCompression.toLinear(aP.g[p]), b = HdrCompression.toLinear(aP.b[p]);
				aD.layers[0][HdrCompression.fineBin(r)]++;
				aD.layers[1][HdrCompression.fineBin(g)]++;
				aD.layers[2][HdrCompression.fineBin(b)]++;
				double aM = Math.max(r, Math.max(g, b));
				aD.max[HdrCompression.fineBin(aM)]++;
				aD.peak = Math.max(aD.peak, aM);
				aD.total++;
			}
		}
	}

	/** Part (0..1) of the pixels whose largest layer is above the linear value aV */
	static double partAbove(Dist aD,double aV) {
		if(aD.total == 0) {
			return 0;
		}
		//Margin for the values brought exactly to it (roundings)
		int aB = HdrCompression.fineBin(aV*1.0005);
		long aN = 0;
		for(int b = aB+1;b < FINE;b++) {
			aN += aD.max[b];
		}
		return aN/(double)aD.total;
	}

	//------------------------------------------------------------------ Curve of the output

	/** The curve of the output: linear source light -> linear output light, up to outMax */
	class Curve {
		/** Largest output (linear, x the SDR white) */
		double outMax = 1;
		/** Sigmoid applied first (null: none) */
		HdrCompression.Sigmoid sigmoid = null;
		/** Description of the output and of the compression */
		String output = "", compression = "";

		double map(double aV) {
			double aO = sigmoid != null ? sigmoid.map(aV) : aV;
			return Math.max(0, Math.min(outMax, aO));
		}
	}

	/** Active HdrCompression after this processor in its clip, null if none */
	HdrCompression compressionAfter() {
		if(!(targetMedia instanceof Clip)) {
			return null;
		}
		Vector<Processor> aPs = new Vector<Processor>(((Clip)targetMedia).getProcessors());
		int aI = aPs.indexOf(this);
		for(int i = aI+1;i < aPs.size();i++) {
			if(aPs.get(i).isActive && aPs.get(i) instanceof HdrCompression) {
				return (HdrCompression)aPs.get(i);
			}
		}
		return null;
	}

	/** Curve of the output of the mode (UI thread) */
	Curve curve() {
		Curve aC = new Curve();
		boolean aMonitor = mode == 0;
		int aProcMode = aMonitor ? tde.gui.monitorGUI.processingMode : TDConfig.PROCESSING_MODE_RENDER;
		boolean aFloat = tde.config.processingHdr[aProcMode];
		boolean aHdrOut;
		if(aMonitor) {
			aHdrOut = HdrCompression.hdrMonitorMode == aProcMode;
			if(aHdrOut) {
				updateScreen();
				aC.outMax = Math.max(1, screenHeadroom);
				aC.output = lng("OutMonitorHdr").replace("%NAME%", screenName).replace("%X%", num(aC.outMax))
						.replace("%NITS%", String.format("%.0f", aC.outMax*REF_NITS));
			}
			else {
				aC.output = lng("OutMonitorSdr");
			}
		}
		else {
			String aOut = tde.config.renderOutputHdr;
			aHdrOut = aFloat && !"SDR".equals(aOut);
			if(aHdrOut) {
				aC.outMax = ("PQ".equals(aOut) ? 10000 : 1000)/REF_NITS;
				aC.output = lng("OutRender").replace("%OUT%", aOut).replace("%NITS%", String.format("%.0f", aC.outMax*REF_NITS));
			}
			else {
				aC.output = lng(aFloat ? "OutRenderSdr" : "OutRender8");
			}
		}
		HdrCompression aHc = compressionAfter();
		if(aHc != null) {
			aC.sigmoid = new HdrCompression.Sigmoid(aHc.valuesAt(lastTime));
			aC.compression = lng("CompClip");
		}
		else if(!aHdrOut && aFloat && targetMedia instanceof Clip && ((Clip)targetMedia).isHdrClip()
				&& !((Clip)targetMedia).hasActiveCompression()) {
			aC.sigmoid = new HdrCompression.Sigmoid(HdrCompression.defaultValues());
			aC.compression = lng("CompDefault");
		}
		else {
			aC.compression = lng(aHdrOut ? "CompNone" : "CompClipped");
		}
		return aC;
	}

	void updateScreen() {
		long aNow = System.currentTimeMillis();
		if(aNow-screenCheckMS < DISPLAY_MS) {
			return;
		}
		screenCheckMS = aNow;
		com.cubaix.TDenlive.utils.DisplayHdr.Info aI = com.cubaix.TDenlive.utils.DisplayHdr.query(tde.gui.shell);
		screenHeadroom = aI == null ? 1 : (aI.current > 0 ? aI.current : aI.headroom());
		screenName = aI == null || aI.name.isEmpty() ? "?" : aI.name;
	}

	static String num(double aV) {
		return aV >= 10 ? String.format("%.0f", aV) : String.format("%.1f", aV);
	}

	//------------------------------------------------------------------ Drawing

	static double enc(double aV) {
		return HdrCompression.enc(aV);
	}

	/** x of the linear value aV on an axis 0..aVMax of width aW */
	static int xOf(double aV,double aVMax,int aW) {
		return (int)Math.round(Math.min(1, enc(aV)/enc(aVMax))*(aW-1));
	}

	@Override
	public void paint(GC aGC, Rectangle aR) {
		aGC.setBackground(tde.gui.display.getSystemColor(SWT.COLOR_BLACK));
		aGC.fillRectangle(aR);
		if(aR.width < 20 || aR.height < 20) {
			return;
		}
		aGC.setFont(tde.gui.fontsSwt.roboto);
		aGC.setAntialias(SWT.ON);
		Color aGray = tde.gui.display.getSystemColor(SWT.COLOR_GRAY);
		Dist aD = dist;
		if(aD == null) {
			aGC.setForeground(aGray);
			aGC.drawString(lng("Waiting"), aR.x+4, aR.y+2, true);
			return;
		}
		Curve aC = curve();
		int aTH = aGC.getFontMetrics().getHeight();
		//Axis: a power of 2 above the peak, the output and the white of the sigmoid
		double aM = Math.max(2, Math.max(aD.peak, aC.sigmoid != null ? Math.max(aC.sigmoid.white, aC.outMax) : aC.outMax));
		double aVMax = 2;
		while(aVMax < aM && aVMax < HdrCompression.AXIS_MAX) {
			aVMax *= 2;
		}
		Rectangle aG = new Rectangle(aR.x+MARGIN, aR.y+2*aTH+2, aR.width-2*MARGIN, aR.height-4*aTH-6);
		if(aG.height < 10) {
			return;
		}
		drawHistogram(aGC, aG, aD, aVMax);
		Color aOrange = new Color(tde.gui.display, 255, 150, 30);
		Color aYellow = new Color(tde.gui.display, 255, 230, 60);
		Color aRed = new Color(tde.gui.display, 255, 70, 70);
		try {
			//SDR white (dotted), ticks x1, x2, x4...
			int aX1 = aG.x+xOf(1, aVMax, aG.width);
			aGC.setLineStyle(SWT.LINE_DOT);
			aGC.setForeground(tde.gui.display.getSystemColor(SWT.COLOR_WHITE));
			aGC.drawLine(aX1, aG.y, aX1, aG.y+aG.height);
			aGC.setLineStyle(SWT.LINE_SOLID);
			aGC.setForeground(aGray);
			for(double v = 1;v <= aVMax;v *= 2) {
				int aX = aG.x+xOf(v, aVMax, aG.width);
				aGC.drawLine(aX, aG.y+aG.height, aX, aG.y+aG.height+3);
				String aL = "×"+(int)v+(v == 1 ? " ("+(int)REF_NITS+" nits)" : "");
				Point aE = aGC.stringExtent(aL);
				aGC.drawString(aL, Math.max(aR.x, Math.min(aR.x+aR.width-aE.x, aX-aE.x/2)), aG.y+aG.height+3, true);
			}
			//Largest output (red) when above the SDR white; middle (dashed) and white of the sigmoid (orange)
			if(aC.outMax > 1.001 && aC.outMax < aVMax) {
				int aXO = aG.x+xOf(aC.outMax, aVMax, aG.width);
				aGC.setForeground(aRed);
				aGC.drawLine(aXO, aG.y, aXO, aG.y+aG.height);
				String aMark = lng("MaxMark");
				int aMW = aGC.stringExtent(aMark).x;
				aGC.drawString(aMark, aXO+2+aMW > aR.x+aR.width ? aXO-2-aMW : aXO+2, aG.y, true);
			}
			if(aC.sigmoid != null) {
				aGC.setForeground(aOrange);
				int aXM = aG.x+xOf(aC.sigmoid.mid, aVMax, aG.width);
				aGC.setLineStyle(SWT.LINE_DASH);
				aGC.drawLine(aXM, aG.y, aXM, aG.y+aG.height);
				aGC.setLineStyle(SWT.LINE_SOLID);
				int aXW = aG.x+xOf(aC.sigmoid.white, aVMax, aG.width);
				aGC.drawLine(aXW, aG.y, aXW, aG.y+aG.height);
			}
			//The curve: source light on x, output light on y (0 at the bottom, the largest output at the top)
			aGC.setForeground(aYellow);
			aGC.setLineWidth(2);
			double aEMax = enc(aVMax), aEOut = enc(aC.outMax);
			int aPX = -1, aPY = -1;
			for(int x = 0;x < aG.width;x += 2) {
				double aV = HdrCompression.dec(x/(double)(aG.width-1)*aEMax);
				double aO = enc(aC.map(aV))/aEOut;
				int aY = aG.y+aG.height-1-(int)Math.round(Math.min(1, aO)*(aG.height-1));
				if(aPX >= 0) {
					aGC.drawLine(aPX, aPY, aG.x+x, aY);
				}
				aPX = aG.x+x;
				aPY = aY;
			}
			aGC.setLineWidth(1);
			//Summary: peak and part above the SDR white; output; compression and part clipped
			aGC.setForeground(aGray);
			String aInfo = aD.hdr ? lng("Peak").replace("%V%", num(aD.peak)).replace("%NITS%", String.format("%.0f", aD.peak*REF_NITS))
					.replace("%P%", String.format("%.1f", 100*partAbove(aD, 1))) : lng("Sdr8");
			aGC.drawString(aInfo, aR.x+4, aR.y+1, true);
			aGC.drawString(aC.output, aR.x+4, aR.y+aTH+1, true);
			//Clipped: above the white of the sigmoid, else above the largest output
			double aClipAt = aC.sigmoid != null ? aC.sigmoid.white : aC.outMax;
			double aClip = 100*partAbove(aD, aClipAt);
			int aBY = aG.y+aG.height+aTH+4;
			aGC.drawString(aC.compression, aR.x+4, aBY, true);
			aGC.setForeground(aClip >= 0.1 ? aRed : aGray);
			aGC.drawString(lng("Clipped").replace("%P%", String.format("%.1f", aClip)), aR.x+4, aBY+aTH, true);
		}
		finally {
			aOrange.dispose();
			aYellow.dispose();
			aRed.dispose();
		}
	}

	/** Histogram of the layers on the axis 0..aVMax (values above it in the last column), additive colors */
	void drawHistogram(GC aGC,Rectangle aG,Dist aD,double aVMax) {
		int aW = aG.width, aH = aG.height;
		long[][] aCols = new long[3][aW];
		double aEMax = enc(aVMax);
		for(int b = 0;b < FINE;b++) {
			double aE = b/(double)(FINE-1)*HdrCompression.ENC_MAX;
			int aX = (int)Math.min(aW-1, Math.round(aE/aEMax*(aW-1)));
			for(int c = 0;c < 3;c++) {
				aCols[c][aX] += aD.layers[c][b];
			}
		}
		long aMax = 1;
		for(int c = 0;c < 3;c++) {
			for(int x = 1;x < aW-1;x++) {
				aMax = Math.max(aMax, aCols[c][x]);
			}
		}
		BufferedImage aBI = new BufferedImage(aW, aH, BufferedImage.TYPE_INT_ARGB);
		int[] aPix = ((DataBufferInt)aBI.getRaster().getDataBuffer()).getData();
		java.util.Arrays.fill(aPix, 0xFF000000);
		int[] aShift = {16, 8, 0};
		int[] aLevel = {200, 200, 230};
		for(int c = 0;c < 3;c++) {
			for(int x = 0;x < aW;x++) {
				int aBarH = (int)Math.min(aH, Math.round(aCols[c][x]*(double)aH/aMax));
				for(int y = 0;y < aBarH;y++) {
					int p = (aH-1-y)*aW+x;
					int aV = Math.min(255, ((aPix[p] >> aShift[c]) & 0xFF)+aLevel[c]);
					aPix[p] = (aPix[p] & ~(0xFF << aShift[c])) | aV << aShift[c];
				}
			}
		}
		Image aImg = ImageUtils.imageToSwt(tde.gui.display, aBI);
		try {
			aGC.drawImage(aImg, aG.x, aG.y);
		}
		finally {
			aImg.dispose();
		}
	}
}
