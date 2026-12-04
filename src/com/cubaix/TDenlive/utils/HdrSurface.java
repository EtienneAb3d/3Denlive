package com.cubaix.TDenlive.utils;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

import org.eclipse.swt.widgets.Control;

/**
 * An HDR (EDR) surface over a control of SWT, which only draws in 8 bits: the image given (float RGB on the sRGB
 * curve extended above 1, 1 = the SDR white, the values of the float images of the application) is shown with its
 * values above 1 in the headroom of the screen.
 * <p>
 * macOS only (Objective-C / Core Animation through the FFM API, no SWT internal API at compile time): a CALayer added
 * as a sublayer of the layer of the NSView of the control, covering it, with wantsExtendedDynamicRangeContent and
 * the high dynamic range preferred; its contents = a CGImage of half floats in the extended sRGB color space. A layer
 * gets no event: the mouse and the keyboard still go to the SWT control below it. UI thread only.
 * <p>
 * Windows: HdrSurfaceWin (child window with a DXGI swap chain in scRGB).
 * <p>
 * create() gives null where it is not possible (other systems, failure); the callers keep their SWT drawing then.
 */
public class HdrSurface {
	static final boolean MAC = System.getProperty("os.name", "").toLowerCase().contains("mac");
	static final boolean WIN = System.getProperty("os.name", "").toLowerCase().contains("win");
	static boolean failed = false;
	static final boolean _TRACE = false;

	final MemorySegment view;
	final MemorySegment layer;
	boolean hidden = true;
	int lastW = -1, lastH = -1;

	HdrSurface(MemorySegment aView, MemorySegment aLayer) {
		view = aView;
		layer = aLayer;
	}

	/** An HDR surface over aControl, null if not possible here */
	public static HdrSurface create(Control aControl) {
		if(WIN) {
			return HdrSurfaceWin.createWin(aControl);
		}
		if(!MAC || failed || aControl == null || aControl.isDisposed()) {
			return null;
		}
		try {
			init();
			long aViewId = nativeView(aControl);
			if(aViewId == 0) {
				failed = true;
				return null;
			}
			MemorySegment aView = MemorySegment.ofAddress(aViewId);
			try(Arena aA = Arena.ofConfined()) {
				msgVoidBool.invokeExact(aView, sel(aA, "setWantsLayer:"), true);
				MemorySegment aParent = send(aView, sel(aA, "layer"));
				if(aParent.equals(MemorySegment.NULL)) {
					failed = true;
					return null;
				}
				//Owned (+1), released by dispose()
				MemorySegment aLayer = send(cls(aA, "CALayer"), sel(aA, "new"));
				if(responds(aA, aLayer, "setWantsExtendedDynamicRangeContent:")) {
					msgVoidBool.invokeExact(aLayer, sel(aA, "setWantsExtendedDynamicRangeContent:"), true);
				}
				if(responds(aA, aLayer, "setPreferredDynamicRange:") && !dynamicRangeHigh.equals(MemorySegment.NULL)) {
					msgVoidPtr.invokeExact(aLayer, sel(aA, "setPreferredDynamicRange:"), dynamicRangeHigh);
				}
				msgVoidBool.invokeExact(aLayer, sel(aA, "setHidden:"), true);
				msgVoidBool.invokeExact(aLayer, sel(aA, "setOpaque:"), true);
				//The image fills the layer, sampled bilinearly when the screen has more pixels (Retina)
				msgVoidPtr.invokeExact(aLayer, sel(aA, "setContentsGravity:"), nsString(aA, "resize"));
				//Above everything the control draws
				msgVoidDouble.invokeExact(aLayer, sel(aA, "setZPosition:"), 1000.0);
				msgVoidPtr.invokeExact(aParent, sel(aA, "addSublayer:"), aLayer);
				HdrSurface aS = new HdrSurface(aView, aLayer);
				aControl.addListener(org.eclipse.swt.SWT.Dispose, e -> aS.dispose());
				if(_TRACE) {
					System.err.println("HdrSurface: layer added, EDR "+responds(aA, aLayer, "setWantsExtendedDynamicRangeContent:")
							+", preferred range "+responds(aA, aLayer, "setPreferredDynamicRange:"));
				}
				return aS;
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			failed = true;
			return null;
		}
	}

	/**
	 * aRGB (aW x aH pixels, 3 floats each, lines from the top, opaque) shown over the control at its top left corner
	 * aW x aH points (the client area)
	 */
	public void show(float[] aRGB, int aW, int aH) {
		if(failed || aW <= 0 || aH <= 0) {
			return;
		}
		try(Arena aA = Arena.ofConfined()) {
			long aBpr = aW*8L;
			long aLen = aBpr*aH;
			MemorySegment aData = (MemorySegment)cfDataCreateMutable.invokeExact(MemorySegment.NULL, 0L);
			cfDataSetLength.invokeExact(aData, aLen);
			MemorySegment aBytes = ((MemorySegment)cfDataGetMutableBytePtr.invokeExact(aData)).reinterpret(aLen);
			//Half floats RGBA (premultiplied alpha = 1), little endian, lines on all the cores
			Par.rows(aH, (aY0, aY1) -> {
				short[] aRow = new short[aW*4];
				short aOne = Float.floatToFloat16(1f);
				for(int y = aY0;y < aY1;y++) {
					int aI = y*aW*3;
					for(int x = 0;x < aW;x++) {
						aRow[4*x] = Float.floatToFloat16(aRGB[aI++]);
						aRow[4*x+1] = Float.floatToFloat16(aRGB[aI++]);
						aRow[4*x+2] = Float.floatToFloat16(aRGB[aI++]);
						aRow[4*x+3] = aOne;
					}
					MemorySegment.copy(aRow, 0, aBytes, ValueLayout.JAVA_SHORT, y*aBpr, aRow.length);
				}
			});
			MemorySegment aProv = (MemorySegment)cgDataProviderCreateWithCFData.invokeExact(aData);
			cfRelease.invokeExact(aData);
			//kCGImageAlphaPremultipliedLast | kCGBitmapFloatComponents | kCGBitmapByteOrder16Little
			int aInfo = 1 | (1 << 8) | (1 << 12);
			MemorySegment aImg = (MemorySegment)cgImageCreate.invokeExact((long)aW, (long)aH, 16L, 64L, aBpr, colorSpace
					, aInfo, aProv, MemorySegment.NULL, true, 0);
			cgDataProviderRelease.invokeExact(aProv);
			if(aImg.equals(MemorySegment.NULL)) {
				return;
			}
			MemorySegment aTr = cls(aA, "CATransaction");
			send(aTr, sel(aA, "begin"));
			//No implicit animation (fade of the contents, move of the frame)
			msgVoidBool.invokeExact(aTr, sel(aA, "setDisableActions:"), true);
			if(aW != lastW || aH != lastH) {
				lastW = aW;
				lastH = aH;
				MemorySegment aR = aA.allocate(CGRECT);
				aR.set(ValueLayout.JAVA_DOUBLE, 0, 0.0);
				aR.set(ValueLayout.JAVA_DOUBLE, 8, 0.0);
				aR.set(ValueLayout.JAVA_DOUBLE, 16, (double)aW);
				aR.set(ValueLayout.JAVA_DOUBLE, 24, (double)aH);
				msgVoidRect.invokeExact(layer, sel(aA, "setFrame:"), aR);
			}
			msgVoidPtr.invokeExact(layer, sel(aA, "setContents:"), aImg);
			if(hidden) {
				hidden = false;
				msgVoidBool.invokeExact(layer, sel(aA, "setHidden:"), false);
			}
			send(aTr, sel(aA, "commit"));
			cgImageRelease.invokeExact(aImg);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			failed = true;
		}
	}

	/** The control shown again (its SWT drawing) */
	public void hide() {
		if(hidden || failed) {
			return;
		}
		hidden = true;
		try(Arena aA = Arena.ofConfined()) {
			MemorySegment aTr = cls(aA, "CATransaction");
			send(aTr, sel(aA, "begin"));
			msgVoidBool.invokeExact(aTr, sel(aA, "setDisableActions:"), true);
			msgVoidBool.invokeExact(layer, sel(aA, "setHidden:"), true);
			//Its image freed
			msgVoidPtr.invokeExact(layer, sel(aA, "setContents:"), MemorySegment.NULL);
			send(aTr, sel(aA, "commit"));
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	public boolean isShown() {
		return !hidden;
	}

	/**
	 * True while the surface keeps the control from getting its paint events (Windows: a child window over its whole
	 * client area, clipped out of its update region); the caller then paints by itself (MonitorGUI.redrawCanvas())
	 */
	public boolean blocksPaint() {
		return false;
	}

	boolean disposed = false;

	public void dispose() {
		if(disposed) {
			return;
		}
		disposed = true;
		try(Arena aA = Arena.ofConfined()) {
			send(layer, sel(aA, "removeFromSuperlayer"));
			send(layer, sel(aA, "release"));
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	/** True while the surface can still be used */
	public boolean isUsable() {
		return !failed && !disposed;
	}

	/**
	 * What aDraw draws with a GC of SWT (client area coordinates, aW x aH) composed over aBuf (float RGB, 3 per pixel):
	 * drawn once on black and once on white (a GC of SWT does not write the alpha of an image on macOS, nor GDI), alpha =
	 * 1 - (white - black), color = black / alpha. UI thread.
	 */
	public static void composeSwt(org.eclipse.swt.widgets.Display aDisplay, float[] aBuf, int aW, int aH
			, java.util.function.Consumer<org.eclipse.swt.graphics.GC> aDraw) {
		int[][] aPix = new int[2][];
		org.eclipse.swt.graphics.PaletteData aPal = null;
		for(int k = 0;k < 2;k++) {
			org.eclipse.swt.graphics.Image aI = new org.eclipse.swt.graphics.Image(aDisplay, aW, aH);
			org.eclipse.swt.graphics.GC aGC = new org.eclipse.swt.graphics.GC(aI);
			try {
				aGC.setBackground(aDisplay.getSystemColor(k == 0 ? org.eclipse.swt.SWT.COLOR_BLACK : org.eclipse.swt.SWT.COLOR_WHITE));
				aGC.fillRectangle(0, 0, aW, aH);
				aGC.setAntialias(org.eclipse.swt.SWT.ON);
				aGC.setTextAntialias(org.eclipse.swt.SWT.ON);
				aDraw.accept(aGC);
			}
			finally {
				aGC.dispose();
			}
			org.eclipse.swt.graphics.ImageData aID = aI.getImageData();
			aI.dispose();
			aPal = aID.palette;
			aPix[k] = new int[aW*aH];
			for(int y = 0;y < aH;y++) {
				aID.getPixels(0, y, aW, aPix[k], y*aW);
			}
		}
		final int aRM = aPal.redMask, aGM = aPal.greenMask, aBM = aPal.blueMask;
		final int aRS = Integer.numberOfTrailingZeros(aRM), aGS = Integer.numberOfTrailingZeros(aGM), aBS = Integer.numberOfTrailingZeros(aBM);
		final int[] aB = aPix[0], aWh = aPix[1];
		Par.rows(aH, (aY0, aY1) -> {
			for(int p = aY0*aW;p < aY1*aW;p++) {
				int aPB = aB[p], aPW = aWh[p];
				if(aPB == aPW && ((aPB & aRM) >>> aRS) == 0 && ((aPB & aGM) >>> aGS) == 0 && ((aPB & aBM) >>> aBS) == 0) {
					continue;
				}
				float aRb = ((aPB & aRM) >>> aRS)/255f, aGb = ((aPB & aGM) >>> aGS)/255f, aBb = ((aPB & aBM) >>> aBS)/255f;
				float aRw = ((aPW & aRM) >>> aRS)/255f, aGw = ((aPW & aGM) >>> aGS)/255f, aBw = ((aPW & aBM) >>> aBS)/255f;
				float aA = 1f-Math.max(aRw-aRb, Math.max(aGw-aGb, aBw-aBb));
				if(aA <= 0.002f) {
					continue;
				}
				aA = Math.min(1f, aA);
				int aO = p*3;
				aBuf[aO] = Math.min(1f, aRb/aA)*aA+aBuf[aO]*(1f-aA);
				aBuf[aO+1] = Math.min(1f, aGb/aA)*aA+aBuf[aO+1]*(1f-aA);
				aBuf[aO+2] = Math.min(1f, aBb/aA)*aA+aBuf[aO+2]*(1f-aA);
			}
		});
	}

	//------------------------------------------------------------------ Native

	static final MemoryLayout CGRECT = MemoryLayout.structLayout(ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE
			, ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE);
	static MethodHandle getClass, selName, msgPtr, msgVoidPtr, msgVoidBool, msgVoidDouble, msgVoidRect, msgResponds, msgPtrPtr;
	static MethodHandle cfDataCreateMutable, cfDataSetLength, cfDataGetMutableBytePtr, cfRelease;
	static MethodHandle cgDataProviderCreateWithCFData, cgDataProviderRelease, cgImageCreate, cgImageRelease;
	static MemorySegment colorSpace = MemorySegment.NULL, dynamicRangeHigh = MemorySegment.NULL;

	static synchronized void init() throws Throwable {
		if(msgPtr != null) {
			return;
		}
		Linker aL = Linker.nativeLinker();
		Arena aG = Arena.global();
		SymbolLookup aObjc = SymbolLookup.libraryLookup("/usr/lib/libobjc.A.dylib", aG);
		SymbolLookup aCF = SymbolLookup.libraryLookup("/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation", aG);
		SymbolLookup aCG = SymbolLookup.libraryLookup("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics", aG);
		SymbolLookup aQC = SymbolLookup.libraryLookup("/System/Library/Frameworks/QuartzCore.framework/QuartzCore", aG);
		java.lang.foreign.AddressLayout P = ValueLayout.ADDRESS;
		ValueLayout J = ValueLayout.JAVA_LONG;
		getClass = aL.downcallHandle(aObjc.find("objc_getClass").orElseThrow(), FunctionDescriptor.of(P, P));
		selName = aL.downcallHandle(aObjc.find("sel_registerName").orElseThrow(), FunctionDescriptor.of(P, P));
		MemorySegment aSend = aObjc.find("objc_msgSend").orElseThrow();
		msgVoidPtr = aL.downcallHandle(aSend, FunctionDescriptor.ofVoid(P, P, P));
		msgVoidBool = aL.downcallHandle(aSend, FunctionDescriptor.ofVoid(P, P, ValueLayout.JAVA_BOOLEAN));
		msgVoidDouble = aL.downcallHandle(aSend, FunctionDescriptor.ofVoid(P, P, ValueLayout.JAVA_DOUBLE));
		msgVoidRect = aL.downcallHandle(aSend, FunctionDescriptor.ofVoid(P, P, CGRECT));
		msgPtrPtr = aL.downcallHandle(aSend, FunctionDescriptor.of(P, P, P, P));
		msgResponds = aL.downcallHandle(aSend, FunctionDescriptor.of(ValueLayout.JAVA_BOOLEAN, P, P, P));
		cfDataCreateMutable = aL.downcallHandle(aCF.find("CFDataCreateMutable").orElseThrow(), FunctionDescriptor.of(P, P, J));
		cfDataSetLength = aL.downcallHandle(aCF.find("CFDataSetLength").orElseThrow(), FunctionDescriptor.ofVoid(P, J));
		cfDataGetMutableBytePtr = aL.downcallHandle(aCF.find("CFDataGetMutableBytePtr").orElseThrow(), FunctionDescriptor.of(P, P));
		cfRelease = aL.downcallHandle(aCF.find("CFRelease").orElseThrow(), FunctionDescriptor.ofVoid(P));
		cgDataProviderCreateWithCFData = aL.downcallHandle(aCG.find("CGDataProviderCreateWithCFData").orElseThrow(), FunctionDescriptor.of(P, P));
		cgDataProviderRelease = aL.downcallHandle(aCG.find("CGDataProviderRelease").orElseThrow(), FunctionDescriptor.ofVoid(P));
		cgImageCreate = aL.downcallHandle(aCG.find("CGImageCreate").orElseThrow(), FunctionDescriptor.of(P
				, J, J, J, J, J, P, ValueLayout.JAVA_INT, P, P, ValueLayout.JAVA_BOOLEAN, ValueLayout.JAVA_INT));
		cgImageRelease = aL.downcallHandle(aCG.find("CGImageRelease").orElseThrow(), FunctionDescriptor.ofVoid(P));
		MethodHandle aCsCreate = aL.downcallHandle(aCG.find("CGColorSpaceCreateWithName").orElseThrow(), FunctionDescriptor.of(P, P));
		//const CFStringRef variables: their value
		MemorySegment aName = aCG.find("kCGColorSpaceExtendedSRGB").orElseThrow().reinterpret(8).get(P, 0);
		colorSpace = (MemorySegment)aCsCreate.invokeExact(aName);
		if(colorSpace.equals(MemorySegment.NULL)) {
			throw new IllegalStateException("No extended sRGB color space");
		}
		dynamicRangeHigh = aQC.find("CADynamicRangeHigh").map(s -> s.reinterpret(8).get(P, 0)).orElse(MemorySegment.NULL);
		//Last: init() done
		msgPtr = aL.downcallHandle(aSend, FunctionDescriptor.of(P, P, P));
	}

	/** NSView of aControl (`view.id` of SWT Cocoa), 0 if unknown */
	static long nativeView(Control aControl) {
		try {
			java.lang.reflect.Field aF = Control.class.getDeclaredField("view");
			aF.setAccessible(true);
			Object aV = aF.get(aControl);
			return aV == null ? 0 : aV.getClass().getField("id").getLong(aV);
		}
		catch(Throwable t) {
			return 0;
		}
	}

	static MemorySegment sel(Arena aA, String aName) throws Throwable {
		return (MemorySegment)selName.invokeExact(aA.allocateFrom(aName));
	}

	static MemorySegment cls(Arena aA, String aName) throws Throwable {
		return (MemorySegment)getClass.invokeExact(aA.allocateFrom(aName));
	}

	static MemorySegment send(MemorySegment aObj, MemorySegment aSel) throws Throwable {
		return (MemorySegment)msgPtr.invokeExact(aObj, aSel);
	}

	static boolean responds(Arena aA, MemorySegment aObj, String aSel) throws Throwable {
		return (boolean)msgResponds.invokeExact(aObj, sel(aA, "respondsToSelector:"), sel(aA, aSel));
	}

	/** An autoreleased NSString (kept by the receiver of the message it is passed to) */
	static MemorySegment nsString(Arena aA, String aS) throws Throwable {
		return (MemorySegment)msgPtrPtr.invokeExact(cls(aA, "NSString"), sel(aA, "stringWithUTF8String:"), (MemorySegment)aA.allocateFrom(aS));
	}
}
