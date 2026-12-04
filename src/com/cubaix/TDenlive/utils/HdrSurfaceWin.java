package com.cubaix.TDenlive.utils;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;

import org.eclipse.swt.widgets.Control;

/**
 * The HDR surface of Windows (see HdrSurface): a child window of the control (class STATIC: WM_NCHITTEST gives
 * HTTRANSPARENT, and disabled, so the mouse goes to the SWT control below it), covering it, presenting a flip model
 * DXGI swap chain of half floats (DXGI_FORMAT_R16G16B16A16_FLOAT) in the scRGB color space
 * (DXGI_COLOR_SPACE_RGB_FULL_G10_NONE_P709: linear BT.709, 1 = 80 nits), which the compositor of Windows shows in
 * HDR when HDR is on for the screen. The values of the application (sRGB curve extended above 1, 1 = SDR white) are
 * made linear and put at the SDR white of the screen (DisplayHdr.Info.sdrWhiteNits / 80), so that the SDR part of
 * the image matches the SDR drawing of the rest of the window. The image (points) is uploaded at its size into the
 * back buffer (ID3D11DeviceContext::UpdateSubresource) and stretched by DXGI to the pixels of the window. Direct3D 11
 * and DXGI by their COM vtables through the FFM API. UI thread only.
 */
class HdrSurfaceWin extends HdrSurface {
	static boolean failedWin = false;
	static final boolean _TRACE = false;

	static final String IID_DXGI_DEVICE = "54ec77fa-1377-44e6-8c32-88fd5f44c84c";
	static final String IID_FACTORY2 = "50c83a1c-e072-4c48-87b0-3630fa36a6d0";
	static final String IID_SWAPCHAIN3 = "94d99bdb-f1f8-4ab0-b236-7da0170edab1";
	static final String IID_TEXTURE2D = "6f15aaf2-d208-4e89-9ab4-489535d34f9c";
	//Vtable indexes
	static final int QI = 0, GET_PARENT = 6, DXGI_DEVICE_GET_ADAPTER = 7, FACTORY2_CREATE_SWAPCHAIN_FOR_HWND = 15;
	static final int SC_PRESENT = 8, SC_GET_BUFFER = 9, SC_RESIZE_BUFFERS = 13, SC3_SET_COLOR_SPACE1 = 38;
	static final int CTX_UPDATE_SUBRESOURCE = 48;
	static final int FORMAT_R16G16B16A16_FLOAT = 10, COLOR_SPACE_SCRGB = 1;
	static final int WS_CHILD = 0x40000000, WS_DISABLED = 0x08000000, WS_CLIPSIBLINGS = 0x04000000;
	static final int SWP_NOACTIVATE = 0x10, SW_HIDE = 0, SW_SHOWNA = 8;
	static final int SDR_CHECK_MS = 2000;

	static MethodHandle createWindowEx, destroyWindow, setWindowPos, showWindow, getClientRect, d3d11CreateDevice;

	final Control control;
	final MemorySegment parentHwnd, hwnd;
	MemorySegment device = MemorySegment.NULL, context = MemorySegment.NULL, factory = MemorySegment.NULL;
	MemorySegment swapChain = MemorySegment.NULL, swapChain3 = MemorySegment.NULL;
	MethodHandle updateSubresource;
	boolean broken = false;
	//First image presented: logged once (swap chain, color space and window placement worked)
	boolean presented = false;
	int bufW = -1, bufH = -1, winW = -1, winH = -1;
	//Pixels uploaded (half floats RGBA), written by all the cores
	MemorySegment pixels = null;
	//scRGB value of the SDR white
	float sdrScale = 1f;
	long sdrCheckMS = 0;

	HdrSurfaceWin(Control aControl, MemorySegment aParent, MemorySegment aHwnd) {
		super(MemorySegment.NULL, MemorySegment.NULL);
		control = aControl;
		parentHwnd = aParent;
		hwnd = aHwnd;
	}

	static synchronized void initWin() {
		if(d3d11CreateDevice != null) {
			return;
		}
		Linker aL = Linker.nativeLinker();
		Arena aG = Arena.global();
		SymbolLookup aUser = SymbolLookup.libraryLookup("user32.dll", aG);
		SymbolLookup aD3D = SymbolLookup.libraryLookup("d3d11.dll", aG);
		java.lang.foreign.AddressLayout P = ValueLayout.ADDRESS;
		ValueLayout.OfInt I = ValueLayout.JAVA_INT;
		createWindowEx = aL.downcallHandle(aUser.find("CreateWindowExW").orElseThrow()
				, FunctionDescriptor.of(P, I, P, P, I, I, I, I, I, P, P, P, P));
		destroyWindow = aL.downcallHandle(aUser.find("DestroyWindow").orElseThrow(), FunctionDescriptor.of(I, P));
		setWindowPos = aL.downcallHandle(aUser.find("SetWindowPos").orElseThrow(), FunctionDescriptor.of(I, P, P, I, I, I, I, I));
		showWindow = aL.downcallHandle(aUser.find("ShowWindow").orElseThrow(), FunctionDescriptor.of(I, P, I));
		getClientRect = aL.downcallHandle(aUser.find("GetClientRect").orElseThrow(), FunctionDescriptor.of(I, P, P));
		//Last: initWin() done
		d3d11CreateDevice = aL.downcallHandle(aD3D.find("D3D11CreateDevice").orElseThrow()
				, FunctionDescriptor.of(I, P, I, P, I, P, I, I, P, P, P));
	}

	/** An HDR surface over aControl, null if not possible here */
	static HdrSurface createWin(Control aControl) {
		if(failedWin || aControl == null || aControl.isDisposed()) {
			return null;
		}
		HdrSurfaceWin aS = null;
		try {
			initWin();
			long aParentId = Control.class.getField("handle").getLong(aControl);
			if(aParentId == 0) {
				failedWin = true;
				return null;
			}
			MemorySegment aParent = MemorySegment.ofAddress(aParentId);
			MemorySegment aHwnd;
			try(Arena aA = Arena.ofConfined()) {
				aHwnd = (MemorySegment)createWindowEx.invokeExact(0, aA.allocateFrom("STATIC", StandardCharsets.UTF_16LE)
						, aA.allocateFrom("", StandardCharsets.UTF_16LE), WS_CHILD | WS_DISABLED | WS_CLIPSIBLINGS
						, 0, 0, 1, 1, aParent, MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL);
			}
			if(aHwnd.equals(MemorySegment.NULL)) {
				failedWin = true;
				return null;
			}
			aS = new HdrSurfaceWin(aControl, aParent, aHwnd);
			aS.createDevice();
			final HdrSurfaceWin aF = aS;
			aControl.addListener(org.eclipse.swt.SWT.Dispose, e -> aF.dispose());
			System.err.println("HDR surface (Windows): child window and Direct3D 11 device created");
			return aS;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			failedWin = true;
			if(aS != null) {
				aS.dispose();
			}
			return null;
		}
	}

	/** Direct3D 11 device and its context, DXGI factory of its adapter */
	void createDevice() throws Throwable {
		try(Arena aA = Arena.ofConfined()) {
			MemorySegment aDev = aA.allocate(ValueLayout.ADDRESS), aCtx = aA.allocate(ValueLayout.ADDRESS);
			//Default adapter, hardware, BGRA support, SDK version 7
			int aHr = (int)d3d11CreateDevice.invokeExact(MemorySegment.NULL, 1, MemorySegment.NULL, 0x20, MemorySegment.NULL, 0, 7
					, aDev, MemorySegment.NULL, aCtx);
			check(aHr, "D3D11CreateDevice");
			device = aDev.get(ValueLayout.ADDRESS, 0);
			context = aCtx.get(ValueLayout.ADDRESS, 0);
			MemorySegment aPP = aA.allocate(ValueLayout.ADDRESS);
			check(DisplayHdr.call(device, QI, FD_QI, DisplayHdr.guid(aA, IID_DXGI_DEVICE), aPP), "IDXGIDevice");
			MemorySegment aDxgiDev = aPP.get(ValueLayout.ADDRESS, 0);
			MemorySegment aAdapter = MemorySegment.NULL;
			try {
				check(DisplayHdr.call(aDxgiDev, DXGI_DEVICE_GET_ADAPTER, FD_PTR, aPP), "GetAdapter");
				aAdapter = aPP.get(ValueLayout.ADDRESS, 0);
				check(DisplayHdr.call(aAdapter, GET_PARENT, FD_QI, DisplayHdr.guid(aA, IID_FACTORY2), aPP), "IDXGIFactory2");
				factory = aPP.get(ValueLayout.ADDRESS, 0);
			}
			finally {
				DisplayHdr.release(aAdapter);
				DisplayHdr.release(aDxgiDev);
			}
			updateSubresource = Linker.nativeLinker().downcallHandle(DisplayHdr.method(context, CTX_UPDATE_SUBRESOURCE)
					, FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS
							, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
		}
	}

	static final FunctionDescriptor FD_QI = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS);
	static final FunctionDescriptor FD_PTR = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS);

	static void check(int aHr, String aWhat) {
		if(aHr < 0) {
			throw new IllegalStateException(aWhat+" failed: 0x"+Integer.toHexString(aHr));
		}
	}

	/** Swap chain of aW x aH pixels created, or its buffers resized */
	void sizeSwapChain(int aW, int aH) throws Throwable {
		if(aW == bufW && aH == bufH && !swapChain.equals(MemorySegment.NULL)) {
			return;
		}
		try(Arena aA = Arena.ofConfined()) {
			if(swapChain.equals(MemorySegment.NULL)) {
				//DXGI_SWAP_CHAIN_DESC1
				MemorySegment aD = aA.allocate(48, 8);
				aD.set(ValueLayout.JAVA_INT, 0, aW);
				aD.set(ValueLayout.JAVA_INT, 4, aH);
				aD.set(ValueLayout.JAVA_INT, 8, FORMAT_R16G16B16A16_FLOAT);
				aD.set(ValueLayout.JAVA_INT, 12, 0);//Stereo
				aD.set(ValueLayout.JAVA_INT, 16, 1);//SampleDesc.Count
				aD.set(ValueLayout.JAVA_INT, 20, 0);//SampleDesc.Quality
				aD.set(ValueLayout.JAVA_INT, 24, 0x20);//DXGI_USAGE_RENDER_TARGET_OUTPUT
				aD.set(ValueLayout.JAVA_INT, 28, 2);//BufferCount
				aD.set(ValueLayout.JAVA_INT, 32, 0);//DXGI_SCALING_STRETCH
				aD.set(ValueLayout.JAVA_INT, 36, 4);//DXGI_SWAP_EFFECT_FLIP_DISCARD
				aD.set(ValueLayout.JAVA_INT, 40, 0);//DXGI_ALPHA_MODE_UNSPECIFIED
				aD.set(ValueLayout.JAVA_INT, 44, 0);//Flags
				MemorySegment aPP = aA.allocate(ValueLayout.ADDRESS);
				check(DisplayHdr.call(factory, FACTORY2_CREATE_SWAPCHAIN_FOR_HWND
						, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS
								, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
						, device, hwnd, aD, MemorySegment.NULL, MemorySegment.NULL, aPP), "CreateSwapChainForHwnd");
				swapChain = aPP.get(ValueLayout.ADDRESS, 0);
				check(DisplayHdr.call(swapChain, QI, FD_QI, DisplayHdr.guid(aA, IID_SWAPCHAIN3), aPP), "IDXGISwapChain3");
				swapChain3 = aPP.get(ValueLayout.ADDRESS, 0);
			}
			else {
				//Count and format kept
				check(DisplayHdr.call(swapChain, SC_RESIZE_BUFFERS, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS
						, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)
						, 0, aW, aH, 0, 0), "ResizeBuffers");
			}
			check(DisplayHdr.call(swapChain3, SC3_SET_COLOR_SPACE1, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS
					, ValueLayout.JAVA_INT), COLOR_SPACE_SCRGB), "SetColorSpace1");
		}
		bufW = aW;
		bufH = aH;
		pixels = Arena.ofAuto().allocate(aW*8L*aH, 16);
	}

	/** The child window over the whole image: aW x aH points at the top left corner of the control */
	void placeWindow(int aW, int aH) throws Throwable {
		int aPW = aW, aPH = aH;
		try(Arena aA = Arena.ofConfined()) {
			MemorySegment aR = aA.allocate(16, 4);
			org.eclipse.swt.graphics.Rectangle aCA = control instanceof org.eclipse.swt.widgets.Scrollable aSc ? aSc.getClientArea()
					: new org.eclipse.swt.graphics.Rectangle(0, 0, control.getSize().x, control.getSize().y);
			if((int)getClientRect.invokeExact(parentHwnd, aR) != 0 && aCA.width > 0 && aCA.height > 0) {
				//Pixels of the screen per point
				double aSX = aR.get(ValueLayout.JAVA_INT, 8)/(double)aCA.width;
				double aSY = aR.get(ValueLayout.JAVA_INT, 12)/(double)aCA.height;
				aPW = (int)Math.round(aW*aSX);
				aPH = (int)Math.round(aH*aSY);
			}
		}
		if(aPW == winW && aPH == winH) {
			return;
		}
		winW = aPW;
		winH = aPH;
		//HWND_TOP (NULL): above the other children of the control
		int aRes = (int)setWindowPos.invokeExact(hwnd, MemorySegment.NULL, 0, 0, aPW, aPH, SWP_NOACTIVATE);
	}

	/** scRGB value of the SDR white of the screen of the control, read again every SDR_CHECK_MS */
	void updateSdrScale() {
		long aNow = System.currentTimeMillis();
		if(aNow-sdrCheckMS < SDR_CHECK_MS) {
			return;
		}
		sdrCheckMS = aNow;
		DisplayHdr.Info aI = DisplayHdr.query(control.getShell());
		float aS = aI != null && aI.sdrWhiteNits > 0 ? (float)(aI.sdrWhiteNits/80) : 1f;
		if(aS != sdrScale) {
			sdrScale = aS;
			System.err.println("HDR surface (Windows): SDR white "+(aI != null ? aI.sdrWhiteNits : 0)+" nits, scRGB "+aS);
		}
	}

	//sRGB curve -> linear for the values 0..1, interpolated
	static final int LIN_N = 4096;
	static final float[] LIN = new float[LIN_N+2];
	static {
		for(int i = 0;i <= LIN_N+1;i++) {
			LIN[i] = (float)toLinear(i/(double)LIN_N);
		}
	}

	static double toLinear(double aV) {
		return aV <= 0.04045 ? aV/12.92 : Math.pow((aV+0.055)/1.055, 2.4);
	}

	static float linear(float aV) {
		if(!(aV > 0f)) {
			return 0f;
		}
		if(aV >= 1f) {
			return (float)toLinear(aV);
		}
		float aF = aV*LIN_N;
		int aI = (int)aF;
		aF -= aI;
		return LIN[aI]+(LIN[aI+1]-LIN[aI])*aF;
	}

	@Override
	public void show(float[] aRGB, int aW, int aH) {
		if(broken || disposed || aW <= 0 || aH <= 0) {
			return;
		}
		try(Arena aA = Arena.ofConfined()) {
			updateSdrScale();
			sizeSwapChain(aW, aH);
			placeWindow(aW, aH);
			final MemorySegment aBytes = pixels;
			final float aK = sdrScale;
			final long aBpr = aW*8L;
			//Half floats RGBA, linear, the SDR white at aK, lines on all the cores
			Par.rows(aH, (aY0, aY1) -> {
				short[] aRow = new short[aW*4];
				short aOne = Float.floatToFloat16(1f);
				for(int y = aY0;y < aY1;y++) {
					int aI = y*aW*3;
					for(int x = 0;x < aW;x++) {
						aRow[4*x] = Float.floatToFloat16(linear(aRGB[aI++])*aK);
						aRow[4*x+1] = Float.floatToFloat16(linear(aRGB[aI++])*aK);
						aRow[4*x+2] = Float.floatToFloat16(linear(aRGB[aI++])*aK);
						aRow[4*x+3] = aOne;
					}
					MemorySegment.copy(aRow, 0, aBytes, ValueLayout.JAVA_SHORT, y*aBpr, aRow.length);
				}
			});
			MemorySegment aPP = aA.allocate(ValueLayout.ADDRESS);
			check(DisplayHdr.call(swapChain, SC_GET_BUFFER, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS
					, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS), 0, DisplayHdr.guid(aA, IID_TEXTURE2D), aPP), "GetBuffer");
			MemorySegment aTex = aPP.get(ValueLayout.ADDRESS, 0);
			try {
				updateSubresource.invokeExact(context, aTex, 0, MemorySegment.NULL, aBytes, (int)aBpr, 0);
			}
			finally {
				DisplayHdr.release(aTex);
			}
			//No wait for the vertical blank: the UI thread goes on
			check(DisplayHdr.call(swapChain, SC_PRESENT, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS
					, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT), 0, 0), "Present");
			if(!presented) {
				presented = true;
				System.err.println("HDR surface (Windows): first image presented, "+aW+" x "+aH+" points, window "+winW+" x "+winH+" pixels");
			}
			if(hidden) {
				hidden = false;
				int aRes = (int)showWindow.invokeExact(hwnd, SW_SHOWNA);
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			broken = true;
			hide();
		}
	}

	/**
	 * The child window covers the client area of the control, whose WS_CLIPCHILDREN (SWT composites) takes it out
	 * of its update region: a redraw() gets no paint event while it is shown (the monitor froze on its HDR image)
	 */
	@Override
	public boolean blocksPaint() {
		return !hidden && !disposed;
	}

	@Override
	public void hide() {
		if(hidden || disposed) {
			return;
		}
		hidden = true;
		try {
			int aRes = (int)showWindow.invokeExact(hwnd, SW_HIDE);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	@Override
	public void dispose() {
		if(disposed) {
			return;
		}
		disposed = true;
		hidden = true;
		DisplayHdr.release(swapChain3);
		DisplayHdr.release(swapChain);
		DisplayHdr.release(factory);
		DisplayHdr.release(context);
		DisplayHdr.release(device);
		swapChain3 = swapChain = factory = context = device = MemorySegment.NULL;
		pixels = null;
		try {
			int aRes = (int)destroyWindow.invokeExact(hwnd);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	@Override
	public boolean isUsable() {
		return !broken && !disposed;
	}
}
