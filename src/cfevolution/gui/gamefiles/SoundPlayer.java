package cfevolution.gui.gamefiles;

import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays a sound preview (16-bit mono samples) on the desktop, through a streamed
 * line rather than a Clip: a Clip, which the first version used, is refused by
 * some sound drivers that play a streamed line happily (2026-12-05, a tester's
 * "could not be played"). Tries the system's default line first, then every
 * sound device in turn, and each in mono and stereo at 44.1 and 48 kHz (the
 * samples converted to suit), so a device that takes only stereo or only 48 kHz
 * still plays it. Only when none opens does it give up, with the last reason.
 */
final class SoundPlayer
{
    /** Called once, on the player's own thread, when the sound ends or is stopped. */
    interface Ended { void ended(); }

    private final SourceDataLine line;
    private final byte[] data;
    private volatile boolean stopped;

    private SoundPlayer(SourceDataLine line, byte[] data) { this.line = line; this.data = data; }

    /** Opens a line for the samples (at the given rate) and starts playing them; throws the last refusal if no line opens. */
    static SoundPlayer play(short[] samples, int rate, final Ended ended) throws Exception
    {
        Exception last = null;
        for (AudioFormat f : formats(rate))
        {
            for (SourceDataLine l : lines(f))
            {
                try
                {
                    l.open(f);
                }
                catch (Exception | LinkageError x)
                {
                    last = x instanceof Exception ? (Exception) x : new Exception(x);
                    continue;
                }
                final SoundPlayer p = new SoundPlayer(l, convert(samples, rate, f));
                new Thread(new Runnable() { public void run() { p.run(ended); } }, "sound preview player").start();
                return p;
            }
        }
        throw last != null ? last : new Exception("no sound device takes 16-bit sound");
    }

    /** Stops the sound; ended is still called, from the player's thread. */
    void stop()
    {
        stopped = true;
        line.stop();
        line.flush();
    }

    private void run(Ended ended)
    {
        try
        {
            line.start();
            int chunk = Math.max(line.getFormat().getFrameSize(), line.getBufferSize() / 4 / line.getFormat().getFrameSize() * line.getFormat().getFrameSize());
            for (int at = 0; at < data.length && !stopped; at += chunk)
                line.write(data, at, Math.min(chunk, data.length - at));
            if (!stopped)
                line.drain();
        }
        finally
        {
            line.close();
            ended.ended();
        }
    }

    /** The formats to try, best first: as made, then stereo, then 48 kHz. */
    private static List<AudioFormat> formats(int rate)
    {
        List<AudioFormat> f = new ArrayList<AudioFormat>();
        for (int r : rate == 48000 ? new int[] { rate } : new int[] { rate, 48000 })
            for (int ch = 1; ch <= 2; ch++)
                f.add(new AudioFormat(r, 16, ch, true, false));
        return f;
    }

    /** The system's default line for a format, then each device's own; ones that cannot be had are left out. */
    private static List<SourceDataLine> lines(AudioFormat f)
    {
        List<SourceDataLine> lines = new ArrayList<SourceDataLine>();
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, f);
        try { lines.add((SourceDataLine) AudioSystem.getLine(info)); } catch (Exception | LinkageError x) { }
        Mixer.Info[] mixers;
        try { mixers = AudioSystem.getMixerInfo(); } catch (Exception | LinkageError x) { return lines; }
        for (Mixer.Info mi : mixers)
        {
            try
            {
                Mixer m = AudioSystem.getMixer(mi);
                if (m.isLineSupported(info))
                    lines.add((SourceDataLine) m.getLine(info));
            }
            catch (Exception | LinkageError x) { }
        }
        return lines;
    }

    /** The samples in the line's format: resampled (straight-line between samples) and copied to each channel, little-endian. */
    static byte[] convert(short[] in, int rate, AudioFormat f)
    {
        int outRate = Math.round(f.getSampleRate()), ch = f.getChannels();
        int n = (int) ((long) in.length * outRate / rate);
        byte[] out = new byte[n * 2 * ch];
        for (int i = 0, o = 0; i < n; i++)
        {
            int v;
            if (outRate == rate)
                v = in[i];
            else
            {
                long pos = (long) i * rate;                 // in units of 1/outRate of an input sample
                int j = (int) (pos / outRate);
                int frac = (int) (pos % outRate);
                int a = in[Math.min(j, in.length - 1)], b = in[Math.min(j + 1, in.length - 1)];
                v = a + (int) ((long) (b - a) * frac / outRate);
            }
            for (int c = 0; c < ch; c++)
            {
                out[o++] = (byte) v;
                out[o++] = (byte) (v >> 8);
            }
        }
        return out;
    }
}
