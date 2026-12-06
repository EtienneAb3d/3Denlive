package com.cubaix.TDenlive.processors;

import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Tools that a processor offers to the AI assistant, as the tools of an MCP server: computations of what its
 * settings would give, without showing anything and without changing the project, so that the assistant decides
 * the values before doing the gestures (GUI/AssistantTools lists and calls them).
 */
public interface Simulable {
	/** Its tools: {name, parameters, what it returns}, in English for the model */
	String[][] tools();

	/**
	 * Runs the tool aName (its arguments aArgs, the values of the sliders as set_value takes them) at aTime (time of
	 * the montage, in the clip); aInput gives, when asked, the image entering this processor at that time (left
	 * view). Changes nothing. The result in English for the model.
	 */
	String callTool(String aName,Map<String,String> aArgs,long aTime,Supplier<BufferedImage> aInput) throws Exception;

	/** The numbers of a list "0.1,0.2 0.3" */
	static java.util.List<Double> values(String aList) {
		java.util.List<Double> aL = new java.util.ArrayList<Double>();
		if(aList == null) {
			return aL;
		}
		for(String aV : aList.split("[,;\\s]+")) {
			try {
				if(!aV.isEmpty() && aL.size() < 16) {
					aL.add(Double.parseDouble(aV.replace("%", "")));
				}
			}
			catch(NumberFormatException e) {
			}
		}
		return aL;
	}

	static String f(double aV) {
		return String.format(java.util.Locale.ROOT, "%.0f", aV);
	}
}
