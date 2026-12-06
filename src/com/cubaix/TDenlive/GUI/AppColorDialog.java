package com.cubaix.TDenlive.GUI;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Spinner;
import org.eclipse.swt.widgets.Text;

/**
 * Color chooser of the application, in place of org.eclipse.swt.widgets.ColorDialog (same API: setText(), setRGB(),
 * getRGB(), open() returns the color or null). A palette of named colors (each a clickable swatch whose help is its
 * name and hexadecimal value), the R / G / B values (0..255), the hexadecimal value (#RRGGBB), the preview of the old
 * and the new color, Cancel / OK. A window of SWT: the AI assistant clicks a swatch or types the values.
 */
public class AppColorDialog extends AppDialog {
	RGB rgb = new RGB(0, 0, 0);
	RGB result = null;
	Spinner[] spinners = new Spinner[3];
	Text hexT;
	Label preview;
	Color previewColor = null;
	boolean updating = false;
	final List<Color> colors = new ArrayList<Color>();

	//Palette: name, hexadecimal value
	static final String[][] PALETTE = {
		{"Black", "000000"}, {"Dark gray", "404040"}, {"Gray", "808080"}, {"Light gray", "C0C0C0"}, {"White", "FFFFFF"},
		{"Dark red", "800000"}, {"Red", "FF0000"}, {"Orange", "FF8000"}, {"Yellow", "FFFF00"}, {"Gold", "FFD700"},
		{"Dark green", "006400"}, {"Green", "00C000"}, {"Lime", "80FF00"}, {"Olive", "808000"}, {"Teal", "008080"},
		{"Navy", "000080"}, {"Blue", "0000FF"}, {"Sky blue", "87CEEB"}, {"Cyan", "00FFFF"}, {"Turquoise", "40E0D0"},
		{"Purple", "800080"}, {"Violet", "821EC8"}, {"Magenta", "FF00FF"}, {"Pink", "FFC0CB"}, {"Brown", "8B4513"},
		{"Beige", "F5F5DC"}, {"Cream", "FFFDD0"}, {"Salmon", "FA8072"}, {"Coral", "FF7F50"}, {"Indigo", "4B0082"},
	};

	public AppColorDialog(Shell aParent) {
		this(aParent, SWT.NONE);
	}

	public AppColorDialog(Shell aParent,int aStyle) {
		super(aParent, aStyle);
	}

	public void setRGB(RGB aRGB) {
		if(aRGB != null) {
			rgb = new RGB(aRGB.red, aRGB.green, aRGB.blue);
		}
	}

	public RGB getRGB() {
		return result != null ? result : rgb;
	}

	void setColor(RGB aRGB,boolean aFromHex) {
		updating = true;
		try {
			rgb = aRGB;
			spinners[0].setSelection(aRGB.red);
			spinners[1].setSelection(aRGB.green);
			spinners[2].setSelection(aRGB.blue);
			if(!aFromHex) {
				hexT.setText(String.format("#%02X%02X%02X", aRGB.red, aRGB.green, aRGB.blue));
			}
			Color aOld = previewColor;
			previewColor = new Color(shell.getDisplay(), aRGB);
			preview.setBackground(previewColor);
			if(aOld != null) {
				aOld.dispose();
			}
		}
		finally {
			updating = false;
		}
	}

	public RGB open() {
		createShell(false);
		GridLayout aGL = new GridLayout(1, false);
		aGL.marginWidth = 12;
		aGL.marginHeight = 10;
		shell.setLayout(aGL);
		if(title == null) {
			shell.setText(lng("ChooseColor", "Choose a color"));
		}
		//Palette
		Composite aPal = new Composite(shell, SWT.NONE);
		applyFont(aPal);
		GridLayout aPGL = new GridLayout(10, true);
		aPGL.horizontalSpacing = aPGL.verticalSpacing = 4;
		aPal.setLayout(aPGL);
		for(String[] aC : PALETTE) {
			RGB aR = new RGB(Integer.parseInt(aC[1].substring(0, 2), 16), Integer.parseInt(aC[1].substring(2, 4), 16),
					Integer.parseInt(aC[1].substring(4, 6), 16));
			Label aSw = new Label(aPal, SWT.BORDER);
			Color aCol = new Color(shell.getDisplay(), aR);
			colors.add(aCol);
			aSw.setBackground(aCol);
			GridData aSGD = new GridData();
			aSGD.widthHint = 26;
			aSGD.heightHint = 20;
			aSw.setLayoutData(aSGD);
			aSw.setToolTipText(lng("Color_"+aC[0].replace(" ", ""), aC[0])+" #"+aC[1]);
			aSw.addListener(SWT.MouseDown, e -> setColor(aR, false));
			aSw.addListener(SWT.MouseDoubleClick, e -> {
				setColor(aR, false);
				result = rgb;
				shell.close();
			});
		}
		//Values
		Composite aV = new Composite(shell, SWT.NONE);
		applyFont(aV);
		aV.setLayout(new GridLayout(9, false));
		String[] aLetters = {"R", "G", "B"};
		for(int c = 0;c < 3;c++) {
			Label aL = new Label(aV, SWT.NONE);
			applyFont(aL);
			aL.setText(aLetters[c]);
			Spinner aS = new Spinner(aV, SWT.BORDER);
			applyFont(aS);
			aS.setValues(0, 0, 255, 0, 1, 16);
			aS.addListener(SWT.Modify, e -> {
				if(!updating) {
					setColor(new RGB(spinners[0].getSelection(), spinners[1].getSelection(), spinners[2].getSelection()), false);
				}
			});
			spinners[c] = aS;
		}
		Label aHL = new Label(aV, SWT.NONE);
		applyFont(aHL);
		aHL.setText("#");
		hexT = new Text(aV, SWT.BORDER | SWT.SINGLE);
		applyFont(hexT);
		GridData aHGD = new GridData();
		aHGD.widthHint = 80;
		hexT.setLayoutData(aHGD);
		hexT.addListener(SWT.Modify, e -> {
			if(updating) {
				return;
			}
			String aH = hexT.getText().trim().replace("#", "");
			if(aH.matches("[0-9a-fA-F]{6}")) {
				setColor(new RGB(Integer.parseInt(aH.substring(0, 2), 16), Integer.parseInt(aH.substring(2, 4), 16),
						Integer.parseInt(aH.substring(4, 6), 16)), true);
			}
		});
		preview = new Label(aV, SWT.BORDER);
		GridData aPrGD = new GridData();
		aPrGD.widthHint = 60;
		aPrGD.heightHint = 24;
		preview.setLayoutData(aPrGD);
		//Buttons
		Composite aRow = new Composite(shell, SWT.NONE);
		applyFont(aRow);
		aRow.setLayoutData(new GridData(GridData.HORIZONTAL_ALIGN_END));
		GridLayout aRL = new GridLayout(2, true);
		aRL.marginWidth = aRL.marginHeight = 0;
		aRow.setLayout(aRL);
		Button aCancel = new Button(aRow, SWT.PUSH);
		applyFont(aCancel);
		aCancel.setText(lng("Cancel", "Cancel"));
		aCancel.setLayoutData(new GridData(GridData.FILL_HORIZONTAL));
		aCancel.addListener(SWT.Selection, e -> shell.close());
		Button aOk = new Button(aRow, SWT.PUSH);
		applyFont(aOk);
		aOk.setText(lng("OK", "OK"));
		GridData aOGD = new GridData(GridData.FILL_HORIZONTAL);
		aOGD.widthHint = 90;
		aOk.setLayoutData(aOGD);
		aOk.addListener(SWT.Selection, e -> {
			result = rgb;
			shell.close();
		});
		shell.setDefaultButton(aOk);
		shell.addListener(SWT.Dispose, e -> {
			for(Color aC : colors) {
				aC.dispose();
			}
			if(previewColor != null) {
				previewColor.dispose();
			}
		});
		setColor(rgb, false);
		run(aOk);
		return result;
	}
}
