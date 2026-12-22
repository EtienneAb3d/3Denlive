package com.cubaix.TDenlive.GUI;

import java.io.File;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CLabel;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.events.SelectionListener;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import com.cubaix.TDenlive.GUI.AppDirectoryDialog;
import org.eclipse.swt.widgets.Shell;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.res.Lngs;

public class SettingsGUI {
	TDenlive tde = null;
	Shell shell = null;

	public SettingsGUI(TDenlive aTDe) {
		tde = aTDe;
		shell = new Shell(tde.gui.display);
		shell.setText("3Denlive");
		shell.setLayout(new GridLayout(1, false));
		shell.setSize(600, 600);
		tde.gui.applyColorFont(shell);
		shell.setImage(tde.gui.imgsSwt.getIcon("3Denlive32.png"));
		createContents();
		tde.gui.centerOnMain(shell);
		shell.open();
	}
	
	void createContents() {
		addLanguageLine();
		
		Button aRB = new Button(shell, SWT.PUSH);
		tde.gui.applyColorFont(aRB);
		aRB.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		tde.gui.tip(aRB, "RenderDir");
		aRB.setText(tde.gui.lngs.get("Config.RenderDir")+"="+tde.renderDir);
		aRB.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				AppDirectoryDialog aDD = new AppDirectoryDialog(shell, SWT.OPEN);
				aDD.setFilterPath(tde.renderDir);
				String aDir = aDD.open();
				if(aDir != null && !aDir.trim().isEmpty() && new File(aDir).exists()) {
					tde.renderDir = tde.config.renderDir = aDir;
					tde.config.saveGeneral(tde.configPath);
					aRB.setText(tde.gui.lngs.get("Config.RenderDir")+"="+tde.renderDir);
				}
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
			}
		});
		
		addModeLine(TDConfig.PROCESSING_MODE_WORK, tde.gui.lngs.get("Config.WorkMode"));
		addModeLine(TDConfig.PROCESSING_MODE_FULLSCREEN, tde.gui.lngs.get("Config.FullScreenMode"));
		addModeLine(TDConfig.PROCESSING_MODE_RENDER, tde.gui.lngs.get("Config.RenderMode"));
		addVideoBufferLine();
		addAssistantModelLine();
		addAssistantGpusLine();

		Button aOk = new Button(shell, SWT.PUSH);
		GridData aOGD = new GridData();
		aOGD.heightHint = tde.gui.h(20);
		aOk.setLayoutData(aOGD);
		aOk.setText(tde.gui.lngs.get("Config.Done"));
		aOk.setImage(tde.gui.imgsSwt.getIcon("checked.gif"));
		tde.gui.applyColorFont(aOk);
		tde.gui.tip(aOk, "CloseWindow");
		aOk.setAlignment(SWT.CENTER);
		aOk.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				shell.close();
				shell.dispose();
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				shell.close();
				shell.dispose();
			}
		});
	}
	
	/**
	 * Interface language: the main window and this one are built again in the chosen language
	 */
	void addLanguageLine() {
		Composite aLngC = new Composite(shell,SWT.NONE); 
		GridData aLCGD = new GridData(GridData.FILL_HORIZONTAL);
		aLCGD.heightHint = tde.gui.h(25);
		aLngC.setLayoutData(aLCGD);
		tde.gui.applyColorFont(aLngC);
		GridLayout aGL = new GridLayout(3, false);
		tde.gui.applyNoMargin(aGL);
		aLngC.setLayout(aGL);

		CLabel aLabel = new CLabel(aLngC, SWT.NONE);
		GridData aLGD = new GridData();
		aLGD.heightHint = tde.gui.h(20);
		aLabel.setLayoutData(aLGD);
		aLabel.setText(tde.gui.lngs.get("Config.Language"));
		tde.gui.applyColorFont(aLabel);

		Composite aSpace = new Composite(aLngC, SWT.SEPARATOR|SWT.FILL);
		tde.gui.applyColorFont(aSpace);
		GridData aSpaceGD = new GridData(GridData.FILL_HORIZONTAL);
		aSpaceGD.heightHint = tde.gui.h(25);
		aSpace.setLayoutData(aSpaceGD);

		Combo aLngs = new Combo(aLngC, SWT.DROP_DOWN|SWT.READ_ONLY);
		GridData aLngsGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aLngsGD.widthHint = 160;
		aLngsGD.heightHint = tde.gui.h(20);
		aLngs.setLayoutData(aLngsGD);
		tde.gui.applyColorFont(aLngs);
		tde.gui.tip(aLngs, "Language");
		for(int l = 0;l < Lngs.LANGUAGES.length;l++) {
			aLngs.add(Lngs.LANGUAGES[l][1]);
			if(Lngs.LANGUAGES[l][0].equalsIgnoreCase(tde.config.lng)) {
				aLngs.select(l);
			}
		}
		aLngs.addListener(SWT.Selection, e -> {
			int aSel = aLngs.getSelectionIndex();
			if(aSel < 0 || Lngs.LANGUAGES[aSel][0].equalsIgnoreCase(tde.config.lng)) {
				return;
			}
			String aLng = Lngs.LANGUAGES[aSel][0];
			//After the end of this event: the combo is disposed by the rebuilding
			tde.gui.display.asyncExec(() -> {
				if(shell.isDisposed()) {
					return;
				}
				tde.gui.setLanguage(aLng);
				//This window too
				shell.setRedraw(false);
				try {
					for(Control aC : shell.getChildren()) {
						aC.dispose();
					}
					createContents();
					shell.layout(true, true);
				}
				finally {
					shell.setRedraw(true);
				}
				shell.forceActive();
			});
		});
	}
	
	/**
	 * Images of each video decoded ahead while playing (TDConfig.videoBufferImages): the feeding buffer of the video
	 * readers, and how long before their start the clips are prepared (medias.ClipPrefetcher)
	 */
	void addVideoBufferLine() {
		Composite aBufC = new Composite(shell,SWT.NONE);
		GridData aBCGD = new GridData(GridData.FILL_HORIZONTAL);
		aBCGD.heightHint = tde.gui.h(25);
		aBufC.setLayoutData(aBCGD);
		tde.gui.applyColorFont(aBufC);
		GridLayout aGL = new GridLayout(3, false);
		tde.gui.applyNoMargin(aGL);
		aBufC.setLayout(aGL);

		CLabel aLabel = new CLabel(aBufC, SWT.NONE);
		GridData aLGD = new GridData();
		aLGD.heightHint = tde.gui.h(20);
		aLabel.setLayoutData(aLGD);
		aLabel.setText(tde.gui.lngs.get("Config.VideoBuffer"));
		tde.gui.applyColorFont(aLabel);
		tde.gui.tip(aLabel, "VideoBuffer");

		Composite aSpace = new Composite(aBufC, SWT.SEPARATOR|SWT.FILL);
		tde.gui.applyColorFont(aSpace);
		GridData aSpaceGD = new GridData(GridData.FILL_HORIZONTAL);
		aSpaceGD.heightHint = tde.gui.h(25);
		aSpace.setLayoutData(aSpaceGD);

		org.eclipse.swt.widgets.Spinner aSp = new org.eclipse.swt.widgets.Spinner(aBufC, SWT.BORDER);
		GridData aSpGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aSpGD.heightHint = tde.gui.h(20);
		aSp.setLayoutData(aSpGD);
		tde.gui.applyColorFont(aSp);
		tde.gui.tip(aSp, "VideoBuffer");
		aSp.setValues(tde.config.videoBuffer(), TDConfig.VIDEO_BUFFER_MIN, TDConfig.VIDEO_BUFFER_MAX, 0, 1, 5);
		aSp.addListener(SWT.Modify, e -> {
			int aN = aSp.getSelection();
			if(aN != tde.config.videoBufferImages) {
				//Read by the feeding of each reader at its next image: no restart needed
				tde.config.videoBufferImages = aN;
				tde.config.saveGeneral(tde.configPath);
			}
		});
	}

	/**
	 * Model of the AI assistant (TDConfig.aiAssistantModel): automatic (Assistant.choose(): the best of Assistant.MODELS
	 * that fits in the free GPU memory, else Assistant.DEFAULT_ID, the 2B + LoRA, on the CPU) or one of the three models
	 * of Assistant.MODELS, with the graphics memory (VRAM) it needs and whether it is
	 * downloaded; a change is applied at once (AssistantGUI.modelChanged(): the model loaded unloaded)
	 */
	void addAssistantModelLine() {
		Composite aAsC = new Composite(shell,SWT.NONE);
		GridData aACGD = new GridData(GridData.FILL_HORIZONTAL);
		aACGD.heightHint = tde.gui.h(25);
		aAsC.setLayoutData(aACGD);
		tde.gui.applyColorFont(aAsC);
		GridLayout aGL = new GridLayout(3, false);
		tde.gui.applyNoMargin(aGL);
		aAsC.setLayout(aGL);

		CLabel aLabel = new CLabel(aAsC, SWT.NONE);
		GridData aLGD = new GridData();
		aLGD.heightHint = tde.gui.h(20);
		aLabel.setLayoutData(aLGD);
		aLabel.setText(tde.gui.lngs.get("Config.AssistantModel"));
		tde.gui.applyColorFont(aLabel);
		tde.gui.tip(aLabel, "AssistantModel");

		Composite aSpace = new Composite(aAsC, SWT.SEPARATOR|SWT.FILL);
		tde.gui.applyColorFont(aSpace);
		GridData aSpaceGD = new GridData(GridData.FILL_HORIZONTAL);
		aSpaceGD.heightHint = tde.gui.h(25);
		aSpace.setLayoutData(aSpaceGD);

		Combo aModels = new Combo(aAsC, SWT.DROP_DOWN|SWT.READ_ONLY);
		GridData aMGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aMGD.heightHint = tde.gui.h(20);
		aModels.setLayoutData(aMGD);
		tde.gui.applyColorFont(aModels);
		tde.gui.tip(aModels, "AssistantModel");
		String aAuto = tde.gui.lngs.get("Config.AssistantAuto");
		AssistantGUI aAG = tde.gui.assistantGUI;
		com.cubaix.TDenlive.ai.Assistant.Model aNow = aAG == null ? null : aAG.chosenModel();
		if(tde.config.aiAssistantModel.isEmpty() && aNow != null) {
			aAuto += " : "+aNow.label();
		}
		aModels.add(aAuto);
		aModels.select(0);
		//The GGUF models everywhere (llama.cpp); a model of transformers in 4 bits only where it runs (NVIDIA): elsewhere
		//the same model in full precision is loaded. A model with its adapter everywhere (its 4-bit base simulated where
		//bitsandbytes does not run)
		java.util.List<com.cubaix.TDenlive.ai.Assistant.Model> aList = new java.util.ArrayList<>();
		boolean aQuant = com.cubaix.TDenlive.ai.Assistant.quantPossible();
		for(com.cubaix.TDenlive.ai.Assistant.Model aM : com.cubaix.TDenlive.ai.Assistant.MODELS) {
			if(aM.quant == 0 || aM.lora != null || aM.isGguf() || aQuant) {
				aList.add(aM);
			}
		}
		com.cubaix.TDenlive.ai.Assistant.Model[] aMs = aList.toArray(new com.cubaix.TDenlive.ai.Assistant.Model[0]);
		//A 4-bit model of the configuration not offered here: shown as its model of full precision (what choose() loads)
		com.cubaix.TDenlive.ai.Assistant.Model aCfg = com.cubaix.TDenlive.ai.Assistant.byId(tde.config.aiAssistantModel);
		String aCfgId = aCfg == null ? tde.config.aiAssistantModel
				: (aQuant ? aCfg : com.cubaix.TDenlive.ai.Assistant.fullOf(aCfg)).id;
		//The model advised for this machine (the best measured that fits in its free GPU memory): marked
		com.cubaix.TDenlive.ai.Assistant.Model aAdvised = com.cubaix.TDenlive.ai.Assistant.advised();
		for(int m = 0;m < aMs.length;m++) {
			com.cubaix.TDenlive.ai.Assistant.Model aM = aMs[m];
			aModels.add(tde.gui.lngs.get("Config.AssistantModelItem").replace("%MODEL%", aM.label())
					.replace("%GPU%", gbText(aM.gpuMemory()))
					.replace("%STATE%", com.cubaix.TDenlive.ai.Assistant.isInstalled(aM, tde.tdeDir)
							? tde.gui.lngs.get("Config.AssistantInstalled")
							: tde.gui.lngs.get("Config.AssistantToDownload").replace("%SIZE%",
									gbText(com.cubaix.TDenlive.ai.Assistant.bytesToDownload(aM, tde.tdeDir))))
					+(aM == aAdvised ? " "+tde.gui.lngs.get("Config.AssistantAdvised") : ""));
			if(aM.id.equalsIgnoreCase(aCfgId)) {
				aModels.select(m+1);
			}
		}
		aModels.addListener(SWT.Selection, e -> {
			int aSel = aModels.getSelectionIndex();
			String aId = aSel <= 0 ? "" : aMs[aSel-1].id;
			if(aId.equals(tde.config.aiAssistantModel)) {
				return;
			}
			tde.config.aiAssistantModel = aId;
			tde.config.saveGeneral(tde.configPath);
			if(tde.gui.assistantGUI != null) {
				tde.gui.assistantGUI.modelChanged();
			}
		});
	}

	/**
	 * A size in GB for the selector of the model: a whole number, else one decimal ("7", "4.5"), the decimal separator of
	 * the language of the interface (the unit is in the text of the item)
	 */
	String gbText(long aBytes) {
		double aG = aBytes/(1024.0*1024.0*1024.0);
		String aT = Math.abs(aG-Math.rint(aG)) < 0.05 ? ""+Math.round(aG) : String.format(java.util.Locale.ROOT, "%.1f", aG);
		return "EN".equalsIgnoreCase(tde.config.lng) ? aT : aT.replace('.', ',');
	}

	/**
	 * Graphics cards of the AI assistant, only when the machine has several NVIDIA cards: all (the model spread over them
	 * when it does not fit in one) or one (the case of most machines, to test it here)
	 */
	void addAssistantGpusLine() {
		int aN = com.cubaix.TDenlive.depth.DepthEstimator.nvidiaGpus().size();
		if(aN < 2) {
			return;
		}
		Composite aGC = new Composite(shell,SWT.NONE);
		GridData aGCGD = new GridData(GridData.FILL_HORIZONTAL);
		aGCGD.heightHint = tde.gui.h(25);
		aGC.setLayoutData(aGCGD);
		tde.gui.applyColorFont(aGC);
		GridLayout aGL = new GridLayout(3, false);
		tde.gui.applyNoMargin(aGL);
		aGC.setLayout(aGL);

		CLabel aLabel = new CLabel(aGC, SWT.NONE);
		GridData aLGD = new GridData();
		aLGD.heightHint = tde.gui.h(20);
		aLabel.setLayoutData(aLGD);
		aLabel.setText(tde.gui.lngs.get("Config.AssistantGpus"));
		tde.gui.applyColorFont(aLabel);
		tde.gui.tip(aLabel, "AssistantGpus");

		Composite aSpace = new Composite(aGC, SWT.SEPARATOR|SWT.FILL);
		tde.gui.applyColorFont(aSpace);
		GridData aSpaceGD = new GridData(GridData.FILL_HORIZONTAL);
		aSpaceGD.heightHint = tde.gui.h(25);
		aSpace.setLayoutData(aSpaceGD);

		Combo aGpus = new Combo(aGC, SWT.DROP_DOWN|SWT.READ_ONLY);
		GridData aGGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aGGD.heightHint = tde.gui.h(20);
		aGpus.setLayoutData(aGGD);
		tde.gui.applyColorFont(aGpus);
		tde.gui.tip(aGpus, "AssistantGpus");
		aGpus.add(tde.gui.lngs.get("Config.AssistantGpusAll").replace("%N%", String.valueOf(aN)));
		aGpus.add(tde.gui.lngs.get("Config.AssistantGpusOne"));
		aGpus.select(tde.config.aiAssistantGpus == 1 ? 1 : 0);
		aGpus.addListener(SWT.Selection, e -> {
			int aMax = aGpus.getSelectionIndex() == 1 ? 1 : 0;
			if(aMax == tde.config.aiAssistantGpus) {
				return;
			}
			tde.config.aiAssistantGpus = aMax;
			com.cubaix.TDenlive.ai.Assistant.maxGpus = aMax;
			tde.config.saveGeneral(tde.configPath);
			if(tde.gui.assistantGUI != null) {
				tde.gui.assistantGUI.modelChanged();
			}
		});
	}

	void addModeLine(final int aMode,String aText) {
		Composite aWorkC = new Composite(shell,SWT.NONE); 
		GridData aWCGD = new GridData(GridData.FILL_HORIZONTAL);
		aWCGD.heightHint = tde.gui.h(25);
		aWorkC.setLayoutData(aWCGD);
		tde.gui.applyColorFont(aWorkC);
		GridLayout aGL = new GridLayout(4, false);
		tde.gui.applyNoMargin(aGL);
		aWorkC.setLayout(aGL);

		CLabel aWork = new CLabel(aWorkC, SWT.NONE);
		GridData aWGD = new GridData();
		aWGD.heightHint = tde.gui.h(20);
		aWork.setLayoutData(aWGD);
		aWork.setText(aText);
		tde.gui.applyColorFont(aWork);

		Composite aSpace = new Composite(aWorkC, SWT.SEPARATOR|SWT.FILL);
		tde.gui.applyColorFont(aSpace);
		GridData aSpaceGD = new GridData(GridData.FILL_HORIZONTAL);
		aSpaceGD.heightHint = tde.gui.h(25);
		aSpace.setLayoutData(aSpaceGD);

		Combo processingRes = new Combo(aWorkC, SWT.DROP_DOWN);//|SWT.READ_ONLY);
		GridData aResGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aResGD.widthHint = 80;
		aResGD.heightHint = tde.gui.h(20);
		processingRes.setLayoutData(aResGD);
		tde.gui.applyColorFont(processingRes);
		tde.gui.tip(processingRes, "ModeRes");
		processingRes.setItems(TDConfig.RESNAMES);
		aResGD.widthHint = tde.gui.comboW(processingRes, 80);
		processingRes.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				tde.config.processingResNames[aMode] = TDConfig.RESSHORTNAMES[processingRes.getSelectionIndex()];
				int aOld = tde.config.processingResValues[aMode];
				tde.config.processingResValues[aMode] = TDConfig.RESVALUES[processingRes.getSelectionIndex()];
				processingRes.setText(TDConfig.RESSHORTNAMES[processingRes.getSelectionIndex()]);//Doesn't work if READ_ONLY !
				tde.config.saveGeneral(tde.configPath);
				if((aMode == TDConfig.PROCESSING_MODE_WORK || aMode == TDConfig.PROCESSING_MODE_FULLSCREEN) && aOld != tde.config.processingResValues[aMode]) {
					//Work copies of the videos at the new size (the monitor and the full screen player have their own)
					com.cubaix.TDenlive.ffmpeg.VideoReader.workResChanged();
				}
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				tde.config.processingResNames[aMode] = TDConfig.RESSHORTNAMES[processingRes.getSelectionIndex()];
				int aOld = tde.config.processingResValues[aMode];
				tde.config.processingResValues[aMode] = TDConfig.RESVALUES[processingRes.getSelectionIndex()];
				processingRes.setText(TDConfig.RESSHORTNAMES[processingRes.getSelectionIndex()]);//Doesn't work if READ_ONLY !
				tde.config.saveGeneral(tde.configPath);
				if((aMode == TDConfig.PROCESSING_MODE_WORK || aMode == TDConfig.PROCESSING_MODE_FULLSCREEN) && aOld != tde.config.processingResValues[aMode]) {
					//Work copies of the videos at the new size (the monitor and the full screen player have their own)
					com.cubaix.TDenlive.ffmpeg.VideoReader.workResChanged();
				}
			}
		});
		processingRes.setText(tde.config.processingResNames[aMode]);

		Combo processingHdr = new Combo(aWorkC, SWT.DROP_DOWN);//|SWT.READ_ONLY);
		GridData aHdrGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aHdrGD.widthHint = 80;
		aHdrGD.heightHint = tde.gui.h(20);
		processingHdr.setLayoutData(aHdrGD);
		tde.gui.applyColorFont(processingHdr);
		tde.gui.tip(processingHdr, "ModeHdr");
		processingHdr.setItems(TDConfig.HDRLIST);
		processingHdr.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				tde.config.processingHdr[aMode] = processingHdr.getSelectionIndex() == 1;
				tde.config.saveGeneral(tde.configPath);
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				tde.config.processingHdr[aMode] = processingHdr.getSelectionIndex() == 1;
				tde.config.saveGeneral(tde.configPath);
			}
		});
		processingHdr.setText(tde.config.processingHdr[aMode]?TDConfig.HDRLIST[1]:TDConfig.HDRLIST[0]);
	}
}
