package com.cubaix.TDenlive.GUI;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Region;
import org.eclipse.swt.widgets.Shell;

import com.cubaix.TDenlive.TDenlive;

/**
 * Cursor of the AI assistant, shown besides the one of the user while it carries out a plan: a violet arrow
 * (assistantCursor.png) in a small window shaped as the arrow (region of its opaque pixels), always on top,
 * without focus. move() glides it onto the target of the next step (from the worker thread), highlight() frames
 * the control it works on (a violet frame, as a hover), click() shows the click (the arrow pressed and a ring
 * spreading from its tip), as if the user did it.
 */
public class AssistantCursor {
	final TDenlive tde;
	Shell shell = null;
	Region region = null;
	Image image = null;
	//Last place (display coordinates of its tip)
	Point at = null;
	static final int GLIDE_MS = 550;
	//Frame of the control worked on, ring of a click
	Shell frame = null;
	Shell ring = null;
	static final int FRAME_MS = 15;

	public AssistantCursor(TDenlive aTDe) {
		tde = aTDe;
	}

	//UI thread
	void create() {
		if(shell != null && !shell.isDisposed()) {
			return;
		}
		image = tde.gui.imgsSwt.getIcon("assistantCursor.png");
		shell = new Shell(tde.gui.shell, SWT.NO_TRIM | SWT.ON_TOP | SWT.TOOL | SWT.NO_FOCUS);
		shell.setData(AssistantDriver.OWN, Boolean.TRUE);
		ImageData aD = image.getImageData();
		region = new Region(tde.gui.display);
		for(int y = 0;y < aD.height;y++) {
			int aStart = -1;
			for(int x = 0;x <= aD.width;x++) {
				boolean aIn = x < aD.width && (aD.alphaData != null ? aD.getAlpha(x, y) > 60 : aD.getPixel(x, y) != aD.transparentPixel);
				if(aIn && aStart < 0) {
					aStart = x;
				}
				else if(!aIn && aStart >= 0) {
					region.add(aStart, y, x-aStart, 1);
					aStart = -1;
				}
			}
		}
		shell.setRegion(region);
		shell.setSize(aD.width, aD.height);
		shell.addListener(SWT.Paint, e -> e.gc.drawImage(image, 0, 0));
		shell.addListener(SWT.Dispose, e -> {
			if(region != null && !region.isDisposed()) {
				region.dispose();
			}
		});
	}

	void syncExec(Runnable aR) {
		if(tde.gui.display.isDisposed()) {
			return;
		}
		if(tde.gui.display.getThread() == Thread.currentThread()) {
			aR.run();
		}
		else {
			//Never waits for a blocked UI (a dialog of the system)
			tde.gui.display.asyncExec(aR);
		}
	}

	/**
	 * Glides from its last place (else from the center of the main window) to aTarget (worker thread)
	 */
	public void move(Point aTarget,java.util.function.BooleanSupplier aStopped) {
		if(aTarget == null) {
			return;
		}
		Point aFrom = at;
		if(aFrom == null) {
			Point[] aC = {null};
			java.util.concurrent.CountDownLatch aL = new java.util.concurrent.CountDownLatch(1);
			syncExec(() -> {
				try {
					org.eclipse.swt.graphics.Rectangle aB = tde.gui.shell.getBounds();
					aC[0] = new Point(aB.x+aB.width/2, aB.y+aB.height/2);
				}
				finally {
					aL.countDown();
				}
			});
			try {
				aL.await(1, java.util.concurrent.TimeUnit.SECONDS);
			}
			catch(InterruptedException e) {
			}
			aFrom = aC[0] != null ? aC[0] : aTarget;
		}
		int aSteps = Math.max(1, GLIDE_MS/FRAME_MS);
		for(int i = 1;i <= aSteps;i++) {
			if(aStopped.getAsBoolean()) {
				return;
			}
			double t = i/(double)aSteps;
			//Ease in and out
			double k = t < 0.5 ? 2*t*t : 1-Math.pow(-2*t+2, 2)/2;
			int x = (int)Math.round(aFrom.x+(aTarget.x-aFrom.x)*k);
			int y = (int)Math.round(aFrom.y+(aTarget.y-aFrom.y)*k);
			syncExec(() -> show(x, y));
			try {
				Thread.sleep(FRAME_MS);
			}
			catch(InterruptedException e) {
				return;
			}
		}
		at = aTarget;
	}

	/**
	 * At aP at once (a drag: it follows the thumb), worker thread
	 */
	public void jump(Point aP) {
		if(aP == null) {
			return;
		}
		at = aP;
		syncExec(() -> show(aP.x, aP.y));
	}

	void show(int aX,int aY) {
		if(tde.gui.shell == null || tde.gui.shell.isDisposed()) {
			return;
		}
		create();
		shell.setLocation(aX, aY);
		if(!shell.isVisible()) {
			shell.setVisible(true);
		}
	}

	/**
	 * The arrow pressed then released, a ring spreading from its tip (worker thread)
	 */
	public void click() {
		Point aP = at;
		if(aP == null) {
			return;
		}
		syncExec(() -> show(aP.x+2, aP.y+2));
		for(int r : new int[] {6, 11, 16, 21}) {
			syncExec(() -> showRing(aP.x, aP.y, r));
			sleep(45);
		}
		syncExec(() -> {
			show(aP.x, aP.y);
			if(ring != null && !ring.isDisposed()) {
				ring.setVisible(false);
			}
		});
		sleep(60);
	}

	static void sleep(long aMS) {
		try {
			Thread.sleep(aMS);
		}
		catch(InterruptedException e) {
		}
	}

	static int[] circle(int aCX,int aCY,int aR) {
		int aN = Math.max(16, aR*2);
		int[] aP = new int[aN*2];
		for(int i = 0;i < aN;i++) {
			double a = 2*Math.PI*i/aN;
			aP[2*i] = aCX+(int)Math.round(aR*Math.cos(a));
			aP[2*i+1] = aCY+(int)Math.round(aR*Math.sin(a));
		}
		return aP;
	}

	Shell ownShell() {
		Shell aS = new Shell(tde.gui.shell, SWT.NO_TRIM | SWT.ON_TOP | SWT.TOOL | SWT.NO_FOCUS);
		aS.setData(AssistantDriver.OWN, Boolean.TRUE);
		aS.setBackground(tde.gui.colorsSwt.VIOLET);
		return aS;
	}

	//UI thread: a violet ring of radius aR around (aX, aY), under the arrow
	void showRing(int aX,int aY,int aR) {
		if(tde.gui.shell == null || tde.gui.shell.isDisposed()) {
			return;
		}
		if(ring == null || ring.isDisposed()) {
			ring = ownShell();
		}
		int aS = 2*aR+4;
		Region aReg = new Region(tde.gui.display);
		aReg.add(circle(aS/2, aS/2, aR));
		aReg.subtract(circle(aS/2, aS/2, Math.max(1, aR-2)));
		Region aOld = ring.getRegion();
		ring.setRegion(aReg);
		if(aOld != null && !aOld.isDisposed()) {
			aOld.dispose();
		}
		ring.setBounds(aX-aS/2, aY-aS/2, aS, aS);
		if(!ring.isVisible()) {
			ring.setVisible(true);
		}
		if(shell != null && !shell.isDisposed()) {
			shell.moveAbove(ring);
		}
	}

	/**
	 * A violet frame around aR (display coordinates), null: none (any thread)
	 */
	public void highlight(org.eclipse.swt.graphics.Rectangle aR) {
		syncExec(() -> {
			if(tde.gui.shell == null || tde.gui.shell.isDisposed()) {
				return;
			}
			if(aR == null) {
				if(frame != null && !frame.isDisposed()) {
					frame.setVisible(false);
				}
				return;
			}
			if(frame == null || frame.isDisposed()) {
				frame = ownShell();
			}
			int m = 3, t = 2;
			int w = aR.width+2*m, h = aR.height+2*m;
			Region aReg = new Region(tde.gui.display);
			aReg.add(0, 0, w, h);
			aReg.subtract(t, t, w-2*t, h-2*t);
			Region aOld = frame.getRegion();
			frame.setRegion(aReg);
			if(aOld != null && !aOld.isDisposed()) {
				aOld.dispose();
			}
			frame.setBounds(aR.x-m, aR.y-m, w, h);
			if(!frame.isVisible()) {
				frame.setVisible(true);
			}
			if(shell != null && !shell.isDisposed() && shell.isVisible()) {
				shell.moveAbove(frame);
			}
		});
	}

	/**
	 * Hidden (any thread); it starts again from the center of the window
	 */
	public void hide() {
		at = null;
		syncExec(() -> {
			for(Shell aS : new Shell[] {shell, frame, ring}) {
				if(aS != null && !aS.isDisposed()) {
					aS.setVisible(false);
				}
			}
		});
	}

	public void dispose() {
		for(Shell aS : new Shell[] {shell, frame, ring}) {
			if(aS != null && !aS.isDisposed()) {
				aS.dispose();
			}
		}
		shell = frame = ring = null;
	}
}
