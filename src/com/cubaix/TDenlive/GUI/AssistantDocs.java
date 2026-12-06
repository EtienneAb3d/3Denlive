package com.cubaix.TDenlive.GUI;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Documentation of the AI assistant: the Markdown files of the Assistant/ folder of the application (distrib/
 * in development, copied into the deliveries, readable by the user). README.md is the table of contents: one link
 * per file describing a function in detail (English). The assistant reads them to answer (files()), and the chat
 * icon shows them in the central panel, rendered in HTML (render(): one page per file, in
 * ~/3Denlive/AssistantDoc/, the links between the files kept).
 */
public class AssistantDocs {
	public static final String DIR = "Assistant";
	public static final String README = "README.md";

	/**
	 * The folder of the documentation (relative to the working directory: distrib/ or the delivery)
	 */
	public static File dir() {
		return new File(DIR).getAbsoluteFile();
	}

	public static boolean exists() {
		return new File(dir(), README).isFile();
	}

	public static String read(String aName) {
		try {
			File aF = new File(dir(), aName);
			if(!aF.isFile() || !aF.getCanonicalPath().startsWith(dir().getCanonicalPath())) {
				return null;
			}
			return new String(Files.readAllBytes(aF.toPath()), StandardCharsets.UTF_8);
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
	}

	static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\(([^)\\s]+)\\)");

	/**
	 * The files listed by README.md: name -> its line of the table of contents (title and summary, the links
	 * replaced by their text), in their order
	 */
	public static Map<String,String> files() {
		Map<String,String> aM = new LinkedHashMap<String,String>();
		String aR = read(README);
		if(aR == null) {
			return aM;
		}
		//Only the table of contents (the topics above it link sections, not files)
		aR = aR.replace("\r", "");
		int aToc = aR.indexOf("## Table of contents");
		if(aToc >= 0) {
			aR = aR.substring(aToc);
		}
		//The continuation lines of an item joined to it
		for(String aLine : aR.replaceAll("\n[ \t]+(?=\\S)", " ").split("\n")) {
			Matcher aMt = LINK.matcher(aLine);
			while(aMt.find()) {
				String aTarget = aMt.group(2);
				int aHash = aTarget.indexOf('#');
				if(aHash >= 0) {
					aTarget = aTarget.substring(0, aHash);
				}
				if(aTarget.toLowerCase().endsWith(".md") && !aTarget.contains("/") && !aM.containsKey(aTarget)
						&& new File(dir(), aTarget).isFile()) {
					aM.put(aTarget, LINK.matcher(aLine).replaceAll("$1").replaceAll("^\\s*([-*+]|\\d+[.)])\\s+", "").trim());
				}
			}
		}
		return aM;
	}

	/** A section of the documentation: a "## " heading of a file (or its introduction) and its text */
	public static class Section {
		public String id;
		public String file;
		public String title;
		public String heading;
		public String text;
	}

	/**
	 * The sections of the files of the table of contents, in its order: "S1", "S2"... For the reading of the
	 * assistant: it chooses in their index (file title > heading) the ones it reads. The introduction of a file
	 * (before its first "## ") is a section when it holds more than its title.
	 */
	public static java.util.List<Section> sections() {
		java.util.List<Section> aL = new java.util.ArrayList<Section>();
		for(String aF : files().keySet()) {
			String aT = read(aF);
			if(aT == null) {
				continue;
			}
			aT = aT.replace("\r", "");
			String aTitle = aF;
			java.util.regex.Matcher aTM = Pattern.compile("(?m)^# (.+)$").matcher(aT);
			if(aTM.find()) {
				aTitle = aTM.group(1).trim();
			}
			String[] aParts = aT.split("(?m)^(?=## )");
			for(String aP : aParts) {
				String aH;
				String aBody = aP.trim();
				if(aBody.startsWith("## ")) {
					int aNl = aBody.indexOf('\n');
					aH = (aNl < 0 ? aBody : aBody.substring(0, aNl)).substring(3).trim();
				}
				else {
					//The introduction: without its title line
					aBody = aBody.replaceFirst("^# .*\n?", "").trim();
					if(aBody.length() < 40) {
						continue;
					}
					aH = "Introduction";
				}
				Section aS = new Section();
				aS.id = "S"+(aL.size()+1);
				aS.file = aF;
				aS.title = aTitle;
				aS.heading = aH;
				aS.text = aBody;
				aL.add(aS);
			}
		}
		//The links to other parts ([label](file.md#heading)) given with the id of their section, so that the
		//assistant can read it (step read_doc); each section of a file with an introduction points to it (the
		//general part of the file)
		for(Section aS : aL) {
			Matcher aM = LINK.matcher(aS.text);
			StringBuilder aOut = new StringBuilder();
			while(aM.find()) {
				Section aT = linked(aL, aS.file, aM.group(2));
				aM.appendReplacement(aOut, Matcher.quoteReplacement(aT == null ? aM.group(0)
						: aM.group(1)+" (section "+aT.id+")"));
			}
			aM.appendTail(aOut);
			aS.text = aOut.toString();
			Section aIntro = null;
			for(Section aO : aL) {
				if(aO.file.equals(aS.file) && "Introduction".equals(aO.heading)) {
					aIntro = aO;
					break;
				}
			}
			if(aIntro != null && aIntro != aS) {
				aS.text += "\n(General part of this file: section "+aIntro.id+".)";
			}
		}
		return aL;
	}

	/** A topic of README.md ("## Topics"): every section about one kind of task, from all the files */
	public static class Topic {
		public String id;
		public String name;
		public List<String> sections = new ArrayList<String>();
	}

	/**
	 * The topics of README.md, "T1", "T2"...: one item per topic, "- **name**: links", a link to a file without
	 * anchor = all its sections
	 */
	public static List<Topic> topics(List<Section> aAll) {
		List<Topic> aL = new ArrayList<Topic>();
		String aR = read(README);
		if(aR == null) {
			return aL;
		}
		aR = aR.replace("\r", "");
		int aStart = aR.indexOf("## Topics");
		if(aStart < 0) {
			return aL;
		}
		int aEnd = aR.indexOf("\n## ", aStart+3);
		String aPart = aR.substring(aStart, aEnd < 0 ? aR.length() : aEnd).replaceAll("\n[ \t]+(?=\\S)", " ");
		Pattern aItem = Pattern.compile("^\\s*[-*]\\s+\\*\\*(.+?)\\*\\*:?(.*)$");
		for(String aLine : aPart.split("\n")) {
			Matcher aM = aItem.matcher(aLine);
			if(!aM.matches()) {
				continue;
			}
			Topic aT = new Topic();
			aT.id = "T"+(aL.size()+1);
			aT.name = aM.group(1).trim();
			Matcher aLk = LINK.matcher(aM.group(2));
			while(aLk.find()) {
				String aTarget = aLk.group(2);
				if(!aTarget.contains("#")) {
					for(Section aS : aAll) {
						if(aS.file.equals(aTarget) && !aT.sections.contains(aS.id)) {
							aT.sections.add(aS.id);
						}
					}
				}
				else {
					Section aS = linked(aAll, README, aTarget);
					if(aS != null && !aT.sections.contains(aS.id)) {
						aT.sections.add(aS.id);
					}
				}
			}
			aL.add(aT);
		}
		return aL;
	}

	/** Slug of a heading, as the anchors of the links: lower case, words joined by "-" */
	static String slug(String aHeading) {
		//The same ids as the headings of the HTML pages (toHtml())
		return aHeading.toLowerCase().replaceAll("[^a-z0-9 -]", "").trim().replace(' ', '-');
	}

	/** The section a link points to: "file.md#anchor" (its heading starts with the anchor), "file.md" (its first section), "#anchor" (this file) */
	static Section linked(List<Section> aL,String aFrom,String aTarget) {
		int aHash = aTarget.indexOf('#');
		String aFile = aHash < 0 ? aTarget : aTarget.substring(0, aHash);
		String aAnchor = aHash < 0 ? null : aTarget.substring(aHash+1).toLowerCase();
		if(aFile.isEmpty()) {
			aFile = aFrom;
		}
		if(!aFile.toLowerCase().endsWith(".md")) {
			return null;
		}
		for(Section aS : aL) {
			if(aS.file.equals(aFile) && (aAnchor == null || slug(aS.heading).startsWith(aAnchor))) {
				return aS;
			}
		}
		return null;
	}

	/**
	 * Every .md file of the folder rendered in HTML into aOutDir
	 * @return the page of README.md, null if the folder is missing
	 */
	public static File render(File aOutDir) {
		File[] aMds = dir().listFiles((aD, aN) -> aN.toLowerCase().endsWith(".md"));
		if(aMds == null || !exists()) {
			return null;
		}
		aOutDir.mkdirs();
		for(File aMd : aMds) {
			try {
				String aText = new String(Files.readAllBytes(aMd.toPath()), StandardCharsets.UTF_8);
				String aName = aMd.getName().replaceAll("(?i)[.]md$", ".html");
				String aTitle = aMd.getName().replaceAll("(?i)[.]md$", "");
				Files.write(new File(aOutDir, aName).toPath(), page(aTitle, toHtml(aText), !aMd.getName().equals(README))
						.getBytes(StandardCharsets.UTF_8));
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
			}
		}
		return new File(aOutDir, "README.html");
	}

	static String page(String aTitle,String aBody,boolean aBack) {
		return "<!doctype html>\n<html><head><meta charset=\"utf-8\"><title>"+esc(aTitle)+"</title>\n<style>\n"
				+"body{font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;background:#ffffff;color:#222;"
				+"max-width:900px;margin:0 auto;padding:18px 28px 40px;line-height:1.5;font-size:14px}\n"
				+"h1{color:#821ec8;border-bottom:2px solid #821ec8;padding-bottom:4px}\n"
				+"h2{color:#1e4c8c;margin-top:1.6em;border-bottom:1px solid #ddd}\nh3{color:#1e4c8c}\n"
				+"a{color:#821ec8}\ncode{background:#f2eef8;padding:1px 4px;border-radius:3px;font-size:92%}\n"
				+"pre{background:#f6f4fa;border:1px solid #e2dbef;padding:10px;border-radius:6px;overflow:auto}\n"
				+"pre code{background:none;padding:0}\n"
				+"table{border-collapse:collapse;margin:8px 0}td,th{border:1px solid #ddd;padding:4px 8px;vertical-align:top}"
				+"th{background:#f2eef8}\nblockquote{border-left:4px solid #c9b2e6;margin:8px 0;padding:2px 12px;color:#555}\n"
				+".back{font-size:12px}\n</style></head><body>\n"
				+(aBack ? "<p class=\"back\"><a href=\"README.html\">&#8592; README</a></p>\n" : "")
				+aBody+"\n</body></html>\n";
	}

	static String esc(String aS) {
		return aS.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}

	/**
	 * Inline Markdown: code, bold, italic, links (a .md file becomes its .html page)
	 */
	static String inline(String aS) {
		StringBuilder aSB = new StringBuilder();
		//Code spans first, kept as they are
		String[] aParts = aS.split("`", -1);
		for(int i = 0;i < aParts.length;i++) {
			if(i % 2 == 1 && i < aParts.length-1) {
				aSB.append("<code>").append(esc(aParts[i])).append("</code>");
				continue;
			}
			String aT = esc(i % 2 == 1 ? "`"+aParts[i] : aParts[i]);
			Matcher aM = LINK.matcher(aT);
			StringBuilder aL = new StringBuilder();
			while(aM.find()) {
				String aHref = aM.group(2).replaceAll("(?i)[.]md(#|$)", ".html$1");
				aM.appendReplacement(aL, Matcher.quoteReplacement("<a href=\""+aHref+"\">"+aM.group(1)+"</a>"));
			}
			aM.appendTail(aL);
			aT = aL.toString().replaceAll("\\*\\*([^*]+)\\*\\*", "<b>$1</b>")
					.replaceAll("(^|[^*\\w])\\*([^*\\s][^*]*)\\*", "$1<i>$2</i>")
					.replaceAll("(^|\\W)_([^_\\s][^_]*)_(\\W|$)", "$1<i>$2</i>$3");
			aSB.append(aT);
		}
		return aSB.toString();
	}

	/**
	 * Markdown to HTML: headings, paragraphs, lists (nested by indentation), code blocks, quotes, tables, rules
	 */
	public static String toHtml(String aMd) {
		String[] aLines = aMd.replace("\r", "").split("\n", -1);
		StringBuilder aH = new StringBuilder();
		List<String> aPara = new ArrayList<String>();
		//Open lists: indentation and tag
		List<int[]> aLists = new ArrayList<int[]>();
		int i = 0;
		while(i < aLines.length) {
			String aL = aLines[i];
			String aT = aL.trim();
			if(aT.startsWith("```")) {
				flushPara(aH, aPara);
				//Indented: inside the item of the list (its numbering goes on)
				if(!aL.startsWith(" ") && !aL.startsWith("\t")) {
					closeLists(aH, aLists, -1);
				}
				StringBuilder aCode = new StringBuilder();
				i++;
				while(i < aLines.length && !aLines[i].trim().startsWith("```")) {
					aCode.append(esc(aLines[i])).append('\n');
					i++;
				}
				aH.append("<pre><code>").append(aCode).append("</code></pre>\n");
				i++;
				continue;
			}
			if(aT.isEmpty()) {
				flushPara(aH, aPara);
				i++;
				continue;
			}
			Matcher aHead = Pattern.compile("^(#{1,6})\\s+(.*)$").matcher(aT);
			if(aHead.matches()) {
				flushPara(aH, aPara);
				closeLists(aH, aLists, -1);
				int aN = aHead.group(1).length();
				String aText = aHead.group(2);
				String aId = aText.toLowerCase().replaceAll("[^a-z0-9 -]", "").trim().replace(' ', '-');
				aH.append("<h").append(aN).append(" id=\"").append(aId).append("\">").append(inline(aText))
					.append("</h").append(aN).append(">\n");
				i++;
				continue;
			}
			if(aT.matches("^(-{3,}|\\*{3,}|_{3,})$")) {
				flushPara(aH, aPara);
				closeLists(aH, aLists, -1);
				aH.append("<hr>\n");
				i++;
				continue;
			}
			if(aT.startsWith("|")) {
				flushPara(aH, aPara);
				closeLists(aH, aLists, -1);
				aH.append("<table>\n");
				boolean aHeader = i+1 < aLines.length && aLines[i+1].trim().matches("^\\|?[\\s:|-]+\\|?$");
				boolean aFirst = true;
				while(i < aLines.length && aLines[i].trim().startsWith("|")) {
					String aRow = aLines[i].trim();
					if(aRow.matches("^\\|?[\\s:|-]+\\|?$")) {
						i++;
						continue;
					}
					aRow = aRow.replaceAll("^\\|", "").replaceAll("\\|$", "");
					String aCell = aFirst && aHeader ? "th" : "td";
					aH.append("<tr>");
					for(String aC : aRow.split("\\|", -1)) {
						aH.append("<").append(aCell).append(">").append(inline(aC.trim())).append("</").append(aCell).append(">");
					}
					aH.append("</tr>\n");
					aFirst = false;
					i++;
				}
				aH.append("</table>\n");
				continue;
			}
			if(aT.startsWith(">")) {
				flushPara(aH, aPara);
				closeLists(aH, aLists, -1);
				StringBuilder aQ = new StringBuilder();
				while(i < aLines.length && aLines[i].trim().startsWith(">")) {
					aQ.append(inline(aLines[i].trim().substring(1).trim())).append(' ');
					i++;
				}
				aH.append("<blockquote><p>").append(aQ.toString().trim()).append("</p></blockquote>\n");
				continue;
			}
			Matcher aItem = Pattern.compile("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$").matcher(aL);
			if(aItem.matches()) {
				flushPara(aH, aPara);
				int aIndent = aItem.group(1).replace("\t", "    ").length();
				String aTag = aItem.group(2).matches("\\d+[.)]") ? "ol" : "ul";
				//Deeper lists closed, a new deeper one opened
				while(!aLists.isEmpty() && aLists.get(aLists.size()-1)[0] > aIndent) {
					closeLast(aH, aLists);
				}
				if(aLists.isEmpty() || aLists.get(aLists.size()-1)[0] < aIndent) {
					aLists.add(new int[] {aIndent, "ol".equals(aTag) ? 1 : 0});
					aH.append("<").append(aTag).append(">\n");
				}
				else {
					aH.append("</li>\n");
				}
				StringBuilder aText = new StringBuilder(aItem.group(3));
				i++;
				//Continuation lines of the item
				while(i < aLines.length && !aLines[i].trim().isEmpty() && aLines[i].startsWith(" ")
						&& !aLines[i].trim().matches("^([-*+]|\\d+[.)])\\s+.*$")) {
					aText.append(' ').append(aLines[i].trim());
					i++;
				}
				aH.append("<li>").append(inline(aText.toString()));
				continue;
			}
			if(!aLists.isEmpty() && aL.startsWith(" ")) {
				aH.append(' ').append(inline(aT));
				i++;
				continue;
			}
			closeLists(aH, aLists, -1);
			aPara.add(aT);
			i++;
		}
		flushPara(aH, aPara);
		closeLists(aH, aLists, -1);
		return aH.toString();
	}

	static void flushPara(StringBuilder aH,List<String> aPara) {
		if(aPara.isEmpty()) {
			return;
		}
		aH.append("<p>").append(inline(String.join(" ", aPara))).append("</p>\n");
		aPara.clear();
	}

	static void closeLast(StringBuilder aH,List<int[]> aLists) {
		int[] aL = aLists.remove(aLists.size()-1);
		aH.append("</li>\n</").append(aL[1] == 1 ? "ol" : "ul").append(">\n");
	}

	static void closeLists(StringBuilder aH,List<int[]> aLists,int aIndent) {
		while(!aLists.isEmpty() && aLists.get(aLists.size()-1)[0] > aIndent) {
			closeLast(aH, aLists);
		}
	}
}
