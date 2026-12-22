package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Vector;
import java.util.regex.Pattern;

import com.cubaix.TDenlive.TDenlive;

/**
 * Inquiries of the AI assistant: steps that do not act on the interface but give the model what it needs to decide
 * (the content of a folder of the disk, the files of a name, the description of a file). Read only: they change
 * nothing, and once the model has decided, its actions are all gestures on the interface (AssistantDriver), so that
 * the user can do them again by himself. Their result goes to the model, which always gets another round.
 */
public class AssistantInquiry {
	public static final Set<String> STEPS = Set.of("list_folder", "find_files", "file_info", "read_text", "describe", "measure", "try_3d", "project",
			"view_file", "sample_video", "view_folder");
	//Images made by an inquiry (view_file, sample_video): taken by the caller and given to the model with its next
	//request
	public final List<String> images = new ArrayList<String>();
	//Limits of the answers (the prompt of the model)
	static final int MAX_ENTRIES = 80;
	static final int MAX_FOUND = 40;
	static final int MAX_DEPTH = 5;
	static final int MAX_VISITED = 20000;
	static final int MAX_TEXT = 4000;
	//Folders never searched (systems, caches, data of the application)
	static final Set<String> SKIP = Set.of("Library", "Applications", "System", "node_modules", "WorkCache", "Models",
			"Cache", "AssistantDoc", "AppData", "Windows", "Program Files", "proc", "sys", "dev", "snap");

	final TDenlive tde;

	public AssistantInquiry(TDenlive aTDe) {
		tde = aTDe;
	}

	static String str(Map<String,Object> aStep,String aKey) {
		Object aO = aStep.get(aKey);
		return aO == null ? null : aO.toString().trim();
	}

	static File file(String aPath) {
		if(aPath == null || aPath.isEmpty()) {
			return null;
		}
		//Relative: from the base folder ~/3Denlive, as in the windows of files
		return AppDialog.typedPath(aPath);
	}

	/** A path for the model: relative to ~/3Denlive (as typed in the windows of files) when inside it */
	static String where(File aF) {
		String aS = AppDialog.shownPath(aF);
		return aS.isEmpty() ? "~/3Denlive (the base folder)" : aS;
	}

	static String size(long aBytes) {
		if(aBytes < 1024) {
			return aBytes+" B";
		}
		if(aBytes < 1024*1024) {
			return (aBytes/1024)+" KB";
		}
		if(aBytes < 1024L*1024*1024) {
			return String.format(java.util.Locale.ROOT, "%.1f MB", aBytes/(1024.0*1024));
		}
		return String.format(java.util.Locale.ROOT, "%.2f GB", aBytes/(1024.0*1024*1024));
	}

	static String date(long aMS) {
		return new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(aMS));
	}

	/** Kind of a file for the model, from its extension */
	static String kind(File aF) {
		String aN = aF.getName().toLowerCase();
		if(aN.endsWith(".3de")) {
			return "project";
		}
		if(aN.matches(".*[.](mp4|m4v|mov|mkv|webm|avi|mpg|mpeg|ts|mts|m2ts|dv|wmv|flv)$")) {
			return "video";
		}
		if(aN.matches(".*[.](jpg|jpeg|png|gif|bmp|tif|tiff|webp|heic|heif|avif|mpo|jps|jxl)$")) {
			return "image";
		}
		if(aN.matches(".*[.](wav|mp3|m4a|aac|flac|ogg|opus|aif|aiff)$")) {
			return "sound";
		}
		if(aN.matches(".*[.](srt|vtt)$")) {
			return "subtitles";
		}
		if(aN.endsWith(".ply")) {
			return "3D scene";
		}
		return "file";
	}

	/** Does the inquiry; its result for the model */
	public String run(Map<String,Object> aStep) throws AssistantDriver.StepException {
		String aDo = str(aStep, "do");
		switch(aDo) {
			case "list_folder": return listFolder(aStep);
			case "find_files": return findFiles(aStep);
			case "file_info": return fileInfo(aStep);
			case "read_text": return readText(aStep);
			case "describe": return describe(aStep);
			case "project": return project(aStep);
			case "view_file": return viewFile(aStep);
			case "view_folder": return viewFolder(aStep);
			case "sample_video": return sampleVideo(aStep);
			case "measure": return measure(aStep);
			case "try_3d": return try3D(aStep);
		}
		throw new AssistantDriver.StepException("unknown inquiry "+aDo);
	}

	String listFolder(Map<String,Object> aStep) throws AssistantDriver.StepException {
		String aP = str(aStep, "path");
		File aDir = aP == null || aP.isEmpty() ? new File(tde.tdeDir) : file(aP);
		if(!aDir.isDirectory()) {
			throw new AssistantDriver.StepException("no folder "+aDir);
		}
		File[] aFs = aDir.listFiles(f -> !f.getName().startsWith("."));
		if(aFs == null) {
			throw new AssistantDriver.StepException("the folder "+aDir+" cannot be read");
		}
		Arrays.sort(aFs, (a, b) -> a.isDirectory() != b.isDirectory() ? (a.isDirectory() ? -1 : 1)
				: a.getName().compareToIgnoreCase(b.getName()));
		StringBuilder aSB = new StringBuilder("content of the folder ").append(where(aDir)).append(" (")
				.append(aFs.length).append(" entries): ");
		int aN = 0;
		for(File aF : aFs) {
			if(aN++ >= MAX_ENTRIES) {
				aSB.append(" … (more not listed)");
				break;
			}
			aSB.append(aN > 1 ? "; " : "");
			if(aF.isDirectory()) {
				aSB.append("[folder] ").append(aF.getName());
			}
			else {
				aSB.append(aF.getName()).append(" (").append(kind(aF)).append(", ").append(size(aF.length())).append(")");
			}
		}
		return aSB.toString();
	}

	/**
	 * Files or folders whose name holds "name" (or matches it as a glob with * and ?), under "folder" (default: the
	 * folder of the projects, then the home folder), "kind" optional (project, video, image, sound, subtitles,
	 * folder)
	 */
	String findFiles(Map<String,Object> aStep) throws AssistantDriver.StepException {
		String aName = str(aStep, "name");
		if(aName == null || aName.isEmpty()) {
			aName = str(aStep, "pattern");
		}
		if(aName == null || aName.isEmpty()) {
			throw new AssistantDriver.StepException("\"name\" missing");
		}
		String aKind = str(aStep, "kind");
		Pattern aGlob = null;
		String aLow = aName.toLowerCase();
		if(aName.contains("*") || aName.contains("?")) {
			aGlob = Pattern.compile(Pattern.quote(aLow).replace("*", "\\E.*\\Q").replace("?", "\\E.\\Q"));
		}
		List<File> aRoots = new ArrayList<File>();
		String aFolder = str(aStep, "folder");
		if(aFolder != null && !aFolder.isEmpty()) {
			aRoots.add(file(aFolder));
		}
		else {
			aRoots.add(new File(tde.tdeDir));
			aRoots.add(new File(System.getProperty("user.home")));
		}
		List<File> aFound = new ArrayList<File>();
		java.util.Set<String> aSeen = new java.util.HashSet<String>();
		int aVisited = 0;
		for(File aRoot : aRoots) {
			if(aRoot == null || !aRoot.isDirectory()) {
				continue;
			}
			ArrayDeque<Object[]> aQ = new ArrayDeque<Object[]>();
			aQ.add(new Object[] {aRoot, 0});
			while(!aQ.isEmpty() && aFound.size() < MAX_FOUND && aVisited < MAX_VISITED) {
				Object[] aE = aQ.poll();
				File aDir = (File)aE[0];
				int aDepth = (Integer)aE[1];
				File[] aFs = aDir.listFiles();
				if(aFs == null) {
					continue;
				}
				for(File aF : aFs) {
					aVisited++;
					String aN = aF.getName();
					if(aN.startsWith(".")) {
						continue;
					}
					String aNL = aN.toLowerCase();
					boolean aMatch = aGlob != null ? aGlob.matcher(aNL).matches() : aNL.contains(aLow);
					if(aMatch && aKind != null && !aKind.isEmpty()) {
						aMatch = aKind.equalsIgnoreCase("folder") ? aF.isDirectory() : !aF.isDirectory() && kind(aF).equalsIgnoreCase(aKind);
					}
					if(aMatch && aSeen.add(aF.getAbsolutePath())) {
						aFound.add(aF);
						if(aFound.size() >= MAX_FOUND) {
							break;
						}
					}
					if(aF.isDirectory() && aDepth < MAX_DEPTH && !SKIP.contains(aN) && !aN.endsWith(".app")) {
						aQ.add(new Object[] {aF, aDepth+1});
					}
				}
			}
		}
		if(aFound.isEmpty()) {
			return "no file named like \""+aName+"\" found under "+aRoots;
		}
		aFound.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
		StringBuilder aSB = new StringBuilder("found (most recent first): ");
		int aN = 0;
		for(File aF : aFound) {
			aSB.append(aN++ > 0 ? "; " : "").append(where(aF)).append(" (")
				.append(aF.isDirectory() ? "folder" : kind(aF)+", "+size(aF.length())).append(", ").append(date(aF.lastModified())).append(")");
		}
		if(aFound.size() >= MAX_FOUND) {
			aSB.append(" … (more not listed: give a more precise name or a folder)");
		}
		return aSB.toString();
	}

	String fileInfo(Map<String,Object> aStep) throws AssistantDriver.StepException {
		File aF = file(str(aStep, "path"));
		if(aF == null || !aF.exists()) {
			throw new AssistantDriver.StepException("no file "+str(aStep, "path"));
		}
		if(aF.isDirectory()) {
			return listFolder(aStep);
		}
		StringBuilder aSB = new StringBuilder(where(aF)).append(": ").append(kind(aF)).append(", ")
				.append(size(aF.length())).append(", modified ").append(date(aF.lastModified()));
		String aK = kind(aF);
		if("video".equals(aK) || "sound".equals(aK) || "image".equals(aK)) {
			try {
				String aInfo = com.cubaix.TDenlive.ffmpeg.MediaInfo.describe(aF.getAbsolutePath(), k -> k.replaceFirst("^MediaInfo[.]", ""), "EN");
				if(aInfo != null && !aInfo.isEmpty()) {
					String[] aLs = aInfo.split("\n");
					for(int i = 0;i < aLs.length && i < 30;i++) {
						aSB.append("; ").append(aLs[i].trim());
					}
				}
			}
			catch(Throwable t) {
			}
		}
		return aSB.toString();
	}

	static final int MAX_DESCRIBE = 9000;

	static final Pattern MEDIA_BLOCK = Pattern.compile("<(StereoMovie|StereoImage|StereoSvg|AudioMedia|ShapesMedia|Model3DMedia|SceneMedia|ColorBck|MontagePlaceholder)>(.*?)</\\1>", Pattern.DOTALL);

	static String tag(String aXml,String aTag) {
		java.util.regex.Matcher aM = Pattern.compile("<"+aTag+">([^<]*)</"+aTag+">").matcher(aXml);
		return aM.find() ? aM.group(1).trim() : null;
	}

	/**
	 * The project file named aName: a project of the folder of the projects (its name, exact then contained), else a path (a
	 * .3De file, or a folder holding one); null: none
	 */
	static File findProject(TDenlive aTDe,String aName) {
		File aFile = null;
		String aL = aName.toLowerCase().replaceAll("[.]3de$", "");
		File aContains = null;
		for(File aF : aTDe == null ? new ArrayList<File>() : OpenProjectGUI.projectsOf(aTDe)) {
			String aN = aF.getName().replaceAll("(?i)[.]3de$", "").toLowerCase();
			if(aN.equals(aL)) {
				aFile = aF;
				break;
			}
			if(aContains == null && aN.contains(aL)) {
				aContains = aF;
			}
		}
		if(aFile == null) {
			aFile = aContains;
		}
		if(aFile == null) {
			File aP = AppDialog.typedPath(aName);
			if(aP != null && aP.isDirectory()) {
				//The project of the folder: the one named as the folder, else the latest saved
				File[] aIn = aP.listFiles((d, n) -> n.toLowerCase().endsWith(".3de"));
				File aBest = null;
				for(File aX : aIn == null ? new File[0] : aIn) {
					boolean aNamed = aX.getName().replaceAll("(?i)[.]3de$", "").equalsIgnoreCase(aP.getName());
					boolean aBestNamed = aBest != null && aBest.getName().replaceAll("(?i)[.]3de$", "").equalsIgnoreCase(aP.getName());
					if(aBest == null || (aNamed && !aBestNamed) || (aNamed == aBestNamed && aX.lastModified() > aBest.lastModified())) {
						aBest = aX;
					}
				}
				aP = aBest != null ? aBest : aP;
			}
			aFile = aP != null && aP.isFile() ? aP : null;
		}
		return aFile;
	}

	/** The same file whatever the way its path is written */
	static String canon(File aF) {
		try {
			return aF.getCanonicalPath();
		}
		catch(Throwable t) {
			return aF.getAbsolutePath();
		}
	}

	/** A media file of another project, for the code that chooses the file to import (AssistantPlanner) */
	static class ProjectFile {
		File file;
		//The path as typed in the windows of files (relative to ~/3Denlive inside it)
		String path;
		//video, image, sound
		String kind;
		//Its layout in the project (add_media: 2d, parallel, crossed, left_right, anaglyph, sound); null: a file of its folder
		//that is not a media of the project
		String layout = null;
		//What made it (madeBy()), null: an original
		String madeBy = null;
		//Its references in the montages of the project, -1: not a media of the project
		int refs = -1;
		//Its duration, -1: not known
		double seconds = -1;

		/** The file as an option of a choice: what it is, where it comes from, whether the project uses it */
		String describe() {
			StringBuilder aSB = new StringBuilder(kind);
			if(seconds >= 0) {
				aSB.append(String.format(java.util.Locale.ROOT, ", %.1f s", seconds));
			}
			aSB.append(", ").append(madeBy == null ? "original file (filmed or brought by the user)" : madeBy);
			aSB.append(refs < 0 ? ", in the folder of the project, not one of its medias"
					: refs == 0 ? ", a media of the project not used in its montage"
					//What the project shows: "the main video clip of the project" (as the user validated for Demos/Remix; the
					//4B chose the original 0.81 for "main" without it, x19 of the real benches)
					: ", used in the montage of the project ("+refs+" time(s)): what the project shows, its main video, its clip");
			return aSB.toString();
		}
	}

	/**
	 * The media files of a project (the medias of a file: videos, images, sounds, with their layout and use in its montage),
	 * then the other media files of its folder and sub-folders (not made by the application first); null: no such project
	 */
	static List<ProjectFile> projectFiles(TDenlive aTDe,String aName) {
		File aFile = findProject(aTDe, aName);
		if(aFile == null) {
			return null;
		}
		String aXml;
		try {
			aXml = new String(Files.readAllBytes(aFile.toPath()), StandardCharsets.UTF_8);
		}
		catch(Throwable t) {
			return null;
		}
		File aDir = aFile.getParentFile();
		List<ProjectFile> aL = new ArrayList<ProjectFile>();
		java.util.Set<String> aSeen = new java.util.HashSet<String>();
		java.util.regex.Matcher aM = MEDIA_BLOCK.matcher(aXml);
		while(aM.find()) {
			String aTag = aM.group(1), aB = aM.group(2);
			if(!aTag.equals("StereoMovie") && !aTag.equals("StereoImage") && !aTag.equals("AudioMedia")) {
				continue;
			}
			String aPath = tag(aB, "pathL");
			if(aPath == null || aPath.isEmpty() || aPath.equals("null")) {
				continue;
			}
			File aF = new File(aPath);
			if(!aF.isAbsolute()) {
				aF = new File(aDir, aPath);
			}
			if(!aF.isFile() || !aSeen.add(canon(aF))) {
				continue;
			}
			ProjectFile aP = new ProjectFile();
			aP.file = aF;
			aP.path = AppDialog.shownPath(aF);
			aP.kind = aTag.equals("AudioMedia") ? "sound" : kind(aF);
			String aR = tag(aB, "pathR");
			String aStereo = tag(aB, "stereo");
			if(aTag.equals("AudioMedia")) {
				aP.layout = "sound";
			}
			else if("1".equals(aStereo)) {
				aP.layout = "crossed";
			}
			else if("2".equals(aStereo)) {
				aP.layout = "parallel";
			}
			else if(aR != null && !aR.isEmpty() && !aR.equals("null") && !aR.equals(aPath)) {
				aP.layout = "left_right";
			}
			else {
				aP.layout = tag(aB, "anaglyph") != null ? "anaglyph" : "2d";
			}
			String aUID = tag(aB, "UID");
			aP.refs = aUID == null ? 0 : Math.max(0, aXml.split(Pattern.quote(aUID), -1).length-2);
			aP.madeBy = madeBy(aDir, aF, tag(aB, "montageUID") != null);
			try {
				String aDur = tag(aB, "durationMS");
				aP.seconds = aDur == null ? -1 : Long.parseLong(aDur)/1000.0;
			}
			catch(NumberFormatException e) {
				aP.seconds = -1;
			}
			aL.add(aP);
		}
		//The other media files of its folder: the originals first
		List<ProjectFile> aMade = new ArrayList<ProjectFile>();
		for(String aSub : new String[] {"", "AI", "Montages", "Clips", "Snapshots", "Rendered"}) {
			File[] aFs = new File(aDir, aSub).listFiles();
			if(aFs == null) {
				continue;
			}
			Arrays.sort(aFs);
			for(File aX : aFs) {
				String aK = kind(aX);
				if(aX.isFile() && ("video".equals(aK) || "image".equals(aK) || "sound".equals(aK))
						&& !aX.getName().contains("_3De_") && !aX.getName().contains("_3eDepthMap") && aSeen.add(canon(aX))) {
					ProjectFile aP = new ProjectFile();
					aP.file = aX;
					aP.path = AppDialog.shownPath(aX);
					aP.kind = aK;
					aP.madeBy = madeBy(aDir, aX, false);
					(aP.madeBy == null ? aL : aMade).add(aP);
				}
			}
		}
		aL.addAll(aMade);
		return aL;
	}

	/**
	 * What another project (or this one) holds, read from its file without opening it ("name": a project of the
	 * folder of the projects, as listed in the state, or a path): its medias (kind, name, file, duration, how many
	 * references in its montages), the renderings of its montages, and the media files of its folder, so that the
	 * model finds "the video of the project X" and adds it with add_media (its path)
	 */
	String project(Map<String,Object> aStep) throws AssistantDriver.StepException {
		String aName = str(aStep, "name");
		if(aName == null || aName.isEmpty()) {
			aName = str(aStep, "path");
		}
		if(aName == null || aName.isEmpty()) {
			throw new AssistantDriver.StepException("\"name\" missing: the name of the project (see the state) or its path");
		}
		File aFile = findProject(tde, aName);
		if(aFile == null) {
			throw new AssistantDriver.StepException("no project \""+aName+"\" (the projects are listed in the state; or find_files name=... kind=project)");
		}
		String aXml;
		try {
			aXml = new String(Files.readAllBytes(aFile.toPath()), StandardCharsets.UTF_8);
		}
		catch(Throwable t) {
			throw new AssistantDriver.StepException("cannot read "+aFile+": "+t.getMessage());
		}
		File aDir = aFile.getParentFile();
		StringBuilder aSB = new StringBuilder("project ").append(where(aFile)).append(":\nits medias (kind, name, file, duration, ")
				.append("references in its montages):");
		java.util.regex.Matcher aM = MEDIA_BLOCK.matcher(aXml);
		int aN = 0;
		//The files its montage uses ("the main video", "the clip of the project": the user validated the remix the
		//montage uses for "the main video clip of the project Demos/Remix", not its original)
		List<String> aUsed = new ArrayList<String>();
		while(aM.find()) {
			String aKind = aM.group(1), aB = aM.group(2);
			String aUID = tag(aB, "UID");
			String aPath = tag(aB, "pathL");
			String aLib = tag(aB, "libName");
			String aDur = tag(aB, "durationMS");
			boolean aMontage = tag(aB, "montageUID") != null;
			int aRefs = aUID == null ? 0 : aXml.split(Pattern.quote(aUID), -1).length-2;
			aSB.append("\n- ").append(aMontage ? "rendering of a montage (video)" : kindName(aKind));
			if(aLib != null && !aLib.isEmpty()) {
				aSB.append(" \"").append(aLib).append("\"");
			}
			if(aPath != null && !aPath.equals("null") && !aPath.isEmpty()) {
				File aF = new File(aPath);
				if(!aF.isAbsolute()) {
					aF = new File(aDir, aPath);
				}
				if(aRefs > 0 && !aMontage && aF.exists() && !aUsed.contains(where(aF))) {
					aUsed.add(where(aF));
				}
				aSB.append(", file ").append(where(aF)).append(aF.exists() ? "" : " (MISSING)")
					.append(madeBy(aDir, aF, aMontage) != null ? " ["+madeBy(aDir, aF, aMontage)+"]" : " [ORIGINAL]");
			}
			if(aDur != null) {
				try {
					aSB.append(String.format(java.util.Locale.ROOT, ", %.1f s", Long.parseLong(aDur)/1000.0));
				}
				catch(NumberFormatException e) {
				}
			}
			aSB.append(", ").append(Math.max(0, aRefs)).append(" reference(s)");
			if(++aN >= 40) {
				aSB.append("\n…");
				break;
			}
		}
		if(aN == 0) {
			aSB.append(" none");
		}
		//The media files of its folder (and of its usual sub-folders): the originals first, then those the
		//application made from them (AI results, renderings, snapshots...)
		List<String> aOrig = new ArrayList<String>(), aMade = new ArrayList<String>();
		for(String aSub : new String[] {"", "AI", "Montages", "Clips", "Snapshots", "Rendered"}) {
			File[] aFs = new File(aDir, aSub).listFiles();
			if(aFs == null) {
				continue;
			}
			Arrays.sort(aFs);
			for(File aX : aFs) {
				String aK = kind(aX);
				if(aX.isFile() && ("video".equals(aK) || "image".equals(aK) || "sound".equals(aK))
						&& !aX.getName().contains("_3De_") && !aX.getName().contains("_3eDepthMap")) {
					String aBy = madeBy(aDir, aX, false);
					String aDesc = where(aX)+" ("+aK+", "+size(aX.length())+(aBy != null ? ", "+aBy : "")+")";
					(aBy == null ? aOrig : aMade).add(aDesc);
				}
			}
		}
		//At the top of the answer, what each kind of request means (the small model took the first media listed)
		String aTop = "";
		if(!aUsed.isEmpty()) {
			aTop += "USED IN THE MONTAGE of the project (\"the main video\", \"the clip of the project\", \"the video of the "
					+"project\"): "+String.join("; ", aUsed)+"\n";
		}
		if(!aOrig.isEmpty()) {
			aTop += "ORIGINAL FILES (filmed or brought by the user: \"the original video\", \"the source\"): "
					+String.join("; ", aOrig)+"\n";
		}
		aSB.insert(0, aTop);
		aSB.append("\nORIGINAL media files of its folder (not made by the application): ")
			.append(aOrig.isEmpty() ? "none" : String.join("; ", aOrig));
		aSB.append("\nfiles MADE by the application (AI results, renderings, clips, snapshots): ")
			.append(aMade.isEmpty() ? "none" : String.join("; ", aMade));
		aSB.append("\nWhich file: \"the main video\", \"the clip\", \"the video of the project\" = the one USED IN THE "
				+"MONTAGE; \"the original\", \"the source\" = an ORIGINAL file; a result named (\"the remix\", \"the "
				+"rendering\", \"the snapshot\") = that result. The paths above "
				+"are complete (relative to ~/3Denlive): to use one here, add_media layout=<its layout>, then type that "
				+"path as it is into \"File name:\" (Enter).");
		return aSB.toString();
	}

	static final int VIEW_SIDE = 1024;

	/** An image of the disk given to the model (reduced; HDR images brought to SDR as for the monitor) */
	String viewFile(Map<String,Object> aStep) throws AssistantDriver.StepException {
		File aF = file(str(aStep, "path"));
		if(aF == null || !aF.isFile()) {
			throw new AssistantDriver.StepException("no file "+str(aStep, "path"));
		}
		if(!"image".equals(kind(aF))) {
			throw new AssistantDriver.StepException(where(aF)+" is not an image ("+kind(aF)+"): sample_video for a video, read_text for a text");
		}
		try {
			java.awt.image.BufferedImage aI = com.cubaix.TDenlive.utils.ImageUtils.loadImage(aF.getAbsolutePath(), false);
			if(aI == null) {
				throw new AssistantDriver.StepException("cannot read the image "+where(aF));
			}
			int aW0 = aI.getWidth(), aH0 = aI.getHeight();
			java.awt.image.BufferedImage aOut = scaled(com.cubaix.TDenlive.utils.FloatDraw.clamped(aI), VIEW_SIDE);
			File aPng = new File(System.getProperty("java.io.tmpdir"), "3De_assistant_file_"+images.size()+".png");
			javax.imageio.ImageIO.write(aOut, "png", aPng);
			images.add(aPng.getAbsolutePath());
			return "the image "+where(aF)+" ("+aW0+" x "+aH0+" pixels"+(aW0 >= 2*aH0 ? ", maybe side by side (parallel / crossed)" : "")
					+") is image "+images.size()+" given with the next message";
		}
		catch(AssistantDriver.StepException e) {
			throw e;
		}
		catch(Throwable t) {
			throw new AssistantDriver.StepException("cannot read the image "+where(aF)+": "+t.getMessage());
		}
	}

	static java.awt.image.BufferedImage scaled(java.awt.image.BufferedImage aI,int aMax) {
		double aK = Math.min(1, aMax/(double)Math.max(aI.getWidth(), aI.getHeight()));
		int aW = Math.max(1, (int)(aI.getWidth()*aK)), aH = Math.max(1, (int)(aI.getHeight()*aK));
		java.awt.image.BufferedImage aOut = new java.awt.image.BufferedImage(aW, aH, java.awt.image.BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D aG = aOut.createGraphics();
		aG.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		aG.drawImage(aI, 0, 0, aW, aH, null);
		aG.dispose();
		return aOut;
	}

	/** Duration of a video or a sound in ms (ffmpeg -i), -1 if unknown */
	static long durationMS(File aF) {
		try {
			Process aP = new ProcessBuilder(com.cubaix.TDenlive.ffmpeg.Ffmpeg.ffmpegPath(), "-hide_banner", "-i", aF.getAbsolutePath())
					.redirectErrorStream(true).start();
			String aOut = new String(aP.getInputStream().readAllBytes());
			aP.waitFor();
			java.util.regex.Matcher aM = Pattern.compile("Duration: (\\d+):(\\d\\d):(\\d\\d)[.](\\d+)").matcher(aOut);
			if(aM.find()) {
				return ((Long.parseLong(aM.group(1))*60+Long.parseLong(aM.group(2)))*60+Long.parseLong(aM.group(3)))*1000
						+Math.round(Double.parseDouble("0."+aM.group(4))*1000);
			}
		}
		catch(Throwable t) {
		}
		return -1;
	}

	static final int SAMPLE_MAX = 6;
	static final int SAMPLE_W = 480;

	/**
	 * Images of a video of the disk given to the model, in one sheet (each image with its time): "count" images
	 * spread over the video (4 by default, at most SAMPLE_MAX), or "at" = seconds / percentages ("10, 50%")
	 */
	String sampleVideo(Map<String,Object> aStep) throws AssistantDriver.StepException {
		File aF = file(str(aStep, "path"));
		if(aF == null || !aF.isFile()) {
			throw new AssistantDriver.StepException("no file "+str(aStep, "path"));
		}
		long aDur = durationMS(aF);
		if(aDur <= 0) {
			throw new AssistantDriver.StepException("no video duration for "+where(aF)+" (not a video?)");
		}
		List<Long> aTimes = new ArrayList<Long>();
		String aAt = str(aStep, "at");
		if(aAt != null && !aAt.isEmpty()) {
			for(String aP : aAt.split("[,;\\s]+")) {
				try {
					aTimes.add(aP.endsWith("%") ? Math.round(Double.parseDouble(aP.replace("%", ""))/100*aDur)
							: Math.round(Double.parseDouble(aP.replace("s", ""))*1000));
				}
				catch(NumberFormatException e) {
				}
			}
		}
		if(aTimes.isEmpty()) {
			int aN = aStep.get("count") != null ? (int)Math.round(Double.parseDouble(str(aStep, "count"))) : 4;
			aN = Math.max(1, Math.min(SAMPLE_MAX, aN));
			for(int i = 0;i < aN;i++) {
				aTimes.add(Math.round((i+0.5)*aDur/aN));
			}
		}
		while(aTimes.size() > SAMPLE_MAX) {
			aTimes.remove(aTimes.size()-1);
		}
		String aSdr = com.cubaix.TDenlive.ffmpeg.Ffmpeg.sdrFilter(aF.getAbsolutePath());
		List<java.awt.image.BufferedImage> aFrames = new ArrayList<java.awt.image.BufferedImage>();
		List<Long> aGot = new ArrayList<Long>();
		for(long aT : aTimes) {
			aT = Math.max(0, Math.min(aDur-50, aT));
			try {
				File aPng = File.createTempFile("3De_sample_", ".png");
				String aVf = (aSdr != null ? aSdr+"," : "")+"scale="+SAMPLE_W+":-2";
				Process aP = new ProcessBuilder(com.cubaix.TDenlive.ffmpeg.Ffmpeg.ffmpegPath(), "-y", "-hide_banner", "-loglevel", "error",
						"-ss", String.format(java.util.Locale.ROOT, "%.3f", aT/1000.0), "-i", aF.getAbsolutePath(), "-frames:v", "1",
						"-vf", aVf, aPng.getAbsolutePath()).redirectErrorStream(true).start();
				aP.getInputStream().readAllBytes();
				aP.waitFor();
				java.awt.image.BufferedImage aI = javax.imageio.ImageIO.read(aPng);
				aPng.delete();
				if(aI != null) {
					aFrames.add(aI);
					aGot.add(aT);
				}
			}
			catch(Throwable t) {
			}
		}
		if(aFrames.isEmpty()) {
			throw new AssistantDriver.StepException("no image could be read from "+where(aF));
		}
		//The sheet: 2 columns, each image with its time
		int aCols = aFrames.size() == 1 ? 1 : 2, aRows = (aFrames.size()+aCols-1)/aCols;
		int aCW = aFrames.get(0).getWidth(), aCH = aFrames.get(0).getHeight()+20;
		java.awt.image.BufferedImage aSheet = new java.awt.image.BufferedImage(aCols*aCW, aRows*aCH, java.awt.image.BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D aG = aSheet.createGraphics();
		aG.setColor(java.awt.Color.WHITE);
		aG.fillRect(0, 0, aSheet.getWidth(), aSheet.getHeight());
		aG.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 14));
		for(int i = 0;i < aFrames.size();i++) {
			int aX = (i%aCols)*aCW, aY = (i/aCols)*aCH;
			aG.drawImage(aFrames.get(i), aX, aY+20, null);
			aG.setColor(java.awt.Color.BLACK);
			aG.drawString(String.format(java.util.Locale.ROOT, "%d: %.1f s", i+1, aGot.get(i)/1000.0), aX+6, aY+15);
		}
		aG.dispose();
		try {
			File aOut = new File(System.getProperty("java.io.tmpdir"), "3De_assistant_sample_"+images.size()+".png");
			javax.imageio.ImageIO.write(aSheet, "png", aOut);
			images.add(aOut.getAbsolutePath());
		}
		catch(Throwable t) {
			throw new AssistantDriver.StepException("cannot write the sheet: "+t.getMessage());
		}
		return "the video "+where(aF)+String.format(java.util.Locale.ROOT, " (%.1f s): ", aDur/1000.0)+aFrames.size()
				+" images in one sheet (image "+images.size()+" given with the next message), numbered with their times"
				+(aFrames.get(0).getWidth() >= 2*aFrames.get(0).getHeight() ? "; the images look side by side (a stereo video)" : "");
	}

	static final int SHEET_PER_PAGE = 24;
	static final int SHEET_COLS = 6;
	static final int SHEET_THUMB = 200;

	/**
	 * The images (and videos: their image at a third) of a folder as sheets of numbered thumbnails, given to the model:
	 * to find in one look "an image with a dog in the folder X". SHEET_PER_PAGE per sheet ("page" = 1, 2...),
	 * "kind" = image (default), video or all; the text gives number -> file
	 */
	String viewFolder(Map<String,Object> aStep) throws AssistantDriver.StepException {
		String aP = str(aStep, "path");
		File aDir = aP == null || aP.isEmpty() ? new File(tde.tdeDir) : file(aP);
		if(aDir == null || !aDir.isDirectory()) {
			throw new AssistantDriver.StepException("no folder "+aP);
		}
		String aKind = str(aStep, "kind");
		aKind = aKind == null || aKind.isEmpty() ? "image" : aKind.toLowerCase();
		final String aK = aKind;
		File[] aFs = aDir.listFiles(f -> f.isFile() && !f.getName().startsWith(".") && !f.getName().contains("_3De_")
				&& !f.getName().contains("_3eDepthMap")
				&& (aK.equals("all") ? (kind(f).equals("image") || kind(f).equals("video")) : kind(f).equals(aK)));
		if(aFs == null || aFs.length == 0) {
			return "no "+(aK.equals("all") ? "image or video" : aK)+" in "+where(aDir);
		}
		Arrays.sort(aFs, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
		int aPage = 1;
		try {
			aPage = Math.max(1, (int)Double.parseDouble(str(aStep, "page")));
		}
		catch(Throwable t) {
		}
		int aPages = (aFs.length+SHEET_PER_PAGE-1)/SHEET_PER_PAGE;
		aPage = Math.min(aPage, aPages);
		int aFrom = (aPage-1)*SHEET_PER_PAGE, aTo = Math.min(aFs.length, aFrom+SHEET_PER_PAGE);
		int aN = aTo-aFrom;
		int aCols = Math.min(SHEET_COLS, aN), aRows = (aN+aCols-1)/aCols;
		int aCW = SHEET_THUMB, aCH = SHEET_THUMB*3/4+18;
		java.awt.image.BufferedImage aSheet = new java.awt.image.BufferedImage(aCols*aCW, aRows*aCH, java.awt.image.BufferedImage.TYPE_INT_RGB);
		java.awt.Graphics2D aG = aSheet.createGraphics();
		aG.setColor(java.awt.Color.WHITE);
		aG.fillRect(0, 0, aSheet.getWidth(), aSheet.getHeight());
		aG.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		aG.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 13));
		StringBuilder aSB = new StringBuilder();
		for(int i = aFrom;i < aTo;i++) {
			File aF = aFs[i];
			int aNum = i+1;
			int aX = ((i-aFrom)%aCols)*aCW, aY = ((i-aFrom)/aCols)*aCH;
			java.awt.image.BufferedImage aT = thumb(aF);
			if(aT != null) {
				double aSc = Math.min((aCW-4)/(double)aT.getWidth(), (aCH-22)/(double)aT.getHeight());
				int aW = (int)(aT.getWidth()*aSc), aH = (int)(aT.getHeight()*aSc);
				aG.drawImage(aT, aX+(aCW-aW)/2, aY+18+(aCH-18-aH)/2, aW, aH, null);
			}
			aG.setColor(java.awt.Color.RED);
			aG.drawString(""+aNum, aX+4, aY+14);
			aSB.append(aSB.length() > 0 ? "; " : "").append(aNum).append(" = ").append(aF.getName());
		}
		aG.dispose();
		try {
			File aOut = new File(System.getProperty("java.io.tmpdir"), "3De_assistant_folder_"+images.size()+".png");
			javax.imageio.ImageIO.write(aSheet, "png", aOut);
			images.add(aOut.getAbsolutePath());
		}
		catch(Throwable t) {
			throw new AssistantDriver.StepException("cannot write the sheet: "+t.getMessage());
		}
		return "the "+aFs.length+" "+(aK.equals("all") ? "images / videos" : aK+"s")+" of "+where(aDir)+": sheet of page "+aPage+" / "+aPages
				+" (image "+images.size()+" given with the next message), thumbnails numbered in red: "+aSB
				+(aPage < aPages ? ". More: view_folder path="+where(aDir)+" page="+(aPage+1) : "")
				+". To look at one closer: view_file path=<folder>/<its name>.";
	}

	/** Thumbnail of an image (read) or of a video (its image at a third, by ffmpeg) */
	static java.awt.image.BufferedImage thumb(File aF) {
		try {
			if("video".equals(kind(aF))) {
				long aDur = durationMS(aF);
				File aPng = File.createTempFile("3De_thumb_", ".png");
				String aSdr = com.cubaix.TDenlive.ffmpeg.Ffmpeg.sdrFilter(aF.getAbsolutePath());
				Process aP = new ProcessBuilder(com.cubaix.TDenlive.ffmpeg.Ffmpeg.ffmpegPath(), "-y", "-hide_banner", "-loglevel", "error",
						"-ss", String.format(java.util.Locale.ROOT, "%.3f", Math.max(0, aDur/3000.0)), "-i", aF.getAbsolutePath(),
						"-frames:v", "1", "-vf", (aSdr != null ? aSdr+"," : "")+"scale="+SHEET_THUMB+":-2", aPng.getAbsolutePath())
						.redirectErrorStream(true).start();
				aP.getInputStream().readAllBytes();
				aP.waitFor();
				java.awt.image.BufferedImage aI = javax.imageio.ImageIO.read(aPng);
				aPng.delete();
				return aI;
			}
			java.awt.image.BufferedImage aI = com.cubaix.TDenlive.utils.ImageUtils.loadImage(aF.getAbsolutePath(), false);
			return aI == null ? null : scaled(com.cubaix.TDenlive.utils.FloatDraw.clamped(aI), SHEET_THUMB*2);
		}
		catch(Throwable t) {
			return null;
		}
	}

	/**
	 * Why a file of the project folder aDir was made by the application, null for an original: in its folders of
	 * results (AI, Montages, Clips, Snapshots, Rendered), a rendering of a montage, a name of a result (remix,
	 * snapshot, _View_, _Clip_)
	 */
	static String madeBy(File aDir,File aF,boolean aMontage) {
		if(aMontage) {
			return "rendering of a montage";
		}
		String aPath = aF.getAbsolutePath().replace('\\', '/');
		String aBase = aDir.getAbsolutePath().replace('\\', '/');
		String aRel = aPath.startsWith(aBase+"/") ? aPath.substring(aBase.length()+1) : aPath;
		String aFirst = aRel.contains("/") ? aRel.substring(0, aRel.indexOf('/')) : "";
		switch(aFirst) {
		case "AI": return "made by the AI tools";
		case "Montages": return "rendering of a montage";
		case "Clips": return "clip rendered by the application";
		case "Snapshots": return "snapshot of the monitor";
		case "Rendered": return "rendering";
		}
		String aN = aF.getName().toLowerCase();
		if(aN.contains("remix") || aN.contains("_snapshot_") || aN.contains("_view_") || aN.contains("_clip_")) {
			return "made by the application";
		}
		return null;
	}

	static String kindName(String aTag) {
		switch(aTag) {
		case "StereoMovie": return "video";
		case "StereoImage": case "StereoSvg": return "image";
		case "AudioMedia": return "sound";
		case "ShapesMedia": return "shapes / texts";
		case "Model3DMedia": return "3D model";
		case "SceneMedia": return "3D scene";
		case "ColorBck": return "color background";
		case "MontagePlaceholder": return "montage not computed";
		}
		return aTag;
	}

	/** The clip of the montage edited whose media is named aName (exact, then contained); none: the selected clip. UI thread. */
	static com.cubaix.TDenlive.medias.Clip findClip(TDenlive aTDe,String aName) {
		if(aName == null || aName.trim().isEmpty()) {
			return aTDe.selected.clips.isEmpty() ? null : aTDe.selected.clips.lastElement();
		}
		String aN = aName.trim().toLowerCase();
		com.cubaix.TDenlive.medias.Clip aContains = null;
		Vector<com.cubaix.TDenlive.medias.VideoTimeLine> aLines = new Vector<com.cubaix.TDenlive.medias.VideoTimeLine>(aTDe.timeLineStack.videoTimeLineStack);
		aLines.addAll(aTDe.timeLineStack.audioTimeLineStack);
		for(com.cubaix.TDenlive.medias.VideoTimeLine aTL : aLines) {
			for(com.cubaix.TDenlive.medias.Clip aC : aTL.clipList) {
				String aMN = aC.getMedia() == null ? "" : aC.getMedia().displayName().toLowerCase();
				if(aMN.equals(aN)) {
					return aC;
				}
				if(aContains == null && aMN.contains(aN)) {
					aContains = aC;
				}
			}
		}
		return aContains;
	}

	/**
	 * Times of the montage for "start", "middle", "end" of the clip (the end: its last image), or seconds of the
	 * montage, separated by commas or spaces
	 */
	static List<Long> clipTimes(com.cubaix.TDenlive.medias.Clip aC,String aAt) {
		List<Long> aL = new ArrayList<Long>();
		long aS = aC.getStartTimeMS(), aE = aC.getStartTimeMS()+aC.getDurationMS();
		for(String aP : (aAt == null || aAt.trim().isEmpty() ? "middle" : aAt).split("[,;\\s]+")) {
			String aT = aP.trim().toLowerCase();
			if(aT.isEmpty()) {
				continue;
			}
			if(aT.startsWith("s")) {
				aL.add(aS);
			}
			else if(aT.startsWith("m")) {
				aL.add((aS+aE)/2);
			}
			else if(aT.startsWith("e")) {
				//Its last image, as the button ClipEnd
				aL.add(Math.max(aS, aE-1));
			}
			else if(aT.startsWith("q")) {
				aL.add(aS+(aE-aS)/4);
			}
			else {
				try {
					aL.add((long)(Double.parseDouble(aT.replace("s", ""))*1000));
				}
				catch(NumberFormatException e) {
				}
			}
		}
		return aL;
	}





	static final int TRY_H = 270;
	static final int TRY_MAX = 12;

	/**
	 * Values tried at once for a 3D model in its clip, nothing changed: "forward" (parts of the distance of the
	 * camera, as edit_3d_clip forward) or "scale" (factors of the size of now, as edit_3d_clip scale), a list
	 * ("0.1,0.2,0.3"), at "at" (start, middle, end, a percentage, seconds; one time). For each value, the model as it
	 * would be rendered (the camera and the poses of the keys at that time, the value applied as the gesture does)
	 * at a small size: its place and size in the frame, the edges touched, its depth; with a spin, also over a whole
	 * turn (every 30 degrees: the largest extent while it turns). Then the largest value that touches no edge.
	 */
	String try3D(Map<String,Object> aStep) throws AssistantDriver.StepException {
		String aName = str(aStep, "clip");
		if(aName == null || aName.isEmpty()) {
			aName = str(aStep, "name");
		}
		final String aN = aName;
		boolean aFwd = aStep.get("forward") != null;
		if(!aFwd && aStep.get("scale") == null) {
			throw new AssistantDriver.StepException("give forward=0.1,0.2,0.3 or scale=0.8,0.9,1.1 (the values to try)");
		}
		List<Double> aValues = new ArrayList<Double>();
		for(String aV : str(aStep, aFwd ? "forward" : "scale").split("[,;\\s]+")) {
			try {
				if(!aV.isEmpty() && aValues.size() < TRY_MAX) {
					aValues.add(Double.parseDouble(aV.replace("%", "")));
				}
			}
			catch(NumberFormatException e) {
			}
		}
		if(aValues.isEmpty()) {
			throw new AssistantDriver.StepException("no value to try");
		}
		Object[] aCO = new Object[3];
		tde.gui.display.syncExec(() -> {
			com.cubaix.TDenlive.medias.Clip aC = findClip(tde, aN);
			aCO[0] = aC;
			if(aC != null) {
				for(com.cubaix.TDenlive.processors.Processor aP : aC.getProcessors()) {
					if(aP instanceof com.cubaix.TDenlive.processors.Objects3D) {
						aCO[1] = aP;
					}
				}
				List<Long> aTs = clipTimes(aC, str(aStep, "at") != null ? str(aStep, "at") : "middle");
				aCO[2] = aTs.isEmpty() ? null : aTs.get(0);
			}
		});
		if(aCO[1] == null) {
			throw new AssistantDriver.StepException("no clip of a 3D model "+(aN == null ? "selected" : "of \""+aN+"\""));
		}
		com.cubaix.TDenlive.medias.Clip aClip = (com.cubaix.TDenlive.medias.Clip)aCO[0];
		com.cubaix.TDenlive.processors.Objects3D aOb = (com.cubaix.TDenlive.processors.Objects3D)aCO[1];
		long aT = aCO[2] == null ? aClip.getStartTimeMS()+aClip.getDurationMS()/2 : (Long)aCO[2];
		int aH = TRY_H, aW = Math.max(1, (int)Math.round(TRY_H*tde.config.outRatio));
		double[] aPivot = aOb.getBaseModel().getTarget();
		long aMediaT = Math.max(0, aClip.mediaTimeMS(aT));
		StringBuilder aSB = new StringBuilder("try of ").append(aFwd ? "forward" : "scale").append(" for \"")
				.append(aClip.getMedia().displayName()).append("\"").append(String.format(java.util.Locale.ROOT, " at %.2f s", aT/1000.0))
				.append(" (nothing changed; x, y, w, h in % of the frame):");
		double aBest = Double.NaN;
		//The values are counted from the start of the clip, as edit_3d_clip at a time does
		com.cubaix.TDenlive.model3d.Model3D aRef = aOb.startRef(aT);
		for(double aV : aValues) {
			com.cubaix.TDenlive.model3d.Model3D aM = aOb.modelAt(aT);
			if(aFwd) {
				aM.targetX = aRef.targetX;
				aM.targetY = aRef.targetY;
				aM.targetZ = aRef.targetZ;
				aM.yaw = aRef.yaw;
				aM.pitch = aRef.pitch;
				aM.distance = aRef.distance;
			}
			else {
				for(com.cubaix.TDenlive.model3d.Object3D aO : aM.objects) {
					com.cubaix.TDenlive.model3d.Object3D aR = aRef.findById(aO.id);
					if(aO.parent < 0 && aR != null) {
						aO.sx = aR.sx;
						aO.sy = aR.sy;
						aO.sz = aR.sz;
					}
				}
			}
			if(aFwd) {
				//As Objects3DGUI.dolly(): the camera nearer, the screen plane kept
				double aYaw = Math.toRadians(aM.yaw);
				double aPitch = Math.toRadians(Math.max(com.cubaix.TDenlive.model3d.Model3D.MIN_PITCH,
						Math.min(com.cubaix.TDenlive.model3d.Model3D.MAX_PITCH, aM.pitch)));
				double aShift = aV*aM.distance;
				aM.targetX -= Math.cos(aPitch)*Math.sin(aYaw)*aShift;
				aM.targetY -= Math.sin(aPitch)*aShift;
				aM.targetZ -= Math.cos(aPitch)*Math.cos(aYaw)*aShift;
			}
			else {
				//As the Scale fields of the objects at the root
				for(com.cubaix.TDenlive.model3d.Object3D aO : aM.objects) {
					if(aO.parent < 0) {
						aO.sx *= aV;
						aO.sy *= aV;
						aO.sz *= aV;
					}
				}
			}
			com.cubaix.TDenlive.model3d.Renderer3D.Options aOpt = new com.cubaix.TDenlive.model3d.Renderer3D.Options();
			aOpt.ss = 1;
			aOpt.pivot = aPivot;
			aOpt.timeMS = aMediaT;
			double aSpin = aM.spin*aMediaT/1000.0;
			com.cubaix.TDenlive.model3d.Renderer3D.Result[] aRs = com.cubaix.TDenlive.model3d.Renderer3D.renderPair(aM, aW, aH, aSpin, aOpt);
			int[] aBL = com.cubaix.TDenlive.utils.ImageMeasure.opaqueBox(aRs[0].image);
			int[] aBR = com.cubaix.TDenlive.utils.ImageMeasure.opaqueBox(aRs[1].image);
			aSB.append(String.format(java.util.Locale.ROOT, "\n- %s=%s: ", aFwd ? "forward" : "scale", aV));
			if(aBL == null) {
				aSB.append("NOT VISIBLE");
				continue;
			}
			boolean aTouch = com.cubaix.TDenlive.utils.ImageMeasure.touches(aBL, aW, aH);
			aSB.append(String.format(java.util.Locale.ROOT, "x %.0f, y %.0f, w %.0f, h %.0f", 100.0*aBL[0]/aW, 100.0*aBL[1]/aH,
					100.0*aBL[2]/aW, 100.0*aBL[3]/aH)).append(aTouch ? ", TOUCHES AN EDGE" : ", inside");
			if(aBR != null) {
				double aP = ((aBR[0]+aBR[2]/2.0)-(aBL[0]+aBL[2]/2.0))*100.0/aW;
				aSB.append(String.format(java.util.Locale.ROOT, ", parallax %.2f %%", aP));
			}
			if(aM.spin != 0) {
				//The largest extent over a whole turn
				int[] aU = null;
				for(int aDeg = 0;aDeg < 360;aDeg += 30) {
					int[] aB = com.cubaix.TDenlive.utils.ImageMeasure.opaqueBox(com.cubaix.TDenlive.model3d.Renderer3D.render(aM, aW, aH, -1, aDeg, aOpt).image);
					if(aB != null) {
						aU = aU == null ? aB : new int[] {Math.min(aU[0], aB[0]), Math.min(aU[1], aB[1]),
								Math.max(aU[0]+aU[2], aB[0]+aB[2])-Math.min(aU[0], aB[0]), Math.max(aU[1]+aU[3], aB[1]+aB[3])-Math.min(aU[1], aB[1])};
					}
				}
				if(aU != null) {
					aTouch = com.cubaix.TDenlive.utils.ImageMeasure.touches(aU, aW, aH);
					aSB.append(String.format(java.util.Locale.ROOT, "; over a whole turn: w %.0f, h %.0f", 100.0*aU[2]/aW, 100.0*aU[3]/aH))
						.append(aTouch ? ", TOUCHES AN EDGE while it turns" : ", inside while it turns");
				}
			}
			if(!aTouch && (Double.isNaN(aBest) || aV > aBest)) {
				aBest = aV;
			}
		}
		aSB.append(Double.isNaN(aBest) ? "\nEvery value touches an edge (or is not visible): try smaller values."
				: "\nThe largest value that touches no edge: "+(aFwd ? "forward=" : "scale=")+aBest
					+" (use it, or a little less to keep a margin).");
		return aSB.toString();
	}







	/**
	 * Programmed check of a clip in the montage ("clip" = the name of its media, none: the selected one; "at":
	 * start, middle, end of the clip or seconds of the montage, several separated by commas): its image after its
	 * processors computed at those times, then for each: where its visible part is in the frame (percent of the
	 * width / height), its size, whether it goes out of the frame, and its depth (the horizontal shift between the
	 * left and the right view: in front of the screen, on it, behind it)
	 */
	String measure(Map<String,Object> aStep) throws AssistantDriver.StepException {
		String aName = str(aStep, "clip");
		if(aName == null || aName.isEmpty()) {
			aName = str(aStep, "name");
		}
		final String aN = aName;
		com.cubaix.TDenlive.medias.Clip[] aC = {null};
		MonitorGUI[] aMon = {null};
		tde.gui.display.syncExec(() -> {
			aC[0] = findClip(tde, aN);
			aMon[0] = tde.gui.monitorGUI;
		});
		if(aC[0] == null) {
			throw new AssistantDriver.StepException("no clip "+(aN == null ? "selected" : "of \""+aN+"\"")+" in the montage edited");
		}
		com.cubaix.TDenlive.medias.Clip aClip = aC[0];
		List<Long> aTimes = clipTimes(aClip, str(aStep, "at") != null ? str(aStep, "at") : str(aStep, "time"));
		if(aTimes.isEmpty()) {
			throw new AssistantDriver.StepException("\"at\": start, middle, end, or seconds of the montage");
		}
		List<double[]> aMs = new ArrayList<double[]>();
		List<Long> aMTimes = new ArrayList<Long>();
		StringBuilder aSB = new StringBuilder("measure of the clip \"").append(aClip.getMedia().displayName())
			.append("\" in the frame of the montage (x, y of the top left corner and w, h in % of the frame; 0,0 = top left):");
		int aMode = aMon[0].processingMode;
		com.cubaix.TDenlive.processors.Inpainting.Precomputer.suspend();
		try {
			for(long aT : aTimes) {
				aSB.append(String.format(java.util.Locale.ROOT, "\n- at %.2f s: ", aT/1000.0));
				if(aT < aClip.getStartTimeMS() || aT >= aClip.getStartTimeMS()+aClip.getDurationMS()) {
					aSB.append("the clip is not shown at this time");
					continue;
				}
				java.awt.image.BufferedImage[] aLR;
				synchronized(aMon[0]) {
					//Without the crop box drawn over a selected clip (it frames the whole image)
					com.cubaix.TDenlive.processors.StereoAligner.hideBox = true;
					try {
						tde.timeLineStack.reBuild(aMode, aT);
						aLR = aClip.lastFinal();
					}
					finally {
						com.cubaix.TDenlive.processors.StereoAligner.hideBox = false;
					}
				}
				if(aLR == null) {
					aSB.append("no image");
					continue;
				}
				int aW = aLR[0].getWidth(), aH = aLR[0].getHeight();
				int[] aBL = com.cubaix.TDenlive.utils.ImageMeasure.opaqueBox(aLR[0]);
				int[] aBR = com.cubaix.TDenlive.utils.ImageMeasure.opaqueBox(aLR[1]);
				if(aBL == null && aBR == null) {
					aSB.append("NOT VISIBLE (nothing of the clip in the frame: out of the frame, too small, or transparent)");
					continue;
				}
				int[] aB = aBL != null ? aBL : aBR;
				aSB.append(String.format(java.util.Locale.ROOT, "x %.0f, y %.0f, w %.0f, h %.0f", 100.0*aB[0]/aW, 100.0*aB[1]/aH,
						100.0*aB[2]/aW, 100.0*aB[3]/aH));
				List<String> aCut = new ArrayList<String>();
				if(aB[0] <= 0) aCut.add("left");
				if(aB[0]+aB[2] >= aW) aCut.add("right");
				if(aB[1] <= 0) aCut.add("top");
				if(aB[1]+aB[3] >= aH) aCut.add("bottom");
				if(aB[2] >= aW && aB[3] >= aH) {
					aSB.append(" (fills the whole frame)");
				}
				else if(!aCut.isEmpty()) {
					aSB.append(" (TOUCHES / GOES OUT OF the ").append(String.join(", ", aCut)).append(" edge)");
				}
				else {
					aSB.append(" (inside the frame)");
				}
				double aP = 0;
				if(aBL != null && aBR != null && !(aB[2] >= aW && aB[3] >= aH)) {
					//Parallax of the centers: right view shifted to the left = in front of the screen
					aP = ((aBR[0]+aBR[2]/2.0)-(aBL[0]+aBL[2]/2.0))*100.0/aW;
					aSB.append(String.format(java.util.Locale.ROOT, ", parallax %.2f %% of the width: ", aP))
						.append(Math.abs(aP) < 0.15 ? "on the screen plane" : aP < 0 ? "IN FRONT of the screen (comes out)" : "BEHIND the screen");
				}
				//A 3D model that turns: also over a whole turn, as the tools and edit_3d_clip report it (the image of one
				//time is not its largest extent)
				for(com.cubaix.TDenlive.processors.Processor aPr : aClip.getProcessors()) {
					if(aPr instanceof com.cubaix.TDenlive.processors.Objects3D && ((com.cubaix.TDenlive.processors.Objects3D)aPr).modelAt(aT).spin != 0) {
						double[] aE = ((com.cubaix.TDenlive.processors.Objects3D)aPr).extent3D(aClip, aT, false, 1, tde.config.outRatio);
						aSB.append(String.format(java.util.Locale.ROOT, "; over a whole turn: %.0f %% of the frame (w %.0f %%, h %.0f %%), %s",
								aE[0]*100, aE[2], aE[3], aE[1] > 0 ? "TOUCHES AN EDGE while it turns" : "inside while it turns"));
						if(aE[1] > 0) {
							aCut.add("while it turns");
						}
					}
				}
				aMs.add(new double[] {100.0*aB[2]/aW, 100.0*aB[3]/aH, aP, aCut.isEmpty() ? 0 : 1});
				aMTimes.add(aT);
			}
		}
		finally {
			com.cubaix.TDenlive.processors.Inpainting.Precomputer.resume();
			tde.gui.display.asyncExec(aMon[0]::redraw);
		}
		//Compared with the first time: what changed (to judge an animation against the request)
		if(aMs.size() > 1) {
			double[] a0 = aMs.get(0);
			aSB.append("\ncompared with ").append(String.format(java.util.Locale.ROOT, "%.2f s", aMTimes.get(0)/1000.0)).append(":");
			for(int i = 1;i < aMs.size();i++) {
				double[] a = aMs.get(i);
				double aSize = a0[0] > 0 ? a[0]/a0[0] : 1;
				double aDP = a[2]-a0[2];
				aSB.append(String.format(java.util.Locale.ROOT, "\n- at %.2f s: size x%.2f (%s), depth %s%s", aMTimes.get(i)/1000.0, aSize,
						Math.abs(aSize-1) < 0.02 ? "the same" : aSize > 1 ? "bigger" : "smaller",
						Math.abs(aDP) < 0.1 ? "the same" : aDP < 0 ? String.format(java.util.Locale.ROOT, "more in front (%.2f %%)", aDP)
								: String.format(java.util.Locale.ROOT, "farther back (+%.2f %%)", aDP),
						a[3] > 0 ? ", TOUCHES AN EDGE" : ""));
			}
			aSB.append("\nJudge these numbers against the request: when they match it, the request is done (DONE); undo only ")
				.append("what they show wrong.");
		}
		return aSB.toString();
	}

	/** The XML of a media or a clip, compact: one line per tag, no indentation */
	static String compactXml(com.cubaix.TDenlive.medias.Media aM) throws Exception {
		StringBuffer aSB = new StringBuffer();
		aM.saveProject(aSB);
		//name{ key=value ... }: half the tokens of the XML (AssistantFormat.xml)
		return AssistantFormat.xml(aSB.toString())+"\n";
	}

	/**
	 * Every characteristic of an element of the project, as saved in the project: "name" = a media of the media list
	 * (its settings: a 3D model with its objects, textures, colors, camera, spin...) and each of its clips in all the
	 * montages (line, start, end, the processors with their keys); no name: the selected clip and its media
	 */
	String describe(Map<String,Object> aStep) throws AssistantDriver.StepException {
		String aName = str(aStep, "name");
		if(aName == null || aName.isEmpty()) {
			aName = str(aStep, "clip");
		}
		final String aN = aName == null ? "" : aName.trim().toLowerCase();
		String[] aRes = {null};
		String[] aErr = {null};
		tde.gui.display.syncExec(() -> {
			try {
				com.cubaix.TDenlive.medias.Media aFound = null;
				if(aN.isEmpty()) {
					if(tde.selected.clips.isEmpty()) {
						aErr[0] = "no name and no selected clip: describe name=<name of a media>";
						return;
					}
					aFound = tde.selected.clips.lastElement().getMedia();
				}
				else {
					for(com.cubaix.TDenlive.medias.Media aM : tde.mediaList.mediaList) {
						if(aM.displayName().toLowerCase().equals(aN)) {
							aFound = aM;
							break;
						}
					}
					if(aFound == null) {
						for(com.cubaix.TDenlive.medias.Media aM : tde.mediaList.mediaList) {
							if(aM.displayName().toLowerCase().contains(aN)) {
								aFound = aM;
								break;
							}
						}
					}
				}
				if(aFound == null) {
					aErr[0] = "no media named \""+aN+"\" (the names are in the state of the project)";
					return;
				}
				StringBuilder aSB = new StringBuilder("characteristics of \"").append(aFound.displayName())
						.append("\" (").append(aFound.getClass().getSimpleName()).append("), as saved in the project:\n")
						.append(compactXml(aFound));
				for(com.cubaix.TDenlive.medias.Montage aMo : tde.montages) {
					Vector<com.cubaix.TDenlive.medias.VideoTimeLine> aLines = new Vector<com.cubaix.TDenlive.medias.VideoTimeLine>(aMo.stack.videoTimeLineStack);
					aLines.addAll(aMo.stack.audioTimeLineStack);
					for(com.cubaix.TDenlive.medias.VideoTimeLine aTL : aLines) {
						for(com.cubaix.TDenlive.medias.Clip aC : aTL.clipList) {
							if(aC.getMedia() != aFound) {
								continue;
							}
							aSB.append("\nits clip in the montage \"").append(aMo.displayName(tde)).append("\", line ")
								.append(aTL.getName()).append(String.format(java.util.Locale.ROOT, ", %.2f s to %.2f s",
									aC.getStartTimeMS()/1000.0, (aC.getStartTimeMS()+aC.getDurationMS())/1000.0))
								.append(tde.selected.clips.contains(aC) ? " (selected)" : "").append(", with its processors (the keys: time= in ms from the clip start):\n")
								.append(compactXml(aC));
						}
					}
				}
				String aT = aSB.toString();
				if(aT.length() > MAX_DESCRIBE) {
					aT = aT.substring(0, MAX_DESCRIBE)+"\n… (cut)";
				}
				aRes[0] = aT;
			}
			catch(Throwable t) {
				aErr[0] = "cannot describe: "+t;
			}
		});
		if(aErr[0] != null) {
			throw new AssistantDriver.StepException(aErr[0]);
		}
		return aRes[0];
	}

	/** First characters of a text file (subtitles, script, notes, a project: its XML) */
	String readText(Map<String,Object> aStep) throws AssistantDriver.StepException {
		File aF = file(str(aStep, "path"));
		if(aF == null || !aF.isFile()) {
			throw new AssistantDriver.StepException("no file "+str(aStep, "path"));
		}
		try {
			byte[] aB = Files.readAllBytes(aF.toPath());
			String aT = new String(aB, 0, Math.min(aB.length, MAX_TEXT*4), StandardCharsets.UTF_8);
			if(aT.chars().limit(2000).filter(c -> c == 0).count() > 0) {
				throw new AssistantDriver.StepException("not a text file: "+aF);
			}
			if(aT.length() > MAX_TEXT) {
				aT = aT.substring(0, MAX_TEXT)+"\n… (cut)";
			}
			return "text of "+aF.getAbsolutePath()+":\n"+aT;
		}
		catch(AssistantDriver.StepException e) {
			throw e;
		}
		catch(Throwable t) {
			throw new AssistantDriver.StepException("cannot read "+aF+": "+t.getMessage());
		}
	}
}
