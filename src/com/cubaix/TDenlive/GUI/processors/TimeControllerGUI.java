package com.cubaix.TDenlive.GUI.processors;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.GUI.widgets.LabelImageButton;
import com.cubaix.TDenlive.GUI.widgets.LabelText;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.processors.Processor;
import com.cubaix.TDenlive.processors.TimeController;

public class TimeControllerGUI extends ProcessorGUI {
	TimeController tc = null;
	LabelText startTime = null;
	LabelText shiftTime = null;
	LabelText duration = null;
	LabelText endTime = null;
	LabelText fadeIn = null;
	LabelText fadeOut = null;
	
	public TimeControllerGUI(TDenlive aTDe, Composite aParent, Processor aP) {
		super(aTDe, aParent, aP);
		tc = (TimeController)aP;
		createContents();
	}

	void createContents() {
		Composite aWGT = new Composite(container, SWT.NONE);
		aWGT.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		GridLayout aGL = new GridLayout(1, false);
		aGL.marginLeft = aGL.marginTop = aGL.marginRight = aGL.marginBottom = 0;
		aGL.verticalSpacing = aGL.horizontalSpacing = 0;
		aGL.marginWidth = aGL.marginHeight = 0;
		aWGT.setLayout(aGL);
		aWGT.setBackground(tde.gui.colorsSwt.WHITE);
		aWGT.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
		
		Label aName = new Label(aWGT,SWT.NULL);
		aName.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		aName.setBackground(tde.gui.colorsSwt.WHITE);
		aName.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
		aName.setFont(tde.gui.fontsSwt.robotoBold);
		Media aShownM = tc.targetMedia instanceof Clip && ((Clip)tc.targetMedia).getMedia() != null ? ((Clip)tc.targetMedia).getMedia() : tc.targetMedia;
		aName.setText(aShownM.displayName() != null ? aShownM.displayName() : "");
		aName.setAlignment(SWT.CENTER);
		
		Clip aClip = (Clip)tc.targetMedia;
		if(tde.timeLineStack.isAudioClip(aClip)) {
			//Sound clip: moves between the audio time lines
			new LabelImageButton(tde,aWGT,tde.gui.lngs.get("TimeController.MoveClipUp"),"arrowUp.png") {
				@Override
				public void clicked() {
					tde.timeLineStack.moveUpAudio(aClip);
					tde.gui.timeLinesGUI.redraw();
				}
			}.tip("MoveClipUp");
			new LabelImageButton(tde,aWGT,tde.gui.lngs.get("TimeController.MoveClipDown"),"arrowDown.png") {
				@Override
				public void clicked() {
					tde.timeLineStack.moveDownAudio(aClip);
					tde.gui.timeLinesGUI.redraw();
				}
			}.tip("MoveClipDown");
		}
		else {
			new LabelImageButton(tde,aWGT,tde.gui.lngs.get("TimeController.MoveClipUp"),"arrowUp.png") {
				@Override
				public void clicked() {
					tde.timeLineStack.moveUpVideo(aClip);
					tde.gui.timeLinesGUI.redraw();
					tde.gui.monitorGUI.redraw();
				}
			}.tip("MoveClipUp");

			new LabelImageButton(tde,aWGT,tde.gui.lngs.get("TimeController.MoveClipDown"),"arrowDown.png") {
				@Override
				public void clicked() {
					tde.timeLineStack.moveDownVideo(aClip);
					tde.gui.timeLinesGUI.redraw();
					tde.gui.monitorGUI.redraw();
				}
			}.tip("MoveClipDown");

			new LabelImageButton(tde,aWGT,tde.gui.lngs.get("TimeController.DuplicateClipUp"),"copy.png") {
				@Override
				public void clicked() {
					tde.timeLineStack.duplicateUpVideo(aClip);
					tde.gui.timeLinesGUI.redraw();
					tde.gui.monitorGUI.redraw();
				}
			}.tip("DuplicateClipUp");

			//Heavy clip computed apart: it goes into a new montage, whose rendering takes its place
			new LabelImageButton(tde,aWGT,tde.gui.lngs.get("TimeController.ClipToNewMontage"),"plusSquared.gif") {
				@Override
				public void clicked() {
					if(tde.gui.montageListGUI == null || com.cubaix.TDenlive.GUI.MontageRenderGUI.isRunning()) {
						return;
					}
					java.util.Vector<com.cubaix.TDenlive.medias.Clip> aOne = new java.util.Vector<com.cubaix.TDenlive.medias.Clip>();
					aOne.add(aClip);
					tde.gui.display.asyncExec(() -> tde.gui.montageListGUI.extractClips(aOne));
				}
			}.tip("ClipToNewMontage");

		}
		
		if(aClip.getMedia() != null && aClip.getMedia().getAudioReader() != null) {
			//Sound of this clip heard or not (the line can also be muted)
			Button aSoundB = new Button(aWGT, SWT.CHECK);
			tde.gui.applyColorFont(aSoundB);
			tde.gui.tip(aSoundB, "ClipSoundOn");
			GridData aSGD = new GridData(GridData.FILL_HORIZONTAL);
			aSGD.heightHint = tde.gui.h(20);
			aSoundB.setLayoutData(aSGD);
			aSoundB.setText(tde.gui.lngs.get("TimeController.SoundOn"));
			aSoundB.setSelection(aClip.soundOn);
			aSoundB.addListener(SWT.Selection, e -> {
				aClip.soundOn = aSoundB.getSelection();
				tde.gui.timeLinesGUI.redraw();
			});
		}
		
		if(aClip.getTwinClips().size() > 0) {
			new LabelImageButton(tde,aWGT,tde.gui.lngs.get("TimeController.UnlinkTwins"),"cut.gif") {
				@Override
				public void clicked() {
					aClip.unlinkTwins();
					//Rebuild this panel after the end of the click event
					tde.gui.display.asyncExec(() -> tde.gui.processorGUI.setProcessors(aClip.getProcessors()));
				}
			}.tip("UnlinkTwins");
		}
		
		//Delete and cut buttons on the same row
		Composite aClipRow = new Composite(aWGT, SWT.NONE);
		aClipRow.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		GridLayout aCRL = new GridLayout(2, true);
		aCRL.marginLeft = aCRL.marginTop = aCRL.marginRight = aCRL.marginBottom = 0;
		aCRL.verticalSpacing = aCRL.horizontalSpacing = 0;
		aCRL.marginWidth = aCRL.marginHeight = 0;
		aClipRow.setLayout(aCRL);
		aClipRow.setBackground(tde.gui.colorsSwt.WHITE);
		aClipRow.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);

		new LabelImageButton(tde,aClipRow,tde.gui.lngs.get(aClip.getTwinClips().size() > 0 ? "TimeController.TrashClipAndTwins" : "TimeController.TrashClip"),"trash.png") {
			@Override
			public void clicked() {
				tde.timeLineStack.trashClip(aClip);
				//Remove this panel after the end of the click event
				tde.gui.display.asyncExec(() -> tde.gui.processorGUI.clean());
				tde.gui.timeLinesGUI.redraw();
				tde.gui.monitorGUI.redraw();
			}
		}.tip("TrashClip");

		new LabelImageButton(tde,aClipRow,tde.gui.lngs.get("TimeController.CutAtPos"),"cut.gif") {
			@Override
			public void clicked() {
				//Cut at the time cursor (nothing at the start or end of the clip): the second part is a new clip of the same time line
				if(tde.timeLineStack.cutClip(aClip, tde.timeLineStack.getTimePosMS()) == null) {
					return;
				}
				//Rebuild this panel after the end of the click event (new end time)
				tde.gui.display.asyncExec(() -> tde.gui.processorGUI.setProcessors(aClip.getProcessors()));
				tde.gui.timeLinesGUI.redraw();
				tde.gui.monitorGUI.redraw();
			}
		}.tip("CutAtPos");
		
		startTime = new LabelText(tde,aWGT,tde.gui.lngs.get("TimeController.StartTime"),tc.getStartClock()) {
			@Override
			public void change(String aValue) {
				long aT = tc.setStartClock(aValue);
				if(aT < 0) {
					startTime.setWarning(true);
				}
				else {
					startTime.setWarning(false);
					endTime.setValue(tc.getEndClock());
					tde.gui.timeLinesGUI.redraw();
					tde.gui.monitorGUI.redraw();
				}
			}
		}.tip("ClipStartTime");

		shiftTime = new LabelText(tde,aWGT,tde.gui.lngs.get("TimeController.ShiftTime"),tc.getShiftClock()) {
			@Override
			public void change(String aValue) {
				long aT = tc.setShiftClock(aValue);
				if(aT < 0) {
					shiftTime.setWarning(true);
				}
				else {
					shiftTime.setWarning(false);
					duration.setValue(tc.getDurationClock());//Be sure the value is ok
					endTime.setValue(tc.getEndClock());
					tde.gui.timeLinesGUI.redraw();
					tde.gui.monitorGUI.redraw();
				}
			}
		}.tip("ClipShift");

		duration = new LabelText(tde,aWGT,tde.gui.lngs.get("TimeController.Duration"),tc.getDurationClock()) {
			@Override
			public void change(String aValue) {
				long aT = tc.setDurationClock(aValue);
				if(aT < 0) {
					duration.setWarning(true);
				}
				else {
					duration.setWarning(false);
					duration.setValue(tc.getDurationClock());//Be sure the value is ok
					endTime.setValue(tc.getEndClock());
					tde.gui.timeLinesGUI.redraw();
					tde.gui.monitorGUI.redraw();
				}
			}
		}.tip("ClipDuration");

		endTime = new LabelText(tde,aWGT,tde.gui.lngs.get("TimeController.EndTime"),tc.getEndClock()) {
			@Override
			public void change(String aValue) {
				long aT = tc.setEndClock(aValue);
				if(aT < 0) {
					endTime.setWarning(true);
				}
				else {
					endTime.setWarning(false);
					duration.setValue(tc.getDurationClock());
					endTime.setValue(tc.getEndClock());
					tde.gui.timeLinesGUI.redraw();
					tde.gui.monitorGUI.redraw();
				}
			}
		}.tip("ClipEndTime");

		fadeIn = new LabelText(tde,aWGT,tde.gui.lngs.get("TimeController.FadeIn"),tc.getFadeInClock()) {
			@Override
			public void change(String aValue) {
				long aT = tc.setFadeInClock(aValue);
				if(aT < 0) {
					fadeIn.setWarning(true);
				}
				else {
					fadeIn.setWarning(false);
					tde.gui.timeLinesGUI.redraw();
					tde.gui.monitorGUI.redraw();
				}
			}
		}.tip("ClipFadeIn");
		
		fadeOut = new LabelText(tde,aWGT,tde.gui.lngs.get("TimeController.FadeOut"),tc.getFadeOutClock()) {
			@Override
			public void change(String aValue) {
				long aT = tc.setFadeOutClock(aValue);
				if(aT < 0) {
					fadeOut.setWarning(true);
				}
				else {
					fadeOut.setWarning(false);
					tde.gui.timeLinesGUI.redraw();
					tde.gui.monitorGUI.redraw();
				}
			}
		}.tip("ClipFadeOut");

		addHlgPeak(aWGT, aClip);
	}

	//Slider of the peak luminance of the HLG display: log2(nits / 1000) x HLG_SCALE
	static final double HLG_SCALE = 1000;

	/**
	 * An HLG source with a mode computed in HDR: the peak luminance of the display it is shown for (Clip.hlgPeakNits,
	 * utils.HlgPeak), logarithmic slider, 1000 nits (BT.2100) at the middle button
	 */
	void addHlgPeak(Composite aWGT, Clip aClip) {
		boolean aHdr = false;
		for(int m = 0;m < tde.config.processingHdr.length;m++) {
			aHdr |= tde.config.processingHdr[m];
		}
		if(!aHdr || aClip.getMedia() == null || !aClip.getMedia().isHlgSource()) {
			return;
		}
		Label aL = new Label(aWGT, SWT.WRAP);
		aL.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		aL.setBackground(tde.gui.colorsSwt.WHITE);
		aL.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
		tde.gui.tip(aL, "HlgPeak");
		Runnable aShow = () -> {
			long aN = Math.round(aClip.hlgPeakNits);
			aL.setText(tde.gui.lngs.get("TimeController.HlgPeak").replace("%N%", ""+aN)
					+(aN == Math.round(com.cubaix.TDenlive.utils.HlgPeak.REF_NITS) ? " "+tde.gui.lngs.get("TimeController.HlgPeakNorm") : ""));
		};
		aShow.run();
		new com.cubaix.TDenlive.GUI.widgets.LabelScale(tde, aWGT, tde.gui.lngs.get("TimeController.HlgPeakLetter")
				, toHlgSlider(com.cubaix.TDenlive.utils.HlgPeak.MIN_NITS), 0, toHlgSlider(com.cubaix.TDenlive.utils.HlgPeak.MAX_NITS)
				, toHlgSlider(aClip.hlgPeakNits)) {
			@Override
			public void change(int aValue) {
				double aN = com.cubaix.TDenlive.utils.HlgPeak.REF_NITS*Math.pow(2, aValue/HLG_SCALE);
				//Whole tens of nits
				aClip.hlgPeakNits = Math.max(com.cubaix.TDenlive.utils.HlgPeak.MIN_NITS
						, Math.min(com.cubaix.TDenlive.utils.HlgPeak.MAX_NITS, Math.round(aN/10)*10.0));
				aShow.run();
				if(!isDragging()) {
					tde.gui.monitorGUI.redraw();
				}
			}
			@Override
			public void changeEnd() {
				tde.gui.monitorGUI.redraw();
			}
		}.tip("HlgPeak");
	}

	static int toHlgSlider(double aNits) {
		return (int)Math.round(Math.log(aNits/com.cubaix.TDenlive.utils.HlgPeak.REF_NITS)/Math.log(2)*HLG_SCALE);
	}
}
