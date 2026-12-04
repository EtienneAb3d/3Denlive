package com.cubaix.TDenlive.depth;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rewriting of an ONNX model for the DirectML provider of ONNX Runtime, which computes two constructions of the
 * PyTorch exports wrongly (found on iw3 light_inpaint_v1; Depth Anything V2 needs nothing):
 * - Reshape with allowzero=1: an error at the run (allowzero=0 gives the same result when no shape holds a 0,
 * never the case of these image models);
 * - Pad of constant negative pads (a crop): a wrong result (31 / 255 of mean error in the holes), replaced by the
 * equivalent Slice.
 * The model is parsed as protobuf messages (own minimal reader / writer: ModelProto.graph = 7, GraphProto.node = 1,
 * initializer = 5; NodeProto input = 1, output = 2, name = 3, op_type = 4, attribute = 5; TensorProto dims = 1,
 * data_type = 2, name = 8, raw_data = 9), only the nodes changed are rewritten.
 */
public class OnnxFix {
	/** A field of a message: number, wire type, varint value or bytes */
	static class F {
		int f, t;
		long v;
		byte[] b;
		F(int aF,int aT,long aV,byte[] aB) {
			f = aF; t = aT; v = aV; b = aB;
		}
	}

	static List<F> parse(byte[] aB) {
		List<F> aL = new ArrayList<F>();
		int[] aP = {0};
		while(aP[0] < aB.length) {
			long aK = varint(aB, aP);
			int aF = (int)(aK >>> 3), aT = (int)(aK & 7);
			if(aT == 0) {
				aL.add(new F(aF, aT, varint(aB, aP), null));
			}
			else if(aT == 2) {
				int aN = (int)varint(aB, aP);
				aL.add(new F(aF, aT, 0, Arrays.copyOfRange(aB, aP[0], aP[0]+aN)));
				aP[0] += aN;
			}
			else if(aT == 5 || aT == 1) {
				int aN = aT == 5 ? 4 : 8;
				aL.add(new F(aF, aT, 0, Arrays.copyOfRange(aB, aP[0], aP[0]+aN)));
				aP[0] += aN;
			}
			else {
				throw new IllegalArgumentException("Unexpected protobuf wire type "+aT);
			}
		}
		return aL;
	}

	static long varint(byte[] aB,int[] aP) {
		long aR = 0;
		int aS = 0;
		while(true) {
			int aC = aB[aP[0]++] & 0xFF;
			aR |= (long)(aC & 0x7F) << aS;
			if(aC < 0x80) {
				return aR;
			}
			aS += 7;
		}
	}

	static void writeVarint(ByteArrayOutputStream aO,long aV) {
		while((aV & ~0x7FL) != 0) {
			aO.write((int)((aV & 0x7F) | 0x80));
			aV >>>= 7;
		}
		aO.write((int)aV);
	}

	static byte[] encode(List<F> aL) {
		ByteArrayOutputStream aO = new ByteArrayOutputStream();
		for(F aX : aL) {
			writeVarint(aO, ((long)aX.f << 3) | aX.t);
			if(aX.t == 0) {
				writeVarint(aO, aX.v);
			}
			else if(aX.t == 2) {
				writeVarint(aO, aX.b.length);
				aO.writeBytes(aX.b);
			}
			else {
				aO.writeBytes(aX.b);
			}
		}
		return aO.toByteArray();
	}

	static F str(int aF,String aS) {
		return new F(aF, 2, 0, aS.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	static String str(F aF) {
		return new String(aF.b, java.nio.charset.StandardCharsets.UTF_8);
	}

	static F int64Tensor(String aName,List<Long> aV) {
		ByteBuffer aBB = ByteBuffer.allocate(8*aV.size()).order(ByteOrder.LITTLE_ENDIAN);
		for(long aX : aV) {
			aBB.putLong(aX);
		}
		return new F(5, 2, 0, encode(List.of(new F(1, 0, aV.size(), null), new F(2, 0, 7, null), str(8, aName), new F(9, 2, 0, aBB.array()))));
	}

	/**
	 * The model rewritten for DirectML
	 * @return {model bytes, number of changes}
	 */
	static Object[] forDirectML(byte[] aModel) {
		List<F> aM = parse(aModel);
		int aChanges = 0;
		for(F aGF : aM) {
			if(aGF.f != 7 || aGF.t != 2) {
				continue;
			}
			List<F> aG = parse(aGF.b);
			//Constant int64 tensors (pads of the Pad nodes)
			Map<String,long[]> aInts = new HashMap<String,long[]>();
			for(F aX : aG) {
				if(aX.f != 5 || aX.t != 2) {
					continue;
				}
				String aName = null;
				long aType = 0;
				byte[] aRaw = null;
				for(F aY : parse(aX.b)) {
					if(aY.f == 8) aName = str(aY);
					else if(aY.f == 2 && aY.t == 0) aType = aY.v;
					else if(aY.f == 9) aRaw = aY.b;
				}
				if(aName != null && aType == 7 && aRaw != null && aRaw.length <= 1024) {
					ByteBuffer aBB = ByteBuffer.wrap(aRaw).order(ByteOrder.LITTLE_ENDIAN);
					long[] aV = new long[aRaw.length/8];
					for(int i = 0;i < aV.length;i++) {
						aV[i] = aBB.getLong();
					}
					aInts.put(aName, aV);
				}
			}
			List<F> aExtra = new ArrayList<F>();
			for(F aX : aG) {
				if(aX.f != 1 || aX.t != 2) {
					continue;
				}
				List<F> aN = parse(aX.b);
				String aOp = "", aName = "";
				List<String> aIn = new ArrayList<String>();
				for(F aY : aN) {
					if(aY.f == 4) aOp = str(aY);
					else if(aY.f == 3) aName = str(aY);
					else if(aY.f == 1) aIn.add(str(aY));
				}
				if("Reshape".equals(aOp)) {
					boolean aChanged = false;
					for(F aY : aN) {
						if(aY.f != 5 || aY.t != 2) {
							continue;
						}
						List<F> aA = parse(aY.b);
						boolean aAllowZero = false;
						for(F aZ : aA) {
							if(aZ.f == 1 && "allowzero".equals(str(aZ))) {
								aAllowZero = true;
							}
						}
						if(!aAllowZero) {
							continue;
						}
						for(F aZ : aA) {
							if(aZ.f == 3 && aZ.t == 0 && aZ.v != 0) {
								aZ.v = 0;
								aChanged = true;
							}
						}
						aY.b = encode(aA);
					}
					if(aChanged) {
						aX.b = encode(aN);
						aChanges++;
					}
				}
				else if("Pad".equals(aOp) && aIn.size() >= 2 && aInts.containsKey(aIn.get(1))) {
					long[] aP = aInts.get(aIn.get(1));
					int aR = aP.length/2;
					boolean aNeg = false, aPos = false;
					for(long aV : aP) {
						aNeg |= aV < 0;
						aPos |= aV > 0;
					}
					if(!aNeg || aPos || aR == 0) {
						continue;
					}
					//A crop: Slice of starts -pad begin, ends pad end (from the end) on the axes cut
					List<Long> aSt = new ArrayList<Long>(), aEn = new ArrayList<Long>(), aAx = new ArrayList<Long>();
					for(int d = 0;d < aR;d++) {
						if(aP[d] != 0 || aP[d+aR] != 0) {
							aAx.add((long)d);
							aSt.add(-aP[d]);
							aEn.add(aP[d+aR] == 0 ? Long.MAX_VALUE : aP[d+aR]);
						}
					}
					String aPre = aName+"_3De_slice_";
					aExtra.add(int64Tensor(aPre+"starts", aSt));
					aExtra.add(int64Tensor(aPre+"ends", aEn));
					aExtra.add(int64Tensor(aPre+"axes", aAx));
					List<F> aNN = new ArrayList<F>();
					aNN.add(str(1, aIn.get(0)));
					aNN.add(str(1, aPre+"starts"));
					aNN.add(str(1, aPre+"ends"));
					aNN.add(str(1, aPre+"axes"));
					for(F aY : aN) {
						if(aY.f == 2 || aY.f == 3 || aY.f == 7) {
							aNN.add(aY);
						}
					}
					aNN.add(str(4, "Slice"));
					aX.b = encode(aNN);
					aChanges++;
				}
			}
			aG.addAll(aExtra);
			aGF.b = encode(aG);
		}
		return new Object[] {aChanges == 0 ? aModel : encode(aM), aChanges};
	}

	/**
	 * The model for DirectML: aModel itself when nothing has to change, else its rewritten copy in aDir (made once,
	 * named with the size of the source)
	 */
	public static File forDirectML(File aModel,File aDir) throws Exception {
		String aBase = aModel.getName().replaceAll("\\.onnx$", "");
		File aOut = new File(aDir, aBase+"_"+aModel.length()+".dml.onnx");
		File aSame = new File(aDir, aBase+"_"+aModel.length()+".dml.same");
		if(aSame.isFile()) {
			return aModel;
		}
		if(aOut.isFile() && aOut.length() > 0) {
			return aOut;
		}
		Object[] aR = forDirectML(Files.readAllBytes(aModel.toPath()));
		aDir.mkdirs();
		if((Integer)aR[1] == 0) {
			Files.write(aSame.toPath(), new byte[0]);
			System.out.println("DirectML: "+aModel.getName()+" used as it is");
			return aModel;
		}
		File aTmp = new File(aDir, aOut.getName()+".part");
		Files.write(aTmp.toPath(), (byte[])aR[0]);
		Files.move(aTmp.toPath(), aOut.toPath(), StandardCopyOption.REPLACE_EXISTING);
		System.out.println("DirectML: "+aModel.getName()+" rewritten ("+aR[1]+" nodes) -> "+aOut.getName());
		return aOut;
	}
}
