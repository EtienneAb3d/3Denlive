package com.cubaix.TDenlive.GUI;

import java.util.Vector;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Text;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Montage;
import com.cubaix.TDenlive.medias.StereoMovie;
import com.cubaix.TDenlive.utils.StringUtils;

/**
 * Properties of a montage (processors area, after a click in the montage list, or the montage opened in the time
 * lines): its name (editable, as the name of a media; "Master" by default for the main montage), duration, state of its
 * final rendering with a button to make it, a button opening it in the time lines (when it is not the one edited), the
 * characteristics of the video of its rendering (showRender(): file, date, layout, resolution per view, dynamic range,
 * codec, sound... from ffmpeg in a thread), the montages it includes and those that include it (a click selects that montage in the list).
 */
public class MontagePropsGUI extends CompositePanel {
	Composite box;
	Text nameText;
	boolean settingName = false;
	Label duration;
	Label state;
	Button renderButton;
	Button editButton;
	Composite includes;
	Composite includers;
	Montage shown = null;
	PropsSection occurrences;
	//Characteristics of the rendering: rows of renderBox, made again only when renderKey (file, size, date, language) changes
	Composite renderBox;
	String renderKey = null;
	static final java.util.regex.Pattern INFO_LINE = java.util.regex.Pattern.compile("\\[([^\\]]+)\\] (\\S+) - (.*)");

	public MontagePropsGUI(TDenlive aTDe, Composite aParent) {
		super(aTDe, aParent);
		createContents();
	}

	Label label(Composite aParent, String aText, boolean aBold) {
		Label aL = new Label(aParent, SWT.WRAP);
		aL.setBackground(tde.gui.colorsSwt.WHITE);
		aL.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
		aL.setFont(aBold ? tde.gui.fontsSwt.robotoBold : tde.gui.fontsSwt.roboto);
		aL.setText(aText);
		return aL;
	}

	void createContents() {
		box = new Composite(container, SWT.NONE);
		box.setLayoutData(new GridData(GridData.FILL_BOTH));
		GridLayout aGL = new GridLayout(2, false);
		aGL.marginWidth = 3;
		aGL.marginHeight = 3;
		box.setLayout(aGL);
		box.setBackground(tde.gui.colorsSwt.WHITE);

		Label aTitle = label(box, tde.gui.lngs.get("Montage.PropsTitle"), true);
		GridData aTGD = new GridData(GridData.FILL_HORIZONTAL);
		aTGD.horizontalSpan = 2;
		aTitle.setLayoutData(aTGD);

		label(box, tde.gui.lngs.get("Montage.Name"), false);
		nameText = new Text(box, SWT.BORDER | SWT.SINGLE);
		GridData aGD = new GridData(GridData.FILL_HORIZONTAL);
		aGD.heightHint = tde.gui.h(18);
		nameText.setLayoutData(aGD);
		nameText.setFont(tde.gui.fontsSwt.roboto);
		nameText.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
		tde.gui.tip(nameText, "MontageName");
		nameText.addListener(SWT.Modify, e -> {
			Montage aM = shown;
			if(settingName || aM == null) {
				return;
			}
			String aV = nameText.getText().trim();
			aM.name = aV.isEmpty() ? null : aV;
			//The clips of its rendering show its name
			StereoMovie aR = aM.renderMedia(tde);
			if(aR != null) {
				aR.libName = aM.displayName(tde);
			}
			if(tde.gui.montageListGUI != null) {
				tde.gui.montageListGUI.redraw();
			}
			tde.gui.timeLinesGUI.redraw();
		});

		label(box, tde.gui.lngs.get("Montage.Duration"), false);
		duration = label(box, "", false);
		duration.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));

		label(box, tde.gui.lngs.get("Montage.RenderLabel"), false);
		state = label(box, "", false);
		state.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));

		Composite aButtons = new Composite(box, SWT.NONE);
		GridData aBsGD = new GridData(GridData.FILL_HORIZONTAL);
		aBsGD.horizontalSpan = 2;
		aButtons.setLayoutData(aBsGD);
		GridLayout aBGL = new GridLayout(2, false);
		aBGL.marginWidth = 0;
		aBGL.marginHeight = 0;
		aButtons.setLayout(aBGL);
		aButtons.setBackground(tde.gui.colorsSwt.WHITE);
		editButton = new Button(aButtons, SWT.PUSH);
		editButton.setLayoutData(new GridData());
		editButton.setFont(tde.gui.fontsSwt.roboto);
		editButton.setImage(tde.gui.imgsSwt.getIcon("pencil.png"));
		editButton.setText(tde.gui.lngs.get("Montage.EditButton"));
		tde.gui.tip(editButton, "MontageEdit");
		editButton.addListener(SWT.Selection, e -> {
			Montage aM = shown;
			if(aM != null && tde.montages.contains(aM) && !MontageRenderGUI.isRunning()) {
				tde.gui.showMontage(aM, true);
			}
		});
		renderButton = new Button(aButtons, SWT.PUSH);
		renderButton.setLayoutData(new GridData());
		renderButton.setFont(tde.gui.fontsSwt.roboto);
		tde.gui.tip(renderButton, "MontageRender");
		renderButton.addListener(SWT.Selection, e -> {
			Montage aM = shown;
			if(aM == null || aM.isMain() || MontageRenderGUI.isRunning()) {
				return;
			}
			if(aM.stack.getMaxTimePosMS() <= 0) {
				tde.gui.montageListGUI.warn(tde.gui.lngs.get("Montage.Empty").replace("%s", aM.displayName(tde)));
				return;
			}
			//Its included montages out of date first, then itself
			Vector<Montage> aChain = Montage.staleChain(tde, aM);
			aChain.add(aM);
			MontageRenderGUI.render(tde, aChain, aOk -> refresh());
		});

		Label aInc = label(box, tde.gui.lngs.get("Montage.Includes"), true);
		GridData aIGD = new GridData(GridData.FILL_HORIZONTAL);
		aIGD.horizontalSpan = 2;
		aInc.setLayoutData(aIGD);
		includes = list();
		Label aIncBy = label(box, tde.gui.lngs.get("Montage.IncludedIn"), true);
		GridData aIBGD = new GridData(GridData.FILL_HORIZONTAL);
		aIBGD.horizontalSpan = 2;
		aIncBy.setLayoutData(aIBGD);
		includers = list();
		//Clips of its rendering in the time lines of all the montages
		occurrences = new PropsSection(tde, box, "Montage.Occurrences", "Montage.NoOccurrence", "MontageOccurrences"
				, new String[] {"MediaProps.OccMontage", "MediaProps.OccLine", "MediaProps.OccStart", "MediaProps.OccEnd"}, aD -> {
					Object[] aU = (Object[])aD;
					tde.gui.display.asyncExec(() -> goTo((Montage)aU[0], (com.cubaix.TDenlive.medias.Clip)aU[1]));
				});
		GridData aOGD = (GridData)occurrences.box.getLayoutData();
		aOGD.horizontalSpan = 2;
		//Characteristics of the video of its rendering (what replaces it in the montages that include it)
		renderBox = new Composite(box, SWT.NONE);
		GridData aRBGD = new GridData(GridData.FILL_HORIZONTAL);
		aRBGD.horizontalSpan = 2;
		renderBox.setLayoutData(aRBGD);
		GridLayout aRBGL = new GridLayout(2, false);
		aRBGL.marginWidth = 3;
		aRBGL.marginHeight = 4;
		aRBGL.verticalSpacing = 1;
		renderBox.setLayout(aRBGL);
		renderBox.setBackground(tde.gui.colorsSwt.WHITE);
		refresh();
	}

	Composite list() {
		Composite aC = new Composite(box, SWT.NONE);
		GridData aGD = new GridData(GridData.FILL_HORIZONTAL);
		aGD.horizontalSpan = 2;
		aC.setLayoutData(aGD);
		GridLayout aGL = new GridLayout(1, false);
		aGL.marginWidth = 8;
		aGL.marginHeight = 0;
		aGL.verticalSpacing = 1;
		aC.setLayout(aGL);
		aC.setBackground(tde.gui.colorsSwt.WHITE);
		return aC;
	}

	/** One clickable line per montage (shows it), a gray text when none */
	void fill(Composite aList, java.util.Collection<Montage> aMs) {
		for(org.eclipse.swt.widgets.Control aC : aList.getChildren()) {
			aC.dispose();
		}
		if(aMs.isEmpty()) {
			Label aL = label(aList, tde.gui.lngs.get("Montage.NoneListed"), false);
			aL.setForeground(tde.gui.colorsSwt.GRAY);
		}
		for(Montage aM : aMs) {
			Label aL = label(aList, "• "+aM.displayName(tde), false);
			tde.gui.tip(aL, "MontageGoTo");
			aL.addListener(SWT.MouseDown, e -> tde.gui.display.asyncExec(() -> {
				if(MontageRenderGUI.isRunning() || tde.gui.montageListGUI == null) {
					return;
				}
				if(aM.isMain()) {
					tde.gui.showMontage(aM, true);
				}
				else {
					tde.gui.montageListGUI.selectMontage(aM);
				}
			}));
		}
	}

	/**
	 * The montage aIn edited, the time cursor on aClip (a clip of the rendering of the montage shown); this panel
	 * keeps showing the same montage
	 */
	void goTo(Montage aIn, com.cubaix.TDenlive.medias.Clip aClip) {
		Montage aShown = shown;
		tde.gui.goToClip(aIn, aClip);
		if(aShown != null && tde.gui.montagePropsGUI != null) {
			if(tde.gui.montageListGUI != null) {
				tde.gui.montageListGUI.selected = aShown;
				tde.gui.montageListGUI.redraw();
			}
			tde.gui.montagePropsGUI.setMontage(aShown);
		}
	}

	/**
	 * The characteristics of aR (the video of the rendering of the montage shown, null for the main montage or none):
	 * file, date, layout, resolution per view, dynamic range... read by ffmpeg (MediaInfo, cached) in a thread
	 */
	void showRender(StereoMovie aR) {
		boolean aShow = aR != null;
		renderBox.setVisible(aShow);
		((GridData)renderBox.getLayoutData()).exclude = !aShow;
		if(!aShow) {
			renderKey = null;
			return;
		}
		String aPath = aR instanceof com.cubaix.TDenlive.medias.MontagePlaceholder ? null : aR.getPathL();
		java.io.File aF = aPath == null ? null : new java.io.File(aPath);
		String aKey = aR.UID+"|"+aPath+"|"+(aF == null ? 0 : aF.length())+"|"+(aF == null ? 0 : aF.lastModified())+"|"+tde.config.lng;
		if(aKey.equals(renderKey)) {
			return;
		}
		renderKey = aKey;
		java.util.LinkedHashMap<String,String> aRows = new java.util.LinkedHashMap<String,String>();
		if(aPath == null) {
			aRows.put(tde.gui.lngs.get("Montage.RenderPath"), tde.gui.lngs.get("Montage.RenderPlaceholder"));
			fillRender(aRows, null);
			return;
		}
		aRows.put(tde.gui.lngs.get("Montage.RenderPath"), aPath);
		if(!aF.isFile()) {
			aRows.put("", tde.gui.lngs.get("Montage.RenderMissing"));
			fillRender(aRows, tde.gui.colorsSwt.RED);
			return;
		}
		aRows.put(tde.gui.lngs.get("Montage.RenderDate"), java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
				.format(new java.util.Date(aF.lastModified())));
		aRows.put(tde.gui.lngs.get("Montage.RenderLayout"), tde.gui.lngs.get(aR.origStereo == 2 ? "Montage.RenderLayoutP"
				: (aR.origStereo == 1 ? "Montage.RenderLayoutX" : "Montage.RenderLayoutLR")));
		java.util.LinkedHashMap<String,String> aReading = new java.util.LinkedHashMap<String,String>(aRows);
		aReading.put("", tde.gui.lngs.get("Montage.RenderReading"));
		fillRender(aReading, null);
		int aOrigStereo = aR.origStereo;
		String aLng = tde.config.lng;
		Thread aTh = new Thread(() -> {
			//Keys of the language entries instead of their texts: lines "[MediaInfo.Video 1 ...] MediaInfo.Resolution - 3840 x 1080"
			String aInfo = "";
			try {
				aInfo = com.cubaix.TDenlive.ffmpeg.MediaInfo.describe(aPath, k -> k, aLng);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
			java.util.HashMap<String,String> aFile = new java.util.HashMap<String,String>(), aVideo = new java.util.HashMap<String,String>()
					, aAudio = new java.util.HashMap<String,String>();
			for(String aLine : aInfo.split("\\R")) {
				java.util.regex.Matcher aM = INFO_LINE.matcher(aLine.trim());
				if(!aM.matches() || !aM.group(2).startsWith("MediaInfo.")) {
					//Tags of the file / streams
					continue;
				}
				String aG = aM.group(1);
				java.util.HashMap<String,String> aTo = aG.equals("MediaInfo.File") ? aFile
						: (aG.startsWith("MediaInfo.Video 1") ? aVideo : (aG.startsWith("MediaInfo.Audio 1") ? aAudio : null));
				if(aTo != null) {
					aTo.putIfAbsent(aM.group(2), aM.group(3));
				}
			}
			tde.gui.display.asyncExec(() -> {
				if(renderBox.isDisposed() || !aKey.equals(renderKey)) {
					return;
				}
				if(aVideo.isEmpty()) {
					aRows.put("", tde.gui.lngs.get("Montage.RenderNoInfo"));
					fillRender(aRows, null);
					return;
				}
				String aRes = aVideo.get("MediaInfo.Resolution");
				java.util.regex.Matcher aWH = aRes == null ? null : java.util.regex.Pattern.compile("(\\d+) x (\\d+)").matcher(aRes);
				if(aWH != null && aWH.matches()) {
					int aW = Integer.parseInt(aWH.group(1)), aH = Integer.parseInt(aWH.group(2));
					//Side by side: two views in the width of the file
					int aVW = aOrigStereo == 1 || aOrigStereo == 2 ? aW/2 : aW;
					aRows.put(tde.gui.lngs.get("Montage.RenderViewRes"), aVW+" x "+aH);
				}
				put(aRows, "Montage.RenderFileRes", aRes);
				put(aRows, "MediaInfo.Dynamic", aVideo.get("MediaInfo.Dynamic"));
				put(aRows, "MediaInfo.BitDepth", aVideo.get("MediaInfo.BitDepth"));
				put(aRows, "MediaInfo.Fps", aVideo.get("MediaInfo.Fps"));
				put(aRows, "MediaInfo.Duration", aFile.get("MediaInfo.Duration"));
				put(aRows, "Montage.RenderVideoCodec", aVideo.get("MediaInfo.Codec"));
				put(aRows, "MediaInfo.PixFmt", aVideo.get("MediaInfo.PixFmt"));
				String aRange = aVideo.get("MediaInfo.Range");
				put(aRows, "MediaInfo.Range", aRange == null ? null : tde.gui.lngs.get(aRange));
				put(aRows, "MediaInfo.Colors", aVideo.get("MediaInfo.Colors"));
				put(aRows, "MediaInfo.Bitrate", aFile.get("MediaInfo.Bitrate"));
				put(aRows, "MediaInfo.FileSize", aFile.get("MediaInfo.FileSize"));
				put(aRows, "MediaInfo.Container", aFile.get("MediaInfo.Container"));
				String aSound = tde.gui.lngs.get("Montage.RenderNoSound");
				if(!aAudio.isEmpty()) {
					StringBuilder aS = new StringBuilder();
					for(String aK : new String[] {"MediaInfo.Codec", "MediaInfo.SampleRate", "MediaInfo.Channels"}) {
						if(aAudio.get(aK) != null) {
							aS.append(aS.length() > 0 ? ", " : "").append(aAudio.get(aK));
						}
					}
					aSound = aS.toString();
				}
				aRows.put(tde.gui.lngs.get("Montage.RenderSound"), aSound);
				fillRender(aRows, null);
			});
		}, "MontageRenderInfo");
		aTh.setDaemon(true);
		aTh.start();
	}

	void put(java.util.LinkedHashMap<String,String> aRows, String aLabelKey, String aValue) {
		if(aValue != null && !aValue.isEmpty()) {
			aRows.put(tde.gui.lngs.get(aLabelKey), aValue);
		}
	}

	/** Title + one row label / value per entry (an empty label: the value alone, in aColor when given) */
	void fillRender(java.util.LinkedHashMap<String,String> aRows, org.eclipse.swt.graphics.Color aColor) {
		for(org.eclipse.swt.widgets.Control aC : renderBox.getChildren()) {
			aC.dispose();
		}
		Label aTitle = label(renderBox, tde.gui.lngs.get("Montage.RenderVideo"), true);
		GridData aTGD = new GridData(GridData.FILL_HORIZONTAL);
		aTGD.horizontalSpan = 2;
		aTitle.setLayoutData(aTGD);
		for(java.util.Map.Entry<String,String> aE : aRows.entrySet()) {
			Label aK = label(renderBox, aE.getKey().isEmpty() ? "" : aE.getKey(), false);
			aK.setLayoutData(new GridData(SWT.LEFT, SWT.TOP, false, false));
			Label aV = label(renderBox, aE.getValue(), false);
			//Wraps in the width of the panel (a long path)
			GridData aVGD = new GridData(GridData.FILL_HORIZONTAL);
			aVGD.widthHint = 50;
			aV.setLayoutData(aVGD);
			aV.setToolTipText(aE.getValue());
			if(aE.getKey().isEmpty()) {
				aV.setForeground(aColor != null ? aColor : tde.gui.colorsSwt.GRAY);
			}
		}
		box.layout(true, true);
		container.layout(true, true);
	}

	/** Shows the properties of aM */
	public void setMontage(Montage aM) {
		shown = aM;
		refresh();
	}

	/** Contents for the montage shown (the active one when none or removed) */
	public void refresh() {
		if(box == null || box.isDisposed()) {
			return;
		}
		Montage aM = shown != null && tde.montages.contains(shown) ? shown : tde.montage;
		shown = aM;
		if(aM == null) {
			return;
		}
		settingName = true;
		String aName = aM.name == null ? "" : aM.name;
		if(!nameText.getText().equals(aName)) {
			nameText.setText(aName);
		}
		//Empty: its default name
		nameText.setMessage(aM.isMain() ? Montage.MASTER_NAME : tde.gui.lngs.get("Montage.NewName"));
		settingName = false;
		duration.setText(StringUtils.time2Clock(aM.stack.getMaxTimePosMS()));
		if(aM.isMain()) {
			state.setText(tde.gui.lngs.get("Montage.MainNoRender"));
			state.setForeground(tde.gui.colorsSwt.GRAY);
		}
		else {
			StereoMovie aR = aM.renderMedia(tde);
			state.setText(tde.gui.lngs.get(aR == null ? "Montage.StateNone" : (aR.montageStale ? "Montage.StateStale" : "Montage.StateOk")));
			state.setForeground(aR == null ? tde.gui.colorsSwt.GRAY : (aR.montageStale ? tde.gui.colorsSwt.RED : tde.gui.display.getSystemColor(SWT.COLOR_DARK_GREEN)));
			renderButton.setText(tde.gui.lngs.get(aR == null ? "Montage.RenderNow" : "Montage.RenderAgain"));
		}
		renderButton.setVisible(!aM.isMain());
		((GridData)renderButton.getLayoutData()).exclude = aM.isMain();
		boolean aEdited = aM == tde.montage;
		editButton.setVisible(!aEdited);
		((GridData)editButton.getLayoutData()).exclude = aEdited;
		renderButton.getParent().setVisible(!aM.isMain() || !aEdited);
		((GridData)renderButton.getParent().getLayoutData()).exclude = aM.isMain() && aEdited;
		fill(includes, aM.included(tde));
		fill(includers, aM.includers(tde));
		//Occurrences of its rendering (none for the main montage, never included)
		java.util.List<String[]> aRows = new java.util.ArrayList<String[]>();
		java.util.List<Object> aDatas = new java.util.ArrayList<Object>();
		StereoMovie aRender = aM.isMain() ? null : aM.renderMedia(tde);
		for(Object[] aO : TDeGUI.occurrencesOf(tde, aRender)) {
			Montage aIn = (Montage)aO[0];
			com.cubaix.TDenlive.medias.Clip aC = (com.cubaix.TDenlive.medias.Clip)aO[1];
			com.cubaix.TDenlive.medias.VideoTimeLine aTL = aIn.stack.getLineOf(aC);
			aRows.add(new String[] {aIn.displayName(tde), aTL != null && aTL.getName() != null ? aTL.getName() : "?"
					, StringUtils.time2Clock(aC.getStartTimeMS())
					, StringUtils.time2Clock(aC.getStartTimeMS()+aC.getDurationMS())});
			aDatas.add(aO);
		}
		showRender(aRender);
		occurrences.fill(aRows, aDatas);
		occurrences.box.setVisible(!aM.isMain());
		((GridData)occurrences.box.getLayoutData()).exclude = aM.isMain();
		box.layout(true, true);
		container.layout(true, true);
	}
}
