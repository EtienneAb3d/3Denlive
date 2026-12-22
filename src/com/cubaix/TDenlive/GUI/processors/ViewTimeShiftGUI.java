package com.cubaix.TDenlive.GUI.processors;

import java.util.Locale;
import java.util.Vector;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Text;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.GUI.widgets.LabelCombo;
import com.cubaix.TDenlive.GUI.widgets.LabelKeyFrame;
import com.cubaix.TDenlive.GUI.widgets.LabelScale;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.StereoMovie;
import com.cubaix.TDenlive.processors.Processor;
import com.cubaix.TDenlive.processors.ViewTimeShift;

/**
 * Time shift between the left and right views (processors.ViewTimeShift), with key frames: the view moved (right,
 * left, both 50 / 50: a setting of the clip), the shift in ms (right view minus left view) typed, and its slider,
 * logarithmic on each side of 0: from 1 frame of the video to MAX_MS (1 s), to the right the right view ahead, to the
 * left the left view ahead (0 at the middle: no shift)
 */
public class ViewTimeShiftGUI extends ProcessorGUI {
	//Slider positions on each side of 0: 1 = 1 frame, STEPS = MAX_MS
	static final int STEPS = 1000;
	ViewTimeShift vts = null;
	Clip clip = null;
	Composite wgt = null;
	LabelKeyFrame lkf = null;
	LabelScale shiftLS = null;
	Text msT = null;
	Label framesL = null;

	public ViewTimeShiftGUI(TDenlive aTDe, Composite aParent,Processor aP) {
		super(aTDe, aParent,aP);
		vts = (ViewTimeShift)proc;
		clip = (Clip)vts.targetMedia;
		createContents();
	}

	/** Frame rate of the video of the clip (the montage rate until a reader of the video knows it) */
	double fps() {
		double aFps = clip.getMedia() instanceof StereoMovie ? ((StereoMovie)clip.getMedia()).videoFps() : -1;
		return aFps > 0 ? aFps : tde.config.outFps;
	}

	/** Duration of a frame of the video (ms), below MAX_MS */
	double frameMS() {
		return Math.min(1000/fps(), ViewTimeShift.MAX_MS/2);
	}

	/** Slider position of a shift: 0, else logarithmic from 1 frame (1) to MAX_MS (STEPS), with its sign */
	int toSlider(double aMs) {
		double aA = Math.abs(aMs);
		double aF = frameMS();
		if(aA < aF/2) {
			return 0;
		}
		if(aA <= aF) {
			return aMs < 0 ? -1 : 1;
		}
		int aS = 1+(int)Math.round((STEPS-1)*Math.log(aA/aF)/Math.log(ViewTimeShift.MAX_MS/aF));
		aS = Math.min(STEPS, aS);
		return aMs < 0 ? -aS : aS;
	}

	/** The shift of a slider position (inverse of toSlider()) */
	double fromSlider(int aS) {
		if(aS == 0) {
			return 0;
		}
		double aF = frameMS();
		double aA = aF*Math.pow(ViewTimeShift.MAX_MS/aF, (Math.abs(aS)-1)/(double)(STEPS-1));
		aA = Math.min(ViewTimeShift.MAX_MS, aA);
		return aS < 0 ? -aA : aA;
	}

	void createContents() {
		wgt = new Composite(container, SWT.NONE);
		wgt.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		GridLayout aGL = new GridLayout(1, false);
		aGL.marginLeft = aGL.marginTop = aGL.marginRight = aGL.marginBottom = 0;
		aGL.verticalSpacing = aGL.horizontalSpacing = 0;
		aGL.marginWidth = aGL.marginHeight = 0;
		wgt.setLayout(aGL);
		wgt.setBackground(tde.gui.colorsSwt.WHITE);
		wgt.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);

		int aSelectedKey = vts.getPrevKeyGT(tde.timeLineStack.getTimePosMS());
		if(aSelectedKey < 0) {
			aSelectedKey = 0;
		}

		lkf = new LabelKeyFrame(tde,wgt,vts,"K") {
			@Override
			public void change(int aValue) {
				if(aValue >= 0) {
					show(vts.getShift(aValue));
				}
			}
			@Override
			public void move(int aTime) {
				tde.timeLineStack.setRequestedTimePosMS(clip.getStartTimeMS()+aTime);
				tde.gui.timeLinesGUI.redraw();
				tde.gui.monitorGUI.redraw();
			}
		};
		lkf.setSelection(aSelectedKey);

		//The view moved: a setting of the clip (not keyed)
		Vector<String[]> aViews = new Vector<String[]>();
		for(int v = 0;v < ViewTimeShift.VIEW_TAGS.length;v++) {
			aViews.add(new String[] {""+v, tde.gui.lngs.get("ViewTimeShift.View_"+ViewTimeShift.VIEW_TAGS[v])});
		}
		new LabelCombo(tde,wgt,tde.gui.lngs.get("ViewTimeShift.View"),aViews,""+vts.getView()) {
			@Override
			public void change(String aValue) {
				vts.setView(Integer.parseInt(aValue));
				tde.gui.monitorGUI.redraw();
			}
		}.tip("ViewTimeShiftView");

		//The shift typed, in ms, and its number of frames of the video
		Composite aRow = new Composite(wgt, SWT.NONE);
		aRow.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		GridLayout aRGL = new GridLayout(4, false);
		tde.gui.applyNoMargin(aRGL);
		aRow.setLayout(aRGL);
		tde.gui.applyColorFont(aRow);
		Label aSL = new Label(aRow,SWT.NONE);
		tde.gui.applyColorFont(aSL);
		aSL.setText(tde.gui.lngs.get("ViewTimeShift.Shift"));
		msT = tde.gui.framedText(aRow, SWT.RIGHT);
		GridData aTGD = new GridData(GridData.VERTICAL_ALIGN_CENTER);
		aTGD.widthHint = 50;
		aTGD.heightHint = tde.gui.h(12)+2;//+ the frame
		msT.getParent().setLayoutData(aTGD);
		tde.gui.tip(msT, "ViewTimeShiftMs");
		msT.addListener(SWT.DefaultSelection, e -> applyMs());
		msT.addListener(SWT.FocusOut, e -> applyMs());
		Label aML = new Label(aRow,SWT.NONE);
		tde.gui.applyColorFont(aML);
		aML.setText(" ms");
		framesL = new Label(aRow,SWT.NONE);
		tde.gui.applyColorFont(framesL);
		framesL.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));

		shiftLS = new LabelScale(tde,wgt,tde.gui.lngs.get("ViewTimeShift.ShiftLetter")
				,-STEPS,0,STEPS,toSlider(vts.getShift(aSelectedKey))) {
			@Override
			public void change(int aValue) {
				if(lkf.getSelection() >= 0) {
					double aMs = fromSlider(aValue);
					lkf.edit(aEK -> vts.setShift(aEK, aMs));
					showText(aMs);
					tde.gui.monitorGUI.redraw();
				}
			}
		}.tip("ViewTimeShift_shift");

		lkf.change(lkf.displayKey(lkf.getSelection()));
		tde.timeLineStack.addTimeListener(this);
	}

	void show(double aMs) {
		shiftLS.setSelection(toSlider(aMs));
		showText(aMs);
	}

	/** The shift in ms, and in frames of the video */
	void showText(double aMs) {
		if(msT.isDisposed()) {
			return;
		}
		msT.setText(String.format(Locale.ROOT, "%.0f", aMs));
		double aFps = fps();
		framesL.setText("  "+tde.gui.lngs.get("ViewTimeShift.Frames")
				.replace("%N%", String.format(Locale.ROOT, "%.1f", Math.abs(aMs)*aFps/1000))
				.replace("%FPS%", String.format(Locale.ROOT, "%.3g", aFps)));
		framesL.getParent().layout();
	}

	void applyMs() {
		if(msT.isDisposed()) {
			return;
		}
		int aShow = lkf.displayKey(lkf.getSelection());
		try {
			double aMs = Double.parseDouble(msT.getText().trim().replace(',', '.'));
			aMs = Math.max(-ViewTimeShift.MAX_MS, Math.min(ViewTimeShift.MAX_MS, aMs));
			if(lkf.getSelection() >= 0 && aShow >= 0 && Math.abs(vts.getShift(aShow)-aMs) > 0.01) {
				double aV = aMs;
				lkf.edit(aEK -> vts.setShift(aEK, aV));
				tde.gui.monitorGUI.redraw();
			}
			show(aMs);
		}
		catch(Throwable t) {
			//Not a number: back to the value of the key
			if(aShow >= 0) {
				show(vts.getShift(aShow));
			}
		}
	}

	@Override
	public void timeChanged(long aTimeNew) {
		super.timeChanged(aTimeNew);
		if(wgt.isDisposed()) {
			tde.timeLineStack.removeTimeListener(this);
			return;
		}
		int aSelectedKey = vts.getPrevKeyGT(tde.timeLineStack.getTimePosMS());
		if(aSelectedKey < 0) {
			aSelectedKey = 0;
		}
		final int aKey = aSelectedKey;
		tde.gui.display.asyncExec(new Runnable() {
			@Override
			public void run() {
				if(wgt.isDisposed()) {
					return;
				}
				lkf.setSelection(aKey);
				show(vts.getShift(lkf.displayKey(aKey)));
				lkf.checkAddMode(tde.timeLineStack.getTimePosMS());
			}
		});
	}
}
