package com.cubaix.TDenlive.GUI;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CLabel;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.events.SelectionListener;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import com.cubaix.TDenlive.GUI.AppFileDialog;
import com.cubaix.TDenlive.GUI.AppMessageBox;
import org.eclipse.swt.widgets.Shell;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.GUI.widgets.LabelImageButton;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.medias.StereoImage;
import com.cubaix.TDenlive.utils.ImageUtils;
import com.cubaix.TDenlive.utils.ProjectFiles;
import com.cubaix.TDenlive.utils.StringUtils;

public class OpenMediaGUI {
	TDenlive tde = null;
	Shell shell = null;
	String currentMediaDir = null;
	String currentMediaDir2 = null;
	CLabel preview = null;
	
	public OpenMediaGUI(TDenlive aTDe) {
		tde = aTDe;
		loadPath();
		createContents();
		shell.open();
	}
	
	void createContents() {
		shell = new Shell(tde.gui.display);
		shell.setText("3Denlive");
		shell.setLayout(new GridLayout(1, false));
		shell.setSize(600, 600);
		tde.gui.applyColorFont(shell);
		shell.setImage(tde.gui.imgsSwt.getIcon("3Denlive32.png"));
		
		new LabelImageButton(tde,shell,tde.gui.lngs.get("MediaOpen.OpenX"),"openObject.png"){
			@Override
			public void clicked() {
				String aPath = fileChoose(currentMediaDir == null ? currentMediaDir = tde.tdeDir:currentMediaDir);
				if(aPath != null){
					currentMediaDir = new File(aPath).getParent();
					savePath();
					final String aChosen = aPath;
					final boolean aCopy = askCopy(aPath);
					tde.gui.setWaitCursor(true,shell);
					Thread aTh = new Thread(new Runnable() {
						@Override
						public void run() {
							//Copied into the project folder first if asked (may be long: videos)
							String aPath = aCopy ? ProjectFiles.importFile(tde, aChosen, false, null) : aChosen;
							try {
								tde.gui.setWaitCursor(true,shell);
								if(aPath.toLowerCase().endsWith(".mpo")) {
									tde.mediaList.loadImageMPO(aPath);
								}
								else {
									tde.mediaList.loadImageX(aPath,TDConfig.PROCESSING_MODE_RENDER,0);
								}
								tde.gui.display.syncExec(new Runnable() {
									@Override
									public void run() {
										if(!StringUtils.copiesOf(StringUtils.path2workingcopy(aPath, tde.getWorkCacheDir()), "processing_").isEmpty()) {
											AppMessageBox messageBox = new AppMessageBox(shell,SWT.ICON_INFORMATION|SWT.OK);
										    messageBox.setMessage(tde.gui.lngs.get("MediaOpen.WorkCopyProcessing"));
										    int rc = messageBox.open();
										}
										showPreview();
										preview.layout(true);
										tde.gui.mediaListGUI.redraw();
										tde.gui.setWaitCursor(false,shell);
									}
								});
							}
							catch(Throwable t) {
								t.printStackTrace(System.err);
							}
						}
					});
					aTh.start();
				}
			}
		}.tip("OpenX");
		new LabelImageButton(tde,shell,tde.gui.lngs.get("MediaOpen.OpenP"),"openObject.png"){
			@Override
			public void clicked() {
				String aPath = fileChoose(currentMediaDir == null ? currentMediaDir = tde.tdeDir:currentMediaDir);
				if(aPath != null){
					currentMediaDir = new File(aPath).getParent();
					savePath();
					final String aChosen = aPath;
					final boolean aCopy = askCopy(aPath);
					tde.gui.setWaitCursor(true,shell);
					Thread aTh = new Thread(new Runnable() {
						@Override
						public void run() {
							//Copied into the project folder first if asked (may be long: videos)
							String aPath = aCopy ? ProjectFiles.importFile(tde, aChosen, false, null) : aChosen;
							try {
								if(aPath.toLowerCase().endsWith(".mpo")) {
									tde.mediaList.loadImageMPO(aPath);
								}
								else {
									tde.mediaList.loadImageP(aPath,TDConfig.PROCESSING_MODE_RENDER,0);
								}
								tde.gui.display.syncExec(new Runnable() {
									@Override
									public void run() {
										if(!StringUtils.copiesOf(StringUtils.path2workingcopy(aPath, tde.getWorkCacheDir()), "processing_").isEmpty()) {
											AppMessageBox messageBox = new AppMessageBox(shell,SWT.ICON_INFORMATION|SWT.OK);
										    messageBox.setMessage(tde.gui.lngs.get("MediaOpen.WorkCopyProcessing"));
										    int rc = messageBox.open();
										}
										showPreview();
										preview.layout(true);
										tde.gui.mediaListGUI.redraw();
										tde.gui.setWaitCursor(false,shell);
									}
								});
							}
							catch(Throwable t) {
								t.printStackTrace(System.err);
							}
						}
					});
					aTh.start();
				}
			}
		}.tip("OpenP");
		new LabelImageButton(tde,shell,tde.gui.lngs.get("MediaOpen.OpenLR"),"openObject.png"){
			@Override
			public void clicked() {
				final String[] aPaths = new String[2];
				aPaths[0] = fileChoose(currentMediaDir == null ? currentMediaDir = tde.tdeDir:currentMediaDir);
				if(aPaths[0] != null){
					currentMediaDir = new File(aPaths[0]).getParent();
					savePath();
					if(aPaths[0].toLowerCase().endsWith(".mpo")) {
						aPaths[1] = aPaths[0];
					}
					else {
						aPaths[1] = fileChoose(currentMediaDir2 != null ? currentMediaDir2 : (currentMediaDir == null ? currentMediaDir = tde.tdeDir:currentMediaDir));
					}
					if(aPaths[1] != null){
						currentMediaDir2 = new File(aPaths[1]).getParent();
						final boolean aCopy = askCopy(aPaths);
						tde.gui.setWaitCursor(true,shell);
						Thread aTh = new Thread(new Runnable() {
							@Override
							public void run() {
								//Copied into the project folder first if asked (may be long: videos)
								if(aCopy) {
									boolean aSame = aPaths[0].equals(aPaths[1]);
									aPaths[0] = ProjectFiles.importFile(tde, aPaths[0], false, null);
									aPaths[1] = aSame ? aPaths[0] : ProjectFiles.importFile(tde, aPaths[1], false, null);
								}
								try {
									if(aPaths[0].toLowerCase().endsWith(".mpo")) {
										tde.mediaList.loadImageMPO(aPaths[0]);
									}
									else {
										tde.mediaList.loadImageLR(aPaths[0],aPaths[1],TDConfig.PROCESSING_MODE_RENDER,0);
									}
									tde.gui.display.syncExec(new Runnable() {
										@Override
										public void run() {
											if(!StringUtils.copiesOf(StringUtils.path2workingcopy(aPaths[0], tde.getWorkCacheDir()), "processing_").isEmpty()) {
												AppMessageBox messageBox = new AppMessageBox(shell,SWT.ICON_INFORMATION|SWT.OK);
											    messageBox.setMessage(tde.gui.lngs.get("MediaOpen.WorkCopyProcessing"));
											    int rc = messageBox.open();
											}
											showPreview();
											preview.layout(true);
											tde.gui.mediaListGUI.redraw();
											tde.gui.setWaitCursor(false,shell);
										}
									});
								}
								catch(Throwable t) {
									t.printStackTrace(System.err);
								}
							}
						});
						aTh.start();
					}
				}
			}
		}.tip("OpenLR");
		
		new LabelImageButton(tde,shell,tde.gui.lngs.get("MediaOpen.OpenFlat"),"openObject.png"){
			@Override
			public void clicked() {
				String aPath = fileChoose(currentMediaDir == null ? currentMediaDir = tde.tdeDir:currentMediaDir);
				if(aPath != null){
					currentMediaDir = new File(aPath).getParent();
					savePath();
					final String aChosen = aPath;
					final boolean aCopy = askCopy(aPath);
					tde.gui.setWaitCursor(true,shell);
					Thread aTh = new Thread(new Runnable() {
						@Override
						public void run() {
							//Copied into the project folder first if asked (may be long: videos)
							String aPath = aCopy ? ProjectFiles.importFile(tde, aChosen, false, null) : aChosen;
							try {
								if(aPath.toLowerCase().endsWith(".mpo")) {
									tde.mediaList.loadImageMPO(aPath);
								}
								else {
									tde.mediaList.loadImageLR(aPath,aPath,TDConfig.PROCESSING_MODE_RENDER,0);
								}
								tde.gui.display.syncExec(new Runnable() {
									@Override
									public void run() {
										if(!StringUtils.copiesOf(StringUtils.path2workingcopy(aPath, tde.getWorkCacheDir()), "processing_").isEmpty()) {
											AppMessageBox messageBox = new AppMessageBox(shell,SWT.ICON_INFORMATION|SWT.OK);
										    messageBox.setMessage(tde.gui.lngs.get("MediaOpen.WorkCopyProcessing"));
										    int rc = messageBox.open();
										}
										showPreview();
										preview.layout(true);
										tde.gui.mediaListGUI.redraw();
										tde.gui.setWaitCursor(false,shell);
									}
								});
							}
							catch(Throwable t) {
								t.printStackTrace(System.err);
							}
						}
					});
					aTh.start();
				}
			}
		}.tip("OpenFlat");

		//Anaglyph: one file, its views taken from its color layers, of the kind chosen in the combo
		org.eclipse.swt.widgets.Composite aAnaRow = new org.eclipse.swt.widgets.Composite(shell, SWT.NONE);
		GridLayout aARL = new GridLayout(2, false);
		aARL.marginWidth = aARL.marginHeight = 0;
		aAnaRow.setLayout(aARL);
		tde.gui.applyColorFont(aAnaRow);
		new LabelImageButton(tde,aAnaRow,tde.gui.lngs.get("MediaOpen.OpenAnaglyph"),"openObject.png"){
			@Override
			public void clicked() {
				String aPath = fileChoose(currentMediaDir == null ? currentMediaDir = tde.tdeDir:currentMediaDir);
				if(aPath != null){
					currentMediaDir = new File(aPath).getParent();
					savePath();
					final String aChosen = aPath;
					final String aType = MediaDropGUI.lastAnaglyph;
					final boolean aCopy = askCopy(aPath);
					tde.gui.setWaitCursor(true,shell);
					Thread aTh = new Thread(() -> {
						String aP = aCopy ? ProjectFiles.importFile(tde, aChosen, false, null) : aChosen;
						try {
							tde.mediaList.loadImageAnaglyph(aP,aType,TDConfig.PROCESSING_MODE_RENDER,0);
						}
						catch(Throwable t) {
							t.printStackTrace(System.err);
						}
						tde.gui.display.syncExec(() -> {
							if(shell.isDisposed()) {
								return;
							}
							showPreview();
							preview.layout(true);
							tde.gui.mediaListGUI.redraw();
							tde.gui.setWaitCursor(false,shell);
						});
					});
					aTh.start();
				}
			}
		}.tip("OpenAnaglyph");
		MediaDropGUI.anaglyphCombo(tde, aAnaRow);

		new LabelImageButton(tde,shell,tde.gui.lngs.get("MediaOpen.OpenAudio"),"sound.gif"){
			@Override
			public void clicked() {
				String aPath = fileChoose(currentMediaDir == null ? currentMediaDir = tde.tdeDir:currentMediaDir,true);
				if(aPath != null){
					currentMediaDir = new File(aPath).getParent();
					savePath();
					final String aChosen = aPath;
					final boolean aCopy = askCopy(aPath);
					tde.gui.setWaitCursor(true,shell);
					Thread aTh = new Thread(new Runnable() {
						@Override
						public void run() {
							//Copied into the project folder first if asked (may be long: videos)
							String aPath = aCopy ? ProjectFiles.importFile(tde, aChosen, false, null) : aChosen;
							try {
								tde.mediaList.loadAudio(aPath);
							}
							catch(Throwable t) {
								t.printStackTrace(System.err);
							}
							tde.gui.display.syncExec(new Runnable() {
								@Override
								public void run() {
									showPreview();
									preview.layout(true);
									tde.gui.mediaListGUI.redraw();
									tde.gui.setWaitCursor(false,shell);
								}
							});
						}
					});
					aTh.start();
				}
			}
		}.tip("OpenAudio");

		Button aOk = new Button(shell, SWT.PUSH);
		GridData aOGD = new GridData();
		aOGD.heightHint = tde.gui.h(20);
		aOk.setLayoutData(aOGD);
		aOk.setText(tde.gui.lngs.get("MediaOpen.Done"));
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
		
		preview = new CLabel(shell, SWT.NONE);
		preview.setBackground(tde.gui.colorsSwt.WHITE);
		preview.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);
		preview.setFont(tde.gui.fontsSwt.roboto);
		preview.setLayoutData(new GridData(GridData.FILL_BOTH));
		preview.setAlignment(SWT.CENTER);
	}

	/**
	 * Files chosen outside the folder of the saved project: propose to copy them into it,
	 * or to leave them where they are (GUI thread; the copy is done by the loading thread)
	 * @return true to copy
	 */
	boolean askCopy(String... aPaths) {
		java.util.Vector<String> aOutside = ProjectFiles.outside(tde, aPaths);
		if(aOutside.isEmpty()) {
			return false;
		}
		AppMessageBox aMB = new AppMessageBox(shell, SWT.ICON_QUESTION|SWT.YES|SWT.NO);
		aMB.setText(tde.gui.lngs.get("MediaOpen.CopyTitle"));
		aMB.setMessage(tde.gui.lngs.get("MediaOpen.CopyAsk").replace("%DIR%", ProjectFiles.projectDir(tde))
				+"\n\n"+String.join("\n", aOutside));
		java.util.HashMap<Integer,String> aLabels = new java.util.HashMap<Integer,String>();
		aLabels.put(SWT.YES, tde.gui.lngs.get("MediaOpen.CopyYes"));
		aLabels.put(SWT.NO, tde.gui.lngs.get("MediaOpen.CopyNo"));
		aMB.setButtonLabels(aLabels);
		return aMB.open() == SWT.YES;
	}

	void showPreview() {
		if(tde.mediaList.mediaList.size() <= 0) {
			return;
		}
		Media aM = tde.mediaList.mediaList.lastElement();
		BufferedImage aBI = aM instanceof StereoImage ? ((StereoImage)aM).loadedLeft
				: aM.getFinalLeft(TDConfig.PROCESSING_MODE_WORK, 0);
		if(aBI != null) {
			preview.setImage(ImageUtils.imageToSwt(tde.gui.display,ImageUtils.toRes(aBI,300,false,false,true)));
		}
	}

	void savePath() {
		try {
			BufferedWriter aOut = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tde.tdeDir+File.separatorChar+"Path.conf"), "UTF-8"));
			aOut.write("OpenMediaPath="+currentMediaDir);
			aOut.flush();
			aOut.close();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}
	
	void loadPath() {
		try {
			BufferedReader aBR = new BufferedReader(
					new InputStreamReader(
							new FileInputStream(tde.tdeDir+File.separatorChar+"Path.conf"), "UTF8"));
			String aP = null;
			while((aP = aBR.readLine()) != null) {
				if(aP.startsWith("OpenMediaPath=")) {
					currentMediaDir = aP.substring("OpenMediaPath=".length());
				}
			}
			aBR.close();
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}
	
	static final String AUDIO_EXTS = "*.mp3;*.wav;*.wave;*.ogg;*.oga;*.opus;*.flac;*.aac;*.m4a;*.wma;*.aif;*.aiff;*.ac3;*.mka;";
	
	String fileChoose(String filterPath) {
		return fileChoose(filterPath, false);
	}
	
	String fileChoose(String filterPath,boolean aAudio) {
		AppFileDialog aFD = new AppFileDialog (shell, SWT.OPEN);
		String [] filterNames = new String [] {aAudio ? "Sound Files" : "Image Files", "All Files (*)"};
		String aExts = aAudio ? AUDIO_EXTS : "*.gif;*.png;*.xpm;*.jpg;*.jpeg;*.webp;*.heic;*.heif;*.avif;*.tiff;*.mpo;"
				+ "*.mp4;*.m4v;*.mpg;*.mpeg;*.avi;*.mov;*.mkv;*.webm;*.vob;*.ogv;*.wmv;*.ts;*.mts;*.m2ts;*.flv;*.dv;"
				+ "*.svg;*.ply;";
		String [] filterExtensions = new String [] {aExts+aExts.toUpperCase(), "*"};
//		String platform = SWT.getPlatform();
//		if (platform.equals("win32")) {
//			filterNames = new String [] {"Image Files", "All Files (*.*)"};
//			filterExtensions = new String [] {"*.gif;*.png;*.bmp;*.jpg;*.jpeg;*.tiff", "*.*"};
//			filterPath = "c:\\";
//		}
		aFD.setFilterNames (filterNames);
		aFD.setFilterExtensions (filterExtensions);
		aFD.setFilterPath (filterPath);
//		dialog.setFileName ("myfile");//
		String aPath = aFD.open ();
		System.out.println ("Path: " + aPath);
		if(aPath != null && aPath.matches(".*_3De_WorkCopy.*")) {
			AppMessageBox messageBox = new AppMessageBox(shell,SWT.ICON_INFORMATION|SWT.OK);
		    messageBox.setMessage(tde.gui.lngs.get("MediaOpen.WorkCopyChose"));
		    int rc = messageBox.open();
		    return null;
		}
		return aPath;
	}
}
