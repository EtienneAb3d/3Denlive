package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.util.Vector;

import org.eclipse.swt.SWT;
import org.eclipse.swt.dnd.DND;
import org.eclipse.swt.dnd.DragSource;
import org.eclipse.swt.dnd.DragSourceAdapter;
import org.eclipse.swt.dnd.DragSourceEvent;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Composite;
import com.cubaix.TDenlive.GUI.AppMessageBox;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Media;
import com.cubaix.TDenlive.medias.Model3DMedia;
import com.cubaix.TDenlive.medias.ShapesMedia;

public class MediaListGUI extends CanvasPanel {

	public MediaListGUI(TDenlive aTDe,Composite aParent) {
		super(aTDe, aParent);
		createContents(aParent);
	}

	//Data of a media dragged to the time lines: prefix + UID of the media
	public static final String MEDIA_DRAG_PREFIX = "3Denlive-media:";
	//Media being dragged (the drop target only gets the data at the drop)
	static Media draggedMedia = null;

	/**
	 * Drag of a media to a line of the time lines (see TimeLineStackGUI.createDropTarget())
	 */
	void createDragSource() {
		DragSource aDS = new DragSource(canvas, DND.DROP_COPY | DND.DROP_MOVE);
		aDS.setTransfer(new Transfer[] {TextTransfer.getInstance()});
		aDS.addDragListener(new DragSourceAdapter() {
			@Override
			public void dragStart(DragSourceEvent e) {
				draggedMedia = null;
				//The media selected by the mouse down, not its trash button
				if(tde.mediaList.trashAt(e.x, e.y) != null || tde.mediaList.editAt(e.x, e.y) != null || tde.selected.medias.size() != 1) {
					e.doit = false;
					return;
				}
				draggedMedia = tde.selected.medias.elementAt(0);
			}
			@Override
			public void dragSetData(DragSourceEvent e) {
				if(draggedMedia != null) {
					e.data = MEDIA_DRAG_PREFIX+draggedMedia.UID;
				}
			}
			@Override
			public void dragFinished(DragSourceEvent e) {
				draggedMedia = null;
				reorderClear();
				tde.timeLineStack.clearDropPreview();
				tde.gui.timeLinesGUI.redraw();
			}
		});
	}

	//Order changed by a drag in the list: the media dragged goes before reorderBefore (null: at the end), line of
	//the place shown at reorderY (-1: none)
	int reorderY = -1;
	Media reorderBefore = null;

	/**
	 * A media of the list dragged over it at aX, aY (canvas): the place where it would go shown; false if it is not
	 * a media of the list
	 */
	public boolean reorderOver(int aX, int aY) {
		Media aDragged = draggedMedia;
		if(aDragged == null) {
			reorderClear();
			return false;
		}
		Media aBefore = null;
		int aLineY = -1;
		synchronized(tde.mediaList.mediaList) {
			for(Media aM : tde.mediaList.mediaList) {
				Rectangle aB = aM.bounds;
				if(aB == null) {
					//Hidden (rendering of a montage)
					continue;
				}
				if(aY < aB.y+aB.height/2) {
					aBefore = aM;
					aLineY = aB.y-2;
					break;
				}
				aLineY = aB.y+aB.height+1;
			}
		}
		if(aLineY != reorderY || aBefore != reorderBefore) {
			reorderY = aLineY;
			reorderBefore = aBefore;
			canvas.redraw();
		}
		return true;
	}

	/**
	 * The media dragged put at the place of the drop at aX, aY (canvas): computed again from it (SWT sends
	 * dragLeave just before drop, which cleared the place shown)
	 */
	public void reorderDrop(Media aDragged, int aX, int aY) {
		System.out.println("Media list reorder: "+(aDragged == null ? "null" : aDragged.displayName())+" at y="+aY);
		reorderClear();
		if(aDragged == null) {
			return;
		}
		//The media before which it goes (null: at the end), as reorderOver()
		Media aBefore = null;
		synchronized(tde.mediaList.mediaList) {
			for(Media aM : tde.mediaList.mediaList) {
				Rectangle aB = aM.bounds;
				if(aB != null && aY < aB.y+aB.height/2) {
					aBefore = aM;
					break;
				}
			}
		}
		if(aBefore == aDragged) {
			return;
		}
		synchronized(tde.mediaList.mediaList) {
			Vector<Media> aL = tde.mediaList.mediaList;
			if(!aL.remove(aDragged)) {
				return;
			}
			int aIdx = aBefore == null ? aL.size() : aL.indexOf(aBefore);
			aL.add(aIdx < 0 ? aL.size() : aIdx, aDragged);
		}
		canvas.redraw();
	}

	public void reorderClear() {
		if(reorderY >= 0 || reorderBefore != null) {
			reorderY = -1;
			reorderBefore = null;
			if(!canvas.isDisposed()) {
				canvas.redraw();
			}
		}
	}

	void createContents(Composite aParent) {
		createDragSource();
		//Files dropped from the file manager (type asked)
		MediaDropGUI.install(tde, canvas);
		tde.gui.tip(canvas, "MediaList");
		//Trash buttons: hover frame and help
		canvas.addListener(SWT.MouseMove, e -> {
			int aWasOn = buttonAt(tde.mediaList.hoverX, tde.mediaList.hoverY);
			tde.mediaList.hoverX = e.x;
			tde.mediaList.hoverY = e.y;
			int aOn = buttonAt(e.x, e.y);
			if(aOn != aWasOn) {
				tde.gui.tip(canvas, aOn == 1 ? "MediaTrash" : (aOn == 2 ? "MediaEdit" : "MediaList"));
				canvas.redraw();
			}
		});
		canvas.addListener(SWT.MouseExit, e -> {
			boolean aWasOn = buttonAt(tde.mediaList.hoverX, tde.mediaList.hoverY) != 0;
			tde.mediaList.hoverX = tde.mediaList.hoverY = -1;
			if(aWasOn) {
				tde.gui.tip(canvas, "MediaList");
				canvas.redraw();
			}
		});
		canvas.addListener(SWT.MouseDown,e -> {
			Media aEdited = tde.mediaList.editAt(e.x, e.y);
			if(aEdited != null) {
				if(e.count == 1 && e.button == 1) {
					tde.gui.display.asyncExec(() -> editMedia(aEdited));
				}
				return;
			}
			Media aTrashed = tde.mediaList.trashAt(e.x, e.y);
			if(aTrashed != null) {
				//Not the second click of a double click (it would remove the next media)
				if(e.count == 1 && e.button == 1) {
					tde.gui.display.asyncExec(() -> trashMedia(aTrashed));
				}
				return;
			}
			tde.mediaList.select(e.x, e.y, true);
			showSelection();
		});
		canvas.addListener(SWT.MouseDoubleClick,e -> {
			if(buttonAt(e.x, e.y) != 0) {
				return;
			}
			tde.mediaList.select(e.x, e.y, true);
			if(tde.selected.medias.size() == 1) {
				Media aSelMedia = tde.selected.medias.elementAt(0);
				tde.timeLineStack.addMedia(aSelMedia);
				
				tde.gui.setMultiPropsPanel(TDeGUI.MULTIPROPSPANEL_PROCESSORS);
				tde.gui.setMultiMonitorPanel(TDeGUI.MULTIMONITORPANEL_MONITOR);
				tde.gui.monitorGUI.setMedia(tde.timeLineStack);
				tde.gui.processorGUI.setProcessors(tde.selected.clips.elementAt(0).getProcessors());//Must be in
				tde.gui.monitorGUI.redraw();
				tde.gui.timeLinesGUI.redraw();
			}
			else {
				//??
			}
			canvas.redraw();
		});

	}
	
	/**
	 * Button of a media row under the mouse: 1 trash, 2 edit, 0 none
	 */
	int buttonAt(int aX, int aY) {
		if(tde.mediaList.trashAt(aX, aY) != null) {
			return 1;
		}
		return tde.mediaList.editAt(aX, aY) != null ? 2 : 0;
	}

	/**
	 * Opens a media made in the application in its editor again: shapes (the changes go to the clips
	 * of the media, see Shapes.mediaShapesChanged()) or 3D model (the clips follow it, their keys are
	 * relative to it)
	 */
	void editMedia(Media aMedia) {
		if(!tde.mediaList.mediaList.contains(aMedia)) {
			return;
		}
		try {
			if(aMedia instanceof ShapesMedia) {
				ShapesMedia aSM = (ShapesMedia)aMedia;
				Vector<Clip> aClips = tde.timeLineStack.clipsOf(aSM);
				//New shapes: ids above all those of the clips (shapes added on the monitor)
				int aMinId = 0;
				for(com.cubaix.TDenlive.shapes.Shape aS : aSM.getShapes()) {
					aMinId = Math.max(aMinId, aS.id+1);
				}
				for(Clip aC : aClips) {
					for(com.cubaix.TDenlive.processors.Processor aP : aC.getProcessors()) {
						if(aP instanceof com.cubaix.TDenlive.processors.Shapes) {
							aMinId = Math.max(aMinId, ((com.cubaix.TDenlive.processors.Shapes)aP).maxShapeId()+1);
						}
					}
				}
				Vector<com.cubaix.TDenlive.shapes.Shape> aOld = com.cubaix.TDenlive.shapes.Shape.copyAll(aSM.getShapes());
				Vector<com.cubaix.TDenlive.shapes.Shape> aNew = new ShapesClipGUI(tde, aOld, aMinId).open();
				if(aNew == null) {
					return;
				}
				for(Clip aC : aClips) {
					for(com.cubaix.TDenlive.processors.Processor aP : aC.getProcessors()) {
						if(aP instanceof com.cubaix.TDenlive.processors.Shapes) {
							((com.cubaix.TDenlive.processors.Shapes)aP).mediaShapesChanged(aOld, aNew);
						}
					}
				}
				aSM.setShapes(aNew);
				aSM.reloadShapes();
			}
			else if(aMedia instanceof Model3DMedia) {
				Model3DMedia aMM = (Model3DMedia)aMedia;
				com.cubaix.TDenlive.model3d.Model3D aModel = new Model3DGUI(tde, aMM.getModel()).open();
				if(aModel == null) {
					return;
				}
				aMM.setModel(aModel);
			}
			canvas.redraw();
			if(tde.gui.monitorGUI != null) {
				tde.gui.monitorGUI.redraw();
			}
			tde.gui.timeLinesGUI.redraw();
			if(tde.gui.processorGUI != null && tde.selected.clips.size() > 0) {
				//The panels of the selected clip show the new contents
				tde.gui.processorGUI.setProcessors(tde.selected.clips.elementAt(0).getProcessors());
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	/**
	 * Monitor and media panel after a change of the selection of the media list (click, selectMedia())
	 */
	void showSelection() {
		//One selection for both libraries
		if(tde.gui.montageListGUI != null) {
			tde.gui.montageListGUI.unselect();
		}
		tde.gui.setMultiPropsPanel(TDeGUI.MULTIPROPSPANEL_PROPS);
		tde.gui.setMultiMonitorPanel(TDeGUI.MULTIMONITORPANEL_MONITOR);
		if(tde.selected.medias.size() == 1) {
			//First image of the media (Play then plays it alone)
			tde.selected.medias.elementAt(0).setRequestedTimePosMS(0);
			tde.gui.playerControlGUI.showClock(0);
			tde.gui.monitorGUI.setMedia(tde.selected.medias.elementAt(0));
			tde.gui.propsGUI.setMedia(tde.selected.medias.elementAt(0));
		}
		else {
			tde.gui.monitorGUI.clean();
			tde.gui.propsGUI.clean();
		}
		canvas.redraw();
	}

	/**
	 * Selects aMedia alone, as a click on it (MediaPropsGUI: medias using it / used by it), and scrolls the media
	 * list to it
	 */
	public void selectMedia(Media aMedia) {
		if(aMedia == null || !tde.mediaList.mediaList.contains(aMedia)) {
			return;
		}
		tde.selected.medias.clear();
		for(Media aM : tde.mediaList.mediaList) {
			aM.selState = aM == aMedia ? com.cubaix.TDenlive.GUI.Drawable.THUMBSELSTATE_SELECTED : com.cubaix.TDenlive.GUI.Drawable.THUMBSELSTATE_NONE;
		}
		tde.selected.medias.add(aMedia);
		showMedia(aMedia);
		showSelection();
	}

	/**
	 * Shows aMedia selected alone in the media list, scrolled to it, without changing the monitor nor the panels
	 * (click on a clip of the time lines: the media of the clip)
	 */
	public void revealMedia(Media aMedia) {
		if(aMedia == null || canvas.isDisposed() || !tde.mediaList.mediaList.contains(aMedia)) {
			return;
		}
		tde.selected.medias.clear();
		for(Media aM : tde.mediaList.mediaList) {
			aM.selState = aM == aMedia ? com.cubaix.TDenlive.GUI.Drawable.THUMBSELSTATE_SELECTED : com.cubaix.TDenlive.GUI.Drawable.THUMBSELSTATE_NONE;
		}
		tde.selected.medias.add(aMedia);
		showMedia(aMedia);
		canvas.redraw();
	}

	/**
	 * Vertical scroll so that aMedia is visible (its bounds are those of the last drawing)
	 */
	void showMedia(Media aMedia) {
		if(aMedia.bounds == null || canvas.isDisposed()) {
			return;
		}
		org.eclipse.swt.graphics.Rectangle aClient = canvas.getClientArea();
		int aY = aMedia.bounds.y, aH = aMedia.bounds.height;
		int aShift = 0;
		if(aY < 0) {
			aShift = -aY;
		}
		else if(aY + aH > aClient.height) {
			aShift = Math.max(aClient.height - (aY + aH), -aY);
		}
		if(aShift == 0) {
			return;
		}
		int aMaxScroll = Math.max(0, (bounds != null ? bounds.height : 0) - aClient.height);
		origin.y = Math.max(-aMaxScroll, Math.min(0, origin.y + aShift));
		org.eclipse.swt.widgets.ScrollBar aVBar = canvas.getVerticalBar();
		if(aVBar != null) {
			aVBar.setSelection(-origin.y);
		}
	}


	/**
	 * Remove a media from the list, after a confirmation if it is used in the montage
	 * (its clips are removed from the time lines too)
	 */
	void trashMedia(Media aMedia) {
		if(!tde.mediaList.mediaList.contains(aMedia)) {
			return;
		}
		//In all the montages
		Vector<Clip> aClips = new Vector<Clip>();
		Vector<Clip> aDepths = new Vector<Clip>();
		for(com.cubaix.TDenlive.medias.TimeLineStack aS : tde.allStacks()) {
			aClips.addAll(aS.clipsOf(aMedia));
			aDepths.addAll(aS.depthUsesOf(aMedia));
		}
		//3D models textured by it
		Vector<com.cubaix.TDenlive.medias.Model3DMedia> aModels = new Vector<com.cubaix.TDenlive.medias.Model3DMedia>();
		for(Media aM : tde.mediaList.mediaList) {
			if(aM instanceof com.cubaix.TDenlive.medias.Model3DMedia && ((com.cubaix.TDenlive.medias.Model3DMedia)aM).getModel().usesMedia(aMedia.UID)) {
				aModels.add((com.cubaix.TDenlive.medias.Model3DMedia)aM);
			}
		}
		if(aClips.size() > 0 || aDepths.size() > 0 || aModels.size() > 0) {
			String aName = aMedia.displayName() == null ? "?" : new File(aMedia.displayName()).getName();
			String aMsg = tde.gui.lngs.get(aClips.size() > 0 ? "MediaTrash.Used" : "MediaTrash.UsedDepthOnly")
					.replace("%s", aName).replace("%n", ""+aClips.size());
			if(aClips.size() > 0 && aDepths.size() > 0) {
				aMsg += "\n"+tde.gui.lngs.get("MediaTrash.Depth").replace("%n", ""+aDepths.size());
			}
			else if(aDepths.size() > 0) {
				aMsg = aMsg.replace("%d", ""+aDepths.size());
			}
			if(aModels.size() > 0) {
				String aT = tde.gui.lngs.get("MediaTrash.Texture3D").replace("%n", ""+aModels.size());
				aMsg = aClips.size() > 0 || aDepths.size() > 0 ? aMsg+"\n"+aT
						: tde.gui.lngs.get("MediaTrash.UsedTexture3DOnly").replace("%s", aName)+"\n"+aT;
			}
			aMsg += "\n\n"+tde.gui.lngs.get("MediaTrash.Confirm");
			AppMessageBox aMB = new AppMessageBox(tde.gui.shell, SWT.ICON_WARNING|SWT.YES|SWT.NO);
			aMB.setText(tde.gui.lngs.get("MediaTrash.Title"));
			aMB.setMessage(aMsg);
			if(aMB.open() != SWT.YES) {
				return;
			}
		}
		//Removed clips with their twins
		Vector<Clip> aRemoved = new Vector<Clip>();
		for(Clip aC : aClips) {
			aRemoved.add(aC);
			aRemoved.addAll(aC.getTwinClips());
		}
		boolean aShownClipRemoved = false;
		ProcessorsGUI aPG = tde.gui.processorGUI;
		for(Clip aC : aRemoved) {
			aShownClipRemoved |= tde.selected.clips.contains(aC)
					|| (aPG != null && aPG.processors != null && aPG.processors == aC.getProcessors());
		}
		try {
			for(com.cubaix.TDenlive.medias.TimeLineStack aS : tde.allStacks()) {
				aS.releaseMedia(aMedia);
			}
			tde.mediaList.removeMedia(aMedia);
			//The objects textured by it take their color again
			for(com.cubaix.TDenlive.medias.Model3DMedia aMM : aModels) {
				com.cubaix.TDenlive.model3d.Model3D aM3 = aMM.getModel().copy();
				aM3.releaseMedia(aMedia.UID);
				aMM.setModel(aM3);
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		//Only one of the properties and processors panels exists at a time (the other is null)
		Media aMonitored = tde.gui.monitorGUI.getMedia();
		if(aMonitored == aMedia || aRemoved.contains(aMonitored)) {
			tde.gui.monitorGUI.clean();
		}
		MediaPropsGUI aProps = tde.gui.propsGUI;
		if(aProps != null && !aProps.container.isDisposed()
				&& (aProps.media == aMedia || aRemoved.contains(aProps.media))) {
			aProps.clean();
		}
		if(aPG != null && !aPG.container.isDisposed() && (aShownClipRemoved || aDepths.size() > 0)) {
			//The panel of a removed clip, or a depth map combo with the media
			aPG.clean();
		}
		canvas.redraw();
		tde.gui.timeLinesGUI.redraw();
		tde.gui.monitorGUI.redraw();
	}

	@Override
	void draw(GC aGC) {
		Rectangle aClientR = canvas.getClientArea();
		aGC.setBackground(tde.gui.colorsSwt.WHITE);
		aGC.fillRectangle(aClientR);
		Rectangle aR = tde.mediaList.drawSwt(aGC, origin.x, origin.y,aClientR);
		if(reorderY >= 0) {
			//Place of the media dragged in the list
			aGC.setBackground(tde.gui.colorsSwt.CUBAIX_BLUE);
			aGC.fillRectangle(aClientR.x+2, reorderY-1, aClientR.width-4, 3);
		}
		if(aR.width != bounds.width || aR.height != bounds.height) {
			bounds = aR;
			adjustScrollBars();
		}
		else {
			bounds = aR;
		}
	}
}
