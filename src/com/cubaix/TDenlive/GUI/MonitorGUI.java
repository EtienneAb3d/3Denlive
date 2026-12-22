package com.cubaix.TDenlive.GUI;

import java.awt.image.BufferedImage;
import java.text.NumberFormat;
import java.util.Vector;

import org.eclipse.swt.SWT;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.events.MouseListener;
import org.eclipse.swt.events.MouseMoveListener;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.events.SelectionListener;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.ScrollBar;

import com.cubaix.TDenlive.TDConfig;
import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.medias.TimeLineStack;
import com.cubaix.TDenlive.processors.AnaMixer;
import com.cubaix.TDenlive.processors.EdgeDetector;
import com.cubaix.TDenlive.processors.Mixer;
import com.cubaix.TDenlive.processors.Processor;
import com.cubaix.TDenlive.processors.SbsMixer;
import com.cubaix.TDenlive.processors.Shapes;
import com.cubaix.TDenlive.shapes.ShapesEditor;

public class MonitorGUI {
	static final boolean _TRACE_DRAW_TIME = false;
	static int countDraw = 0;
	
	public int processingMode = TDConfig.PROCESSING_MODE_WORK;
	
	TDenlive tde = null;
	Canvas canvas = null;
	ScrollBar hSC = null;
	ScrollBar vSC = null;
	
	Media media = null;
	
	Rectangle clientR = null;
	
	int grid = 0;
	EdgeDetector edgeDetector = null;
	
	Mixer mixer = null;
	//0: idle, 1: the computing thread runs (processI()); changed under procLock with redrawAsked / computeAsked
	int processing = 0;
	final Object procLock = new Object();
	//Shown image (UI thread only: set and disposed by showProcessed())
	com.cubaix.TDenlive.utils.SwtStrips processedI = null;
	//Shown image in HDR (UI thread only, see showHdr()): float image of the mixer, values above 1 kept
	BufferedImage processedHdr = null;
	//HDR display of the image (macOS EDR layer over the canvas, utils.HdrSurface), created at the first need
	com.cubaix.TDenlive.utils.HdrSurface hdrSurface = null;
	Canvas hdrCanvas = null;
	//The monitor computes floats for the HDR display (set by the UI thread before a computation)
	volatile boolean hdrDisplay = false;
	//Screen of the window able to show HDR (DisplayHdr, read at most every HDR_CHECK_MS)
	boolean hdrScreen = false;
	String hdrScreenDesc = null;
	long hdrCheckMS = 0;
	static final long HDR_CHECK_MS = 2000;
	//Composed image of the canvas (RGB floats), reused
	float[] hdrBuf = null;
	//redraw() while computing: the computing thread goes on with the next image
	boolean redrawAsked = false;
	//redraw() while idle: the next paint computes, even if merged with a paint only showing an image
	boolean computeAsked = false;
	//Next paint asked by showProcessed(): only shows the image
	boolean selfRepaint = false;
	Rectangle piBounds = null;

	//Rendering in progress (RendererGUI): the last pair produced, mixed in the mode of the monitor, shown instead of
	//its media; one mix at a time, the latest pair waiting wins
	volatile boolean rendering = false;
	Image renderedI = null;
	//Same in HDR (float, values above 1 kept), shown by the HDR surface (renderHdr)
	volatile BufferedImage renderedHdr = null;
	//The images of the rendering are shown in HDR: an HDR screen (UI thread, updateHdrDisplay())
	volatile boolean renderHdr = false;
	BufferedImage[] renderPending = null;
	boolean renderMixing = false;

	boolean isMouseDown = false;
	boolean isDrag = false;
	Point clickedMousePos = null;
	double clickedMixerX = 0;
	double clickedMixerY = 0;
	Point lastMousePos = null;

	//Shapes of the selected clip edited on the image: editor being dragged, views of the frame
	ShapesEditor shapesDragged = null;
	Vector<ShapesEditor.View> shapesViews = null;
	ShapesEditor.Listener shapesListener = new ShapesEditor.Listener() {
		@Override
		public void shapesChanged() {
			redraw();
		}
		@Override
		public void selectionChanged() {
			redraw();
		}
	};

	Vector<MonitorListener> monitorListeners = new Vector<MonitorListener>();
	Vector<MonitorListener> monitorListenersToRemove = new Vector<MonitorListener>();
	
	public MonitorGUI(TDenlive aTDe,Composite aParent) {
		tde = aTDe;
		mixer = new AnaMixer(tde,null,0);
		createContents(aParent);
	}

	//The main window has the wait cursor because SDXL computes (SmartFill.onComputing)
	static boolean waitCursorSet = false;

	void createContents(Composite aParent) {
		canvas = new Canvas (aParent,
//				SWT.BORDER |
				SWT.NO_BACKGROUND
				//Buffered by SWT / the system (draw() paints on the GC of the event: no image of the canvas size,
				//which GC.drawImage() would read back pixel by pixel)
				| SWT.DOUBLE_BUFFERED
				| SWT.FILL
				| SWT.V_SCROLL 
				| SWT.H_SCROLL
				);
		canvas.setLayoutData(new GridData(GridData.FILL_BOTH));
		//Hourglass while SDXL fills the holes of a 3D scene (the image of the monitor is computed meanwhile)
		com.cubaix.TDenlive.model3d.SmartFill.onComputing = () -> tde.gui.display.asyncExec(() -> {
			//The cursor of the main window too, back to normal at the end
			if(tde.gui.shell != null && !tde.gui.shell.isDisposed()) {
				boolean aOn = com.cubaix.TDenlive.model3d.SmartFill.isComputing();
				if(aOn != waitCursorSet) {
					waitCursorSet = aOn;
					tde.gui.shell.setCursor(aOn ? tde.gui.waitCursor : null);
				}
			}
			if(!canvas.isDisposed()) {
				redrawCanvas();
			}
		});

		vSC = canvas.getVerticalBar();
		vSC.setValues(1000,0,3000,1000,10,100);
		vSC.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				mixer.setY((vSC.getSelection()-1000)/1000.0);
				redraw();
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				mixer.setY((vSC.getSelection()-1000)/1000.0);
				redraw();
			}
		});
		hSC = canvas.getHorizontalBar();
		hSC.setValues(1000,0,3000,1000,10,100);
		hSC.addSelectionListener(new SelectionListener() {
			@Override
			public void widgetSelected(SelectionEvent arg0) {
				mixer.setX((hSC.getSelection()-1000)/1000.0);
				redraw();
			}
			@Override
			public void widgetDefaultSelected(SelectionEvent arg0) {
				mixer.setX((hSC.getSelection()-1000)/1000.0);
				redraw();
			}
		});
		
		canvas.addListener(SWT.MouseWheel, new Listener() {
			@Override
			public void handleEvent(Event e) {
				mixer.setZoom(e.count > 0 ? mixer.getZoom()*(1.0+e.count/10.0):mixer.getZoom()/(1.0-e.count/10.0));
				redraw();
				e.doit = false;
			}
		});
		
		canvas.addMouseListener(new MouseListener() {
			@Override
			public void mouseUp(MouseEvent arg0) {
				isMouseDown = false;
				if(shapesDragged != null) {
					ShapesEditor aE = shapesDragged;
					shapesDragged = null;
					aE.mouseUp(arg0.x, arg0.y);
				}
				//Refresh in case of a move
				if(isDrag) {
				}
				isDrag = false;
				clickedMousePos = lastMousePos = null;
			}
			@Override
			public void mouseDown(MouseEvent e) {
				if(isMouseDown) {
					//Multi events !?
					return;
				}
				isMouseDown = true;
				clickedMousePos = lastMousePos = new Point(e.x,e.y);
				clickedMixerX = mixer.getX();
				clickedMixerY = mixer.getY();
				
				for(MonitorListener aML : monitorListenersToRemove) {
					monitorListeners.remove(aML);
				}
				monitorListenersToRemove.clear();
				for(MonitorListener aML : monitorListeners) {
					int aRGB = processedI.getPixel(e.x-piBounds.x, e.y-piBounds.y);
					aML.click((e.x-piBounds.x)/(double)piBounds.width,(e.y-piBounds.y)/(double)piBounds.height,aRGB);
				}
				for(MonitorListener aML : monitorListenersToRemove) {
					monitorListeners.remove(aML);
				}
				monitorListenersToRemove.clear();
				
				//Shapes of the selected clip: edited on the image (else the image is moved)
				Shapes aSh = getEditedShapes();
				if(aSh != null && shapesViews != null && e.button == 1) {
					canvas.setFocus();
					ShapesEditor aE = aSh.getEditor();
					aE.addListener(shapesListener);
					aE.setViews(shapesViews);
					if(aE.mouseDown(e.x, e.y)) {
						shapesDragged = aE;
						//Edited on the image: that processor has the focus
						if(aSh.targetMedia instanceof Clip && ((Clip)aSh.targetMedia).getFocused() != aSh && tde.gui.processorGUI != null) {
							tde.gui.processorGUI.focus(aSh);
						}
					}
				}
			}
			@Override
			public void mouseDoubleClick(MouseEvent arg0) {
			}
		});
		
		canvas.addMouseMoveListener(new MouseMoveListener() {
			@Override
			public void mouseMove(MouseEvent e) {
				if(shapesDragged != null) {
					shapesDragged.mouseMove(e.x, e.y);
					return;
				}
				if(!isMouseDown) {
					//Cursor over the shapes of the selected clip
					Shapes aSh = getEditedShapes();
					int aC = -1;
					if(aSh != null && shapesViews != null) {
						aSh.getEditor().setViews(shapesViews);
						aC = aSh.getEditor().getCursorAt(e.x, e.y);
					}
					canvas.setCursor(aC < 0 ? null : tde.gui.display.getSystemCursor(aC));
				}
				if(isMouseDown) {
					isDrag = true;
					double aDx = -(e.x - clickedMousePos.x)/(mixer.getZoom()*mixer.getLastSizedW());
					double aDy = -(e.y - clickedMousePos.y)/(mixer.getZoom()*mixer.getLastSizedH());
					mixer.setX(clickedMixerX+aDx);
					mixer.setY(clickedMixerY+aDy);
					lastMousePos = new Point(e.x,e.y);
					redraw();
				}
			}
		});
		
		canvas.addListener (SWT.Paint, e -> {
			draw(e.gc);
		});
		
		canvas.addListener(SWT.KeyDown, e -> {
			Shapes aSh = getEditedShapes();
			if(aSh == null) {
				return;
			}
			if(e.keyCode == SWT.DEL || e.keyCode == SWT.BS) {
				aSh.getEditor().addListener(shapesListener);
				aSh.getEditor().deleteSelected();
			}
			else if(e.keyCode == SWT.ESC) {
				aSh.getEditor().setTool(-1);
				aSh.getEditor().select(-1);
			}
		});
	}
	
	/**
	 * Shapes processor of the selected clip when it can be edited on the image
	 * (main monitor, work mode, montage, current time in the clip), else null
	 */
	public Shapes getEditedShapes() {
		if(tde.gui == null || tde.gui.monitorGUI != this || media != tde.timeLineStack
				|| processingMode != TDConfig.PROCESSING_MODE_WORK || tde.selected.clips.size() <= 0) {
			return null;
		}
		Clip aClip = tde.selected.clips.lastElement();
		long aTime = tde.timeLineStack.getTimePosMS();
		if(aTime < aClip.getStartTimeMS() || aTime >= aClip.getStartTimeMS()+aClip.getDurationMS()) {
			return null;
		}
		//The one having the focus when there are several (subtitles...)
		return aClip.getEditedShapes();
	}
	
	/**
	 * Frames of the montage on the screen (one per view of the mixer): {x, y, width, height, eye}
	 */
	Vector<ShapesEditor.View> computeShapesViews(Shapes aSh,Rectangle aPI) {
		Vector<ShapesEditor.View> aVs = new Vector<ShapesEditor.View>();
		long aTime = tde.timeLineStack.getTimePosMS();
		int aN = Math.max(1, mixer.getNbViews());
		double aZ = mixer.getZoom();
		double aSW = aPI.width/(double)aN;
		double aFW = aZ*aSW;
		double aFH = aZ*aPI.height;
		for(int v = 0;v < aN;v++) {
			double aFX = aPI.x+v*aSW-(mixer.getX()+0.5*(1.0-1.0/aZ))*aFW;
			double aFY = aPI.y-(mixer.getY()+0.5*(1.0-1.0/aZ))*aFH;
			int aEye = mixer.getViewEye(v);
			//Both eyes on the same image (anaglyph...): a view per eye, the handles of a shape
			//shifted in depth are doubled
			int[] aEyes = aEye == 0 ? new int[] {-1,1} : new int[] {aEye};
			for(int aE : aEyes) {
				ShapesEditor.View aV = new ShapesEditor.View(aFX, aFY, aFW, aFH, aE);
				aV.group = v;
				//Where the processors after the shapes put them
				aV.setChain(aSh.getChainTransform(aE, aTime));
				aVs.add(aV);
			}
		}
		return aVs;
	}
	
	/**
	 * Hidden shapes, selection and handles of the shapes of the selected clip
	 */
	void drawShapesOverlay(GC aGC,Rectangle aPI) {
		Shapes aSh = getEditedShapes();
		if(aSh == null) {
			shapesViews = null;
			return;
		}
		ShapesEditor aE = aSh.getEditor();
		aE.addListener(shapesListener);
		shapesViews = computeShapesViews(aSh, aPI);
		aE.setViews(shapesViews);
		aE.drawOverlay(aGC, aPI, Math.max(1, mixer.getNbViews()), canvas.getClientArea().height);
	}
	
	public void addMonitorListener(MonitorListener aML) {
		monitorListeners.add(aML);
	}

	public void removeMonitorListener(MonitorListener aML) {
		monitorListenersToRemove.add(aML);
	}

	public void zoomIn() {
		mixer.setZoom(mixer.getZoom()*1.2);
		redraw();
	}
	
	public void zoomOut() {
		mixer.setZoom(mixer.getZoom()/1.2);
		redraw();
	}
	
	public void zoomFit() {
		mixer.setZoom(1.0);
		mixer.setX(0.0);
		mixer.setY(0.0);
		vSC.setSelection(1000);
		hSC.setSelection(1000);
		redraw();
	}
	
	public void clean() {
		media = null;
		redrawCanvas();
	}
	
	public Media getMedia() {
		return media;
	}

	public void setMedia(Media aMedia) {
		media = aMedia;
		askCompute();
		redrawRuler();
	}

	/**
	 * Time ruler of the main monitor (the shown media or its time may have changed)
	 */
	public boolean isRendering() {
		return rendering;
	}

	//Who shows its images (null: a rendering; else a computation that shows its images under construction:
	//inpainting precomputation, depth map), so that it ends only its own display
	volatile Object renderOwner = null;

	/**
	 * Start (true) or end (false) the display of the images of a rendering
	 */
	public void setRendering(boolean aOn) {
		setRendering(aOn, null);
	}

	/**
	 * Same for the images under construction of a computation (aOwner), GUI thread
	 */
	public void setRendering(boolean aOn,Object aOwner) {
		synchronized(this) {
			rendering = aOn;
			renderOwner = aOn ? aOwner : null;
			renderPending = null;
		}
		if(!aOn) {
			renderedHdr = null;
			Image aOld = renderedI;
			renderedI = null;
			if(aOld != null && !aOld.isDisposed()) {
				aOld.dispose();
			}
		}
		if(!canvas.isDisposed()) {
			//Its end: the image of the montage again, computed (the rendering / computation may have changed it)
			if(aOn) {
				redrawCanvas();
			}
			else {
				askCompute();
			}
		}
	}

	/**
	 * End of the display of the images of aOwner, if they are still the ones shown (GUI thread)
	 */
	public void releaseRendering(Object aOwner) {
		if(aOwner != null && rendering && renderOwner == aOwner) {
			setRendering(false, null);
			redraw();
		}
	}

	/**
	 * A rendering shows its images (not the images under construction of a computation)
	 */
	public boolean isRenderingOutput() {
		return rendering && renderOwner == null;
	}

	/**
	 * The monitor shows the images of aOwner
	 */
	public boolean isShownBy(Object aOwner) {
		return rendering && aOwner != null && renderOwner == aOwner;
	}

	/**
	 * Images under construction of aOwner (any thread): shown unless a rendering shows its own
	 */
	public void showBuilding(Object aOwner,BufferedImage aL,BufferedImage aR) {
		if(renderOwner == aOwner && rendering) {
			showRendered(aL, aR);
		}
	}

	/**
	 * A pair just produced by the rendering (any thread): mixed in a thread of its own at the size of the monitor,
	 * then shown; a pair coming while the previous one is mixed replaces the one waiting (the rendering never waits)
	 */
	public void showRendered(BufferedImage aL,BufferedImage aR) {
		if(aL == null || aR == null) {
			return;
		}
		synchronized(this) {
			if(!rendering) {
				return;
			}
			renderPending = new BufferedImage[] {aL, aR};
			if(renderMixing) {
				return;
			}
			renderMixing = true;
		}
		Thread aTh = new Thread(() -> {
			while(true) {
				BufferedImage[] aPair;
				Rectangle aR0;
				synchronized(MonitorGUI.this) {
					aPair = renderPending;
					renderPending = null;
					aR0 = clientR;
					if(aPair == null || !rendering) {
						renderMixing = false;
						return;
					}
				}
				if(aR0 == null || aR0.width <= 0 || aR0.height <= 0) {
					continue;
				}
				try {
					if(renderHdr && mixer.canMixHdr() && com.cubaix.TDenlive.utils.FloatDraw.isFloat(aPair[0])) {
						//HDR rendering on an HDR screen: shown with its values above the SDR white
						BufferedImage aHI = mixer.mix2Hdr(aPair[0], aPair[1], TDConfig.PROCESSING_MODE_FULLSCREEN, aR0);
						if(aHI == null) {
							continue;
						}
						tde.gui.display.asyncExec(() -> {
							if(!rendering || canvas.isDisposed()) {
								return;
							}
							renderedHdr = aHI;
							redrawCanvas();
						});
						continue;
					}
					Image aI = mixer.mix2Swt(ldr(aPair[0]), ldr(aPair[1]), TDConfig.PROCESSING_MODE_FULLSCREEN, aR0);
					tde.gui.display.asyncExec(() -> {
						if(!rendering || canvas.isDisposed()) {
							aI.dispose();
							return;
						}
						renderedHdr = null;
						Image aOld = renderedI;
						renderedI = aI;
						if(aOld != null && !aOld.isDisposed()) {
							aOld.dispose();
						}
						redrawCanvas();
					});
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
				}
			}
		}, "Monitor of the rendering");
		aTh.setDaemon(true);
		aTh.start();
	}

	/**
	 * An 8 bits image (the mixers don't take the HDR images of the rendering)
	 */
	static BufferedImage ldr(BufferedImage aBI) {
		int aT = aBI.getType();
		if(aT == BufferedImage.TYPE_INT_ARGB || aT == BufferedImage.TYPE_INT_RGB) {
			return aBI;
		}
		BufferedImage aO = com.cubaix.TDenlive.utils.ImageUtils.createImage(aBI.getWidth(), aBI.getHeight());
		java.awt.Graphics2D aG = aO.createGraphics();
		//Clamped first: Java2D wraps the values above 1 of a float image
		aG.drawImage(com.cubaix.TDenlive.utils.FloatDraw.clamped(aBI), 0, 0, null);
		aG.dispose();
		return aO;
	}

	void redrawRuler() {
		if(tde.gui != null && tde.gui.monitorGUI == this && tde.gui.monitorRulerGUI != null) {
			tde.gui.monitorRulerGUI.redraw();
		}
	}
	
	public void setEdgeDetector(boolean aActive) {
		if(aActive) {
			edgeDetector = new EdgeDetector(tde,null);
		}
		else {
			edgeDetector = null;
		}
		askCompute();
	}

	public void setProcessor(String aProcName) {
		if("AnaMixerRC".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,0);
		}
		if("AnaMixerRC_Dubois".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,3);
		}
		if("AnaMixerRC_ZhangAllister".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,4);
		}
		if("AnaMixerYB".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,1);
		}
		if("AnaMixerGM".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,2);
		}
		if("SbsMixerX".equals(aProcName)) {
			mixer = new SbsMixer(tde,null,1);
		}
		if("SbsMixerP".equals(aProcName)) {
			mixer = new SbsMixer(tde,null,0);
		}
		if("InterlacedH1".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,5);
		}
		if("InterlacedH2".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,6);
		}
		if("InterlacedV1".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,7);
		}
		if("InterlacedV2".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,8);
		}
		if("Left".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,9);
		}
		if("Right".equals(aProcName)) {
			mixer = new AnaMixer(tde,null,10);
		}
	}
	
	/**
	 * Computing thread (processing = 1, set by the paint which started it): computes the image, gives it to the UI
	 * thread (showProcessed()) and goes on at once with the next one if a redraw was asked meanwhile (play), without
	 * waiting for the paints; one image computed at a time (the images of a frame are kept in the medias)
	 */
	void processI() {
		//Time of the last image computed while playing (the next ones never before: videos are read forward)
		long aLastPlayedT = Long.MIN_VALUE;
		while(true) {
			if(isPlaying()) {
				//At most PLAY_FPS images per second while playing: a light montage (shapes, 3D models, colors)
				//computed at 40 to 60 fps took the cores from the images and videos that need them
				long aWait = lastPlayImageMS+playFrameMS(tde)-System.currentTimeMillis();
				if(aWait > 0) {
					try {
						Thread.sleep(aWait);
					}
					catch(Throwable t) {}
				}
				lastPlayImageMS = System.currentTimeMillis();
			}
			long aStartMS = System.currentTimeMillis();
			boolean aAhead = false;
			Media aMedia = media;//Avoid a concurrent change
			try {
				synchronized (this) {
					if(aMedia == null || canvas.isDisposed() || tde.gui.display.isDisposed()) {
						break;
					}
					long aT = aMedia.getRequestedTimePosMS();
					if(isPlaying()) {
						//Shown about one image duration later (the fps measure): the image of that time, so that it
						//is on time with the clock of the play (the sound); the clock itself is never moved
						aT = Math.max(aLastPlayedT, Math.min(aT+Math.round(frameMS), Math.max(aT, playEndMS(aMedia, aT)-1)));
						aLastPlayedT = aT;
						aAhead = aT != aMedia.getRequestedTimePosMS();
						if(aMedia == tde.timeLineStack) {
							//The videos of the clips about to start prepared meanwhile (10 images at 15 fps ahead)
							com.cubaix.TDenlive.medias.ClipPrefetcher.ahead(tde.timeLineStack, processingMode, aT);
						}
					}
					else {
						com.cubaix.TDenlive.medias.ClipPrefetcher.reset();
					}
					aMedia.setTimePosMS(aT);
					StringBuilder aProf = new StringBuilder();
					com.cubaix.TDenlive.medias.Clip.PROFILE.set(aProf);
					try {
						aMedia.reBuild(processingMode, aT);
					}
					finally {
						com.cubaix.TDenlive.medias.Clip.PROFILE.remove();
					}
					rebuiltProfile = aProf.toString();
					rebuiltMS = System.currentTimeMillis()-aStartMS;
					if(edgeDetector != null) {
						edgeDetector.process2Awt(aMedia, processingMode, aT);
					}
					if(hdrDisplay && mixer.canMixHdr()) {
						//HDR display: the float views as they are (showHdr())
						BufferedImage aHI = mixer.mix2Hdr(aMedia.getFinalLeft(processingMode,aT), aMedia.getFinalRight(processingMode,aT), processingMode, clientR);
						long aDurationMS = System.currentTimeMillis()-aStartMS;
						frameMS = frameMS <= 0 ? aDurationMS : Math.min(MAX_AHEAD_MS, 0.7*frameMS+0.3*aDurationMS);
						traceSlow(aDurationMS, true);
						showProcessedHdr(aHI, aDurationMS);
					}
					else {
					//In bands converted on all the cores
					com.cubaix.TDenlive.utils.SwtStrips aI = mixer.process2SwtStrips(aMedia,processingMode,clientR,aT);
					long aDurationMS = System.currentTimeMillis()-aStartMS;
					//Duration of an image (shown as fps), smoothed: the time computed ahead while playing
					frameMS = frameMS <= 0 ? aDurationMS : Math.min(MAX_AHEAD_MS, 0.7*frameMS+0.3*aDurationMS);
					traceSlow(aDurationMS, false);
					showProcessed(aI, aDurationMS);
					}
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
			synchronized (procLock) {
				if(!redrawAsked) {
					if(aAhead && !isPlaying() && aMedia == media) {
						//Paused / stopped after an image computed ahead: the image of the time of the cursor
						continue;
					}
					processing = 0;//May process again
					return;
				}
				//Asked while computing: the next image now
				redrawAsked = false;
			}
		}
		synchronized (procLock) {
			processing = 0;
			redrawAsked = false;
		}
	}

	//Duration of the reBuild() of the image in progress (computing thread); slow images logged, one line per second at most
	volatile long rebuiltMS = 0;
	volatile String rebuiltProfile = "";
	long lastSlowLogMS = 0;
	static final long SLOW_IMAGE_MS = 300;

	/** A slow image of the monitor logged: its media rebuilt (decoding, processors) / mixed and converted for the display */
	void traceSlow(long aDurationMS,boolean aHdr) {
		long aNow = System.currentTimeMillis();
		if(aDurationMS < SLOW_IMAGE_MS || aNow-lastSlowLogMS < 1000) {
			return;
		}
		lastSlowLogMS = aNow;
		System.err.println("Monitor: image in "+aDurationMS+" ms (media rebuilt "+rebuiltMS+" ms, mixed "+(aDurationMS-rebuiltMS)+" ms"+(aHdr ? ", HDR" : "")+")"+rebuiltProfile);
	}

	//Smoothed duration of an image (ms), see processI(); bounded
	volatile double frameMS = 0;
	static final double MAX_AHEAD_MS = 500;
	//Images computed per second at most while playing (processI()), and rate of the play loops (PlayerControlGUI,
	//FullScreenGUI): the rate of the work copies of the videos (TDConfig.monitorPlayFps(): 15 by default, the output
	//rate, or 60 with the rate of each original), the rest of the machine left to their processing
	public static final int PLAY_FPS = 15;

	/** Duration of an image at the rate of the monitor while playing (PLAY_FPS by default, TDConfig.monitorFps) */
	public static long playFrameMS(TDenlive aTDe) {
		double aFps = aTDe == null || aTDe.config == null ? PLAY_FPS : aTDe.config.monitorPlayFps();
		return Math.max(1, Math.round(1000/Math.max(1, aFps)));
	}
	//Start of the last image computed while playing (computing thread)
	long lastPlayImageMS = 0;
	//Set by the full screen window showing this monitor (its own play)
	FullScreenGUI fullScreen = null;

	/**
	 * True while the montage or a media is played in this monitor
	 */
	boolean isPlaying() {
		if(fullScreen != null) {
			return fullScreen.playing;
		}
		return tde.gui.playerControlGUI != null && tde.gui.playerControlGUI.playing;
	}

	/**
	 * Time where a play from aT stops: the end of the media, or of the selected time range of the montage when
	 * played from before its end (as PlayerControlGUI.rangeEndFor())
	 */
	long playEndMS(Media aMedia,long aT) {
		long aEnd = aMedia.getMaxTimePosMS();
		if(aMedia == tde.timeLineStack) {
			TimeLineStack aTLS = tde.timeLineStack;
			if(aTLS.hasTimeRange() && aT < aTLS.rangeEndMS) {
				aEnd = Math.min(aEnd, aTLS.rangeEndMS);
			}
		}
		return aEnd;
	}

	/**
	 * Image just computed (computing thread): shown by the UI thread, which disposes the previous one (never while
	 * it is painted)
	 */
	void showProcessed(com.cubaix.TDenlive.utils.SwtStrips aI,long aDurationMS) {
		if(aI == null) {
			return;
		}
		try {
			tde.gui.display.asyncExec(() -> {
				if(canvas.isDisposed()) {
					aI.dispose();
					return;
				}
				com.cubaix.TDenlive.utils.SwtStrips aOld = processedI;
				processedI = aI;
				processedHdr = null;
				if(aOld != null && !aOld.isDisposed()) {
					aOld.dispose();
				}
				showFps(aDurationMS);
			});
		}
		catch(Throwable t) {
			//Display disposed meanwhile
			aI.dispose();
		}
	}

	/**
	 * Float image just computed for the HDR display (computing thread): shown by the UI thread (showHdr())
	 */
	void showProcessedHdr(BufferedImage aI,long aDurationMS) {
		if(aI == null) {
			return;
		}
		try {
			tde.gui.display.asyncExec(() -> {
				if(canvas.isDisposed()) {
					return;
				}
				com.cubaix.TDenlive.utils.SwtStrips aOld = processedI;
				processedI = null;
				processedHdr = aI;
				if(aOld != null && !aOld.isDisposed()) {
					aOld.dispose();
				}
				showFps(aDurationMS);
			});
		}
		catch(Throwable t) {
			//Display disposed meanwhile
		}
	}

	/**
	 * Duration of the image computed shown as fps, then a paint only showing it (UI thread)
	 */
	void showFps(long aDurationMS) {
		if(_TRACE_DRAW_TIME) {
			System.out.println("Draw: "+(countDraw++)+" "+aDurationMS+" ms");
		}
		NumberFormat aNF = NumberFormat.getInstance();
		aNF.setMaximumFractionDigits(3);
		aNF.setMinimumFractionDigits(3);
		aNF.setMaximumIntegerDigits(3);
		aNF.setMinimumIntegerDigits(3);
		//While playing: the images really shown per second (at most PLAY_FPS), not what the computation of one
		//would allow (a light montage computed in 20 ms showed 50 fps while 15 were shown)
		long aNow = System.currentTimeMillis();
		double aMS = aDurationMS;
		if(isPlaying()) {
			if(lastShownMS > 0 && aNow-lastShownMS < 1000) {
				long aPeriod = aNow-lastShownMS;
				shownPeriodMS = shownPeriodMS <= 0 ? aPeriod : 0.7*shownPeriodMS+0.3*aPeriod;
				aMS = Math.max(aMS, shownPeriodMS);
			}
			lastShownMS = aNow;
		}
		else {
			lastShownMS = 0;
			shownPeriodMS = 0;
		}
		tde.gui.monitorControlGUI.status.setText((aNF.format(1000.0/Math.max(1, aMS))+" fps"));
		tde.gui.monitorControlGUI.status.setImage(tde.gui.imgsSwt.getIcon("tuneButton.gif"));
		tde.gui.monitorControlGUI.status.layout(true);
		//Paint only showing it (no new computation for this paint)
		selfRepaint = true;
		redrawCanvas();
	}

	//Size of the client area of the last image computed (drawDbl()): another one computes again
	int computedW = -1, computedH = -1;

	/** The image computed again at the next paint (a change of the monitor itself), then the paint asked */
	void askCompute() {
		synchronized (procLock) {
			if(processing == 1) {
				redrawAsked = true;
			}
			else {
				computeAsked = true;
			}
		}
		redrawCanvas();
	}

	public void redraw() {
		if(canvas.isDisposed()) {
			//Window closed (a play thread may still ask)
			return;
		}
		redrawRuler();
		boolean aStart = false;
		synchronized (procLock) {
			if(processing == 1) {
				//Computed after the image in progress (by the same thread)
				redrawAsked = true;
				return;
			}
			if(isPlaying()) {
				//While playing, the computation is started without a paint: the paint would only show the
				//previous image again (one paint more per image); the image computed is painted by showProcessed()
				processing = 1;
				computeAsked = false;
				aStart = true;
			}
			else {
				computeAsked = true;
			}
		}
		if(aStart) {
			startProcessing();
			return;
		}
		redrawCanvas();
	}

	/** The computing thread started (processing set to 1 by the caller, under procLock) */
	void startProcessing() {
		Thread aTh = new Thread(this::processI, "Monitor computation");
		aTh.setDaemon(true);
		aTh.start();
	}

	//Images shown while playing (UI thread, showFps()): time of the last one, smoothed interval
	long lastShownMS = 0;
	double shownPeriodMS = 0;

	void draw(GC aGC) {
		Rectangle aClientR = canvas.getClientArea();
		//Zoom shown in percent under the monitor (wheel, buttons, change of mixer)
		if(tde.gui.playerControlGUI != null) {
			tde.gui.playerControlGUI.showZoom(mixer.getZoom());
		}
		if(drawDbl(aGC)) {
			//Shown in HDR: the messages are in its image
			return;
		}
		int aY = drawWorkCopies(aGC, aClientR);
		drawComputing(aGC, aClientR, aY);
	}

	/**
	 * Message over the top left corner while work copies of videos are made (VideoReader): the images shown come
	 * meanwhile from the original videos, reduced
	 */
	boolean workCopiesTimer = false;

	int drawWorkCopies(GC aGC,Rectangle aR) {
		int aN = com.cubaix.TDenlive.ffmpeg.VideoReader.workCopiesInProgress();
		if(aN <= 0) {
			return aR.y;
		}
		String aMsg = tde.gui.lngs.get("Monitor.WorkCopies").replace("%N%", ""+aN);
		//Its progress and the time left, redrawn every second meanwhile
		long[] aP = com.cubaix.TDenlive.ffmpeg.FfmpegTranscoder.workCopyProgress();
		if(aP != null) {
			String aLeft = "";
			if(aP[0] > 0 && aP[2] > 1000) {
				long aLeftS = aP[2]*(aP[1]-aP[0])/aP[0]/1000;
				aLeft = tde.gui.lngs.get("Monitor.WorkCopiesLeft").replace("%S%", (aLeftS >= 60 ? (aLeftS/60)+" min " : "")+(aLeftS%60)+" s");
			}
			aMsg += " "+(100*aP[0]/aP[1])+" %"+aLeft;
		}
		if(!workCopiesTimer) {
			workCopiesTimer = true;
			tde.gui.display.timerExec(1000, () -> {
				workCopiesTimer = false;
				if(canvas != null && !canvas.isDisposed() && com.cubaix.TDenlive.ffmpeg.VideoReader.workCopiesInProgress() > 0) {
					//The message only: the image is not computed again (drawDbl())
					redrawCanvas();
				}
			});
		}
		org.eclipse.swt.graphics.Point aE = aGC.textExtent(aMsg);
		int aPad = 6;
		aGC.setAlpha(170);
		aGC.setBackground(tde.gui.colorsSwt.BLACK);
		aGC.fillRoundRectangle(aR.x+8, aR.y+8, aE.x+2*aPad, aE.y+2*aPad, 8, 8);
		aGC.setAlpha(255);
		aGC.setForeground(tde.gui.colorsSwt.WHITE);
		aGC.drawText(aMsg, aR.x+8+aPad, aR.y+8+aPad, true);
		return aR.y+8+aE.y+2*aPad;
	}

	/**
	 * Hourglass and elapsed time over the top left corner (below aY) while SDXL fills the holes of a 3D scene
	 * (model3d.SmartFill); redrawn every second meanwhile
	 */
	void drawComputing(GC aGC,Rectangle aR,int aY) {
		if(!com.cubaix.TDenlive.model3d.SmartFill.isComputing()) {
			return;
		}
		long aS = Math.max(0, (System.currentTimeMillis()-com.cubaix.TDenlive.model3d.SmartFill.computingSinceMS())/1000);
		String aMsg = tde.gui.lngs.get("Monitor.Filling").replace("%S%", ""+aS)
				.replace("%MODEL%", tde.gui.lngs.get(com.cubaix.TDenlive.model3d.SmartFill.computingModel().key()));
		org.eclipse.swt.graphics.Image aIcon = tde.gui.imgsSwt.getIcon("wait.png");
		Rectangle aIB = aIcon != null ? aIcon.getBounds() : new Rectangle(0, 0, 0, 0);
		org.eclipse.swt.graphics.Point aE = aGC.textExtent(aMsg);
		int aPad = 6;
		int aH = Math.max(aE.y, aIB.height);
		int aX0 = aR.x+8, aY0 = aY+8;
		aGC.setAlpha(170);
		aGC.setBackground(tde.gui.colorsSwt.BLACK);
		aGC.fillRoundRectangle(aX0, aY0, aIB.width+(aIB.width > 0 ? aPad : 0)+aE.x+2*aPad, aH+2*aPad, 8, 8);
		aGC.setAlpha(255);
		if(aIcon != null) {
			aGC.drawImage(aIcon, aX0+aPad, aY0+aPad+(aH-aIB.height)/2);
		}
		aGC.setForeground(tde.gui.colorsSwt.WHITE);
		aGC.drawText(aMsg, aX0+aPad+aIB.width+(aIB.width > 0 ? aPad : 0), aY0+aPad+(aH-aE.y)/2, true);
		//One timer at a time (the HDR display draws the messages twice per paint)
		if(!computingTimer) {
			computingTimer = true;
			tde.gui.display.timerExec(1000, () -> {
				computingTimer = false;
				if(!canvas.isDisposed()) {
					redrawCanvas();
				}
			});
		}
	}
	boolean computingTimer = false;

	/**
	 * Draws the monitor; true if its image was shown in HDR (showHdr(): nothing drawn by SWT)
	 */
	boolean drawDbl(GC aGC) {
		long aStartMS = System.currentTimeMillis();
		updateHdrDisplay();
		tde.gui.monitorControlGUI.status.setImage(tde.gui.imgsSwt.getIcon("gearsBlack.gif"));
		tde.gui.monitorControlGUI.status.layout(true);
		clientR = canvas.getClientArea();
		aGC.setBackground(tde.gui.colorsSwt.BLACK);
		aGC.fillRectangle(clientR);
		if(rendering) {
			//Images of the rendering in progress
			tde.gui.monitorControlGUI.status.setImage(tde.gui.imgsSwt.getIcon("tuneButton.gif"));
			tde.gui.monitorControlGUI.status.layout(true);
			BufferedImage aRH = renderedHdr;
			if(aRH != null && renderHdr && showHdr(aRH, false)) {
				return true;
			}
			Image aRI = renderedI;
			hideHdr();
			if(aRI == null || aRI.isDisposed()) {
				drawGrid(aGC,clientR);
				return false;
			}
			Rectangle aB = aRI.getBounds();
			int aX = (clientR.width-aB.width)/2;
			int aY = (clientR.height-aB.height)/2;
			aGC.drawImage(aRI, aX, aY);
			piBounds = new Rectangle(aX, aY, aB.width, aB.height);
			drawGrid(aGC,piBounds);
			return false;
		}
		if(media == null) {
			hideHdr();
			tde.gui.monitorControlGUI.status.setImage(tde.gui.imgsSwt.getIcon("tuneButton.gif"));
			tde.gui.monitorControlGUI.status.layout(true);
			drawGrid(aGC,clientR);
			return false;
		}
		//Computed only when something changed: redraw() / askCompute() (time, media, processors, mixer...), no image yet,
		//another size of the monitor, the other display (SDR / HDR). Any other paint (expose, the messages of the work
		//copies / of a filling refreshed every second, a palette brought to the front) shows the last image again with
		//the messages of now: the whole image computed again every second, in HDR with ffmpeg making the copies, took
		//the machine (Windows crashed)
		selfRepaint = false;
		boolean aStart = false;
		synchronized (procLock) {
			boolean aResized = computedW != clientR.width || computedH != clientR.height;
			if(processing == 0 && ((processedI == null && processedHdr == null) || computeAsked || aResized
					//Switched between the SDR and the HDR displays: computed again for the other one
					|| (processedHdr != null) != (hdrDisplay && mixer.canMixHdr()))) {
				processing = 1;//Processing
				computeAsked = false;
				computedW = clientR.width;
				computedH = clientR.height;
				aStart = true;
			}
		}
		if(aStart) {
			startProcessing();
		}
		if(processedHdr != null && hdrDisplay && mixer.canMixHdr()) {
			if(!aStart && processing == 0) {
				tde.gui.monitorControlGUI.status.setImage(tde.gui.imgsSwt.getIcon("tuneButton.gif"));
				tde.gui.monitorControlGUI.status.layout(true);
			}
			if(showHdr(processedHdr, true)) {
				return true;
			}
		}
		hideHdr();
		if(processedI == null) {
			drawGrid(aGC,clientR);
			return false;
		}
		Rectangle aLeftR = processedI.getBounds();
		int aX = (int)((clientR.width - aLeftR.width)/2.0);
		int aY = (int)((clientR.height - aLeftR.height)/2.0);
		aGC.setBackground(tde.gui.colorsSwt.WHITE);//DARK_GRAY);
		aGC.fillRectangle(clientR);
		processedI.draw(aGC, aX, aY);
		aGC.setForeground(tde.gui.colorsSwt.WHITE);
		aGC.drawRectangle(aX, aY, aLeftR.width-1, aLeftR.height-1);
		piBounds = new Rectangle(aX, aY, aLeftR.width, aLeftR.height);
		drawShapesOverlay(aGC, piBounds);
		if(!aStart && processing == 0) {
			tde.gui.monitorControlGUI.status.setImage(tde.gui.imgsSwt.getIcon("tuneButton.gif"));
			tde.gui.monitorControlGUI.status.layout(true);
		}
		drawGrid(aGC,piBounds = new Rectangle(aX, aY, aLeftR.width, aLeftR.height));
		return false;
	}

	/**
	 * Whether the image is computed for the HDR display (UI thread, each paint): macOS or Windows (HDR on), the mode of the monitor
	 * computed in HDR, a screen able to show HDR (or -Dtde.hdrMonitor=on), a mixer showing the views as they are
	 * (side by side, one eye); the mode of the monitor then keeps its values above the SDR white
	 * (HdrCompression.sdrOutput())
	 */
	void updateHdrDisplay() {
		String aForce = System.getProperty("tde.hdrMonitor", "");
		//While rendering: its images in HDR (renderHdr) when they are float (HDR processing of the rendering)
		boolean aWanted = !"off".equals(aForce) && (rendering || tde.config.processingHdr[processingMode]);
		if(aWanted) {
			long aNow = System.currentTimeMillis();
			if(aNow-hdrCheckMS > HDR_CHECK_MS) {
				hdrCheckMS = aNow;
				com.cubaix.TDenlive.utils.DisplayHdr.Info aI = com.cubaix.TDenlive.utils.DisplayHdr.query(canvas.getShell());
				boolean aScreen = aI != null && aI.headroom() > 1.01;
				String aDesc = aI == null ? "unknown" : aI.name+", headroom "+aI.headroom()+(aI.current > 0 ? " (now "+aI.current+")" : "")
						+(aI.sdrWhiteNits > 0 ? ", SDR white "+aI.sdrWhiteNits+" nits" : "");
				if(!aDesc.equals(hdrScreenDesc)) {
					hdrScreenDesc = aDesc;
					System.err.println("Monitor: screen "+aDesc+(aScreen ? ": HDR" : ": SDR"));
				}
				hdrScreen = aScreen;
			}
			aWanted = hdrScreen || "on".equals(aForce);
		}
		if(aWanted && (hdrSurface == null || hdrCanvas != canvas)) {
			hdrCanvas = canvas;
			hdrSurface = com.cubaix.TDenlive.utils.HdrSurface.create(canvas);
		}
		aWanted = aWanted && hdrSurface != null && hdrSurface.isUsable();
		renderHdr = rendering && aWanted;
		aWanted = aWanted && !rendering;
		if(aWanted != hdrDisplay) {
			hdrDisplay = aWanted;
			System.err.println("Monitor: HDR display "+(aWanted ? "on" : "off"));
		}
		int aMode = hdrDisplay && mixer.canMixHdr() ? processingMode : -1;
		if(com.cubaix.TDenlive.processors.HdrCompression.hdrMonitorMode != aMode) {
			com.cubaix.TDenlive.processors.HdrCompression.hdrMonitorMode = aMode;
		}
	}

	/** True while the image of the monitor is shown in HDR (UI thread) */
	public boolean isHdrShown() {
		return hdrSurface != null && hdrSurface.isShown() && hdrBuf != null && !canvas.isDisposed();
	}

	/**
	 * The HDR image shown (copy of the composed client area: float RGBA, opaque) and, in aBounds, its place on the
	 * display (points); null if not shown in HDR (UI thread)
	 */
	public BufferedImage hdrShown(Rectangle aBounds) {
		if(!isHdrShown() || clientR == null || hdrBuf.length != clientR.width*clientR.height*3) {
			return null;
		}
		int aW = clientR.width, aH = clientR.height;
		BufferedImage aBI = com.cubaix.TDenlive.utils.ImageUtils.createHdr(aW, aH);
		float[] aD = ((java.awt.image.DataBufferFloat)aBI.getRaster().getDataBuffer()).getData();
		float[] aS = hdrBuf;
		for(int p = 0;p < aW*aH;p++) {
			aD[4*p] = aS[3*p];
			aD[4*p+1] = aS[3*p+1];
			aD[4*p+2] = aS[3*p+2];
			aD[4*p+3] = 1f;
		}
		Rectangle aR = tde.gui.display.map(canvas, null, clientR);
		aBounds.x = aR.x;
		aBounds.y = aR.y;
		aBounds.width = aR.width;
		aBounds.height = aR.height;
		return aBI;
	}

	void hideHdr() {
		if(hdrSurface != null) {
			hdrSurface.hide();
		}
	}

	/**
	 * canvas.redraw(), or, while the HDR surface keeps the canvas from getting its paints (Windows: its child window,
	 * HdrSurface.blocksPaint()), the same drawing done by itself once (asyncExec, the requests of the moment joined)
	 * on a scratch GC: the image computed again / given to the surface; back in SDR, the surface hidden, a real paint
	 */
	void redrawCanvas() {
		if(canvas.isDisposed()) {
			return;
		}
		if(hdrSurface == null || !hdrSurface.blocksPaint()) {
			canvas.redraw();
			return;
		}
		if(selfPaintPending) {
			return;
		}
		selfPaintPending = true;
		tde.gui.display.asyncExec(() -> {
			selfPaintPending = false;
			if(canvas.isDisposed()) {
				return;
			}
			if(hdrSurface == null || !hdrSurface.blocksPaint()) {
				canvas.redraw();
				return;
			}
			org.eclipse.swt.graphics.Image aScratch = new org.eclipse.swt.graphics.Image(tde.gui.display, 1, 1);
			GC aGC = new GC(aScratch);
			try {
				draw(aGC);
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
			finally {
				aGC.dispose();
				aScratch.dispose();
			}
			if(!hdrSurface.blocksPaint()) {
				//Switched to the SDR display: the canvas paints again
				canvas.redraw();
			}
		});
	}
	boolean selfPaintPending = false;

	/**
	 * aImg (processedHdr, or an image of a rendering) shown by the HDR surface over the canvas, with what SWT draws over the image (frame, grid, shapes
	 * edited, messages) composed into it at the SDR values; false if not possible (SWT drawing then)
	 */
	boolean showHdr(BufferedImage aImg,boolean aOverlay) {
		final int aCW = clientR.width, aCH = clientR.height;
		if(aImg == null || aCW <= 0 || aCH <= 0 || hdrSurface == null || !hdrSurface.isUsable()) {
			return false;
		}
		final int aIW = aImg.getWidth(), aIH = aImg.getHeight();
		final int aX = (int)((aCW-aIW)/2.0), aY = (int)((aCH-aIH)/2.0);
		piBounds = new Rectangle(clientR.x+aX, clientR.y+aY, aIW, aIH);
		if(hdrBuf == null || hdrBuf.length != aCW*aCH*3) {
			hdrBuf = new float[aCW*aCH*3];
		}
		final float[] aBuf = hdrBuf;
		final float[] aSrc = ((java.awt.image.DataBufferFloat)aImg.getRaster().getDataBuffer()).getData();
		//The image over the white background of the monitor (as drawDbl())
		com.cubaix.TDenlive.utils.Par.rows(aCH, (aY0, aY1) -> {
			for(int y = aY0;y < aY1;y++) {
				int aSY = y-aY;
				for(int x = 0;x < aCW;x++) {
					int aO = (y*aCW+x)*3;
					int aSX = x-aX;
					if(aSY < 0 || aSY >= aIH || aSX < 0 || aSX >= aIW) {
						aBuf[aO] = aBuf[aO+1] = aBuf[aO+2] = 1f;
						continue;
					}
					int aS = (aSY*aIW+aSX)*4;
					float aA = Math.max(0f, Math.min(1f, aSrc[aS+3]));
					aBuf[aO] = aSrc[aS]*aA+(1f-aA);
					aBuf[aO+1] = aSrc[aS+1]*aA+(1f-aA);
					aBuf[aO+2] = aSrc[aS+2]*aA+(1f-aA);
				}
			}
		});
		//Frame of the image and grid, white
		hdrLine(aBuf, aCW, aCH, aX, aY, aX+aIW-1, aY);
		hdrLine(aBuf, aCW, aCH, aX, aY+aIH-1, aX+aIW-1, aY+aIH-1);
		hdrLine(aBuf, aCW, aCH, aX, aY, aX, aY+aIH-1);
		hdrLine(aBuf, aCW, aCH, aX+aIW-1, aY, aX+aIW-1, aY+aIH-1);
		for(int g = 1;g <= grid;g++) {
			hdrLine(aBuf, aCW, aCH, aX, aY+(g*aIH)/(grid+1), aX+aIW, aY+(g*aIH)/(grid+1));
			hdrLine(aBuf, aCW, aCH, aX+(g*aIW)/(grid+1), aY, aX+(g*aIW)/(grid+1), aY+aIH);
		}
		//Drawings of SWT over the image: shapes edited, messages (not over the images of a rendering)
		if(!aOverlay) {
			hdrSurface.show(aBuf, aCW, aCH);
			return hdrSurface.isUsable();
		}
		if(getEditedShapes() == null) {
			drawShapesOverlay(null, piBounds);
		}
		if(getEditedShapes() != null || com.cubaix.TDenlive.ffmpeg.VideoReader.workCopiesInProgress() > 0
				|| com.cubaix.TDenlive.model3d.SmartFill.isComputing()) {
			composeOverlay(aBuf, aCW, aCH);
		}
		hdrSurface.show(aBuf, aCW, aCH);
		return hdrSurface.isUsable();
	}

	/** Horizontal or vertical white line of the HDR image, ends included */
	static void hdrLine(float[] aBuf,int aW,int aH,int aX0,int aY0,int aX1,int aY1) {
		for(int y = Math.max(0, Math.min(aY0, aY1));y <= Math.min(aH-1, Math.max(aY0, aY1));y++) {
			for(int x = Math.max(0, Math.min(aX0, aX1));x <= Math.min(aW-1, Math.max(aX0, aX1));x++) {
				int aO = (y*aW+x)*3;
				aBuf[aO] = aBuf[aO+1] = aBuf[aO+2] = 1f;
			}
		}
	}

	/**
	 * What SWT draws over the image (shapes edited, messages) composed over aBuf: drawn once on black and once on
	 * white (a GC of SWT does not write the alpha of an image on macOS), alpha = 1 - (white - black), color =
	 * black / alpha
	 */
	void composeOverlay(float[] aBuf,int aW,int aH) {
		com.cubaix.TDenlive.utils.HdrSurface.composeSwt(tde.gui.display, aBuf, aW, aH, aGC -> {
			//Client area coordinates (origin 0, 0 as the canvas)
			drawShapesOverlay(aGC, piBounds);
			Rectangle aR = new Rectangle(0, 0, aW, aH);
			int aY = drawWorkCopies(aGC, aR);
			drawComputing(aGC, aR, aY);
		});
	}
	
	void drawGrid(GC aGC,Rectangle aR) {
		if(grid == 0) {
			return;
		}
		aGC.setForeground(tde.gui.colorsSwt.WHITE);
		for(int g = 1;g<=grid;g++) {
			aGC.drawLine(aR.x, aR.y+(g*aR.height)/(grid+1), aR.x+aR.width, aR.y+(g*aR.height)/(grid+1));
			aGC.drawLine(aR.x+(g*aR.width)/(grid+1),aR.y,aR.x+(g*aR.width)/(grid+1),aR.y+aR.height);
		}
	}
}
