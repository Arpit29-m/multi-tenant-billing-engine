package com.nitj.billing.eval;

public record ClassificationMetrics(long tp, long fp, long fn, long tn) {
    public ClassificationMetrics {
        if (tp < 0 || fp < 0 || fn < 0 || tn < 0) {
            throw new IllegalArgumentException("Counts must be non-negative");
        }

    }
    public static ClassificationMetrics from(boolean[] actual, boolean[] predicted) {
        if (actual == null || predicted == null || actual.length != predicted.length) {
            throw new IllegalArgumentException("actual and predicted must be non-null and the same length");
        }
        long tp = 0, fp = 0, fn = 0, tn = 0;
        for (int i = 0; i < actual.length; i++) {
            if (actual[i] && predicted[i]) tp++;
            else if (!actual[i] && predicted[i]) fp++;
            else if (actual[i]) fn++;
            else tn++;
        }
        return new ClassificationMetrics(tp, fp, fn, tn);
    }

    public long total() {
        return tp + fp + fn + tn;
    }

    public double accuracy() {
        return total() == 0 ? 0.0 : (double) (tp + tn) / total();
    }
    public double baselineAccuracy() {
        long positives = tp + fn;
        long negatives = fp + tn;
        return total() == 0 ? 0.0 : (double) Math.max(positives, negatives) / total();
    }

    public double precision() {
        long flagged = tp + fp;
        return flagged == 0 ? 0.0 : (double) tp / flagged;
    }

    public double recall() {
        long real = tp + fn;
        return real == 0 ? 0.0 : (double) tp / real;
    }

    public double f1() {
        return fBeta(1.0);
    }
    public double fBeta(double beta) {
        if (!(beta > 0)) {
            throw new IllegalArgumentException("beta must be positive");
        }
        double b2 = beta * beta;
        double denominator = (1 + b2) * tp + b2 * fn + fp;
        return denominator == 0 ? 0.0 : (1 + b2) * tp / denominator;
    }
}
