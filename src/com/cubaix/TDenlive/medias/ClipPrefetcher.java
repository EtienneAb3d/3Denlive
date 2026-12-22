package com.cubaix.TDenlive.medias;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.Vector;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * While the montage plays, the videos of the clips about to start get their images prepared before their start
 * (VideoReader.prefetch(): decoder started at the media time of the start, first image decoded, feeding buffer of
 * images filled (TDConfig.videoBuffer()); a 3D model: the readers of its video textures, StereoMovie.prefetchTexture(), one per video
 * and loop range), instead of an ffmpeg started for the first image at the start of each clip, during the
 * computation of the montage. Only the clips starting within aheadMS() of the time computed: the images of the
 * feeding buffer at the 15 fps of the work copies. A media shown by a clip at that time is not touched (its reader
 * is reading it: a cut clip continued by the next one).
 */
public class ClipPrefetcher {
	/**
	 * The images of the feeding buffer (TDConfig.videoBuffer(), option of the settings) at the rate of the monitor
	 * (TDConfig.monitorPlayFps(), 15 fps by default): 200 ms for the 3 images by default
	 */
	public static long aheadMS(TimeLineStack aTLS) {
		int aN = aTLS.tde != null && aTLS.tde.config != null ? aTLS.tde.config.videoBuffer()
				: com.cubaix.TDenlive.TDConfig.VIDEO_BUFFER_DEFAULT;
		double aFps = aTLS.tde != null && aTLS.tde.config != null ? aTLS.tde.config.monitorPlayFps() : 15;
		return Math.round(aN*1000/aFps);
	}

	//One thread: the preparations one after the other, never on the thread computing the montage
	static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
		Thread aTh = new Thread(r, "3De-ClipPrefetch");
		aTh.setDaemon(true);
		return aTh;
	});

	//Clips already asked in this play: mode;media time of their start
	static final Map<Clip, String> ASKED = Collections.synchronizedMap(new WeakHashMap<Clip, String>());

	/** A play ended: the clips may be asked again at the next one (their readers moved meanwhile) */
	public static void reset() {
		ASKED.clear();
	}

	/**
	 * Clips of the active video lines of aTLS starting after aTime and at most aheadMS() after it: their videos (and
	 * those of their paired depth map clips) prepared in the background in aProcessingMode
	 */
	public static void ahead(TimeLineStack aTLS, int aProcessingMode, long aTime) {
		if(aTLS == null) {
			return;
		}
		try {
			long aAheadMS = aheadMS(aTLS);
			Set<Media> aBusy = Collections.newSetFromMap(new IdentityHashMap<Media, Boolean>());
			//Texture streams being read by the 3D models shown at that time: "UID|stream"
			Set<String> aBusyTex = new java.util.HashSet<String>();
			Vector<Clip> aComing = new Vector<Clip>();
			for(VideoTimeLine aTL : new Vector<VideoTimeLine>(aTLS.videoTimeLineStack)) {
				if(!aTL.isActive) {
					continue;
				}
				for(Clip aC : new Vector<Clip>(aTL.clipList)) {
					if(!aTL.plays(aC)) {
						continue;
					}
					long aStart = aC.startTimeMS;
					if(aTime >= aStart && aTime < aStart+aC.durationMS) {
						for(Media aM : mediasOf(aC)) {
							aBusy.add(aM);
						}
						if(aC.media instanceof Model3DMedia) {
							for(Object[] aT : ((Model3DMedia)aC.media).videoTextures(aC.mediaTimeMS(aTime))) {
								aBusyTex.add(aT[0] + "|" + aT[1]);
							}
						}
					}
					else if(aStart > aTime && aStart-aTime <= aAheadMS) {
						aComing.add(aC);
					}
				}
			}
			//The earliest first: a media of two clips coming is prepared for the first one
			aComing.sort((a, b) -> Long.compare(a.startTimeMS, b.startTimeMS));
			Set<Media> aDone = Collections.newSetFromMap(new IdentityHashMap<Media, Boolean>());
			for(Clip aC : aComing) {
				long aMediaMS = aC.mediaTimeMS(aC.startTimeMS);
				String aKey = aProcessingMode+";"+aMediaMS;
				if(aKey.equals(ASKED.put(aC, aKey))) {
					continue;
				}
				if(aC.media instanceof Model3DMedia) {
					//Its video textures: their own readers per loop range (StereoMovie.textureViews())
					for(Object[] aT : ((Model3DMedia)aC.media).videoTextures(aMediaMS)) {
						String aTexKey = aT[0] + "|" + aT[1];
						Media aV = aC.tde != null && aC.tde.mediaList != null ? aC.tde.mediaList.getMediaByUID((Long)aT[0]) : null;
						if(!(aV instanceof StereoMovie) || aV instanceof MontagePlaceholder
								|| aBusyTex.contains(aTexKey) || !aBusyTex.add(aTexKey)) {
							continue;
						}
						StereoMovie aSM = (StereoMovie)aV;
						String aStream = (String)aT[1];
						long aTexMS = (Long)aT[2];
						POOL.execute(() -> {
							try {
								aSM.prefetchTexture(aTexMS, aStream);
							}
							catch(Throwable t) {
								t.printStackTrace(System.err);
							}
						});
					}
					continue;
				}
				//Its views at their times when they are shifted (ViewTimeShift)
				com.cubaix.TDenlive.processors.ViewTimeShift.At aShift = aC.viewShiftAt(aC.startTimeMS);
				//Converted before the shift (2D -> stereo): both views at the time of each view
				boolean aConverted = aShift != null && aC.convertsBeforeShift();
				for(Media aM : mediasOf(aC)) {
					if(!(aM instanceof StereoMovie) || aM instanceof MontagePlaceholder
							|| aBusy.contains(aM) || !aDone.add(aM)) {
						continue;
					}
					StereoMovie aSM = (StereoMovie)aM;
					POOL.execute(() -> {
						try {
							aSM.prefetch(aProcessingMode, aMediaMS, aShift, aConverted);
						}
						catch(Throwable t) {
							t.printStackTrace(System.err);
						}
					});
				}
			}
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
		}
	}

	/** The media of the clip and those of its paired depth map clips (rebuilt at the same media time) */
	static Vector<Media> mediasOf(Clip aC) {
		Vector<Media> aMs = new Vector<Media>();
		if(aC.media != null) {
			aMs.add(aC.media);
		}
		for(Clip aP : new Vector<Clip>(aC.pairedClips)) {
			if(aP.pairedType == 1 && aP.media != null) {
				aMs.add(aP.media);
			}
		}
		return aMs;
	}
}
