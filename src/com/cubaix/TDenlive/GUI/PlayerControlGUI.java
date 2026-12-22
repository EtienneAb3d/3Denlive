package com.cubaix.TDenlive.GUI;

import org.eclipse.swt.SWT;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.events.MouseListener;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Text;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.audio.AudioPlayer;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.medias.TimeLineStack;
import com.cubaix.TDenlive.medias.TimeListener;
import com.cubaix.TDenlive.utils.StringUtils;

public class PlayerControlGUI extends CompositePanel {
	Composite toolBar = null;
	volatile boolean playing = false;
	//Incremented at each start: a previous playing thread not yet ended stops by itself
	volatile int playGen = 0;
	//Paused: no playing thread, the cursor stays where it is, the buttons are those of the play
	volatile boolean paused = false;
	//Generation of the last playing thread that has ended (its end has been handled)
	volatile int endedGen = 0;
	//Media played or paused, and cursor position restored at the stop
	Media playedMedia = null;
	boolean playedIsLib = false;
	long returnPosMS = 0;
	Label playStop = null;
	Label pause = null;
	//Shown while paused: stops and stays at the current position
	Label stopHere = null;
	Text clock = null;
	//Time relative to the start of the selected clip (empty without selected clip)
	Text clipClock = null;
	boolean settingClipClock = false;
	//True while the program sets the clock text (not a user input)
	boolean settingClock = false;
	//Step in seconds of the back / forward arrows
	Text step = null;
	//Zoom of the monitor in percent
	Label zoomLabel = null;

	public PlayerControlGUI(TDenlive aTDe, Composite aParent) {
		super(aTDe, aParent);
		createContents();
	}
	void createContents() {
		GridData aCB = new GridData(GridData.FILL_HORIZONTAL);
		container.setLayoutData(aCB);
		
		toolBar = new Composite(container, SWT.NULL);
		GridData aTB = new GridData(GridData.FILL_HORIZONTAL);
		aTB.heightHint = tde.gui.h(25);
		toolBar.setLayoutData(aTB);
		tde.gui.applyColorFont(toolBar);
		GridLayout aGL = new GridLayout(22, false);
		tde.gui.applyNoMargin(aGL);
		toolBar.setLayout(aGL);

		//Play button, which becomes the stop button while playing or paused
		playStop = new Label(toolBar,SWT.NONE);
		playStop.setAlignment(SWT.CENTER);
		GridData aPlayGD = new GridData();
		aPlayGD.widthHint = 25;
		aPlayGD.heightHint = tde.gui.h(25);
		playStop.setLayoutData(aPlayGD);
		tde.gui.applyColorFont(playStop);
		playStop.addListener(SWT.MouseDown, e -> {
			if(playing || paused) {
				stop();
				return;
			}
			//A library media shown in the monitor is played alone, otherwise the montage
			Media aShown = tde.gui.monitorGUI.getMedia();
			boolean aIsLibMedia = aShown != null && tde.mediaList.mediaList.contains(aShown);
			Media aPlayed = aIsLibMedia ? aShown : tde.timeLineStack;
			//Cursor position at the click (the requested one: the shown one may not be rendered yet), restored at the stop
			long aTimePosStart = aPlayed.getRequestedTimePosMS();
			//A selected time range of the montage: played from its start
			long aFrom = !aIsLibMedia && tde.timeLineStack.hasTimeRange() ? tde.timeLineStack.rangeStartMS : aTimePosStart;
			startPlay(aPlayed, aIsLibMedia, aFrom, aTimePosStart);
		});

		//Two-state pause button, shown while playing or paused: pressed = paused
		pause = new Label(toolBar,SWT.NONE);
		pause.setAlignment(SWT.CENTER);
		pause.setImage(tde.gui.imgsSwt.getIcon("pause.png"));
		GridData aPauseGD = new GridData();
		aPauseGD.widthHint = 25;
		aPauseGD.heightHint = tde.gui.h(25);
		pause.setLayoutData(aPauseGD);
		tde.gui.applyColorFont(pause);
		pause.addListener(SWT.MouseDown, e -> {
			if(paused) {
				//Goes on from the current cursor position (it may have been moved during the pause)
				long aFrom = playedMedia.getRequestedTimePosMS();
				startPlay(playedMedia, playedIsLib, aFrom, returnPosMS);
			}
			else {
				pause();
			}
		});

		//Stop at the current position (no return to the position of the play click), shown while paused
		stopHere = new Label(toolBar,SWT.NONE);
		stopHere.setAlignment(SWT.CENTER);
		stopHere.setImage(tde.gui.imgsSwt.getIcon("stopHere.png"));
		GridData aStopHereGD = new GridData();
		aStopHereGD.widthHint = 25;
		aStopHereGD.heightHint = tde.gui.h(25);
		stopHere.setLayoutData(aStopHereGD);
		tde.gui.applyColorFont(stopHere);
		tde.gui.tip(stopHere, "StopHere");
		stopHere.addListener(SWT.MouseDown, e -> stopHere());
		updateButtons();

		//Start of the montage (or of the library media shown in the monitor), left of the clock
		Label aMontageStart = new Label(toolBar,SWT.NONE);
		aMontageStart.setLayoutData(new GridData(GridData.FILL_VERTICAL));
		aMontageStart.setImage(tde.gui.imgsSwt.getIcon("montageStart.png"));
		aMontageStart.setBackground(tde.gui.colorsSwt.WHITE);
		tde.gui.tip(aMontageStart, "MontageStart");
		aMontageStart.addListener(SWT.MouseDown,e -> goToEdge(false));

		//Previous / next image on each side of the clock
		Label aLeft = new Label(toolBar,SWT.NONE);
		aLeft.setLayoutData(new GridData(GridData.FILL_VERTICAL));
		aLeft.setImage(tde.gui.imgsSwt.getIcon("arrowLeftSmallCubaixBlue.gif"));
		aLeft.setBackground(tde.gui.colorsSwt.WHITE);
		tde.gui.tip(aLeft, "PrevFrame");
		aLeft.addListener(SWT.MouseDown,e -> {
			tde.timeLineStack.setRequestedTimePosMS(Math.max(0, tde.timeLineStack.getRequestedTimePosMS()-(int)(1000.0/tde.config.outFps)));
			tde.gui.monitorGUI.redraw();
		});

		//Editable clock: a valid time jumps there, an invalid one turns the field red
		clock = framedField(SWT.CENTER);
		clock.setText(StringUtils.time2Clock(0));
		tde.gui.tip(clock, "Clock");
		GridData aClockGD = (GridData)clock.getParent().getLayoutData();
		aClockGD.widthHint = Math.max(80, clock.computeSize(SWT.DEFAULT, SWT.DEFAULT).x + 8);
		//Digits and separators only, at most the length of a clock
		clock.addListener(SWT.Verify, e -> {
			String aNew = clock.getText().substring(0, e.start) + e.text + clock.getText().substring(e.end);
			e.doit = aNew.length() <= 11 && aNew.matches("[0-9:]*");
		});
		clock.addListener(SWT.Modify, e -> {
			if(settingClock) {
				return;
			}
			long aTime = StringUtils.clock2Time(clock.getText());
			clock.setBackground(aTime < 0 ? tde.gui.colorsSwt.RED : tde.gui.colorsSwt.WHITE);
			if(aTime >= 0) {
				jumpTo(aTime);
			}
		});
		//Enter: the typed time is taken, the field is left (it then follows the cursor again)
		clock.addListener(SWT.DefaultSelection, e -> releaseClockFocus());
		//Leaving the field with an invalid time: the current time is shown again
		clock.addListener(SWT.FocusOut, e -> {
			if(StringUtils.clock2Time(clock.getText()) < 0) {
				Media aShown = tde.gui.monitorGUI.getMedia();
				showClock(aShown != null && aShown != tde.timeLineStack && tde.mediaList.mediaList.contains(aShown)
						? aShown.getRequestedTimePosMS() : tde.timeLineStack.getRequestedTimePosMS());
			}
		});

		Label aRight = new Label(toolBar,SWT.NONE);
		aRight.setLayoutData(new GridData(GridData.FILL_VERTICAL));
		aRight.setImage(tde.gui.imgsSwt.getIcon("arrowRightSmallCubaixBlue.gif"));
		aRight.setBackground(tde.gui.colorsSwt.WHITE);
		tde.gui.tip(aRight, "NextFrame");
		aRight.addListener(SWT.MouseDown,e -> {
			long aNext = tde.timeLineStack.getRequestedTimePosMS()+(int)(1000.0/tde.config.outFps);
			//The 3D scenes of the next image filled from those of the image shown (F/F+1 carry-over)
			com.cubaix.TDenlive.model3d.SmartFill.carryNext(aNext);
			tde.timeLineStack.setRequestedTimePosMS(aNext);
			tde.gui.monitorGUI.redraw();
		});

		//End of the montage (or of the library media shown in the monitor), right of the clock
		Label aMontageEnd = new Label(toolBar,SWT.NONE);
		aMontageEnd.setLayoutData(new GridData(GridData.FILL_VERTICAL));
		aMontageEnd.setImage(tde.gui.imgsSwt.getIcon("montageEnd.png"));
		aMontageEnd.setBackground(tde.gui.colorsSwt.WHITE);
		tde.gui.tip(aMontageEnd, "MontageEnd");
		aMontageEnd.addListener(SWT.MouseDown,e -> goToEdge(true));


		//Space of a button, then the step in seconds between its back / forward arrows
		Label aStepSpace = new Label(toolBar,SWT.NONE);
		tde.gui.applyColorFont(aStepSpace);
		GridData aSSGD = new GridData();
		aSSGD.widthHint = 25;
		aStepSpace.setLayoutData(aSSGD);
		Label aStepBack = new Label(toolBar,SWT.NONE);
		aStepBack.setLayoutData(new GridData(GridData.FILL_VERTICAL));
		aStepBack.setImage(tde.gui.imgsSwt.getIcon("doubleArrowLeft.png"));
		aStepBack.setBackground(tde.gui.colorsSwt.WHITE);
		tde.gui.tip(aStepBack, "StepBack");
		aStepBack.addListener(SWT.MouseDown,e -> stepBy(-1));
		step = framedField(SWT.RIGHT);
		step.setText("1");
		tde.gui.tip(step, "StepSeconds");
		((GridData)step.getParent().getLayoutData()).widthHint = 40;
		//Digits and one decimal separator only
		step.addListener(SWT.Verify, e -> {
			String aNew = step.getText().substring(0, e.start) + e.text + step.getText().substring(e.end);
			e.doit = aNew.matches("[0-9]*([.,][0-9]*)?");
		});
		Label aStepUnit = new Label(toolBar,SWT.NONE);
		aStepUnit.setText("s");
		tde.gui.applyColorFont(aStepUnit);
		aStepUnit.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));
		Label aStepForward = new Label(toolBar,SWT.NONE);
		aStepForward.setLayoutData(new GridData(GridData.FILL_VERTICAL));
		aStepForward.setImage(tde.gui.imgsSwt.getIcon("doubleArrowRight.png"));
		aStepForward.setBackground(tde.gui.colorsSwt.WHITE);
		tde.gui.tip(aStepForward, "StepForward");
		aStepForward.addListener(SWT.MouseDown,e -> stepBy(1));

		//Space of a button, then the time relative to the selected clip, editable as the clock
		buttonSpace();
		Label aStart = new Label(toolBar,SWT.NONE);
		aStart.setLayoutData(new GridData(GridData.FILL_VERTICAL));
		aStart.setImage(tde.gui.imgsSwt.getIcon("clipStart.png"));
		aStart.setBackground(tde.gui.colorsSwt.WHITE);
		tde.gui.tip(aStart, "ClipStart");
		aStart.addListener(SWT.MouseDown,e -> goToTime(getStartEnd()[0]));
		clipClock = framedField(SWT.CENTER);
		clipClock.setText(StringUtils.time2Clock(0));
		tde.gui.tip(clipClock, "ClipClock");
		((GridData)clipClock.getParent().getLayoutData()).widthHint = aClockGD.widthHint;
		clipClock.addListener(SWT.Verify, e -> {
			if(settingClipClock) {
				return;
			}
			String aNew = clipClock.getText().substring(0, e.start) + e.text + clipClock.getText().substring(e.end);
			e.doit = aNew.length() <= 11 && aNew.matches("[0-9:]*");
		});
		clipClock.addListener(SWT.Modify, e -> {
			if(settingClipClock) {
				return;
			}
			long aTime = StringUtils.clock2Time(clipClock.getText());
			clipClock.setBackground(aTime < 0 ? tde.gui.colorsSwt.RED : tde.gui.colorsSwt.WHITE);
			if(aTime >= 0 && tde.selected.clips.size() > 0) {
				long[] aSE = getStartEnd();
				goToTime(Math.max(aSE[0], Math.min(aSE[0] + aTime, aSE[1])));
			}
		});
		clipClock.addListener(SWT.DefaultSelection, e -> releaseClockFocus());
		clipClock.addListener(SWT.FocusOut, e -> {
			if(StringUtils.clock2Time(clipClock.getText()) < 0) {
				clipClock.setText("");
				updateClipClock();
			}
		});
		updateClipClock();
		Label aEnd = new Label(toolBar,SWT.NONE);
		aEnd.setLayoutData(new GridData(GridData.FILL_VERTICAL));
		aEnd.setImage(tde.gui.imgsSwt.getIcon("clipEnd.png"));
		aEnd.setBackground(tde.gui.colorsSwt.WHITE);
		tde.gui.tip(aEnd, "ClipEnd");
		aEnd.addListener(SWT.MouseDown,e -> goToTime(getStartEnd()[1]));

		Label aBlank = new Label(toolBar,SWT.NONE);
		tde.gui.applyColorFont(aBlank);
		aBlank.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		
		Label aZoomOut = new Label(toolBar,SWT.NONE);
		aZoomOut.setImage(tde.gui.imgsSwt.getIcon("zoomminus.gif"));
		aZoomOut.setAlignment(SWT.CENTER);
		GridData aZOGD = new GridData();
		aZOGD.widthHint = 25;
		aZOGD.heightHint = tde.gui.h(25);
		aZoomOut.setLayoutData(aZOGD);
		tde.gui.applyColorFont(aZoomOut);
		tde.gui.tip(aZoomOut, "MonitorZoomOut");
		aZoomOut.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
			}
			@Override
			public void mouseDown(MouseEvent arg0) {
				tde.gui.monitorGUI.zoomOut();
			}
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});

		//Zoom of the monitor in percent, between its - / + buttons (updated at each paint of the monitor)
		zoomLabel = new Label(toolBar,SWT.CENTER);
		zoomLabel.setText("100 %");
		tde.gui.applyColorFont(zoomLabel);
		GridData aZPGD = new GridData(SWT.CENTER, SWT.CENTER, false, false);
		aZPGD.widthHint = Math.max(48, zoomLabel.computeSize(SWT.DEFAULT, SWT.DEFAULT).x + 8);
		zoomLabel.setLayoutData(aZPGD);
		tde.gui.tip(zoomLabel, "MonitorZoomPercent");

		Label aZoomIn = new Label(toolBar,SWT.NONE);
		aZoomIn.setImage(tde.gui.imgsSwt.getIcon("zoomplus.gif"));
		aZoomIn.setAlignment(SWT.CENTER);
		GridData aZIGD = new GridData();
		aZIGD.widthHint = 25;
		aZIGD.heightHint = tde.gui.h(25);
		aZoomIn.setLayoutData(aZIGD);
		tde.gui.applyColorFont(aZoomIn);
		tde.gui.tip(aZoomIn, "MonitorZoomIn");
		aZoomIn.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
			}
			@Override
			public void mouseDown(MouseEvent arg0) {
				tde.gui.monitorGUI.zoomIn();
			}
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});

		Label aZoomFit = new Label(toolBar,SWT.NONE);
		aZoomFit.setImage(tde.gui.imgsSwt.getIcon("collapseall.png"));
		aZoomFit.setAlignment(SWT.CENTER);
		GridData aZFGD = new GridData();
		aZFGD.widthHint = 25;
		aZFGD.heightHint = tde.gui.h(25);
		aZoomFit.setLayoutData(aZFGD);
		tde.gui.applyColorFont(aZoomFit);
		tde.gui.tip(aZoomFit, "MonitorZoomFit");
		aZoomFit.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
			}
			@Override
			public void mouseDown(MouseEvent arg0) {
				tde.gui.monitorGUI.zoomFit();
			}
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});
		
		tde.timeLineStack.addTimeListener(this);
	}

	/**
	 * Start and end times of the selected clip, or of the whole montage if no clip is selected.
	 * The end is the last displayed time (1 ms before the end).
	 */
	long[] getStartEnd() {
		if(tde.selected.clips.size() > 0) {
			Clip aClip = tde.selected.clips.lastElement();
			long aStart = aClip.getStartTimeMS();
			return new long[] {aStart, Math.max(aStart, aStart+aClip.getDurationMS()-1)};
		}
		return new long[] {0, Math.max(0, tde.timeLineStack.getMaxTimePosMS()-1)};
	}
	
	void goToTime(long aTime) {
		tde.timeLineStack.setRequestedTimePosMS(aTime);
		tde.gui.monitorGUI.redraw();
		tde.gui.timeLinesGUI.redraw();
	}

	/**
	 * Start (aEnd false) or end of the library media shown in the monitor (as the clock), otherwise of the montage.
	 * While playing, the play goes on from there.
	 */
	void goToEdge(boolean aEnd) {
		Media aShown = tde.gui.monitorGUI.getMedia();
		Media aTarget = aShown != null && aShown != tde.timeLineStack && tde.mediaList.mediaList.contains(aShown)
				? aShown : tde.timeLineStack;
		long aTime = aEnd ? Math.max(0, aTarget.getMaxTimePosMS()-1) : 0;
		if(playing && aTarget == playedMedia) {
			startPlay(playedMedia, playedIsLib, aTime, returnPosMS);
			return;
		}
		if(aTarget == tde.timeLineStack) {
			goToTime(aTime);
		}
		else {
			aTarget.setRequestedTimePosMS(aTime);
			tde.gui.monitorGUI.redraw();
			showClock(aTime);
		}
	}

	/**
	 * Zoom of the monitor shown in percent between its - / + buttons (SWT thread)
	 */
	public void showZoom(double aZoom) {
		if(zoomLabel == null || zoomLabel.isDisposed()) {
			return;
		}
		String aText = Math.round(aZoom*100) + " %";
		if(!aText.equals(zoomLabel.getText())) {
			zoomLabel.setText(aText);
		}
	}

	/**
	 * Move by aDir times the step in seconds (in its bounds) the time of the library media shown in the monitor
	 * (played or not), otherwise of the montage. While playing, the play goes on from the new position.
	 */
	void stepBy(int aDir) {
		double aSec;
		try {
			aSec = Double.parseDouble(step.getText().replace(',', '.'));
		}
		catch(Throwable t) {
			return;
		}
		Media aShown = tde.gui.monitorGUI.getMedia();
		Media aTarget = aShown != null && aShown != tde.timeLineStack && tde.mediaList.mediaList.contains(aShown)
				? aShown : tde.timeLineStack;
		long aTime = aTarget.getRequestedTimePosMS() + aDir*Math.round(aSec*1000);
		aTime = Math.max(0, Math.min(aTime, Math.max(0, aTarget.getMaxTimePosMS()-1)));
		if(playing && aTarget == playedMedia) {
			//The playing thread sets the time from its own clock: the play is started again from there
			startPlay(playedMedia, playedIsLib, aTime, returnPosMS);
			return;
		}
		if(aTarget == tde.timeLineStack) {
			if(aDir > 0) {
				//The 3D scenes of the image reached filled from those of the image shown (F/F+1 carry-over)
				com.cubaix.TDenlive.model3d.SmartFill.carryNext(aTime);
			}
			goToTime(aTime);
		}
		else {
			aTarget.setRequestedTimePosMS(aTime);
			tde.gui.monitorGUI.redraw();
			showClock(aTime);
		}
	}

	/**
	 * Empty space of the width of a button
	 */
	void buttonSpace() {
		Label aSpace = new Label(toolBar,SWT.NONE);
		tde.gui.applyColorFont(aSpace);
		GridData aGD = new GridData();
		aGD.widthHint = 25;
		aSpace.setLayoutData(aGD);
	}

	/**
	 * Time of the montage cursor relative to the start of the main selected clip (negative before it),
	 * empty without selected clip (SWT thread). An invalid time being typed is left as it is.
	 */
	public void updateClipClock() {
		if(clipClock == null || clipClock.isDisposed()) {
			return;
		}
		if(org.eclipse.swt.widgets.Display.getCurrent() == null) {
			//Called from another thread (TimeLineStackGUI.redraw() at the opening of a project): an SWT exception
			//there stopped the opening before TDenlive.markSaved(), and the project was said modified at the end
			tde.gui.display.asyncExec(this::updateClipClock);
			return;
		}
		boolean aHasClip = tde.selected.clips.size() > 0;
		if(clipClock.isFocusControl() && aHasClip && StringUtils.clock2Time(clipClock.getText()) < 0) {
			return;
		}
		String aText = "";
		if(aHasClip) {
			long aRel = tde.timeLineStack.getTimePosMS() - tde.selected.clips.lastElement().getStartTimeMS();
			aText = (aRel < 0 ? "-" : "") + StringUtils.time2Clock(Math.abs(aRel));
		}
		if(clipClock.getEnabled() != aHasClip) {
			clipClock.setEnabled(aHasClip);
		}
		if(aText.equals(clipClock.getText())) {
			return;
		}
		settingClipClock = true;
		try {
			int aCaret = clipClock.getCaretPosition();
			clipClock.setText(aText);
			clipClock.setBackground(tde.gui.colorsSwt.WHITE);
			if(clipClock.isFocusControl()) {
				clipClock.setSelection(Math.min(aCaret, aText.length()));
			}
		}
		finally {
			settingClipClock = false;
		}
	}

	/**
	 * Text field with a gray 1 px frame (the native border is hardly visible on macOS)
	 */
	Text framedField(int aStyle) {
		Text aText = tde.gui.framedText(toolBar, aStyle);
		aText.getParent().setBackground(tde.gui.colorsSwt.GRAY);
		aText.getParent().setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));
		return aText;
	}

	/**
	 * Focus out of the clock (to the time lines), so that its text follows the time cursor again
	 */
	void releaseClockFocus() {
		if(!clock.isDisposed() && (clock.isFocusControl() || (clipClock != null && !clipClock.isDisposed() && clipClock.isFocusControl()))
				&& tde.gui.timeLinesGUI != null
				&& !tde.gui.timeLinesGUI.canvas.isDisposed()) {
			tde.gui.timeLinesGUI.canvas.setFocus();
		}
	}

	/**
	 * Time typed in the clock: the library media shown in the monitor (whose time the clock shows),
	 * otherwise the montage, goes there (in its bounds)
	 */
	void jumpTo(long aTime) {
		Media aShown = tde.gui.monitorGUI.getMedia();
		Media aTarget = aShown != null && aShown != tde.timeLineStack && tde.mediaList.mediaList.contains(aShown)
				? aShown : tde.timeLineStack;
		aTime = Math.max(0, Math.min(aTime, Math.max(0, aTarget.getMaxTimePosMS()-1)));
		if(aTarget == tde.timeLineStack) {
			goToTime(aTime);
		}
		else {
			aTarget.setRequestedTimePosMS(aTime);
			tde.gui.monitorGUI.redraw();
		}
	}

	/**
	 * Time shown by the clock (SWT thread). An invalid time being typed is left as it is.
	 */
	public void showClock(long aTimeMS) {
		if(clock.isDisposed()) {
			return;
		}
		if(clock.isFocusControl() && StringUtils.clock2Time(clock.getText()) < 0) {
			return;
		}
		String aText = StringUtils.time2Clock(aTimeMS);
		if(aText.equals(clock.getText())) {
			return;
		}
		settingClock = true;
		try {
			int aCaret = clock.getCaretPosition();
			clock.setText(aText);
			clock.setBackground(tde.gui.colorsSwt.WHITE);
			if(clock.isFocusControl()) {
				clock.setSelection(Math.min(aCaret, aText.length()));
			}
		}
		finally {
			settingClock = false;
		}
	}

	/**
	 * Play aPlayed from aFromPos; the stop goes back to aReturnPos (SWT thread)
	 */
	void startPlay(final Media aPlayed, final boolean aIsLibMedia, final long aFromPos, final long aReturnPos) {
		//A clock being edited is not refreshed by macOS: the playing time must show
		releaseClockFocus();
		playedMedia = aPlayed;
		playedIsLib = aIsLibMedia;
		returnPosMS = aReturnPos;
		paused = false;
		playing = true;
		updateButtons();
		final int aGen = ++playGen;
		tde.gui.monitorGUI.setMedia(aPlayed);
		Thread aTh = new Thread(new Runnable() {
			@Override
			public void run() {
				long aTimeStart = System.currentTimeMillis();
				aPlayed.setRequestedTimePosMS(aFromPos);
				//Montage with a selected time range: stops at its end (not when played from after it)
				long aRangeEnd = rangeEndFor(aIsLibMedia, aFromPos);
				final long aStopMS = aRangeEnd >= 0 ? aRangeEnd : Long.MAX_VALUE;
				//The sound card gives the time while playing, otherwise the system clock
				AudioPlayer aAudio = aIsLibMedia ? new AudioPlayer(tde, aPlayed) : new AudioPlayer(tde);
				boolean aAudioClock = aAudio.start(aFromPos);
				final boolean[] aShownChanged = new boolean[] {false};
				while(playing && aGen == playGen) {
					long aTimeStartRedraw = System.currentTimeMillis();
					tde.gui.display.syncExec(new Runnable() {
						@Override
						public void run() {
							if(tde.gui.monitorGUI.getMedia() != aPlayed) {
								//Another media or the montage clicked: stop playing this one
								aShownChanged[0] = true;
								return;
							}
							tde.gui.monitorGUI.redraw();
							if(aIsLibMedia) {
								showClock(aPlayed.getRequestedTimePosMS());
							}
							else {
								//Only the cursor moves (the time lines are drawn again when they slide)
								tde.gui.timeLinesGUI.redrawCursor();
							}
						}
					});
					if(aShownChanged[0]) {
						tde.gui.display.syncExec(new Runnable() {
							@Override
							public void run() {
								if(aGen == playGen && !playStop.isDisposed()) {
									setPlaying(false);
								}
							}
						});
						break;
					}
					//MonitorGUI.PLAY_FPS: the monitor computes no more images, and the cursor, the clock and the
					//syncExec of each turn are left to the UI thread at that rate (200 per second before)
					long aWait = aTimeStartRedraw+MonitorGUI.playFrameMS(tde)-System.currentTimeMillis();
					if(aWait > 0) {
						try{
							Thread.sleep(aWait);
						}
						catch(Throwable t) {
							t.printStackTrace(System.err);
						}
					}
					if(!playing || aGen != playGen) {
						//Paused or stopped meanwhile: the cursor is not moved any more
						break;
					}
					long aTimePosNew;
					if(aAudioClock) {
						//Images follow the sound (frames are skipped if the processing is too slow)
						aTimePosNew = aAudio.getPositionMS();
					}
					else {
						aTimePosNew = aFromPos+System.currentTimeMillis()-aTimeStart;
						long aTimePosCur = aIsLibMedia ? aPlayed.getRequestedTimePosMS() : aPlayed.getTimePosMS();
						if(aTimePosNew-aTimePosCur > 200) {
							//Dilate time
							aTimePosNew = aTimePosCur+200;
						}
					}
					//Stop at the end of the media, or of the last clip of the montage
					if(aTimePosNew >= aPlayed.getMaxTimePosMS() || aTimePosNew >= aStopMS) {
						tde.gui.display.syncExec(new Runnable() {
							@Override
							public void run() {
								if(aGen == playGen && !playStop.isDisposed()) {
									setPlaying(false);
								}
							}
						});
						break;
					}
					aPlayed.setRequestedTimePosMS(aTimePosNew);
				}
				aAudio.stop();
				//Back to the start position, done here (the loop has ended, it no longer moves the cursor),
				//unless paused or a new play has started in the meantime
				tde.gui.display.syncExec(new Runnable() {
					@Override
					public void run() {
						if(aGen != playGen || playStop.isDisposed()) {
							return;
						}
						endedGen = aGen;
						if(playing || paused) {
							return;
						}
						returnToStart();
					}
				});
			}
		});
		aTh.start();
	}

	/**
	 * End of the selected time range of the montage where a play from aFromPos stops, -1 if none
	 */
	long rangeEndFor(boolean aIsLibMedia,long aFromPos) {
		TimeLineStack aTLS = tde.timeLineStack;
		if(aIsLibMedia || aTLS == null || !aTLS.hasTimeRange() || aFromPos >= aTLS.rangeEndMS) {
			return -1;
		}
		return aTLS.rangeEndMS;
	}

	/**
	 * Pause while playing (SWT thread): the playing thread ends without going back to the start position
	 * @return true if it was playing
	 */
	public boolean pause() {
		if(!playing) {
			return false;
		}
		paused = true;
		playing = false;
		updateButtons();
		//The image shown may have been computed ahead of the cursor (MonitorGUI.processI()): the one of the cursor
		tde.gui.monitorGUI.redraw();
		return true;
	}

	/**
	 * Pause of the play when a keyed parameter of a processor is changed (one key at the time of the change, not
	 * one key per image played)
	 */
	public static void pauseForEdit(TDenlive aTDe) {
		if(aTDe == null || aTDe.gui == null || aTDe.gui.playerControlGUI == null || !aTDe.gui.playerControlGUI.playing) {
			return;
		}
		if(Thread.currentThread() == aTDe.gui.display.getThread()) {
			aTDe.gui.playerControlGUI.pause();
		}
		else {
			aTDe.gui.display.asyncExec(() -> {
				if(aTDe.gui.playerControlGUI != null) {
					aTDe.gui.playerControlGUI.pause();
				}
			});
		}
	}

	/**
	 * Stop playing (or the pause) and go back to the position of the play click (SWT thread)
	 */
	void stop() {
		boolean aWasPaused = paused;
		setPlaying(false);
		if(aWasPaused && endedGen == playGen) {
			//The thread has already ended: no one else goes back to the start
			returnToStart();
		}
	}

	/**
	 * Stop the pause where the cursor is: the return position becomes the current one (SWT thread)
	 */
	void stopHere() {
		if(!paused || playedMedia == null) {
			return;
		}
		returnPosMS = playedMedia.getRequestedTimePosMS();
		stop();
	}

	/**
	 * Cursor back to the position of the play click (SWT thread)
	 */
	void returnToStart() {
		if(playedMedia == null) {
			return;
		}
		playedMedia.setRequestedTimePosMS(returnPosMS);
		if(tde.gui.monitorGUI.getMedia() == playedMedia) {
			tde.gui.monitorGUI.redraw();
			if(playedIsLib) {
				showClock(returnPosMS);
			}
		}
		if(!playedIsLib) {
			tde.gui.timeLinesGUI.redraw();
		}
	}

	/**
	 * Playing state (false: stopped, the pause too), with the buttons (SWT thread)
	 */
	public boolean isPlaying() {
		return playing;
	}

	/**
	 * True if aMedia is played alone from the media list (playing or paused)
	 */
	public boolean isPlayingAlone(Media aMedia) {
		return (playing || paused) && playedIsLib && playedMedia == aMedia;
	}

	void setPlaying(boolean aPlaying) {
		playing = aPlaying;
		paused = false;
		updateButtons();
	}

	/**
	 * Icon and help message of the play / stop button, pause button shown (pressed when paused)
	 * while playing or paused, stop here button shown while paused (SWT thread)
	 */
	void updateButtons() {
		boolean aActive = playing || paused;
		playStop.setImage(tde.gui.imgsSwt.getIcon(aActive ? "stop.gif" : "play.gif"));
		tde.gui.tip(playStop, aActive ? "Stop" : "Play");
		tde.gui.tip(pause, paused ? "Resume" : "Pause");
		pause.setBackground(paused ? tde.gui.colorsSwt.LIGHTGRAY : tde.gui.colorsSwt.WHITE);
		boolean aLayout = false;
		if(pause.getVisible() != aActive) {
			pause.setVisible(aActive);
			((GridData)pause.getLayoutData()).exclude = !aActive;
			aLayout = true;
		}
		if(stopHere.getVisible() != paused) {
			stopHere.setVisible(paused);
			((GridData)stopHere.getLayoutData()).exclude = !paused;
			aLayout = true;
		}
		if(aLayout) {
			toolBar.layout(true);
		}
	}

	@Override
	public void timeChanged(long aTimeNew) {
		if(clock.isDisposed()) {
			tde.timeLineStack.removeTimeListener(this);
			return;
		}
		tde.gui.display.asyncExec(new Runnable() {
			@Override
			public void run() {
				showClock(tde.timeLineStack.getTimePosMS());
				updateClipClock();
			}
		});
	}
}
