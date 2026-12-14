package com.cubaix.TDenlive.GUI;

import java.util.Map;

import com.cubaix.TDenlive.TDenlive;

/**
 * The gestures of the assistant on the real application, without a model: each step line done by AssistantGUI.doStep()
 * as the planner does it, its result checked (a step that fails, the value of the slider not set). Written because
 * every set_value of the real runs failed ("not a slider or a number") while the benches counted the plans right.
 * Usage (in the sandbox of real/driver_test.sh): DriverTest <project.3De> <report.txt>
 */
public class DriverTest {
	/** {step line, text the result must hold, text the state after must hold (null: not checked)} */
	static final String[][] STEPS = {
		{"select_clip name=Beach.mp4 line=V2", "clicked", null},
		{"add_processor name=ColorTemperature clip=Beach.mp4", "", null},
		{"set_value key=ColorTemperature_kelvin value=8000", "to 8000", "kelvin=8000"},
		{"add_processor name=Vibrance clip=Beach.mp4", "", null},
		{"set_value key=Vibrance_intensity value=40", "to 40", "intensity=40"},
		{"add_processor name=HueSaturation clip=Beach.mp4", "", null},
		{"set_value key=Saturation value=-10000", "to -10000", null},
		{"add_processor name=BrightnessContrast clip=Beach.mp4", "", null},
		{"set_value key=Brightness value=1500", "to 1500", null},
		{"add_processor name=Volume clip=Music.mp3", "", null},
		{"set_value key=Gain value=5000", "to 5000", null},
		//A setting of an effect already on the clip, its panel closed (the clips shown again): opened by its title (2.0.167,
		//processor=, AssistantDriver.openProcessorPanel())
		{"select_clip name=Beach.mp4 line=V2", "clicked", null},
		{"set_value key=ColorTemperature_kelvin value=9000 processor=ColorTemperature", "to 9000", "kelvin=9000"},
		//One file per eye: the right file typed into the second chooser (2.0.149; without right= it stayed open)
		{"add_media layout=left_right path=~/v/left.mp4 right=~/v/right.mp4", "left.mp4 / right.mp4", "left.mp4 / right.mp4"},
		//The auto rotation of a 3D model said by the state (2.0.159: checked by the code, AssistantPlanner.spinText())
		{"edit_3d_model name=Logo3D spin=72", "a turn in 5.0 s", "Logo3D (3D model, 3D, turns all the time: a turn in 5.0 s)"},
	};

	public static void main(String[] aArgs) throws Exception {
		System.setProperty("java.awt.headless", "true");
		TDenlive aTDe = new TDenlive();
		Thread aDriver = new Thread(() -> {
			StringBuilder aOut = new StringBuilder();
			int aFails = 0;
			try {
				long aT0 = System.currentTimeMillis();
				while(aTDe.gui == null || aTDe.gui.assistantGUI == null || aTDe.gui.shell == null || aTDe.gui.shell.isDisposed()
						|| aTDe.gui.assistantGUI.planner == null) {
					Thread.sleep(500);
					if(System.currentTimeMillis()-aT0 > 120000) {
						throw new Exception("the application did not start");
					}
				}
				AssistantGUI aG = aTDe.gui.assistantGUI;
				aTDe.gui.display.syncExec(() -> aTDe.gui.shell.setBounds(0, 0, 1920, 1040));
				Thread.sleep(8000);
				for(String[] aS : STEPS) {
					Map<String,Object> aStep = AssistantGUI.stepLine(aS[0]);
					String aR = aG.doStep(aStep);
					boolean aOk = aR != null && aR.contains(aS[1].startsWith("to ") ? "to " : aS[1]);
					java.util.regex.Matcher aM = java.util.regex.Pattern.compile(" to (-?\\d+)(?=\\s|$)").matcher(aR == null ? "" : aR);
					if(aOk && aS[1].startsWith("to ")) {
						//A drag is precise to a pixel of the bar (about 70 units of a slider of 20000 on 280 px), as for the user
						aOk = aM.find() && Math.abs(Integer.parseInt(aM.group(1))-Integer.parseInt(aS[1].substring(3))) <= 150;
					}
					String aState = null;
					if(aOk && aS[2] != null) {
						aState = aG.planner.executorState();
						//A slider: the state shows the value the drag reported (its precision checked above: a pixel of the
						//bar, whose width follows the processors panel)
						String aWanted = aS[1].startsWith("to ") ? aS[2].replaceAll("=-?\\d+$", "="+aM.group(1)) : aS[2];
						aOk = aState.contains(aWanted);
					}
					aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append(aS[0]).append(" -> ")
						.append(aR != null ? aR : "FAILED: "+aG.lastError).append("\n");
					if(!aOk && aState != null) {
						aOut.append("  state: ").append(aState.replace("\n", "\n  ")).append("\n");
					}
					aFails += aOk ? 0 : 1;
				}
				//The texture of one object of a 3D model, its objects read as the planner reads them (2.0.161,
				//AssistantPlanner.modelObjects() / materialSteps())
				AssistantPlanner.AppWorld aW = new AssistantPlanner.AppWorld(aG);
				java.util.List<String[]> aObjs = aW.modelObjects("Logo3D");
				aOut.append("OBJECTS OF Logo3D:");
				for(String[] aO : aObjs == null ? java.util.List.<String[]>of() : aObjs) {
					aOut.append(" [").append(String.join(" | ", aO)).append("]");
				}
				aOut.append("\n");
				if(aObjs == null || aObjs.isEmpty()) {
					aOut.append("CHECK FAIL modelObjects: none\n");
					aFails++;
				}
				else {
					String aLabel = aObjs.get(0)[0];
					String aR = aG.doStep(AssistantGUI.stepLine("edit_3d_model name=Logo3D target="+aLabel+" texture=Pale planks"));
					boolean aOk = false;
					for(String[] aO : aW.modelObjects("Logo3D")) {
						aOk |= aO[0].equals(aLabel) && aO[2].equals("Pale planks");
					}
					aOut.append(aOk ? "CHECK ok   " : "CHECK FAIL ").append("edit_3d_model target="+aLabel+" texture=Pale planks -> ")
						.append(aR != null ? aR : "FAILED: "+aG.lastError).append("\n");
					aFails += aOk ? 0 : 1;
				}
				aOut.append("\n").append(aG.planner.executorState()).append("\n");
			}
			catch(Throwable t) {
				t.printStackTrace(System.err);
				aOut.append("ERROR ").append(t).append("\n");
				aFails++;
			}
			try {
				java.nio.file.Files.writeString(new java.io.File(aArgs[1]).toPath(), aOut.toString());
			}
			catch(Exception e) {
				e.printStackTrace(System.err);
			}
			System.out.print(aOut);
			System.exit(aFails == 0 ? 0 : 1);
		}, "DriverTest");
		aDriver.setDaemon(true);
		aDriver.start();
		aTDe.start(aArgs[0]);
	}
}
