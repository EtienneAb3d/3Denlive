package com.cubaix.TDenlive.GUI;

import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;

import com.cubaix.TDenlive.TDenlive;

/**
 * The gestures of the end of a tutorial (Tuto) on the real application, without a model (tools/assistant_bench/real/tuto_test.sh):
 * a project opened, a media of the library selected, then MontageStart, a click on the ruler of the monitor, the time
 * cursor read; the places computed and those of the pointer logged.
 */
public class TutoTest {
	public static void main(String[] aArgs) throws Exception {
		System.setProperty("java.awt.headless", "true");
		TDenlive aTDe = new TDenlive();
		Thread aT = new Thread(() -> {
			StringBuilder aOut = new StringBuilder();
			try {
				long aT0 = System.currentTimeMillis();
				while(aTDe.gui == null || aTDe.gui.assistantGUI == null || aTDe.gui.shell == null || aTDe.gui.shell.isDisposed()) {
					Thread.sleep(500);
					if(System.currentTimeMillis()-aT0 > 120000) {
						throw new Exception("the application did not start");
					}
				}
				AssistantGUI aG = aTDe.gui.assistantGUI;
				aTDe.gui.display.syncExec(() -> aTDe.gui.shell.setBounds(0, 0, 1920, 1040));
				Thread.sleep(8000);
				aTDe.gui.display.syncExec(() -> {
					aOut.append("shell ").append(aTDe.gui.shell.getBounds()).append(" client ").append(aTDe.gui.shell.getClientArea())
						.append(" toDisplay(0,0) ").append(aTDe.gui.shell.toDisplay(0, 0)).append("\n");
				});
				aTDe.gui.display.syncExec(() -> {
					for(int aTy : new int[] {org.eclipse.swt.SWT.MouseDown, org.eclipse.swt.SWT.MouseUp}) {
						aTDe.gui.display.addFilter(aTy, e -> System.err.println("TutoTest filter "+e.type+" button "+e.button+" doit "+e.doit+" on "+e.widget));
						aTDe.gui.monitorRulerGUI.canvas.addListener(aTy, e -> System.err.println("TutoTest ruler "+e.type+" button "+e.button+" x "+e.x
							+" media "+aTDe.gui.monitorGUI.getMedia()+" target "+aTDe.gui.monitorRulerGUI.getTarget()+" req "+aTDe.timeLineStack.getRequestedTimePosMS()));
					}
				});
				//Steps given (-Dtt.steps="step||step"): done and reported, nothing else
				String aSteps = System.getProperty("tt.steps", "");
				if(!aSteps.isBlank()) {
					//"object ..." lines go into the objects of the step before (as the answers of the model are read)
					java.util.List<String> aLines = new java.util.ArrayList<String>();
					for(String aStep : aSteps.split("\\|\\|")) {
						if(aStep.trim().startsWith("object ") && !aLines.isEmpty()) {
							aLines.set(aLines.size()-1, aLines.get(aLines.size()-1)+"\n"+aStep.trim());
						}
						else {
							aLines.add(aStep.trim());
						}
					}
					for(String aStep : aLines) {
						java.util.Map<String,Object> aMap = AssistantGUI.stepLine(aStep.split("\n")[0]);
						java.util.List<Object> aObjs = new java.util.ArrayList<Object>();
						for(String aL : aStep.split("\n")) {
							if(aL.startsWith("object ")) {
								java.util.Map<String,Object> aO = AssistantGUI.stepLine(aL);
								aO.remove("do");
								aObjs.add(aO);
							}
						}
						if(!aObjs.isEmpty()) {
							aMap.put("objects", aObjs);
						}
						String aR = aG.doStep(aMap);
						aOut.append(aR != null ? "CHECK ok   " : "CHECK FAIL ").append(aStep.trim()).append(" -> ").append(aR != null ? aR : "FAILED: "+aG.lastError).append("\n");
					}
					aOut.append("STATE ").append(aG.planner == null ? "" : aG.planner.executorState()).append("\n");
					java.nio.file.Files.writeString(java.nio.file.Path.of(aArgs[1]), aOut.toString());
					System.exit(0);
				}
				//The file chooser navigated as a user does (its folders opened one by one)
				{
					String aR = aG.doStep(AssistantGUI.stepLine("add_media layout=2d path=~/Photos/Surf.jpg"));
					boolean aIn = false;
					for(com.cubaix.TDenlive.medias.Media aM : aTDe.mediaList.mediaList) {
						aIn |= "Surf.jpg".equals(aM.fileName);
					}
					aOut.append(aIn ? "CHECK ok   " : "CHECK FAIL ").append("add_media by the folders -> ").append(aR != null ? aR : "FAILED: "+aG.lastError).append("\n");
					aR = aG.doStep(AssistantGUI.stepLine("add_media layout=left_right path=~/Photos/LEFT.JPG right=~/Photos/RIGHT.JPG"));
					aOut.append(aR != null && aR.contains("LEFT.JPG / RIGHT.JPG") ? "CHECK ok   " : "CHECK FAIL ").append("add_media left_right -> ").append(aR != null ? aR : "FAILED: "+aG.lastError).append("\n");
				}
				for(int r = 0;r < 3;r++) {
					long[] aDur = {0};
					aTDe.gui.display.syncExec(() -> aDur[0] = aTDe.timeLineStack.getMaxTimePosMS());
					Tuto.clickOn(aTDe, Tuto.keyed(aTDe, aG, "MontageStart"));
					Thread.sleep(700);
					long aWant = aDur[0]*(r+1)/4;
					Point[] aCalc = {null};
					aTDe.gui.display.syncExec(() -> {
						MonitorRulerGUI aR = aTDe.gui.monitorRulerGUI;
						Rectangle aC = aR.canvas.getClientArea();
						aCalc[0] = aR.canvas.toDisplay(aR.timeToX(aWant, aDur[0], aC.width), aC.height/2);
						aOut.append("ruler client ").append(aC).append(" bounds ").append(aR.canvas.getBounds())
							.append(" toDisplay(0,0) ").append(aR.canvas.toDisplay(0, 0)).append("\n");
					});
					Tuto.clickRuler(aTDe, aWant, aDur[0]);
					Thread.sleep(800);
					Point[] aCur = {null};
					long[] aGot = {0};
					aTDe.gui.display.syncExec(() -> {
						aCur[0] = aTDe.gui.display.getCursorLocation();
						aGot[0] = aTDe.timeLineStack.getRequestedTimePosMS();
						org.eclipse.swt.widgets.Control aU = aTDe.gui.display.getCursorControl();
						aOut.append("under the pointer: ").append(aU == null ? "null" : aU.getClass().getSimpleName()+" "+aU.getBounds()).append("\n");
					});
					aOut.append(Math.abs(aGot[0]-aWant) < aDur[0]/40 ? "CHECK ok   " : "CHECK FAIL ").append("ruler: wanted ").append(aWant)
						.append(" got ").append(aGot[0]).append(" point ").append(aCalc[0]).append(" pointer ").append(aCur[0]).append("\n");
				}
			}
			catch(Throwable t) {
				aOut.append("ERROR ").append(t).append("\n");
				t.printStackTrace(System.err);
			}
			try {
				java.nio.file.Files.writeString(java.nio.file.Path.of(aArgs[1]), aOut.toString());
			}
			catch(Exception e) {
				e.printStackTrace(System.err);
			}
			System.exit(0);
		});
		aT.setDaemon(true);
		aT.start();
		aTDe.start(aArgs[0]);
	}
}
