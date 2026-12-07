package ww.android.voice;

public final class AndroidCaptureSamplesCheck {
    public static void main(String[] args) {
        short[] raw = {Short.MIN_VALUE, -16384, -1, 0, 1, 16384, Short.MAX_VALUE};
        float[] out = new float[8];
        out[7] = .25f;
        AndroidCaptureSamples.validate(out, raw.length);
        AndroidCaptureSamples.pcm16ToFloat(raw, out);
        if (out[0] != -1f || out[1] != -.5f || out[2] != -1f/32768f || out[3] != 0f
            || out[4] != 1f/32768f || out[5] != .5f || out[6] != 32767f/32768f || out[7] != .25f)
            throw new AssertionError("PCM16 conversion");
        AndroidCaptureSamples.validate(out, 0);
        for (int bad : new int[]{-1, 9}) {
            try { AndroidCaptureSamples.validate(out, bad); throw new AssertionError("Bounds"); }
            catch (IllegalArgumentException expected) {}
        }
        System.out.println("PASS: mono PCM16 sample range, silence and capture bounds");
    }
}
