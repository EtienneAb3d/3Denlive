package com.cubaix.TDenlive.utils;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * Background processes (ffmpeg making the work copies, the film strips, the sound caches) put below the normal
 * priority, so that the user keeps the hand on the machine while they take all the cores (on an i5-6200U, Windows
 * crashed while ffmpeg made the copies of a 4K video): Windows BELOW_NORMAL_PRIORITY_CLASS (kernel32 through FFM),
 * elsewhere renice 10. Nothing changes when the machine is idle: they still take all the free time
 */
public class LowPriority {
	static final boolean WIN = System.getProperty("os.name", "").toLowerCase().contains("win");
	static final int PROCESS_SET_INFORMATION = 0x0200;
	static final int BELOW_NORMAL_PRIORITY_CLASS = 0x4000;
	static MethodHandle openProcess, setPriorityClass, closeHandle;
	static boolean failed = false;
	static boolean logged = false;

	/** aP lowered (errors only logged) */
	public static void apply(Process aP) {
		if(aP == null || failed || "off".equals(System.getProperty("tde.lowPriority"))) {
			return;
		}
		try {
			long aPid = aP.pid();
			if(WIN) {
				applyWin(aPid);
			}
			else {
				new ProcessBuilder("renice", "-n", "10", "-p", ""+aPid).redirectErrorStream(true)
						.redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
			}
			if(!logged) {
				logged = true;
				System.err.println("Low priority: background ffmpeg processes "+(WIN ? "below normal" : "reniced 10"));
			}
		}
		catch(Throwable t) {
			failed = true;
			t.printStackTrace(System.err);
		}
	}

	static synchronized void initWin() {
		if(openProcess != null) {
			return;
		}
		Linker aL = Linker.nativeLinker();
		SymbolLookup aK = SymbolLookup.libraryLookup("kernel32", Arena.global());
		openProcess = aL.downcallHandle(aK.find("OpenProcess").orElseThrow()
				, FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
		setPriorityClass = aL.downcallHandle(aK.find("SetPriorityClass").orElseThrow()
				, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
		closeHandle = aL.downcallHandle(aK.find("CloseHandle").orElseThrow()
				, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
	}

	static void applyWin(long aPid) throws Throwable {
		initWin();
		MemorySegment aH = (MemorySegment)openProcess.invokeExact(PROCESS_SET_INFORMATION, 0, (int)aPid);
		if(aH.equals(MemorySegment.NULL)) {
			//Already ended
			return;
		}
		try {
			int aOk = (int)setPriorityClass.invokeExact(aH, BELOW_NORMAL_PRIORITY_CLASS);
		}
		finally {
			int aC = (int)closeHandle.invokeExact(aH);
		}
	}
}
