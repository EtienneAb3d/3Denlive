package com.cubaix.TDenlive.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

import com.cubaix.TDenlive.TDenlive;
import com.cubaix.TDenlive.ffmpeg.AudioReader;
import com.cubaix.TDenlive.medias.Media;

/**
 * Real time playback of the audio time lines on the sound card (javax.sound, works with a headless AWT).
 * While playing, the sound card is the master clock: getPositionMS() gives the time line position
 * actually heard, and the images follow it.
 */
public class AudioPlayer {
	static final int CHUNK_FRAMES = AudioMixer.RATE/50;//20 ms
	static final int LINE_BUFFER_FRAMES = AudioMixer.RATE/8;//125 ms of latency

	TDenlive tde = null;
	AudioMixer mixer = null;
	SourceDataLine line = null;
	Thread playTh = null;
	volatile boolean playing = false;
	long startMS = 0;
	//Wall time of the start of the play
	volatile long clockT0 = 0;
	static int tapCount = 0;
	//If set, plays the sound of this library media alone (positions in the media), instead of the time lines
	Media media = null;

	public AudioPlayer(TDenlive aTDe) {
		tde = aTDe;
		mixer = new AudioMixer(tde);
	}

	public AudioPlayer(TDenlive aTDe,Media aMedia) {
		this(aTDe);
		media = aMedia;
	}

	boolean hasSound() {
		if(media == null) {
			return mixer.hasSound();
		}
		AudioReader aAR = media.getAudioReader();
		return aAR != null && aAR.hasAudio(1000);
	}

	void mix(long aFrame,float[] aMix,int aNbFrames) {
		if(media == null) {
			mixer.mix(aFrame, aMix, aNbFrames);
		}
		else {
			media.getAudioReader().read(aFrame, aMix, aNbFrames);
		}
	}

	/**
	 * Start playing from a time line position.
	 * False if there is nothing to hear (the caller keeps its own clock) or no sound output is available.
	 */
	public synchronized boolean start(long aFromMS) {
		stop();
		if(!hasSound()) {
			return false;
		}
		//The sound played also written into files (-Dtde.audioTap=<base>: the tutorial videos, whose recorder hears nothing;
		//without a sound card, played at the pace of the clock into the files only)
		String aTap = System.getProperty("tde.audioTap");
		try {
			AudioFormat aFormat = new AudioFormat(AudioMixer.RATE, 16, AudioMixer.CHANNELS, true, false);
			line = AudioSystem.getSourceDataLine(aFormat);
			line.open(aFormat, LINE_BUFFER_FRAMES*AudioReader.FRAME_BYTES);
		}
		catch(Throwable t) {
			System.err.println("No sound output: "+t);
			line = null;
			if(aTap == null) {
				return false;
			}
		}
		startMS = aFromMS;
		playing = true;
		final SourceDataLine aLine = line;
		final java.io.OutputStream aTapOut = openTap(aTap);
		clockT0 = System.currentTimeMillis();
		playTh = new Thread(new Runnable() {
			@Override
			public void run() {
				float[] aMix = new float[CHUNK_FRAMES*AudioMixer.CHANNELS];
				byte[] aPcm = new byte[CHUNK_FRAMES*AudioReader.FRAME_BYTES];
				long aFrame = AudioMixer.ms2Frame(startMS);
				long aWritten = 0;
				if(aLine != null) {
					aLine.start();
				}
				while(playing) {
					try {
						mix(aFrame, aMix, CHUNK_FRAMES);
						AudioMixer.toPcm16(aMix, aPcm, CHUNK_FRAMES);
						if(aLine != null) {
							aLine.write(aPcm, 0, aPcm.length);//Blocks while the line buffer is full
						}
						else {
							//No sound card: at most the buffer of a line ahead of the clock
							long aWait = clockT0+AudioMixer.frame2MS(aWritten)-AudioMixer.frame2MS(LINE_BUFFER_FRAMES)-System.currentTimeMillis();
							if(aWait > 0) {
								Thread.sleep(aWait);
							}
						}
						if(aTapOut != null) {
							aTapOut.write(aPcm);
						}
						aWritten += CHUNK_FRAMES;
						aFrame += CHUNK_FRAMES;
					}
					catch(Throwable t) {
						t.printStackTrace(System.err);
						break;
					}
				}
				try {
					if(aTapOut != null) {
						aTapOut.close();
					}
					if(aLine != null) {
						aLine.stop();
						aLine.flush();
						aLine.close();
					}
				}
				catch(Throwable t) {
					t.printStackTrace(System.err);
				}
			}
		});
		playTh.setDaemon(true);
		playTh.setPriority(Thread.MAX_PRIORITY);
		playTh.start();
		return true;
	}

	/**
	 * Time line position currently heard
	 */
	public long getPositionMS() {
		SourceDataLine aLine = line;
		if(aLine == null) {
			//Played into the files of the tap only: the clock
			return playing ? startMS+System.currentTimeMillis()-clockT0 : startMS;
		}
		return startMS + AudioMixer.frame2MS(aLine.getLongFramePosition());
	}

	public boolean isPlaying() {
		return playing;
	}

	/**
	 * A new file <base>_<n>.pcm (s16le, AudioMixer.RATE, CHANNELS) for the sound of this play, its wall start time written
	 * in <base>.txt ("n wallMS"), null without tap
	 */
	static synchronized java.io.OutputStream openTap(String aBase) {
		if(aBase == null) {
			return null;
		}
		try {
			int aN = ++tapCount;
			java.io.OutputStream aOut = new java.io.BufferedOutputStream(new java.io.FileOutputStream(aBase+"_"+aN+".pcm"));
			java.nio.file.Files.writeString(java.nio.file.Path.of(aBase+".txt"), aN+" "+System.currentTimeMillis()+"\n",
					java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
			return aOut;
		}
		catch(Throwable t) {
			t.printStackTrace(System.err);
			return null;
		}
	}

	public synchronized void stop() {
		playing = false;
		if(playTh != null) {
			try {
				playTh.join(1000);
			}
			catch(Throwable t) {}
			playTh = null;
		}
		line = null;
	}
}
