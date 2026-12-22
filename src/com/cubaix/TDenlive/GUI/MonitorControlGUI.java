package com.cubaix.TDenlive.GUI;


import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CLabel;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.events.MouseListener;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.events.SelectionListener;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;

public class MonitorControlGUI extends CompositePanel {
	Composite toolBar = null;
	Combo processingRatio = null;
	public boolean isRatio1mSelected = false;
	Combo processingRes = null;
	Combo processingHdr = null;
	Combo fastMode = null;
	//Images per second of the monitor (TDConfig.monitorFps): 15, the output rate, the rate of the original videos
	Combo monitorFps = null;
	CLabel edgesView = null;
	boolean edgesViewOn = false;
	CLabel glasses = null;
	CLabel grid = null;
	CLabel status = null;
	int wobble = 0;

	public MonitorControlGUI(TDenlive aTDe, Composite aParent) {
		super(aTDe, aParent);
		createContents();
	}
	
	void createContents() {
		toolBar = new Composite(container, SWT.NULL);
		GridData aTB = new GridData(GridData.FILL_HORIZONTAL);
		aTB.heightHint = tde.gui.h(25);
		toolBar.setLayoutData(aTB);
		tde.gui.applyColorFont(toolBar);
		GridLayout aGL = new GridLayout(13, false);
		tde.gui.applyNoMargin(aGL);
		toolBar.setLayout(aGL);
		
		processingRatio = new Combo(toolBar, SWT.DROP_DOWN);//|SWT.READ_ONLY);
		GridData aResGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aResGD.widthHint = 80;
		aResGD.heightHint = tde.gui.h(20);
		processingRatio.setLayoutData(aResGD);
		tde.gui.applyColorFont(processingRatio);
		tde.gui.tip(processingRatio, "Ratio");
		processingRatio.setItems(TDConfig.RATIONAMES);
		processingRatio.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				if(processingRatio.getSelectionIndex() == 0) {
					tde.updateFirstMediaRatio();
					tde.config.outRatio = tde.config.origRatio;
					isRatio1mSelected = true;
				}
				else {
					tde.config.outRatio = TDConfig.RATIOVALUES[processingRatio.getSelectionIndex()];
					isRatio1mSelected = false;
				}
				tde.config.outRatioName = TDConfig.RATIOSHORTNAMES[processingRatio.getSelectionIndex()];
				processingRatio.setText(TDConfig.RATIOSHORTNAMES[processingRatio.getSelectionIndex()]);//Doesn't work if READ_ONLY !
				tde.gui.monitorGUI.redraw();
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				if(processingRatio.getSelectionIndex() == 0) {
					tde.updateFirstMediaRatio();
					tde.config.outRatio = tde.config.origRatio;
					isRatio1mSelected = true;
				}
				else {
					tde.config.outRatio = TDConfig.RATIOVALUES[processingRatio.getSelectionIndex()];
					isRatio1mSelected = false;
				}
				tde.config.outRatioName = TDConfig.RATIOSHORTNAMES[processingRatio.getSelectionIndex()];
				processingRatio.setText(TDConfig.RATIOSHORTNAMES[processingRatio.getSelectionIndex()]);//Doesn't work if READ_ONLY !
				tde.gui.monitorGUI.redraw();
			}
		});

		processingRes = new Combo(toolBar, SWT.DROP_DOWN);//|SWT.READ_ONLY);
		aResGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aResGD.widthHint = 80;
		aResGD.heightHint = tde.gui.h(20);
		processingRes.setLayoutData(aResGD);
		tde.gui.applyColorFont(processingRes);
		tde.gui.tip(processingRes, "WorkRes");
		processingRes.setItems(TDConfig.RESNAMES);
		aResGD.widthHint = tde.gui.comboW(processingRes, 80);
		processingRes.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				tde.config.processingResNames[TDConfig.PROCESSING_MODE_WORK] = TDConfig.RESSHORTNAMES[processingRes.getSelectionIndex()];
				int aOld = tde.config.processingResValues[TDConfig.PROCESSING_MODE_WORK];
				tde.config.processingResValues[TDConfig.PROCESSING_MODE_WORK] = TDConfig.RESVALUES[processingRes.getSelectionIndex()];
				processingRes.setText(TDConfig.RESSHORTNAMES[processingRes.getSelectionIndex()]);//Doesn't work if READ_ONLY !
				if(aOld != tde.config.processingResValues[TDConfig.PROCESSING_MODE_WORK]) {
					//Work copies of the videos at the new size
					com.cubaix.TDenlive.ffmpeg.VideoReader.workResChanged();
				}
				tde.gui.monitorGUI.redraw();
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				tde.config.processingResNames[TDConfig.PROCESSING_MODE_WORK] = TDConfig.RESSHORTNAMES[processingRes.getSelectionIndex()];
				int aOld = tde.config.processingResValues[TDConfig.PROCESSING_MODE_WORK];
				tde.config.processingResValues[TDConfig.PROCESSING_MODE_WORK] = TDConfig.RESVALUES[processingRes.getSelectionIndex()];
				processingRes.setText(TDConfig.RESSHORTNAMES[processingRes.getSelectionIndex()]);//Doesn't work if READ_ONLY !
				if(aOld != tde.config.processingResValues[TDConfig.PROCESSING_MODE_WORK]) {
					//Work copies of the videos at the new size
					com.cubaix.TDenlive.ffmpeg.VideoReader.workResChanged();
				}
				tde.gui.monitorGUI.redraw();
			}
		});
		
		processingHdr = new Combo(toolBar, SWT.DROP_DOWN);//|SWT.READ_ONLY);
		GridData aHdrGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aHdrGD.widthHint = 80;
		aHdrGD.heightHint = tde.gui.h(20);
		processingHdr.setLayoutData(aHdrGD);
		tde.gui.applyColorFont(processingHdr);
		tde.gui.tip(processingHdr, "WorkHdr");
		processingHdr.setItems(TDConfig.HDRLIST);
		processingHdr.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				tde.config.processingHdr[0] = processingHdr.getSelectionIndex() == 1;
				tde.gui.monitorGUI.redraw();
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				tde.config.processingHdr[0] = processingHdr.getSelectionIndex() == 1;
				tde.gui.monitorGUI.redraw();
			}
		});
		
		fastMode = new Combo(toolBar, SWT.DROP_DOWN);//|SWT.READ_ONLY);
		GridData aFastGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aFastGD.widthHint = 80;
		aFastGD.heightHint = tde.gui.h(20);
		fastMode.setLayoutData(aFastGD);
		tde.gui.applyColorFont(fastMode);
		tde.gui.tip(fastMode, "FastMode");
		fastMode.setItems(new String[] {
				tde.gui.lngs.get("Monitor.Fast")
				,tde.gui.lngs.get("Monitor.Quality")
		});
		fastMode.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				tde.config.fastMode = fastMode.getSelectionIndex() == 0;
				tde.gui.monitorGUI.redraw();
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				tde.config.fastMode = fastMode.getSelectionIndex() == 0;
				tde.gui.monitorGUI.redraw();
			}
		});
		fastMode.select(tde.config.fastMode?0:1);

		monitorFps = new Combo(toolBar, SWT.DROP_DOWN|SWT.READ_ONLY);
		GridData aFpsGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aFpsGD.heightHint = tde.gui.h(20);
		monitorFps.setLayoutData(aFpsGD);
		tde.gui.applyColorFont(monitorFps);
		tde.gui.tip(monitorFps, "MonitorFps");
		monitorFps.setItems(fpsItems());
		aFpsGD.widthHint = tde.gui.comboW(monitorFps, 80);
		monitorFps.select(Math.max(0, Math.min(2, tde.config.monitorFps)));
		monitorFps.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				setMonitorFps(monitorFps.getSelectionIndex());
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				setMonitorFps(monitorFps.getSelectionIndex());
			}
		});
		
		glasses = new CLabel(toolBar,SWT.NONE);
		glasses.setImage(tde.gui.imgsSwt.getIcon("glassesMulti.png"));
		glasses.setAlignment(SWT.CENTER);
		GridData aGlassesGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aGlassesGD.widthHint = 32;
		aGlassesGD.heightHint = tde.gui.h(25);
		glasses.setLayoutData(aGlassesGD);
		tde.gui.applyColorFont(glasses);
		tde.gui.tip(glasses, "Glasses");
		glasses.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
			}
			@Override
			public void mouseDown(MouseEvent arg0) {
			}
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});
		final Menu glassesValues = new Menu(tde.gui.shell, SWT.POP_UP);
		String[][] aMixers = new String[][] {
				new String[] {"AnaMixerRC",tde.gui.lngs.get("Glasses.AnaMixerRC")}
				,new String[] {"AnaMixerRC_Dubois",tde.gui.lngs.get("Glasses.AnaMixerRC_Dubois")}
				,new String[] {"AnaMixerRC_ZhangAllister",tde.gui.lngs.get("Glasses.AnaMixerRC_ZhangAllister")}
				,new String[] {"AnaMixerYB",tde.gui.lngs.get("Glasses.AnaMixerYB")}
				,new String[] {"AnaMixerGM",tde.gui.lngs.get("Glasses.AnaMixerGM")}
				,new String[] {"",""}
				,new String[] {"SbsMixerP",tde.gui.lngs.get("Glasses.SbsMixerP")}
				,new String[] {"SbsMixerX",tde.gui.lngs.get("Glasses.SbsMixerX")}
				,new String[] {"",""}
				,new String[] {"InterlacedH1",tde.gui.lngs.get("Glasses.InterlacedH1")}
				,new String[] {"InterlacedH2",tde.gui.lngs.get("Glasses.InterlacedH2")}
				,new String[] {"InterlacedV1",tde.gui.lngs.get("Glasses.InterlacedV1")}
				,new String[] {"InterlacedV2",tde.gui.lngs.get("Glasses.InterlacedV2")}
				,new String[] {"",""}
				,new String[] {"Left",tde.gui.lngs.get("Glasses.Left")}
				,new String[] {"Right",tde.gui.lngs.get("Glasses.Right")}
				,new String[] {"Wobble",tde.gui.lngs.get("Glasses.Wobble")}
				};
		for(String[] m : aMixers){
			if(m[0].isEmpty()) {
				final MenuItem itemGrid = new MenuItem(glassesValues, SWT.SEPARATOR);
				continue;
			}
			final MenuItem itemGrid = new MenuItem(glassesValues, SWT.PUSH);
			itemGrid.setText(m[1]);
			itemGrid.setData(m[0]);
			tde.gui.tip(itemGrid, "Glasses_"+m[0]);
			itemGrid.addListener(SWT.Selection, new Listener() {
				public void handleEvent(Event event) {
					if("Wobble".equals((String)itemGrid.getData())) {
						wobble = 1;
						Thread aTh = new Thread(new Runnable() {
							@Override
							public void run() {
								while(wobble > 0) {
									tde.gui.display.syncExec(new Runnable() {
										@Override
										public void run() {
											if((wobble%2) == 0) {
												glasses.setBackground(tde.gui.colorsSwt.RED);
												tde.gui.monitorGUI.setProcessor("Left");
											}
											else {
												glasses.setBackground(tde.gui.colorsSwt.CYAN);
												tde.gui.monitorGUI.setProcessor("Right");
											}
											tde.gui.monitorGUI.redraw();
										}
									});
									try {
										Thread.sleep(1000);
									}
									catch (Throwable t) {}
									wobble++;
								}
							}
						});
						aTh.start();
					}
					else {
						if(wobble > 0) {
							wobble = -10;
							try {
								Thread.sleep(1000);
							}
							catch (Throwable t) {}
							glasses.setBackground(tde.gui.colorsSwt.WHITE);
						}
						if("Left".equals((String)itemGrid.getData())) {
							glasses.setBackground(tde.gui.colorsSwt.RED);
						}
						else if("Right".equals((String)itemGrid.getData())) {
							glasses.setBackground(tde.gui.colorsSwt.CYAN);
						}
						tde.gui.monitorGUI.setProcessor((String)itemGrid.getData());
						tde.gui.monitorGUI.redraw();
					}
				}
			});
		}
		glasses.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
			}
			@Override
			public void mouseDown(MouseEvent arg0) {
				Rectangle rect = glasses.getBounds();
				Point pt = new Point(rect.x, rect.y + rect.height);
				pt = toolBar.toDisplay(pt);
				glassesValues.setLocation(pt.x, pt.y);
				glassesValues.setVisible(true);
			}
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});

		grid = new CLabel(toolBar,SWT.NONE);
		grid.setImage(tde.gui.imgsSwt.getIcon("grid.png"));
		grid.setAlignment(SWT.CENTER);
		GridData aGridGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aGridGD.widthHint = 32;
		aGridGD.heightHint = tde.gui.h(25);
		grid.setLayoutData(aGridGD);
		tde.gui.applyColorFont(grid);
		tde.gui.tip(grid, "Grid");
		grid.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
			}
			@Override
			public void mouseDown(MouseEvent arg0) {
			}
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});
		final Menu gridValues = new Menu(tde.gui.shell, SWT.POP_UP);
		for(String g : new String[] {"0","1","2","3","4","5","10","15","20","30"}){
			final MenuItem itemGrid = new MenuItem(gridValues, SWT.PUSH);
			itemGrid.setText(g);
			itemGrid.setToolTipText("0".equals(g) ? tde.gui.lngs.get("Tip.GridNone")
					: tde.gui.lngs.get("Tip.GridLines").replace("%n", g));
			itemGrid.addListener(SWT.Selection, new Listener() {
				public void handleEvent(Event event) {
					tde.gui.monitorGUI.grid = Integer.parseInt(itemGrid.getText());
					tde.gui.monitorGUI.redraw();
				}
			});
		}
		grid.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
			}
			@Override
			public void mouseDown(MouseEvent arg0) {
				Rectangle rect = grid.getBounds();
				Point pt = new Point(rect.x, rect.y + rect.height);
				pt = toolBar.toDisplay(pt);
				gridValues.setLocation(pt.x, pt.y);
				gridValues.setVisible(true);
			}
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});

		edgesView = new CLabel(toolBar,SWT.NONE);
		edgesView.setImage(tde.gui.imgsSwt.getIcon("edgesOff.png"));
		edgesView.setAlignment(SWT.CENTER);
		GridData aEdgesGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aEdgesGD.widthHint = 32;
		aEdgesGD.heightHint = tde.gui.h(25);
		edgesView.setLayoutData(aEdgesGD);
		tde.gui.applyColorFont(edgesView);
		tde.gui.tip(edgesView, "EdgesOff");
		edgesView.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
			}
			
			@Override
			public void mouseDown(MouseEvent arg0) {
				setEdgesViewOn(!edgesViewOn);
				tde.gui.monitorGUI.setEdgeDetector(edgesViewOn);
			}
			
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});

		Composite aSpace = new Composite(toolBar, SWT.SEPARATOR|SWT.FILL);
		tde.gui.applyColorFont(aSpace);
		GridData aSpaceGD = new GridData(GridData.FILL_HORIZONTAL);
		aSpaceGD.heightHint = tde.gui.h(25);
		aSpace.setLayoutData(aSpaceGD);
		
		//Snapshot of the view in the final quality, added to the media list
		Label aSnapshot = new Label(toolBar,SWT.NONE);
		aSnapshot.setImage(tde.gui.imgsSwt.getIcon("camera.png"));
		aSnapshot.setAlignment(SWT.CENTER);
		GridData aSnapshotGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aSnapshotGD.widthHint = 32;
		aSnapshotGD.heightHint = tde.gui.h(25);
		aSnapshot.setLayoutData(aSnapshotGD);
		tde.gui.applyColorFont(aSnapshot);
		tde.gui.tip(aSnapshot, "Snapshot");
		aSnapshot.addListener(SWT.MouseDown, e -> tde.gui.snapshotToLibrary());

		//Video of the selected time range in the final quality, added to the media list
		Label aRangeClip = new Label(toolBar,SWT.NONE);
		aRangeClip.setImage(tde.gui.imgsSwt.getIcon("videoCamera.png"));
		aRangeClip.setAlignment(SWT.CENTER);
		GridData aRangeClipGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aRangeClipGD.widthHint = 32;
		aRangeClipGD.heightHint = tde.gui.h(25);
		aRangeClip.setLayoutData(aRangeClipGD);
		tde.gui.applyColorFont(aRangeClip);
		tde.gui.tip(aRangeClip, "RangeClip");
		aRangeClip.addListener(SWT.MouseDown, e -> RangeClipGUI.start(tde));

		Label aFullScreen = new Label(toolBar,SWT.NONE);
		aFullScreen.setImage(tde.gui.imgsSwt.getIcon("screen.png"));
		aFullScreen.setAlignment(SWT.CENTER);
		GridData aFullScreenGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aFullScreenGD.widthHint = 32;
		aFullScreenGD.heightHint = tde.gui.h(25);
		aFullScreen.setLayoutData(aFullScreenGD);
		tde.gui.applyColorFont(aFullScreen);
		tde.gui.tip(aFullScreen, "FullScreen");
		aFullScreen.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
			}
			@Override
			public void mouseDown(MouseEvent arg0) {
				tde.gui.monitorGUI.setMedia(null);
				FullScreenGUI aFSG = new FullScreenGUI(tde);
			}
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});
		
		status = new CLabel(toolBar, SWT.NONE);
		status.setImage(tde.gui.imgsSwt.getIcon("tuneButton.gif"));
		status.setText("000.000 fps");
		status.setAlignment(SWT.CENTER);
		GridData aStatusGD = new GridData(GridData.HORIZONTAL_ALIGN_CENTER);
		aStatusGD.widthHint = 100;
		aStatusGD.heightHint = tde.gui.h(25);
		status.setLayoutData(aStatusGD);
		tde.gui.applyColorFont(status);
		tde.gui.tip(status, "Status");
		
		processingRatio.setText(tde.config.outRatioName);
		processingRes.setText(tde.config.processingResNames[0]);
		processingHdr.setText(tde.config.processingHdr[0]?TDConfig.HDRLIST[1]:TDConfig.HDRLIST[0]);
		
		toolBar.pack();
	}
	
	/** The items of the images per second of the monitor: 15, the output rate, the rate of the original videos */
	String[] fpsItems() {
		java.text.DecimalFormat aDF = new java.text.DecimalFormat("0.###", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT));
		return new String[] {
				tde.gui.lngs.get("Monitor.Fps15")
				,tde.gui.lngs.get("Monitor.FpsOutput").replace("%FPS%", aDF.format(tde.config.outFps))
				,tde.gui.lngs.get("Monitor.FpsOriginal")
		};
	}

	/**
	 * Images per second of the monitor (TDConfig.monitorFps): the work copies of the videos at that rate (made in the
	 * background when missing, VideoReader.workResChanged(); those of another rate kept), the images computed while
	 * playing at that rate (MonitorGUI.playFrameMS())
	 */
	public void setMonitorFps(int aMode) {
		if(aMode < 0 || aMode == tde.config.monitorFps) {
			return;
		}
		tde.config.monitorFps = aMode;
		if(monitorFps != null && !monitorFps.isDisposed() && monitorFps.getSelectionIndex() != aMode) {
			monitorFps.select(aMode);
		}
		com.cubaix.TDenlive.ffmpeg.VideoReader.workResChanged();
		tde.gui.monitorGUI.redraw();
	}

	/**
	 * HDR computation of the monitor on / off (work mode, as the HDR combo, and the mode of the monitor now)
	 */
	public void setMonitorHdr(boolean aOn) {
		tde.config.processingHdr[TDConfig.PROCESSING_MODE_WORK] = aOn;
		tde.config.processingHdr[tde.gui.monitorGUI.processingMode] = aOn;
		if(processingHdr != null && !processingHdr.isDisposed()) {
			processingHdr.setText(aOn?TDConfig.HDRLIST[1]:TDConfig.HDRLIST[0]);
		}
		tde.gui.monitorGUI.redraw();
	}

	/**
	 * State and icon of the edges view button (the monitor's edge detector is set apart)
	 */
	void setEdgesViewOn(boolean aOn) {
		edgesViewOn = aOn;
		if(edgesViewOn) {
			edgesView.setImage(tde.gui.imgsSwt.getIcon("edgesOn.png"));
			tde.gui.tip(edgesView, "EdgesOn");
		}
		else {
			edgesView.setImage(tde.gui.imgsSwt.getIcon("edgesOff.png"));
			tde.gui.tip(edgesView, "EdgesOff");
		}
	}

	public void setRatio(String aRatioName) {
		tde.gui.display.syncExec(new Runnable() {
			@Override
			public void run() {
				processingRatio.setText(tde.config.outRatioName);
			}
		});
	}
}
