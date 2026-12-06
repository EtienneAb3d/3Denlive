package com.cubaix.TDenlive.GUI.processors;

import java.util.HashSet;
import java.util.Vector;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Spinner;
import org.eclipse.swt.widgets.Tree;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.GUI.Model3DGUI;
import com.cubaix.TDenlive.GUI.Model3DView;
import com.cubaix.TDenlive.GUI.widgets.LabelKeyFrame;
import com.cubaix.TDenlive.medias.Clip;
import com.cubaix.TDenlive.medias.Model3DMedia;
import com.cubaix.TDenlive.model3d.Model3D;
import com.cubaix.TDenlive.model3d.Object3D;
import com.cubaix.TDenlive.processors.Objects3D;
import com.cubaix.TDenlive.processors.Processor;

/**
 * Keys of the objects of a 3D clip: a small view of the model at the time cursor (select, move, turn,
 * scale with the handles), its tree and its numeric fields. A change goes to the selected keys, else to
 * the key at the time cursor (added if needed), as for the other processors.
 */
public class Objects3DGUI extends ProcessorGUI implements Model3DView.Source {
	Objects3D ob = null;
	Composite wgt = null;
	public LabelKeyFrame lkf = null;
	public Model3DView view = null;
	public Tree tree = null;
	String treeSignature = null;
	HashSet<Integer> collapsed = new HashSet<Integer>();
	public Spinner[][] spinners = new Spinner[3][3];
	Button[] toolButtons = new Button[3];
	Button[] axisButtons = new Button[4];
	Button snapCheck = null;
	Button resetButton = null;
	//Camera of the montage: free (orbit of the view) or on an axis (Objects3D.CAM_*), in the keys
	Combo camMode = null;
	//Lamp of the montage (model3d.Lamp), in the keys
	com.cubaix.TDenlive.GUI.LampFields lampFields = null;
	//Keys changed by the current camera action (orbit, pan, zoom...)
	Vector<Integer> camKeys = null;
	//Model shown at the time cursor (or the main selected key), the camera of the view
	public Model3D model = null;
	Model3D camera = null;
	//Keys changed by the current action
	Vector<Integer> editKeys = new Vector<Integer>();
	boolean updating = false;

	public Objects3DGUI(TDenlive aTDe, Composite aParent, Processor aP) {
		super(aTDe, aParent, aP);
		ob = (Objects3D)proc;
		camera = ob.getBaseModel().copy();
		createContents();
	}

	String l(String aKey) {
		return tde.gui.lngs.get("Model3D."+aKey);
	}

	void createContents() {
		wgt = new Composite(container, SWT.NONE);
		wgt.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		GridLayout aGL = new GridLayout(1, false);
		tde.gui.applyNoMargin(aGL);
		aGL.verticalSpacing = 2;
		wgt.setLayout(aGL);
		wgt.setBackground(tde.gui.colorsSwt.WHITE);
		wgt.setForeground(tde.gui.colorsSwt.CUBAIX_BLUE);

		//The model of the media, in the modeler
		Button aEdit = new Button(wgt, SWT.PUSH);
		aEdit.setText(l("Edit"));
		aEdit.setImage(tde.gui.imgsSwt.getIcon("cube3d.png"));
		tde.gui.applyColorFont(aEdit);
		aEdit.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		aEdit.addListener(SWT.Selection, e -> editModel());

		lkf = new LabelKeyFrame(tde, wgt, ob, "K") {
			@Override
			public void change(int aKey) {
				refreshModel();
				refreshPanel();
				view.redraw();
				tde.gui.monitorGUI.redraw();
			}
			@Override
			public void move(int aTime) {
				tde.timeLineStack.setRequestedTimePosMS(((Clip)ob.targetMedia).getStartTimeMS()+aTime);
				tde.gui.timeLinesGUI.redraw();
				tde.gui.monitorGUI.redraw();
			}
		};
		updateKey();

		Label aHint = new Label(wgt, SWT.WRAP);
		tde.gui.applyColorFont(aHint);
		GridData aHGD = new GridData(GridData.FILL_HORIZONTAL);
		aHGD.widthHint = 100;
		aHint.setLayoutData(aHGD);
		aHint.setText(l("HintClip"));

		//Camera of the montage, above the view (which shows it)
		Composite aCamRow = new Composite(wgt, SWT.NONE);
		aCamRow.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		tde.gui.applyColorFont(aCamRow);
		GridLayout aCGL = new GridLayout(2, false);
		tde.gui.applyNoMargin(aCGL);
		aCamRow.setLayout(aCGL);
		Label aCamL = new Label(aCamRow, SWT.NONE);
		aCamL.setText(l("Camera"));
		tde.gui.applyColorFont(aCamL);
		camMode = new Combo(aCamRow, SWT.READ_ONLY | SWT.DROP_DOWN);
		tde.gui.applyColorFont(camMode);
		camMode.setItems(l("CamFree"), l("CamX"), l("CamY"), l("CamZ"));
		camMode.select(Objects3D.CAM_FREE);
		camMode.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		tde.gui.tip(camMode, "Objects3DCamera");
		camMode.addListener(SWT.Selection, e -> {
			if(updating) {
				return;
			}
			int aMode = camMode.getSelectionIndex();
			lkf.edit(aEK -> ob.setCameraMode(aEK, aMode));
			refreshModel();
			refreshPanel();
			view.redraw();
			tde.gui.monitorGUI.redraw();
			tde.gui.timeLinesGUI.redraw();
		});
		//Lamp of the montage, in the keys (placed in the scene: from where the lamp tied to the camera lights)
		lampFields = new com.cubaix.TDenlive.GUI.LampFields(tde, wgt, () -> camera, aL -> {
			lkf.edit(aEK -> ob.setLamp(aEK, aL));
			refreshModel();
			view.redraw();
			tde.gui.monitorGUI.redraw();
			tde.gui.timeLinesGUI.redraw();
		});

		refreshModel();
		view = new Model3DView(tde, wgt, SWT.BORDER, this, null);
		view.setCompact(true);
		GridData aVGD = new GridData(GridData.FILL_HORIZONTAL);
		aVGD.heightHint = 200;
		aVGD.widthHint = 100;
		view.canvas.setLayoutData(aVGD);

		Model3DGUI.createToolRows(tde, wgt, view, toolButtons, axisButtons);
		Composite aRow = new Composite(wgt, SWT.NONE);
		aRow.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		tde.gui.applyColorFont(aRow);
		GridLayout aRGL = new GridLayout(3, false);
		tde.gui.applyNoMargin(aRGL);
		aRGL.horizontalSpacing = 2;
		aRow.setLayout(aRGL);
		snapCheck = new Button(aRow, SWT.CHECK);
		snapCheck.setText(l("SnapShort"));
		tde.gui.applyColorFont(snapCheck);
		snapCheck.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		snapCheck.addListener(SWT.Selection, e -> view.snap = snapCheck.getSelection());
		Button aFrame = new Button(aRow, SWT.PUSH);
		aFrame.setText(l("Frame"));
		tde.gui.applyColorFont(aFrame);
		aFrame.addListener(SWT.Selection, e -> view.frameSelection());
		resetButton = new Button(aRow, SWT.PUSH);
		resetButton.setText(l("Reset"));
		tde.gui.applyColorFont(resetButton);
		tde.gui.tip(resetButton, "Objects3DReset");
		resetButton.addListener(SWT.Selection, e -> resetSelected());

		tree = Model3DGUI.createTree(tde, wgt, 5, view, collapsed, () -> {
			refreshPanel();
			view.redraw();
		});
		Model3DGUI.createTransformFields(tde, wgt, spinners, (r, c) -> spinnerChanged(r, c));

		refreshPanel();
		tde.timeLineStack.addTimeListener(this);
	}

	/**
	 * Key widget on the key at the current time (delete mode) or before it (add mode)
	 */
	void updateKey() {
		long aTime = tde.timeLineStack.getTimePosMS();
		int aKey = ob.getPrevKeyGT(aTime);
		if(aKey < 0) {
			aKey = 0;
		}
		lkf.setSelection(aKey);
		boolean aOnKey = ob.isKeyAt(aKey, aTime);
		lkf.setAddMode(!aOnKey);
	}

	/**
	 * Model shown: the main selected key, else the time cursor
	 */
	void refreshModel() {
		if(view != null && view.isDragging()) {
			return;
		}
		int aMain = ob.getMainSelectedKey();
		model = aMain >= 0 ? ob.modelForKey(aMain) : ob.modelAt(tde.timeLineStack.getTimePosMS());
		//The view shows the camera of the montage
		Objects3D.Cam aCam = aMain >= 0 ? ob.camForKey(aMain) : ob.camAt(tde.timeLineStack.getTimePosMS());
		aCam.applyTo(camera);
		if(camMode != null && !camMode.isDisposed() && camMode.getSelectionIndex() != aCam.mode) {
			camMode.select(aCam.mode);
		}
		if(lampFields != null) {
			lampFields.set(aMain >= 0 ? ob.lampForKey(aMain) : ob.lampAt(tde.timeLineStack.getTimePosMS()));
		}
	}

	public void refreshPanel() {
		if(wgt.isDisposed()) {
			return;
		}
		updating = true;
		try {
			view.cleanSelection();
			treeSignature = Model3DGUI.fillTree(tde, tree, model, treeSignature, collapsed, view.selection);
			Model3DGUI.setSpinners(spinners, view.main());
			Model3DGUI.refreshToolRows(view, toolButtons, axisButtons);
			snapCheck.setSelection(view.snap);
			resetButton.setEnabled(view.main() != null);
		}
		finally {
			updating = false;
		}
	}

	//== Model3DView.Source ==

	@Override
	public Model3D getModel() {
		return model;
	}

	@Override
	public Model3D getCamera() {
		return camera;
	}

	/**
	 * Keys of the change: the selected ones, else the one at the time cursor (added if needed);
	 * the view then edits the model of the main one
	 */
	@Override
	public void beginChange() {
		editKeys = ob.getSelectedKeys();
		if(editKeys.isEmpty()) {
			int aK = lkf.editKey();
			if(aK >= 0) {
				editKeys.add(aK);
			}
		}
		if(!editKeys.isEmpty()) {
			model = ob.modelForKey(editKeys.lastElement());
		}
	}

	@Override
	public void changed(boolean aFinal) {
		//The same transform of the edited nodes in all the keys of the change
		for(int aK : editKeys) {
			for(Object3D aO : view.roots()) {
				ob.setPose(aK, aO);
			}
		}
		if(aFinal) {
			refreshModel();
			refreshPanel();
			lkf.setSelection(editKeys.isEmpty() ? lkf.getSelection() : editKeys.lastElement());
			tde.gui.monitorGUI.redraw();
			tde.gui.timeLinesGUI.redraw();
		}
		else {
			updating = true;
			try {
				Model3DGUI.setSpinners(spinners, view.main());
			}
			finally {
				updating = false;
			}
		}
	}

	@Override
	public boolean orbitLocked() {
		return camMode != null && !camMode.isDisposed() && camMode.getSelectionIndex() != Objects3D.CAM_FREE;
	}

	/**
	 * Camera of the view changed: the same camera in the selected keys, else in the key at the time cursor
	 */
	/**
	 * The camera brought nearer to the scene by aPart of its distance (negative: farther), the screen plane kept at
	 * the same distance from it: the target moved away along the view by that much. The objects come out of the
	 * screen toward the viewer (stereo: in front of the screen plane) and grow. In the keys as a move of the view.
	 */
	public void dolly(double aPart) {
		dolly(aPart, null);
	}

	/**
	 * The same from the camera of aRef (absolute: the camera of aRef brought nearer by aPart; null = from the camera
	 * of now, relative)
	 */
	public void dolly(double aPart,Model3D aRef) {
		if(aRef != null) {
			camera.targetX = aRef.targetX;
			camera.targetY = aRef.targetY;
			camera.targetZ = aRef.targetZ;
			camera.yaw = aRef.yaw;
			camera.pitch = aRef.pitch;
			camera.distance = aRef.distance;
		}
		double aYaw = Math.toRadians(camera.yaw);
		double aPitch = Math.toRadians(Math.max(Model3D.MIN_PITCH, Math.min(Model3D.MAX_PITCH, camera.pitch)));
		//From the target to the camera
		double[] aD = {Math.cos(aPitch)*Math.sin(aYaw), Math.sin(aPitch), Math.cos(aPitch)*Math.cos(aYaw)};
		double aShift = aPart*camera.distance;
		camera.targetX -= aD[0]*aShift;
		camera.targetY -= aD[1]*aShift;
		camera.targetZ -= aD[2]*aShift;
		cameraChanged(true);
		refreshModel();
		view.redraw();
	}

	@Override
	public void cameraChanged(boolean aFinal) {
		if(camKeys == null) {
			camKeys = ob.getSelectedKeys();
			if(camKeys.isEmpty()) {
				int aK = lkf.editKey();
				if(aK >= 0) {
					camKeys.add(aK);
				}
			}
		}
		int aMode = Math.max(0, camMode.getSelectionIndex());
		for(int aK : camKeys) {
			ob.setCamera(aK, camera, aMode);
		}
		if(aFinal) {
			int aLast = camKeys.isEmpty() ? lkf.getSelection() : camKeys.lastElement();
			camKeys = null;
			lkf.setSelection(aLast);
			tde.gui.timeLinesGUI.redraw();
		}
		tde.gui.monitorGUI.redraw();
	}

	@Override
	public void selectionChanged() {
		refreshPanel();
	}

	//== Fields ==

	void spinnerChanged(int aRow, int aCol) {
		if(updating) {
			return;
		}
		Object3D aMain = view.main();
		if(aMain == null) {
			return;
		}
		int aMainId = aMain.id;
		Vector<Integer> aSel = new Vector<Integer>(view.selection);
		double aV = Model3DGUI.spinnerValue(spinners[aRow][aCol], aRow);
		lkf.edit(aEK -> {
			Model3D aM = ob.modelForKey(aEK);
			Object3D aKM = aM.findById(aMainId);
			if(aKM == null) {
				return;
			}
			Vector<Object3D> aNodes = new Vector<Object3D>();
			for(Object3D aO : aM.objects) {
				if(aSel.contains(aO.id)) {
					aNodes.add(aO);
				}
			}
			Model3DGUI.applyField(aKM, aNodes, aRow, aCol, aV);
			for(Object3D aO : aNodes) {
				ob.setPose(aEK, aO);
			}
		});
		refreshModel();
		view.redraw();
		tde.gui.monitorGUI.redraw();
	}

	/**
	 * The selected nodes back to the model of the media, in the keys of the change
	 */
	void resetSelected() {
		Vector<Integer> aSel = new Vector<Integer>(view.selection);
		if(aSel.isEmpty()) {
			return;
		}
		lkf.edit(aEK -> {
			for(Integer aId : aSel) {
				ob.resetPose(aEK, aId);
			}
		});
		refreshModel();
		refreshPanel();
		view.redraw();
		tde.gui.monitorGUI.redraw();
	}

	void editModel() {
		if(!(((Clip)ob.targetMedia).getMedia() instanceof Model3DMedia)) {
			return;
		}
		Model3DMedia aMM = (Model3DMedia)((Clip)ob.targetMedia).getMedia();
		Model3D aModel = new Model3DGUI(tde, aMM.getModel()).open();
		if(aModel == null || wgt.isDisposed()) {
			return;
		}
		aMM.setModel(aModel);
		refreshModel();
		refreshPanel();
		view.redraw();
		tde.gui.mediaListGUI.redraw();
		tde.gui.monitorGUI.redraw();
		tde.gui.timeLinesGUI.redraw();
	}

	@Override
	public void timeChanged(long aTimeNew) {
		super.timeChanged(aTimeNew);
		if(wgt.isDisposed()) {
			tde.timeLineStack.removeTimeListener(this);
			return;
		}
		tde.gui.display.asyncExec(() -> {
			if(wgt.isDisposed()) {
				return;
			}
			updateKey();
			lkf.checkAddMode(tde.timeLineStack.getTimePosMS());
			if(isPlaying()) {
				//While playing, only the key row follows: the editable view (a full render of the model, its video
				//textures read at another place) is shown again once the play is over
				previewStale = true;
				watchPlayEnd();
				return;
			}
			refreshPreview();
		});
	}

	//View, tree and fields not refreshed during the play (see timeChanged())
	boolean previewStale = false;
	boolean watchingPlayEnd = false;

	boolean isPlaying() {
		return tde.gui.playerControlGUI != null && tde.gui.playerControlGUI.isPlaying();
	}

	void refreshPreview() {
		previewStale = false;
		refreshModel();
		refreshPanel();
		view.redraw();
	}

	/**
	 * Refresh of the view at the end of the play (stop or pause: the time may not change any more)
	 */
	void watchPlayEnd() {
		if(watchingPlayEnd) {
			return;
		}
		watchingPlayEnd = true;
		tde.gui.display.timerExec(PLAY_END_CHECK_MS, new Runnable() {
			@Override
			public void run() {
				if(wgt.isDisposed()) {
					watchingPlayEnd = false;
					return;
				}
				if(isPlaying()) {
					tde.gui.display.timerExec(PLAY_END_CHECK_MS, this);
					return;
				}
				watchingPlayEnd = false;
				if(previewStale) {
					refreshPreview();
				}
			}
		});
	}

	static final int PLAY_END_CHECK_MS = 150;
}
