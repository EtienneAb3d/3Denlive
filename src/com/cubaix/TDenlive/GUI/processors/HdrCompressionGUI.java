package com.cubaix.TDenlive.GUI.processors;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CLabel;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import com.cubaix.TDenlive.GUI.AppMessageBox;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.GUI.HelpIcon;
import com.cubaix.TDenlive.processors.HdrCompression;
import com.cubaix.TDenlive.processors.HdrCompression.Stats;
import com.cubaix.TDenlive.processors.Processor;
import com.cubaix.TDenlive.utils.DisplayHdr;
import com.cubaix.TDenlive.utils.ImageUtils;

/**
 * Panel of HdrCompression: graph "Source" (distribution of the layers R, G, B of both views at the input, the
 * sigmoid over it: light of the source on x, SDR value given on y; marks: the middle of the sigmoid dashed, its
 * white), the 3 settings of the sigmoid, the capacities of the screen holding the
 * window (utils.DisplayHdr, read again every DISPLAY_MS: the window may move to another screen), the graph after the
 * compression (in red "cannot be computed" when the monitor computes in SDR), then the graph "SDR
 * (center view)": what the SDR outputs show (clipped at the SDR white), with a help icon. Horizontal axis
 * enc(v) = v^(1/2.4), from 0 to a power of 2 above the peaks and the white, shared by the first two graphs; the
 * SDR graph from 0 to the SDR white. When it is shown and the monitor computes in SDR, a question proposes the HDR
 * computation of the monitor (refused: not asked again in the session)
 */
public class HdrCompressionGUI extends ParamProcessorGUI {
	static final int POLL_MS = 40, DISPLAY_MS = 1000, GRAPH_H = 90;
	/**
	 * Margin left and right of the axis of the graphs, and width drawn there by the extreme columns (the values at 0,
	 * and the values beyond the axis, clipped at the SDR white in the SDR graph): visible, not lost on the border
	 */
	static final int MARGIN = 8, EDGE_W = 4;
	static final double REF_NITS = HdrCompression.REF_NITS;
	/** The user refused the HDR computation of the monitor (session) */
	static boolean declined = false;

	Canvas srcC, outC, sdrC;
	Composite displayRow;
	CLabel displayL;
	long shownVersion;
	boolean shownHdr;
	long displayCheckMS;
	String displayText;

	public HdrCompressionGUI(TDenlive aTDe, Composite aParent,Processor aP) {
		super(aTDe, aParent,aP);
		shownVersion = -1;
		shownHdr = monitorHdr();
		displayCheckMS = 0;
		hc().watchedMS = System.currentTimeMillis();
		poll();
		tde.gui.monitorGUI.redraw();
		tde.gui.display.asyncExec(() -> askHdr());
	}

	HdrCompression hc() {
		return (HdrCompression)pp;
	}

	String lng(String aKey) {
		return tde.gui.lngs.get("HdrCompression."+aKey);
	}

	boolean monitorHdr() {
		return tde.config.processingHdr[tde.gui.monitorGUI.processingMode];
	}

	CLabel title(Composite aParent,String aKey) {
		CLabel aL = new CLabel(aParent, SWT.NONE);
		tde.gui.applyColorFont(aL);
		aL.setText(lng(aKey));
		return aL;
	}

	Canvas graph(int aKind) {
		Canvas aC = new Canvas(wgt, SWT.DOUBLE_BUFFERED);
		GridData aGD = new GridData(GridData.FILL_HORIZONTAL);
		aGD.heightHint = tde.gui.h(GRAPH_H);
		aC.setLayoutData(aGD);
		aC.addListener(SWT.Paint, e -> {
			try {
				paintGraph(e.gc, aC.getClientArea(), aKind);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		});
		return aC;
	}

	@Override
	protected void beforeParams() {
		title(wgt, "Source");
		srcC = graph(0);
	}

	@Override
	protected void afterParams() {
		//Capacities of the screen
		displayRow = new Composite(wgt, SWT.NONE);
		tde.gui.applyColorFont(displayRow);
		displayRow.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		GridLayout aGL = new GridLayout(1, false);
		aGL.marginWidth = aGL.marginHeight = 0;
		displayRow.setLayout(aGL);
		displayL = new CLabel(displayRow, SWT.WRAP);
		tde.gui.applyColorFont(displayL);
		displayL.setForeground(tde.gui.colorsSwt.VIOLET);
		displayL.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		showDisplay(null);

		title(wgt, "After");
		outC = graph(1);

		Composite aSdrRow = new Composite(wgt, SWT.NONE);
		tde.gui.applyColorFont(aSdrRow);
		aSdrRow.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		GridLayout aSGL = new GridLayout(2, false);
		aSGL.marginWidth = aSGL.marginHeight = 0;
		aSdrRow.setLayout(aSGL);
		title(aSdrRow, "Sdr");
		HelpIcon.create(tde, aSdrRow, () -> lng("SdrHelp")).setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));
		sdrC = graph(2);
	}

	//------------------------------------------------------------------ Monitor in HDR

	void askHdr() {
		if(wgt.isDisposed() || declined || monitorHdr()) {
			return;
		}
		AppMessageBox aMB = new AppMessageBox(tde.gui.shell, SWT.ICON_QUESTION | SWT.YES | SWT.NO);
		aMB.setText(lng("AskHdrTitle"));
		aMB.setMessage(lng("AskHdr"));
		if(aMB.open() == SWT.YES) {
			tde.gui.monitorControlGUI.setMonitorHdr(true);
		}
		else {
			declined = true;
		}
		redrawGraphs();
	}

	//------------------------------------------------------------------ Screen

	static String num(double aV) {
		return aV >= 10 ? String.format("%.0f", aV) : String.format("%.1f", aV);
	}

	void showDisplay(DisplayHdr.Info aI) {
		String aT = null;
		if(aI != null) {
			StringBuilder aSB = new StringBuilder(lng("Display").replace("%NAME%", aI.name.isEmpty() ? "?" : aI.name)).append(' ');
			if(!aI.hdrCapable) {
				aSB.append(lng("DisplaySdr"));
			}
			else if(aI.potential > 0) {
				aSB.append(lng("DisplayHeadroom").replace("%MAX%", num(aI.potential)).replace("%CUR%", num(aI.current)));
			}
			else if(aI.maxNits > 0) {
				aSB.append(lng("DisplayNits").replace("%NITS%", String.format("%.0f", aI.maxNits)).replace("%X%", num(aI.maxNits/REF_NITS)));
			}
			else {
				aSB.append(lng("DisplayHdr"));
			}
			if(aI.hdrActive != null) {
				aSB.append(' ').append(lng(aI.hdrActive ? "DisplayHdrOn" : Boolean.FALSE.equals(aI.hdrSupported) ? "DisplayHdrNoPath" : "DisplayHdrOff"));
			}
			if(aI.fromEdid) {
				aSB.append(' ').append(lng("DisplayEdid"));
			}
			aT = aSB.toString();
		}
		if(aT != null && aT.equals(displayText)) {
			return;
		}
		displayText = aT;
		boolean aShow = aT != null;
		((GridData)displayRow.getLayoutData()).exclude = !aShow;
		displayRow.setVisible(aShow);
		displayL.setText(aShow ? aT : "");
		wgt.layout(true, true);
		if(!wgt.getParent().isDisposed()) {
			wgt.getParent().layout(true, true);
		}
	}

	//------------------------------------------------------------------ Polling

	void poll() {
		if(wgt.isDisposed()) {
			return;
		}
		if(srcC.isVisible()) {
			boolean aWasWatched = hc().isWatched();
			hc().watchedMS = System.currentTimeMillis();
			if(!aWasWatched) {
				tde.gui.monitorGUI.redraw();
			}
		}
		if(hc().version != shownVersion || shownHdr != monitorHdr()) {
			shownVersion = hc().version;
			shownHdr = monitorHdr();
			redrawGraphs();
		}
		long aNow = System.currentTimeMillis();
		if(aNow-displayCheckMS > DISPLAY_MS) {
			displayCheckMS = aNow;
			showDisplay(DisplayHdr.query(wgt.getShell()));
		}
		tde.gui.display.timerExec(POLL_MS, () -> poll());
	}

	void redrawGraphs() {
		for(Canvas aC : new Canvas[] {srcC, outC, sdrC}) {
			if(aC != null && !aC.isDisposed()) {
				aC.redraw();
			}
		}
	}

	@Override
	void changed() {
		super.changed();
		redrawGraphs();
	}

	//------------------------------------------------------------------ Graphs

	/** Upper end of the axis of the first two graphs: a power of 2 above the peaks and the white */
	static double axisMax(Stats aS,double aWhite) {
		double aM = Math.max(2, Math.max(aWhite, aS == null ? 0 : Math.max(aS.inPeak, aS.outPeak)));
		double aP = 2;
		while(aP < aM && aP < HdrCompression.AXIS_MAX) {
			aP *= 2;
		}
		return aP;
	}

	/** x of the value aV on an axis 0..aVMax of width aW */
	static int xOf(double aV,double aVMax,int aW) {
		return (int)Math.round(Math.min(1, HdrCompression.enc(aV)/HdrCompression.enc(aVMax))*(aW-1));
	}

	void paintGraph(GC aGC,Rectangle aR,int aKind) {
		aGC.setBackground(tde.gui.display.getSystemColor(SWT.COLOR_BLACK));
		aGC.fillRectangle(aR);
		if(aR.width < 10 || aR.height < 10) {
			return;
		}
		aGC.setFont(tde.gui.fontsSwt.roboto);
		aGC.setAntialias(SWT.ON);
		int aKey = lkf.getSelection() >= 0 ? lkf.displayKey(lkf.getSelection()) : 0;
		double[] aVals = new double[pp.params().length];
		for(int i = 0;i < aVals.length;i++) {
			aVals[i] = pp.get(aKey, i);
		}
		HdrCompression.Sigmoid aSig = new HdrCompression.Sigmoid(aVals);
		Stats aS = hc().stats;
		boolean aSdrMonitor = !monitorHdr() || (aS != null && !aS.hdr);
		if(aKind == 1 && aSdrMonitor) {
			//The compression of the values above the SDR white cannot be computed on 8 bits images
			aGC.setForeground(tde.gui.colorsSwt.RED);
			String aT = lng("NotHdr");
			Point aE = aGC.textExtent(aT, SWT.DRAW_DELIMITER | SWT.DRAW_TRANSPARENT);
			aGC.drawText(aT, aR.x+Math.max(4, (aR.width-aE.x)/2), aR.y+Math.max(2, (aR.height-aE.y)/2), SWT.DRAW_DELIMITER | SWT.DRAW_TRANSPARENT);
			return;
		}
		if(aS == null) {
			aGC.setForeground(tde.gui.display.getSystemColor(SWT.COLOR_GRAY));
			aGC.drawString(lng("Waiting"), aR.x+4, aR.y+2, true);
			return;
		}
		double aVMax = aKind == 2 ? 1 : axisMax(aS, aSig.white);
		int aTextH = aGC.getFontMetrics().getHeight();
		Rectangle aG = new Rectangle(aR.x+MARGIN, aR.y+aTextH+2, aR.width-2*MARGIN, aR.height-2*aTextH-4);
		if(aG.height < 10) {
			return;
		}
		long[][] aFine = aKind == 0 ? aS.in : aS.out;
		drawHistogram(aGC, aG, aFine, aVMax);

		//Marks
		int aX1 = aG.x+xOf(1, aVMax, aG.width);
		Color aWhite = tde.gui.display.getSystemColor(SWT.COLOR_WHITE);
		Color aOrange = new Color(tde.gui.display, 255, 150, 30);
		Color aYellow = new Color(tde.gui.display, 255, 230, 60);
		try {
			aGC.setLineStyle(SWT.LINE_DOT);
			aGC.setForeground(aWhite);
			aGC.drawLine(aX1, aG.y, aX1, aG.y+aG.height);
			aGC.setLineStyle(SWT.LINE_SOLID);
			//Ticks: x1, x2, x4... (x0.25, x0.5, x1 on the SDR axis)
			aGC.setForeground(tde.gui.display.getSystemColor(SWT.COLOR_GRAY));
			double[] aTicks = aKind == 2 ? new double[] {0.25, 0.5, 1} : null;
			if(aTicks == null) {
				java.util.Vector<Double> aTs = new java.util.Vector<Double>();
				for(double v = 1;v <= aVMax;v *= 2) {
					aTs.add(v);
				}
				aTicks = new double[aTs.size()];
				for(int i = 0;i < aTicks.length;i++) {
					aTicks[i] = aTs.get(i);
				}
			}
			for(double aT : aTicks) {
				int aX = aG.x+xOf(aT, aVMax, aG.width);
				aGC.drawLine(aX, aG.y+aG.height, aX, aG.y+aG.height+3);
				String aL = (aT < 1 ? String.format("%.2f", aT) : "×"+(int)aT)+(aT == 1 ? " ("+(int)REF_NITS+" nits)" : "");
				Point aE = aGC.stringExtent(aL);
				aGC.drawString(aL, Math.max(aR.x, Math.min(aR.x+aR.width-aE.x, aX-aE.x/2)), aG.y+aG.height+3, true);
			}
			if(aKind == 0) {
				//Middle of the sigmoid (dashed), its white (the light brought to the SDR white)
				aGC.setForeground(aOrange);
				int aXM = aG.x+xOf(aSig.mid, aVMax, aG.width);
				aGC.setLineStyle(SWT.LINE_DASH);
				aGC.drawLine(aXM, aG.y, aXM, aG.y+aG.height);
				aGC.setLineStyle(SWT.LINE_SOLID);
				String aMark = lng("WhiteMark");
				int aXL = aG.x+xOf(aSig.white, aVMax, aG.width);
				aGC.drawLine(aXL, aG.y, aXL, aG.y+aG.height);
				int aMW = aGC.stringExtent(aMark).x;
				aGC.drawString(aMark, aXL+2+aMW > aR.x+aR.width ? aXL-2-aMW : aXL+2, aG.y, true);
			}
			if(aKind == 0) {
				//The sigmoid over the distribution of the source: light of the source on x (the axis of the graph), SDR
				//value given on y (0 at the bottom, the white at the top, on the sRGB curve as the images)
				aGC.setForeground(aYellow);
				aGC.setLineWidth(2);
				double aEMax = HdrCompression.enc(aVMax);
				int aPrevX = -1, aPrevY = -1;
				for(int x = 0;x < aG.width;x += 2) {
					double aV = HdrCompression.dec(x/(double)(aG.width-1)*aEMax);
					double aO = HdrCompression.toValue(aSig.map(aV));
					int aY = aG.y+aG.height-1-(int)Math.round(Math.min(1, aO)*(aG.height-1));
					if(aPrevX >= 0) {
						aGC.drawLine(aPrevX, aPrevY, aG.x+x, aY);
					}
					aPrevX = aG.x+x;
					aPrevY = aY;
				}
				aGC.setLineWidth(1);
			}
			//Summary above the graph
			String aInfo;
			if(aKind == 2) {
				double aPart = aS.total == 0 ? 0 : 100.0*aS.outAbove/aS.total;
				aInfo = lng("Clipped").replace("%P%", String.format("%.1f", aPart));
				aGC.setForeground(aPart >= 0.1 ? tde.gui.colorsSwt.RED : tde.gui.display.getSystemColor(SWT.COLOR_GRAY));
			}
			else {
				double aPk = aKind == 0 ? aS.inPeak : aS.outPeak;
				long aAbove = aKind == 0 ? aS.inAbove : aS.outAbove;
				aInfo = lng("PeakInfo").replace("%V%", num(aPk)).replace("%NITS%", String.format("%.0f", aPk*REF_NITS))
						.replace("%P%", String.format("%.1f", aS.total == 0 ? 0 : 100.0*aAbove/aS.total));
				aGC.setForeground(tde.gui.display.getSystemColor(SWT.COLOR_GRAY));
			}
			aGC.drawString(aInfo, aR.x+4, aR.y+1, true);
		}
		finally {
			aOrange.dispose();
			aYellow.dispose();
		}
	}

	/** Histogram of the fine distributions aFine on the axis 0..aVMax (values above it in the last column) */
	void drawHistogram(GC aGC,Rectangle aG,long[][] aFine,double aVMax) {
		int aW = aG.width, aH = aG.height;
		long[][] aCols = new long[3][aW];
		double aEMax = HdrCompression.enc(aVMax);
		for(int b = 0;b < HdrCompression.FINE;b++) {
			double aE = b/(double)(HdrCompression.FINE-1)*HdrCompression.ENC_MAX;
			int aX = (int)Math.min(aW-1, Math.round(aE/aEMax*(aW-1)));
			for(int c = 0;c < 3;c++) {
				aCols[c][aX] += aFine[c][b];
			}
		}
		long aMax = 1;
		for(int c = 0;c < 3;c++) {
			for(int x = 1;x < aW-1;x++) {
				aMax = Math.max(aMax, aCols[c][x]);
			}
		}
		//The axis from MARGIN to MARGIN + aW - 1, the extreme columns widened into the margins
		int aIW = aW+2*MARGIN;
		BufferedImage aBI = new BufferedImage(aIW, aH, BufferedImage.TYPE_INT_ARGB);
		int[] aPix = ((DataBufferInt)aBI.getRaster().getDataBuffer()).getData();
		java.util.Arrays.fill(aPix, 0xFF000000);
		int[] aShift = {16, 8, 0};
		int[] aLevel = {200, 200, 230};
		for(int c = 0;c < 3;c++) {
			for(int x = 0;x < aW;x++) {
				int aBarH = (int)Math.min(aH, Math.round(aCols[c][x]*(double)aH/aMax));
				int aX0 = MARGIN+x, aX1 = MARGIN+x;
				if(x == 0) {
					aX0 = MARGIN-EDGE_W;
				}
				else if(x == aW-1) {
					aX1 = MARGIN+aW-1+EDGE_W;
				}
				for(int aXI = aX0;aXI <= aX1;aXI++) {
					paintBar(aPix, aIW, aH, aXI, aBarH, aShift[c], aLevel[c]);
				}
			}
		}
		Image aImg = ImageUtils.imageToSwt(tde.gui.display, aBI);
		try {
			aGC.drawImage(aImg, aG.x-MARGIN, aG.y);
		}
		finally {
			aImg.dispose();
		}
	}

	/** Adds aLevel to the layer at aShift of the column aX, over aBarH pixels from the bottom */
	static void paintBar(int[] aPix,int aIW,int aH,int aX,int aBarH,int aShift,int aLevel) {
		for(int y = 0;y < aBarH;y++) {
			int p = (aH-1-y)*aIW+aX;
			int aV = Math.min(255, ((aPix[p] >> aShift) & 0xFF)+aLevel);
			aPix[p] = (aPix[p] & ~(0xFF << aShift)) | aV << aShift;
		}
	}
}
