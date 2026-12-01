package com.cubaix.TDenlive.GUI.processors;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.GUI.CompositePanel;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.processors.Processor;

public class ProcessorGUI extends CompositePanel {
	Processor proc = null;
	
	public ProcessorGUI(TDenlive aTDe,Composite aParent,Processor aP) {
		super(aTDe, aParent);
		proc = aP;
	}

	/** How often the HDR notice checks its state */
	static final int HDR_NOTICE_MS = 1000;

	/**
	 * Violet notice of the processors that can bring an SDR clip above the SDR white (Processor.canExceedSdrWhite()):
	 * shown while its settings do it on an SDR source without an active HDR compression and the monitor computes in
	 * HDR: the clip, made HDR, gets the default compression for the monitor (Clip.defaultCompression()), which also
	 * lowers values below the SDR white: the monitor is not exactly what an HDR rendering gives. Checked every
	 * HDR_NOTICE_MS while the panel exists
	 */
	protected void addHdrNotice(Composite aParent) {
		Label aL = new Label(aParent, SWT.WRAP);
		tde.gui.applyColorFont(aL);
		//A status, in violet as all the statuses of the processor panels
		aL.setForeground(tde.gui.colorsSwt.VIOLET);
		GridData aGD = new GridData(GridData.FILL_HORIZONTAL);
		aGD.widthHint = 100;
		aL.setLayoutData(aGD);
		aL.setText(tde.gui.lngs.get("Processor.HdrNotice"));
		boolean aShow = hdrNoticeShown();
		aGD.exclude = !aShow;
		aL.setVisible(aShow);
		Runnable[] aPoll = new Runnable[1];
		aPoll[0] = () -> {
			if(aL.isDisposed()) {
				return;
			}
			boolean aNow = hdrNoticeShown();
			if(aNow == aGD.exclude) {
				aGD.exclude = !aNow;
				aL.setVisible(aNow);
				aL.requestLayout();
				//The list of the processors scrolls to its new height
				tde.gui.display.asyncExec(() -> {
					if(tde.gui.processorGUI != null) {
						tde.gui.processorGUI.updateScroll();
					}
				});
			}
			tde.gui.display.timerExec(HDR_NOTICE_MS, aPoll[0]);
		};
		tde.gui.display.timerExec(HDR_NOTICE_MS, aPoll[0]);
	}

	/** The condition of addHdrNotice() */
	boolean hdrNoticeShown() {
		try {
			if(proc == null || !proc.isActive || !(proc.targetMedia instanceof Clip) || tde.gui.monitorGUI == null) {
				return false;
			}
			int aMode = tde.gui.monitorGUI.processingMode;
			if(aMode < 0 || aMode >= tde.config.processingHdr.length || !tde.config.processingHdr[aMode]) {
				return false;
			}
			Clip aC = (Clip)proc.targetMedia;
			return proc.canExceedSdrWhite() && !aC.hasActiveCompression()
					&& (aC.getMedia() == null || !aC.getMedia().isHdrSource());
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return false;
		}
	}
}
