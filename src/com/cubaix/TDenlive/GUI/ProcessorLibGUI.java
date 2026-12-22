package com.cubaix.TDenlive.GUI;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.GUI.processors.SubtitlesGUI;
import com.cubaix.TDenlive.processors.Processor;
import com.cubaix.TDenlive.processors.Subtitles;

/**
 * The library of the processors: a panel opened by the "+" button above the processors of the selected clip
 * (ProcessorsGUI), over their stack; a click on a processor adds it to the clip and closes the panel
 */
public class ProcessorLibGUI extends TreeView {
	//Processors working on the sound (see Processor.isAudio())
	static final String AUDIO_PROCESSORS = ";Volume;TrackMixer;Loudness;Equalizer;DeEsser;AudioMeter;Spectrum;";
	//Data of the "+" button that opens the panel: a click on it is not a click outside the panel
	public static final String ANCHOR = "ProcessorLibGUI.anchor";

	@Override
	void populateTree() {
		TreeItem aFolder = createFolder(tree, tde.gui.lngs.get("Processor.Stereo"));
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Align"), "StereoAligner",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.ViewTimeShift"), "ViewTimeShift",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.AdaptColor"), "ColorAdapter",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Depthmap"), "Depthmap",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.DepthmapStereo"), "DepthmapStereo",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Scene3D"), "Scene3D",true);
		aFolder = createFolder(tree, tde.gui.lngs.get("Processor.Colors"));
		createProcessor(aFolder,tde.gui.lngs.get("Processor.HueSaturation"), "HueSaturation",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.BrightnessContrast"), "BrightnessContrast",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Curves"), "Curves",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.ColorTemperature"), "ColorTemperature",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.ColorBalance"), "ColorBalance",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Vibrance"), "Vibrance",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.HdrCompression"), "HdrCompression",true);
		aFolder = createFolder(tree, tde.gui.lngs.get("Processor.Image"));
		createProcessor(aFolder,tde.gui.lngs.get("Processor.LensCorrection"), "LensCorrection",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Sharpen"), "Sharpen",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Smoothing"), "Smoothing",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Vignette"), "Vignette",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Grain"), "Grain",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Pixelize"), "Pixelize",true);
		aFolder = createFolder(tree, tde.gui.lngs.get("Processor.Composition"));
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Cropper"), "Cropper",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Placer"), "Placer",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Transparency"), "Transparency",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Chromakey"), "Chromakey",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Despill"), "Despill",true);
		aFolder = createFolder(tree, tde.gui.lngs.get("Processor.Design"));
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Framing"), "Framing",true);
		aFolder = createFolder(tree, tde.gui.lngs.get("Processor.Video"));
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Subtitles"), "Subtitles",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Speed"), "Speed",true);
		aFolder = createFolder(tree, tde.gui.lngs.get("Processor.Audio"));
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Volume"), "Volume",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.TrackMixer"), "TrackMixer",true);
		//Same processor as in the Video folder: speed of the images and of the sound of any video or sound clip
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Speed"), "Speed",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Loudness"), "Loudness",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Equalizer"), "Equalizer",true);
		createProcessor(aFolder,tde.gui.lngs.get("Processor.DeEsser"), "DeEsser",true);
		aFolder = createFolder(tree, tde.gui.lngs.get("Processor.Monitor"));
		TreeItem aSub = createSubFolder(aFolder, tde.gui.lngs.get("Processor.Image"));
		createProcessor(aSub,tde.gui.lngs.get("Processor.Histogram"), "Histogram",true);
		createProcessor(aSub,tde.gui.lngs.get("Processor.Waveform"), "Waveform",true);
		createProcessor(aSub,tde.gui.lngs.get("Processor.Vectorscope"), "Vectorscope",true);
		createProcessor(aSub,tde.gui.lngs.get("Processor.HdrCurve"), "HdrCurve",true);
		aSub.setExpanded(true);
		aSub = createSubFolder(aFolder, tde.gui.lngs.get("Processor.Audio"));
		createProcessor(aSub,tde.gui.lngs.get("Processor.AudioMeter"), "AudioMeter",true);
		createProcessor(aSub,tde.gui.lngs.get("Processor.Spectrum"), "Spectrum",true);
		aSub.setExpanded(true);
		//Collapsed like the other folders (their setExpanded() in createFolder() has no effect without children
		//yet); its sub-folders open with it
		aFolder = createFolder(tree, tde.gui.lngs.get("Processor.Expert"));
		createProcessor(aFolder,tde.gui.lngs.get("Processor.Scripter"), "Scripter",true);
		
		//Help message: description of the processor under the mouse
		tde.gui.tip(tree, "ProcLib");
		tree.addListener(SWT.MouseMove, e -> {
			TreeItem aTI = tree.getItem(new Point(e.x, e.y));
			String aTip = tde.gui.lngs.get("Tip.ProcLib");
			if(aTI != null && aTI.getData() instanceof String && !"Unavailable".equals(aTI.getData())) {
				aTip = tde.gui.lngs.get("Tip.ProcLib_"+aTI.getData())+"\n"+aTip;
			}
			if(!aTip.equals(tree.getToolTipText())) {
				tree.setToolTipText(aTip);
			}
		});

		//A click on a processor (as in a menu): the panel closed, the processor added to the clip; a folder: nothing
		//(its arrow or a double click opens it)
		tree.addListener(SWT.Selection, e -> {
			TreeItem aTI = e.item instanceof TreeItem ? (TreeItem)e.item : null;
			if(aTI == null || aTI.isDisposed() || !(aTI.getData() instanceof String)) {
				return;
			}
			chosen((String)aTI.getData());
		});
	}

	/**
	 * aName chosen in the panel: the panel hidden at once, then closed and the processor added after the event (its
	 * questions and messages open over the main window, not over the panel)
	 */
	void chosen(String aName) {
		if(popup.isDisposed() || choosing) {
			return;
		}
		choosing = true;
		swallowAfter(popup.getBounds());
		popup.setVisible(false);
		tde.gui.display.asyncExec(() -> {
			close(tde);
			if("Unavailable".equals(aName)) {
				AppMessageBox messageBox = new AppMessageBox(tde.gui.shell,SWT.ICON_INFORMATION|SWT.OK);
			    messageBox.setMessage(tde.gui.lngs.get("Processor.NotYetAvailable"));
			    messageBox.open();
			    return;
			}
			add(tde, aName);
		});
	}

	/**
	 * The second click of a double click (the habit of the former library, a double click) would go to what the panel
	 * covered (the title of a processor, the "+"...): the clicks of the user in its place are ignored for the time of a
	 * double click
	 */
	void swallowAfter(Rectangle aArea) {
		org.eclipse.swt.widgets.Display aD = tde.gui.display;
		long aUntil = System.currentTimeMillis()+aD.getDoubleClickTime();
		Listener aSwallow = e -> {
			if(System.currentTimeMillis() > aUntil || e.data == AssistantDriver.SENT || !(e.widget instanceof Control)
					|| ((Control)e.widget).isDisposed()) {
				return;
			}
			if(aArea.contains(((Control)e.widget).toDisplay(e.x, e.y))) {
				e.type = SWT.None;
				e.doit = false;
			}
		};
		aD.addFilter(SWT.MouseDown, aSwallow);
		aD.addFilter(SWT.MouseUp, aSwallow);
		aD.addFilter(SWT.MouseDoubleClick, aSwallow);
		aD.timerExec(aD.getDoubleClickTime()+100, () -> {
			aD.removeFilter(SWT.MouseDown, aSwallow);
			aD.removeFilter(SWT.MouseUp, aSwallow);
			aD.removeFilter(SWT.MouseDoubleClick, aSwallow);
		});
	}

	/**
	 * The processor aName (class name) added to the selected clip, as the library does: the checks of the clip
	 * (one clip, sound / image, one per clip...) said by a message, then the questions of the processor added
	 * @return the processor added, null if refused
	 */
	public static Processor add(TDenlive tde,String aName) {
		if(tde.selected.clips.size() <= 0) {
			AppMessageBox messageBox = new AppMessageBox(tde.gui.shell,SWT.ICON_INFORMATION|SWT.OK);
		    messageBox.setMessage(tde.gui.lngs.get("Processor.SelectAClip"));
		    messageBox.open();
			return null;
		}
		if(tde.selected.clips.size() > 1) {
			AppMessageBox messageBox = new AppMessageBox(tde.gui.shell,SWT.ICON_INFORMATION|SWT.OK);
		    messageBox.setMessage(tde.gui.lngs.get("Processor.SelectOneClip"));
		    messageBox.open();
			return null;
		}
		Clip aClip = tde.selected.clips.lastElement();
		//Sound processors only on clips with a sound, image processors not on the audio lines
		boolean aIsAudioClip = tde.timeLineStack.isAudioClip(aClip);
		boolean aIsAudioProc = AUDIO_PROCESSORS.indexOf(";"+aName+";") >= 0;
		boolean aHasSound = aClip.getMedia() != null && aClip.getMedia().getAudioReader() != null;
		if("Speed".equals(aName)) {
			//Speed: any clip of a video or a sound (also on the audio lines), only one
			String aMsg = aClip.getMediaLimitMS() < 0 ? "Processor.SelectAVideoOrSoundClip"
					: (aClip.getSpeedProcessor(false) != null ? "Processor.OneSpeed" : null);
			if(aMsg != null) {
				AppMessageBox messageBox = new AppMessageBox(tde.gui.shell,SWT.ICON_INFORMATION|SWT.OK);
			    messageBox.setMessage(tde.gui.lngs.get(aMsg));
			    messageBox.open();
				return null;
			}
		}
		else if((aIsAudioProc && !aHasSound) || (!aIsAudioProc && aIsAudioClip)) {
			AppMessageBox messageBox = new AppMessageBox(tde.gui.shell,SWT.ICON_INFORMATION|SWT.OK);
		    messageBox.setMessage(tde.gui.lngs.get(aIsAudioProc ? "Processor.SelectAnAudioClip" : "Processor.SelectAVideoClip"));
		    messageBox.open();
			return null;
		}
		if("TrackMixer".equals(aName) && aClip.getTrackMixer(false) != null) {
			//One multi-track mixer per clip
			AppMessageBox messageBox = new AppMessageBox(tde.gui.shell,SWT.ICON_INFORMATION|SWT.OK);
			messageBox.setMessage(tde.gui.lngs.get("Processor.OneTrackMixer"));
			messageBox.open();
			return null;
		}
		if("ViewTimeShift".equals(aName)) {
			//Time shift of the views: a clip of a video, only one
			String aMsg = !(aClip.getMedia() instanceof com.cubaix.TDenlive.medias.StereoMovie) ? "Processor.SelectAVideoClipShift"
					: (aClip.getViewTimeShift(false) != null ? "Processor.OneViewTimeShift" : null);
			if(aMsg != null) {
				AppMessageBox messageBox = new AppMessageBox(tde.gui.shell,SWT.ICON_INFORMATION|SWT.OK);
				messageBox.setMessage(tde.gui.lngs.get(aMsg));
				messageBox.open();
				return null;
			}
		}
		if(Clip.isDepthProcessorName(aName) && aClip.getDepthProcessor() != null) {
			AppMessageBox messageBox = new AppMessageBox(tde.gui.shell,SWT.ICON_INFORMATION|SWT.OK);
		    messageBox.setMessage(tde.gui.lngs.get("Processor.OneDepthmap"));
		    messageBox.open();
			return null;
		}
		//2D => 3D scene: an image or a video of a file
		if("Scene3D".equals(aName) && !com.cubaix.TDenlive.depth.ComputedScenes.isConvertible(aClip.getMedia())) {
			AppMessageBox messageBox = new AppMessageBox(tde.gui.shell,SWT.ICON_INFORMATION|SWT.OK);
		    messageBox.setMessage(tde.gui.lngs.get("SceneConvert.NotConvertible"));
		    messageBox.open();
			return null;
		}
		Processor aNewP = aClip.addProcessor(aName);
		tde.gui.monitorGUI.redraw();
		//A depth map processor on a clip without depth map: propose to compute it
		if(aNewP != null) {
			tde.gui.display.asyncExec(() -> DepthmapConvertGUI.checkNewProcessor(tde, aClip, aNewP));
		}
		//2D => 3D scene: its scenes computed at once (asked)
		if(aNewP instanceof com.cubaix.TDenlive.processors.Scene3D) {
			tde.gui.display.asyncExec(() -> SceneConvertGUI.checkNewProcessor(tde, aClip, (com.cubaix.TDenlive.processors.Scene3D)aNewP));
		}
		//Subtitles: choose their file at once
		if(aNewP instanceof Subtitles) {
			tde.gui.display.asyncExec(() -> SubtitlesGUI.chooseFile(tde, (Subtitles)aNewP));
		}
		return aNewP;
	}

	// ---------------------------------------------------------------- the panel of the "+" button

	/**
	 * The panel of the library opened below aAnchor (the "+" button above the processors of a clip), over the stack of
	 * the processors aColumn and as wide as it; closed when it is open
	 */
	public static void toggle(TDenlive aTDe,Control aAnchor,Control aColumn) {
		if(isOpen(aTDe)) {
			close(aTDe);
			return;
		}
		open(aTDe, aAnchor, aColumn);
	}

	public static boolean isOpen(TDenlive aTDe) {
		ProcessorLibGUI aL = aTDe.gui.processorLibGUI;
		return aL != null && aL.popup != null && !aL.popup.isDisposed();
	}

	public static void close(TDenlive aTDe) {
		ProcessorLibGUI aL = aTDe.gui.processorLibGUI;
		aTDe.gui.processorLibGUI = null;
		if(aL != null && aL.popup != null && !aL.popup.isDisposed()) {
			aL.popup.dispose();
		}
	}

	static void open(TDenlive aTDe,Control aAnchor,Control aColumn) {
		close(aTDe);
		if(aAnchor.isDisposed() || aColumn.isDisposed()) {
			return;
		}
		//No focus taken (as the help popups): a click in it works everywhere, the keyboard stays in the main window
		Shell aS = new Shell(aTDe.gui.shell, SWT.TOOL | SWT.ON_TOP | SWT.NO_FOCUS);
		aS.setText(aTDe.gui.lngs.get("Processor.LibTitle"));
		aS.setBackground(aTDe.gui.colorsSwt.CUBAIX_BLUE);
		GridLayout aGL = new GridLayout(1, false);
		aGL.marginWidth = aGL.marginHeight = 1;
		aGL.verticalSpacing = 0;
		aS.setLayout(aGL);
		Composite aIn = new Composite(aS, SWT.NONE);
		aIn.setBackground(aTDe.gui.colorsSwt.WHITE);
		aIn.setLayoutData(new GridData(GridData.FILL_BOTH));
		GridLayout aIGL = new GridLayout(1, false);
		aTDe.gui.applyNoMargin(aIGL);
		aIn.setLayout(aIGL);
		Label aTitle = new Label(aIn, SWT.NONE);
		aTDe.gui.applyColorFont(aTitle);
		aTitle.setFont(aTDe.gui.fontsSwt.robotoBold);
		aTitle.setText(" "+aTDe.gui.lngs.get("Processor.LibTitle"));
		GridData aTGD = new GridData(GridData.FILL_HORIZONTAL);
		aTGD.verticalIndent = 4;
		aTitle.setLayoutData(aTGD);
		aTDe.gui.processorLibGUI = new ProcessorLibGUI(aTDe, aIn, aS, aTitle, aAnchor, aColumn);
	}

	//The panel (its shell), its title
	final Shell popup;
	final Label title;
	//Place of the panel, set at its opening (the "+" and the stack may be made again while it is open)
	int popX = 0, popTop = 0, popW = 0, popMaxH = 0;
	boolean choosing = false;
	//Folders opened during the session (by their path of names): opened again at the next opening of the panel
	static final java.util.HashSet<String> OPENED = new java.util.HashSet<String>();

	ProcessorLibGUI(TDenlive aTDe,Composite aParent,Shell aPopup,Label aTitle,Control aAnchor,Control aColumn) {
		super(aTDe, aParent);
		popup = aPopup;
		title = aTitle;
		populateTree();
		for(TreeItem aI : tree.getItems()) {
			if(OPENED.contains(pathOf(aI))) {
				aI.setExpanded(true);
			}
		}
		tree.addListener(SWT.Expand, e -> folderToggled(e, true));
		tree.addListener(SWT.Collapse, e -> folderToggled(e, false));

		//Below the "+", right edge at that of the stack, as wide as it, down to its bottom at most (kept on the screen)
		org.eclipse.swt.widgets.Display aD = tde.gui.display;
		Rectangle aCol = aD.map(aColumn.getParent(), null, aColumn.getBounds());
		Rectangle aA = aD.map(aAnchor.getParent(), null, aAnchor.getBounds());
		Rectangle aScr = aAnchor.getMonitor().getClientArea();
		popW = Math.max(260, aCol.width);
		popX = Math.max(aScr.x, Math.min(aCol.x+aCol.width-popW, aScr.x+aScr.width-popW));
		popTop = aA.y+aA.height+1;
		popMaxH = Math.max(240, Math.min(aCol.y+aCol.height, aScr.y+aScr.height)-popTop);
		place();

		//Closed by a click outside it (not on the "+", which closes it itself), Esc, the main window moved, resized or
		//left for another window
		Listener aOutside = e -> {
			if(popup.isDisposed() || !(e.widget instanceof Control) || ((Control)e.widget).isDisposed()) {
				return;
			}
			if(((Control)e.widget).getShell() == popup) {
				return;
			}
			for(Control aC = (Control)e.widget;aC != null;aC = aC.getParent()) {
				if(aC.getData(ANCHOR) != null) {
					return;
				}
			}
			close(tde);
		};
		Listener aKeys = e -> {
			if(e.keyCode == SWT.ESC) {
				close(tde);
			}
		};
		Listener aMain = e -> close(tde);
		Listener aDeactivated = e -> aD.asyncExec(() -> {
			Shell aActive = aD.getActiveShell();
			if(!popup.isDisposed() && aActive != tde.gui.shell && aActive != popup) {
				close(tde);
			}
		});
		Shell aMainShell = tde.gui.shell;
		aD.addFilter(SWT.MouseDown, aOutside);
		aD.addFilter(SWT.KeyDown, aKeys);
		aMainShell.addListener(SWT.Move, aMain);
		aMainShell.addListener(SWT.Resize, aMain);
		aMainShell.addListener(SWT.Deactivate, aDeactivated);
		popup.addListener(SWT.Dispose, e -> {
			aD.removeFilter(SWT.MouseDown, aOutside);
			aD.removeFilter(SWT.KeyDown, aKeys);
			if(!aMainShell.isDisposed()) {
				aMainShell.removeListener(SWT.Move, aMain);
				aMainShell.removeListener(SWT.Resize, aMain);
				aMainShell.removeListener(SWT.Deactivate, aDeactivated);
			}
			if(tde.gui.processorLibGUI == this) {
				tde.gui.processorLibGUI = null;
			}
		});
		popup.setVisible(true);
	}

	static String pathOf(TreeItem aI) {
		return (aI.getParentItem() != null ? pathOf(aI.getParentItem())+"/" : "")+aI.getText();
	}

	void folderToggled(org.eclipse.swt.widgets.Event e,boolean aOpened) {
		if(e.item instanceof TreeItem && ((TreeItem)e.item).getParentItem() == null) {
			if(aOpened) {
				OPENED.add(pathOf((TreeItem)e.item));
			}
			else {
				OPENED.remove(pathOf((TreeItem)e.item));
			}
		}
		//Its height follows the folders open (once the tree shows them)
		tde.gui.display.asyncExec(this::place);
	}

	/** The panel at its place, as high as its content within its maximum */
	void place() {
		if(popup.isDisposed() || tree.isDisposed()) {
			return;
		}
		int aH = 2+title.computeSize(SWT.DEFAULT, SWT.DEFAULT).y+4+tree.computeSize(SWT.DEFAULT, SWT.DEFAULT).y+8;
		popup.setBounds(popX, popTop, popW, Math.max(120, Math.min(aH, popMaxH)));
		popup.layout(true, true);
		adaptSize();
	}

	TreeItem createFolder(Tree aTree,String aText) {
		TreeItem aFolder = new TreeItem(aTree, SWT.NONE);
		aFolder.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
		//No bold font: shown only on some folders (Monitor, whose sub-folders are expanded), all alike without it
		aFolder.setText(aText);
		aFolder.setExpanded(true);
		return aFolder;
	}
	/** Folder inside a folder (no data: a double-click does nothing) */
	TreeItem createSubFolder(TreeItem aParent,String aText) {
		TreeItem aFolder = new TreeItem(aParent, SWT.NONE);
		aFolder.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
		aFolder.setText(aText);
		return aFolder;
	}

	TreeItem createProcessor(TreeItem aFolder,String aText,String aProcessorName,boolean aIsAvailable) {
		TreeItem aProcessor = new TreeItem(aFolder, SWT.NONE);
		aProcessor.setForeground(aIsAvailable?tde.gui.colorsSwt.CUBAIX_PINK:tde.gui.colorsSwt.LIGHTGRAY);
		aFolder.setFont(tde.gui.fontsSwt.roboto);//Font is not really changed(!?)
		aProcessor.setText(aText);
		aProcessor.setData(aIsAvailable?aProcessorName:"Unavailable");
		aProcessor.setGrayed(!aIsAvailable);
		return aProcessor;
	}
}
