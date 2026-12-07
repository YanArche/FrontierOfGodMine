package ww.android.voice;

public final class AndroidCaptureSamples {
    private AndroidCaptureSamples() {}

    public static void validate(float[] destination, int frames) {
        if (frames < 0 || frames > destination.length) {
            throw new IllegalArgumentException("Invalid OpenAL PCM16 capture frame count");
        }
    }

    public static void pcm16ToFloat(short[] source, float[] destination) {
        if (source.length > destination.length) throw new IllegalArgumentException("Output buffer is too small");
        for (int i = 0; i < source.length; i++) destination[i] = source[i] * (1.0f / 32768.0f);
    }
}
