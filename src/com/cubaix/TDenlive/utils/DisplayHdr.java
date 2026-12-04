package com.cubaix.TDenlive.utils;

import java.io.File;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Files;

import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Monitor;
import org.eclipse.swt.widgets.Shell;

/**
 * HDR capacities of the display holding a window, read without any SWT internal API at compile time (the code is
 * compiled with the Linux SWT), UI thread only:
 * <ul>
 * <li>macOS: EDR of the NSScreen of the window (Objective-C runtime through the FFM API): headrooms, the SDR white of
 * the screen being 1 (`potential`: largest, `current`: now, depends on the brightness);</li>
 * <li>Windows: DXGI (COM through the FFM API), IDXGIOutput6::GetDesc1 of the output of the HMONITOR of the window:
 * `maxNits`, HDR on when its color space is the PQ one (`hdrActive`);</li>
 * <li>Linux: the EDID of the connected connectors (/sys/class/drm/*&#47;edid), HDR Static Metadata block of the
 * CTA-861 extension (EOTF PQ / HLG, desired max luminance 50 x 2^(CV / 32) nits); the screen of the window is the
 * connector whose native resolution is the size of its monitor (the only connected one otherwise); whether the
 * system has HDR on is not known.</li>
 * </ul>
 * query() gives null when nothing is known
 */
public class DisplayHdr {
	/** Capacities of a screen */
	public static class Info {
		/** Name of the screen ("" if unknown) */
		public String name = "";
		/** Largest headroom over the SDR white of the screen (0: unknown, 1: SDR screen) - macOS */
		public double potential = 0;
		/** Headroom given now (0: unknown) - macOS */
		public double current = 0;
		/** Largest luminance in nits (0: unknown) - Windows, Linux */
		public double maxNits = 0;
		/** True if the screen can show HDR */
		public boolean hdrCapable = false;
		/** HDR on in the system (null: unknown) */
		public Boolean hdrActive = null;
		/**
		 * The system can send HDR to the screen (graphics card, driver, connection; null: unknown) - Windows: the
		 * advancedColorSupported of DISPLAYCONFIG_GET_ADVANCED_COLOR_INFO; false: no HDR switch in the settings even
		 * for a screen that announces HDR
		 */
		public Boolean hdrSupported = null;
		/** True: read from the EDID of the screen (what it says it can do) */
		public boolean fromEdid = false;
		/** True: the screen holding the window given (queryAll()) */
		public boolean main = false;
		/** Luminance of the SDR white in nits, set by the system for the SDR content of an HDR screen (0: unknown) - Windows */
		public double sdrWhiteNits = 0;
		/** True: HDR capable and supported here, only off in the system (to switch on in its display settings) */
		public boolean canSwitchOn() {
			return hdrCapable && Boolean.FALSE.equals(hdrActive) && !Boolean.FALSE.equals(hdrSupported);
		}

		/** GDI name of the screen ("\\\\.\\DISPLAY1") - Windows */
		String gdiName = "";

		/**
		 * Largest headroom over the SDR white that can be shown now (1: SDR, 0: unknown): macOS its potential, Windows
		 * with HDR on the largest luminance / the SDR white (80 nits when unknown), 1 with HDR off
		 */
		public double headroom() {
			if(Boolean.FALSE.equals(hdrSupported) && potential <= 0) {
				return 1;
			}
			if(potential > 0) {
				return potential;
			}
			if(hdrActive != null && !hdrActive) {
				return 1;
			}
			if(hdrActive != null && maxNits > 0) {
				return Math.max(1, maxNits/(sdrWhiteNits > 0 ? sdrWhiteNits : 80));
			}
			return 0;
		}
	}

	static final String OS = System.getProperty("os.name", "").toLowerCase();
	static final boolean MAC = OS.contains("mac"), WIN = OS.contains("win"), LINUX = OS.contains("linux");
	static boolean failed = false;

	/** Capacities of the screen holding aShell, null if not known here */
	public static Info query(Shell aShell) {
		if(failed) {
			return null;
		}
		try {
			if(MAC) {
				return queryMac(aShell);
			}
			if(WIN) {
				return queryWin(aShell);
			}
			if(LINUX) {
				return queryLinux(aShell);
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			failed = true;
		}
		return null;
	}

	/**
	 * Capacities of every screen connected (macOS: the NSScreens, Windows: the DXGI outputs attached to the desktop,
	 * Linux: the connectors with an EDID), the one holding aShell marked `main`; empty if nothing is known here
	 */
	public static java.util.List<Info> queryAll(Shell aShell) {
		if(!failed) {
			try {
				if(MAC) {
					return listMac(aShell);
				}
				if(WIN) {
					return listWin(aShell);
				}
				if(LINUX) {
					return listLinux(aShell);
				}
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				failed = true;
			}
		}
		return new java.util.ArrayList<Info>();
	}

	static Info mainOf(java.util.List<Info> aL) {
		for(Info aI : aL) {
			if(aI.main) {
				return aI;
			}
		}
		return null;
	}

	/** Native field aName (long) of the shell (NSWindow id on macOS: `window.id`, HWND on Windows: `handle`) */
	static long nativeField(Shell aShell,String aName) {
		try {
			if(aShell == null || aShell.isDisposed()) {
				return 0;
			}
			if("handle".equals(aName)) {
				return Shell.class.getField("handle").getLong(aShell);
			}
			java.lang.reflect.Field aF = Shell.class.getDeclaredField(aName);
			aF.setAccessible(true);
			Object aW = aF.get(aShell);
			return aW == null ? 0 : aW.getClass().getField("id").getLong(aW);
		}
		catch(Throwable t) {
			return 0;
		}
	}

	//------------------------------------------------------------------ macOS

	static MethodHandle getClass, selName, msgPtr, msgDouble, msgResponds, msgLong, msgPtrLong;

	static void initMac() {
		if(msgPtr != null) {
			return;
		}
		Linker aL = Linker.nativeLinker();
		SymbolLookup aObjc = SymbolLookup.libraryLookup("/usr/lib/libobjc.A.dylib", Arena.global());
		getClass = aL.downcallHandle(aObjc.find("objc_getClass").orElseThrow()
				, FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS));
		selName = aL.downcallHandle(aObjc.find("sel_registerName").orElseThrow()
				, FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS));
		MemorySegment aSend = aObjc.find("objc_msgSend").orElseThrow();
		msgPtr = aL.downcallHandle(aSend, FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
		//x86_64: objc_msgSend_fpret is only for long double, a double comes back in xmm0 as from objc_msgSend
		msgDouble = aL.downcallHandle(aSend, FunctionDescriptor.of(ValueLayout.JAVA_DOUBLE, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
		msgResponds = aL.downcallHandle(aSend, FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
		msgLong = aL.downcallHandle(aSend, FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
		msgPtrLong = aL.downcallHandle(aSend, FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));
	}

	static MemorySegment sel(Arena aA,String aName) throws Throwable {
		return (MemorySegment)selName.invokeExact(aA.allocateFrom(aName));
	}

	static MemorySegment send(MemorySegment aObj,MemorySegment aSel) throws Throwable {
		return (MemorySegment)msgPtr.invokeExact(aObj, aSel);
	}

	static boolean responds(Arena aA,MemorySegment aObj,String aSel) throws Throwable {
		return (byte)msgResponds.invokeExact(aObj, sel(aA, "respondsToSelector:"), sel(aA, aSel)) != 0;
	}

	static double getDouble(Arena aA,MemorySegment aObj,String aSel,double aDefault) throws Throwable {
		if(!responds(aA, aObj, aSel)) {
			return aDefault;
		}
		return (double)msgDouble.invokeExact(aObj, sel(aA, aSel));
	}

	static Info queryMac(Shell aShell) throws Throwable {
		return mainOf(listMac(aShell));
	}

	/** The NSScreens, main: that of the window of aShell, else the main screen */
	static java.util.List<Info> listMac(Shell aShell) throws Throwable {
		initMac();
		java.util.List<Info> aList = new java.util.ArrayList<Info>();
		try(Arena aA = Arena.ofConfined()) {
			MemorySegment aWinScreen = MemorySegment.NULL;
			long aWin = nativeField(aShell, "window");
			if(aWin != 0) {
				aWinScreen = send(MemorySegment.ofAddress(aWin), sel(aA, "screen"));
			}
			MemorySegment aCls = (MemorySegment)getClass.invokeExact(aA.allocateFrom("NSScreen"));
			if(aWinScreen.equals(MemorySegment.NULL)) {
				aWinScreen = send(aCls, sel(aA, "mainScreen"));
			}
			MemorySegment aArr = send(aCls, sel(aA, "screens"));
			long aN = aArr.equals(MemorySegment.NULL) ? 0 : (long)msgLong.invokeExact(aArr, sel(aA, "count"));
			for(long i = 0;i < aN;i++) {
				MemorySegment aScreen = (MemorySegment)msgPtrLong.invokeExact(aArr, sel(aA, "objectAtIndex:"), i);
				if(aScreen.equals(MemorySegment.NULL)) {
					continue;
				}
				Info aI = macInfo(aA, aScreen);
				aI.main = aScreen.address() == aWinScreen.address();
				aList.add(aI);
			}
			if(aList.isEmpty() && !aWinScreen.equals(MemorySegment.NULL)) {
				Info aI = macInfo(aA, aWinScreen);
				aI.main = true;
				aList.add(aI);
			}
		}
		return aList;
	}

	static Info macInfo(Arena aA,MemorySegment aScreen) throws Throwable {
		Info aI = new Info();
		aI.potential = getDouble(aA, aScreen, "maximumPotentialExtendedDynamicRangeColorComponentValue", 1);
		aI.current = getDouble(aA, aScreen, "maximumExtendedDynamicRangeColorComponentValue", 1);
		aI.hdrCapable = aI.potential > 1.01;
		if(responds(aA, aScreen, "localizedName")) {
			MemorySegment aStr = send(aScreen, sel(aA, "localizedName"));
			if(!aStr.equals(MemorySegment.NULL)) {
				MemorySegment aC = send(aStr, sel(aA, "UTF8String"));
				if(!aC.equals(MemorySegment.NULL)) {
					aI.name = aC.reinterpret(4096).getString(0);
				}
			}
		}
		return aI;
	}

	//------------------------------------------------------------------ Windows

	static final String IID_FACTORY1 = "770aae78-f26f-4dba-a829-253c83d1b387";
	static final String IID_OUTPUT6 = "068346e8-aaec-4b84-add7-137f513f77a1";
	static final int COLOR_SPACE_PQ = 12;//DXGI_COLOR_SPACE_RGB_FULL_G2084_NONE_P2020
	//Methods in the vtables
	static final int QUERY_INTERFACE = 0, RELEASE = 2, ENUM_ADAPTERS = 7, ENUM_OUTPUTS = 7, GET_DESC1 = 27;
	static MethodHandle createFactory, monitorFromWindow;

	static void initWin() {
		if(createFactory != null) {
			return;
		}
		Linker aL = Linker.nativeLinker();
		SymbolLookup aDxgi = SymbolLookup.libraryLookup("dxgi.dll", Arena.global());
		SymbolLookup aUser = SymbolLookup.libraryLookup("user32.dll", Arena.global());
		createFactory = aL.downcallHandle(aDxgi.find("CreateDXGIFactory1").orElseThrow()
				, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
		monitorFromWindow = aL.downcallHandle(aUser.find("MonitorFromWindow").orElseThrow()
				, FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
	}

	static MemorySegment guid(Arena aA,String aS) {
		String aH = aS.replace("-", "");
		MemorySegment aG = aA.allocate(16);
		aG.set(ValueLayout.JAVA_INT_UNALIGNED, 0, (int)Long.parseLong(aH.substring(0, 8), 16));
		aG.set(ValueLayout.JAVA_SHORT_UNALIGNED, 4, (short)Integer.parseInt(aH.substring(8, 12), 16));
		aG.set(ValueLayout.JAVA_SHORT_UNALIGNED, 6, (short)Integer.parseInt(aH.substring(12, 16), 16));
		for(int i = 0;i < 8;i++) {
			aG.set(ValueLayout.JAVA_BYTE, 8+i, (byte)Integer.parseInt(aH.substring(16+2*i, 18+2*i), 16));
		}
		return aG;
	}

	/** Method aIdx of the vtable of the COM object aObj */
	static MemorySegment method(MemorySegment aObj,int aIdx) {
		MemorySegment aVtbl = aObj.reinterpret(8).get(ValueLayout.ADDRESS, 0);
		return aVtbl.reinterpret(8L*(aIdx+1)).getAtIndex(ValueLayout.ADDRESS, aIdx);
	}

	static int call(MemorySegment aObj,int aIdx,FunctionDescriptor aFD,Object... aArgs) throws Throwable {
		MethodHandle aH = Linker.nativeLinker().downcallHandle(method(aObj, aIdx), aFD);
		Object[] aAll = new Object[aArgs.length+1];
		aAll[0] = aObj;
		System.arraycopy(aArgs, 0, aAll, 1, aArgs.length);
		Object aR = aH.invokeWithArguments(aAll);
		return aR instanceof Integer ? (Integer)aR : 0;
	}

	static void release(MemorySegment aObj) {
		try {
			if(aObj != null && !aObj.equals(MemorySegment.NULL)) {
				call(aObj, RELEASE, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	static Info queryWin(Shell aShell) throws Throwable {
		return mainOf(listWin(aShell));
	}

	/** The outputs attached to the desktop (one per HMONITOR), main: that of the window of aShell */
	static java.util.List<Info> listWin(Shell aShell) throws Throwable {
		initWin();
		java.util.List<Info> aList = new java.util.ArrayList<Info>();
		java.util.Set<Long> aSeen = new java.util.HashSet<Long>();
		long aHwnd = nativeField(aShell, "handle");
		long aMon = aHwnd == 0 ? 0
				: ((MemorySegment)monitorFromWindow.invokeExact(MemorySegment.ofAddress(aHwnd), 2)).address();//MONITOR_DEFAULTTONEAREST
		FunctionDescriptor aEnumFD = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS);
		FunctionDescriptor aQiFD = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS);
		FunctionDescriptor aDescFD = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS);
		try(Arena aA = Arena.ofConfined()) {
			MemorySegment aPP = aA.allocate(ValueLayout.ADDRESS);
			if((int)createFactory.invokeExact(guid(aA, IID_FACTORY1), aPP) < 0) {
				return aList;
			}
			MemorySegment aFactory = aPP.get(ValueLayout.ADDRESS, 0);
			try {
				for(int a = 0;;a++) {
					if(call(aFactory, ENUM_ADAPTERS, aEnumFD, a, aPP) < 0) {//DXGI_ERROR_NOT_FOUND at the end
						break;
					}
					MemorySegment aAdapter = aPP.get(ValueLayout.ADDRESS, 0);
					try {
						for(int o = 0;;o++) {
							if(call(aAdapter, ENUM_OUTPUTS, aEnumFD, o, aPP) < 0) {//DXGI_ERROR_NOT_FOUND at the end
								break;
							}
							MemorySegment aOutput = aPP.get(ValueLayout.ADDRESS, 0);
							MemorySegment aOutput6 = MemorySegment.NULL;
							try {
								if(call(aOutput, QUERY_INTERFACE, aQiFD, guid(aA, IID_OUTPUT6), aPP) < 0) {
									continue;
								}
								aOutput6 = aPP.get(ValueLayout.ADDRESS, 0);
								//DXGI_OUTPUT_DESC1
								MemorySegment aD = aA.allocate(256, 8);
								if(call(aOutput6, GET_DESC1, aDescFD, aD) < 0) {
									continue;
								}
								long aHMon = aD.get(ValueLayout.ADDRESS, 88).address();
								//AttachedToDesktop
								if(aD.get(ValueLayout.JAVA_INT, 80) == 0 || !aSeen.add(aHMon)) {
									continue;
								}
								Info aI = new Info();
								aI.main = aHMon == aMon;
								char[] aName = new char[32];
								for(int c = 0;c < 32;c++) {
									aName[c] = aD.get(ValueLayout.JAVA_CHAR_UNALIGNED, 2L*c);
								}
								aI.gdiName = new String(aName).replace("\0", "");
								aI.name = aI.gdiName.replace("\\\\.\\", "");
								aI.hdrActive = aD.get(ValueLayout.JAVA_INT, 100) == COLOR_SPACE_PQ;
								aI.maxNits = aD.get(ValueLayout.JAVA_FLOAT, 140);
								aI.hdrCapable = aI.hdrActive || aI.maxNits > 300;
								try {
									targetInfo(aI);
								}
								catch(Throwable t) {
									t.printStackTrace(System.err);
								}
								aList.add(aI);
							}
							finally {
								release(aOutput6);
								release(aOutput);
							}
						}
					}
					finally {
						release(aAdapter);
					}
				}
			}
			finally {
				release(aFactory);
			}
		}
		return aList;
	}

	static MethodHandle getBufferSizes, queryDisplayConfig, getDeviceInfo;

	/**
	 * Target of the screen whose GDI name is aI.gdiName ("\\\\.\\DISPLAY1"): the active paths of QueryDisplayConfig, the
	 * one whose source has that name; its DISPLAYCONFIG_GET_ADVANCED_COLOR_INFO into hdrSupported (not supported: HDR
	 * off), its DISPLAYCONFIG_SDR_WHITE_LEVEL into sdrWhiteNits (1000 = 80 nits; Windows 10 1709+)
	 */
	static void targetInfo(Info aI) throws Throwable {
		String aGdiName = aI.gdiName;
		if(getDeviceInfo == null) {
			Linker aL = Linker.nativeLinker();
			SymbolLookup aUser = SymbolLookup.libraryLookup("user32.dll", Arena.global());
			getBufferSizes = aL.downcallHandle(aUser.find("GetDisplayConfigBufferSizes").orElseThrow()
					, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
			queryDisplayConfig = aL.downcallHandle(aUser.find("QueryDisplayConfig").orElseThrow()
					, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS
							, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
			getDeviceInfo = aL.downcallHandle(aUser.find("DisplayConfigGetDeviceInfo").orElseThrow()
					, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
		}
		final int QDC_ONLY_ACTIVE_PATHS = 2, PATH_SIZE = 72, MODE_SIZE = 64;
		final int GET_SOURCE_NAME = 1, GET_ADVANCED_COLOR_INFO = 9, GET_SDR_WHITE_LEVEL = 11;
		try(Arena aA = Arena.ofConfined()) {
			MemorySegment aNP = aA.allocate(ValueLayout.JAVA_INT), aNM = aA.allocate(ValueLayout.JAVA_INT);
			if((int)getBufferSizes.invokeExact(QDC_ONLY_ACTIVE_PATHS, aNP, aNM) != 0) {
				return;
			}
			int aNbP = aNP.get(ValueLayout.JAVA_INT, 0), aNbM = aNM.get(ValueLayout.JAVA_INT, 0);
			if(aNbP <= 0) {
				return;
			}
			MemorySegment aPaths = aA.allocate((long)PATH_SIZE*aNbP, 8), aModes = aA.allocate((long)MODE_SIZE*Math.max(1, aNbM), 8);
			if((int)queryDisplayConfig.invokeExact(QDC_ONLY_ACTIVE_PATHS, aNP, aPaths, aNM, aModes, MemorySegment.NULL) != 0) {
				return;
			}
			aNbP = aNP.get(ValueLayout.JAVA_INT, 0);
			for(int p = 0;p < aNbP;p++) {
				long aO = (long)PATH_SIZE*p;
				//DISPLAYCONFIG_SOURCE_DEVICE_NAME: header (type, size, adapter LUID, id) + WCHAR[32]
				MemorySegment aSrc = aA.allocate(84, 8);
				aSrc.set(ValueLayout.JAVA_INT, 0, GET_SOURCE_NAME);
				aSrc.set(ValueLayout.JAVA_INT, 4, 84);
				MemorySegment.copy(aPaths, aO, aSrc, 8, 12);//sourceInfo.adapterId + id
				if((int)getDeviceInfo.invokeExact(aSrc) != 0) {
					continue;
				}
				char[] aName = new char[32];
				for(int c = 0;c < 32;c++) {
					aName[c] = aSrc.get(ValueLayout.JAVA_CHAR_UNALIGNED, 20+2L*c);
				}
				if(!new String(aName).replace("\0", "").equalsIgnoreCase(aGdiName)) {
					continue;
				}
				//DISPLAYCONFIG_GET_ADVANCED_COLOR_INFO of the target: header + flags (bit 0 advancedColorSupported, bit 1
				//advancedColorEnabled) + colorEncoding + bitsPerColorChannel
				MemorySegment aC = aA.allocate(32, 8);
				aC.set(ValueLayout.JAVA_INT, 0, GET_ADVANCED_COLOR_INFO);
				aC.set(ValueLayout.JAVA_INT, 4, 32);
				MemorySegment.copy(aPaths, aO+20, aC, 8, 12);//targetInfo.adapterId + id
				if((int)getDeviceInfo.invokeExact(aC) == 0) {
					aI.hdrSupported = (aC.get(ValueLayout.JAVA_INT, 20) & 1) != 0;
				}
				//DISPLAYCONFIG_SDR_WHITE_LEVEL of the target: header + ULONG
				MemorySegment aW = aA.allocate(24, 8);
				aW.set(ValueLayout.JAVA_INT, 0, GET_SDR_WHITE_LEVEL);
				aW.set(ValueLayout.JAVA_INT, 4, 24);
				MemorySegment.copy(aPaths, aO+20, aW, 8, 12);//targetInfo.adapterId + id
				if((int)getDeviceInfo.invokeExact(aW) == 0) {
					long aLevel = Integer.toUnsignedLong(aW.get(ValueLayout.JAVA_INT, 20));
					aI.sdrWhiteNits = aLevel > 0 ? aLevel*80.0/1000 : 0;
				}
				return;
			}
		}
	}

	//------------------------------------------------------------------ Linux

	/** What an EDID says */
	static class Edid {
		String name = "";
		int w = 0, h = 0;
		boolean pq = false, hlg = false;
		double maxNits = 0;
	}

	static Edid parseEdid(byte[] aB) {
		if(aB == null || aB.length < 128 || (aB[0] & 0xFF) != 0 || (aB[1] & 0xFF) != 0xFF) {
			return null;
		}
		Edid aE = new Edid();
		//Preferred timing (first detailed timing descriptor)
		aE.w = (aB[56] & 0xFF) | (aB[58] & 0xF0) << 4;
		aE.h = (aB[59] & 0xFF) | (aB[61] & 0xF0) << 4;
		//Name (display descriptor 0xFC)
		for(int d = 54;d <= 108;d += 18) {
			if(aB[d] == 0 && aB[d+1] == 0 && (aB[d+3] & 0xFF) == 0xFC) {
				StringBuilder aSB = new StringBuilder();
				for(int i = d+5;i < d+18 && aB[i] != 0x0A && aB[i] != 0;i++) {
					aSB.append((char)(aB[i] & 0xFF));
				}
				aE.name = aSB.toString().trim();
			}
		}
		//CTA-861 extensions: HDR Static Metadata Data Block (extended tag 6)
		int aNbExt = aB[126] & 0xFF;
		for(int x = 1;x <= aNbExt && 128*(x+1) <= aB.length;x++) {
			int aO = 128*x;
			if((aB[aO] & 0xFF) != 0x02) {
				continue;
			}
			int aDtd = aB[aO+2] & 0xFF;
			for(int p = aO+4;p < aO+Math.min(aDtd, 127);) {
				int aTag = (aB[p] & 0xFF) >> 5, aLen = aB[p] & 0x1F;
				if(aTag == 7 && aLen >= 3 && (aB[p+1] & 0xFF) == 6) {
					int aEotf = aB[p+2] & 0xFF;
					aE.pq = (aEotf & 0x04) != 0;
					aE.hlg = (aEotf & 0x08) != 0;
					if(aLen >= 4) {
						int aCV = aB[p+4] & 0xFF;
						if(aCV > 0) {
							aE.maxNits = 50*Math.pow(2, aCV/32.0);
						}
					}
				}
				p += aLen+1;
			}
		}
		return aE;
	}

	static Info queryLinux(Shell aShell) throws Throwable {
		return mainOf(listLinux(aShell));
	}

	/**
	 * The connected connectors with an EDID, main: the one whose native resolution is the size of the monitor of
	 * aShell (the only connected one otherwise)
	 */
	static java.util.List<Info> listLinux(Shell aShell) throws Throwable {
		java.util.List<Info> aList = new java.util.ArrayList<Info>();
		File[] aCons = new File("/sys/class/drm").listFiles();
		if(aCons == null) {
			return aList;
		}
		//Size of the monitor of the window in pixels of the screen
		int aMW = 0, aMH = 0;
		if(aShell != null && !aShell.isDisposed()) {
			Monitor aM = aShell.getMonitor();
			Rectangle aR = aM.getBounds();
			double aZ = aM.getZoom()/100.0;
			aMW = (int)Math.round(aR.width*aZ);
			aMH = (int)Math.round(aR.height*aZ);
		}
		java.util.Arrays.sort(aCons);
		boolean aMatched = false;
		for(File aC : aCons) {
			File aStatus = new File(aC, "status"), aEdidF = new File(aC, "edid");
			if(!aStatus.exists() || !aEdidF.exists()) {
				continue;
			}
			if(!"connected".equals(new String(Files.readAllBytes(aStatus.toPath())).trim())) {
				continue;
			}
			Edid aE = parseEdid(Files.readAllBytes(aEdidF.toPath()));
			if(aE == null) {
				continue;
			}
			Info aI = new Info();
			aI.name = aE.name;
			aI.fromEdid = true;
			aI.hdrCapable = aE.pq || aE.hlg;
			aI.maxNits = aI.hdrCapable ? aE.maxNits : 0;
			if(!aMatched && ((aE.w == aMW && aE.h == aMH) || (aE.w == aMH && aE.h == aMW))) {
				aI.main = aMatched = true;
			}
			aList.add(aI);
		}
		if(!aMatched && aList.size() == 1) {
			aList.get(0).main = true;
		}
		return aList;
	}
}
