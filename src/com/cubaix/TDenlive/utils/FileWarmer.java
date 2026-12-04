package com.cubaix.TDenlive.utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * Reads files once, sequentially, in the background, so that the system keeps them in its file cache: the random
 * reads that follow (seeks of ffmpeg in the work copies, each start of the ffmpeg binary) are then served from the
 * RAM instead of the disk (a hard disk spends most of its time moving its heads between the files read at the same
 * time). One daemon thread of low priority, each file once per session (path + size + date), and only when the
 * memory available after it stays above max(MIN_MARGIN, RAM / 8): on a machine short of memory, filling the cache
 * would only evict other pages (or make the system swap).
 */
public class FileWarmer {
	static final long MB = 1024L*1024L;
	//Memory kept available after a file is read
	static final long MIN_MARGIN = 768*MB;
	static final int BUF = (int)MB;

	static final Set<String> DONE = new HashSet<String>();
	static final ArrayDeque<File> QUEUE = new ArrayDeque<File>();
	static Thread thread = null;

	/** Reads the file in the background (once per session), when the memory available allows it */
	public static void warm(String aPath) {
		if(aPath == null || "off".equals(System.getProperty("tde.warm"))) {
			return;
		}
		File aF = new File(aPath);
		if(!aF.isFile()) {
			return;
		}
		String aKey = aF.getAbsolutePath()+"|"+aF.length()+"|"+aF.lastModified();
		synchronized(QUEUE) {
			if(!DONE.add(aKey)) {
				return;
			}
			QUEUE.add(aF);
			if(thread == null) {
				thread = new Thread(FileWarmer::run, "3De-FileWarmer");
				thread.setDaemon(true);
				thread.setPriority(Thread.MIN_PRIORITY);
				thread.start();
			}
		}
	}

	static void run() {
		while(true) {
			File aF;
			synchronized(QUEUE) {
				aF = QUEUE.poll();
				if(aF == null) {
					thread = null;
					return;
				}
			}
			try {
				long aSize = aF.length();
				long aTotal = totalMemory();
				long aAvail = availableMemory();
				long aMargin = Math.max(MIN_MARGIN, aTotal/8);
				if(aAvail >= 0 && aAvail - aSize < aMargin) {
					System.err.println("File warming: "+aF.getName()+" ("+aSize/MB+" MB) skipped, "+aAvail/MB
							+" MB available (kept: "+aMargin/MB+" MB)");
					continue;
				}
				long aT0 = System.currentTimeMillis();
				byte[] aBuf = new byte[BUF];
				try(InputStream aIn = new FileInputStream(aF)) {
					while(aIn.read(aBuf) > 0) {
						//Only read
					}
				}
				System.err.println("File warming: "+aF.getName()+" ("+aSize/MB+" MB) in "
						+(System.currentTimeMillis()-aT0)+" ms, "+(aAvail < 0 ? "?" : aAvail/MB)+" MB available before");
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
	}

	static long totalMemory() {
		try {
			java.lang.management.OperatingSystemMXBean aOs = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
			if(aOs instanceof com.sun.management.OperatingSystemMXBean) {
				return ((com.sun.management.OperatingSystemMXBean)aOs).getTotalMemorySize();
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return 0;
	}

	/**
	 * Memory available to the processes, the file cache included (it is given back on demand), -1 if unknown:
	 * Linux MemAvailable (the free memory of the JVM is MemFree only), macOS free + inactive + speculative +
	 * purgeable pages of vm_stat, Windows the available memory (standby list included) of the JVM
	 */
	static long availableMemory() {
		String aOs = System.getProperty("os.name").toLowerCase();
		try {
			if(aOs.contains("linux")) {
				for(String aL : java.nio.file.Files.readAllLines(new File("/proc/meminfo").toPath())) {
					if(aL.startsWith("MemAvailable:")) {
						return Long.parseLong(aL.replaceAll("[^0-9]", ""))*1024;
					}
				}
			}
			else if(aOs.contains("mac")) {
				Process aP = new ProcessBuilder("vm_stat").redirectErrorStream(true).start();
				String aOut = new String(aP.getInputStream().readAllBytes());
				aP.waitFor();
				long aPage = 4096;
				long aPages = 0;
				for(String aL : aOut.split("\\R")) {
					if(aL.matches(".*page size of [0-9]+ bytes.*")) {
						aPage = Long.parseLong(aL.replaceAll(".*page size of ([0-9]+) bytes.*", "$1"));
					}
					else if(aL.matches("Pages (free|inactive|speculative|purgeable):\\s+[0-9]+\\.?")) {
						aPages += Long.parseLong(aL.replaceAll("[^0-9]", ""));
					}
				}
				return aPages*aPage;
			}
			java.lang.management.OperatingSystemMXBean aMx = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
			if(aMx instanceof com.sun.management.OperatingSystemMXBean) {
				return ((com.sun.management.OperatingSystemMXBean)aMx).getFreeMemorySize();
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
		return -1;
	}
}
