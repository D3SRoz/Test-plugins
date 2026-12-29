package dev.vigil.core.check;

final class Stats {
    private Stats() {
    }

    static double mean(double[] v, int n) {
        double sum = 0;
        for (int i = 0; i < n; i++) {
            sum += v[i];
        }
        return sum / n;
    }

    static double deviation(double[] v, int n) {
        double mean = mean(v, n), sum = 0;
        for (int i = 0; i < n; i++) {
            sum += (v[i] - mean) * (v[i] - mean);
        }
        return Math.sqrt(sum / n);
    }
}
