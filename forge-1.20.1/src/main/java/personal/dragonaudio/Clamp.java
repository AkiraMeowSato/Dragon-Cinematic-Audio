package personal.dragonaudio;

final class Clamp {
    private Clamp() {}

    static double value(double n, double min, double max) {
        return Math.max(min, Math.min(max, n));
    }

    static float value(float n, float min, float max) {
        return Math.max(min, Math.min(max, n));
    }

    static int value(int n, int min, int max) {
        return Math.max(min, Math.min(max, n));
    }

    static long value(long n, long min, long max) {
        return Math.max(min, Math.min(max, n));
    }
}
