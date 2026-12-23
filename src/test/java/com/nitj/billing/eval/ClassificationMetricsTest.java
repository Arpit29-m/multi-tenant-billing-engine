package com.nitj.billing.eval;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClassificationMetricsTest {

    private static final double EPS = 1e-9;

    @Test
    void neverFlaggingModelHasHighAccuracyButZeroRecall() {
        ClassificationMetrics a = new ClassificationMetrics(0, 0, 100, 9900);
        assertEquals(0.99, a.accuracy(), EPS);
        assertEquals(0.99, a.baselineAccuracy(), EPS);
        assertEquals(0.0, a.precision(), EPS);
        assertEquals(0.0, a.recall(), EPS);
        assertEquals(0.0, a.f1(), EPS);
    }

    @Test
    void modelBMatchesHandCalculation() {
        ClassificationMetrics b = new ClassificationMetrics(80, 70, 20, 9830);
        assertEquals(0.991, b.accuracy(), EPS);
        assertEquals(80.0 / 150, b.precision(), EPS);
        assertEquals(0.8, b.recall(), EPS);
        assertEquals(0.64, b.f1(), EPS);
        assertEquals(400.0 / 550, b.fBeta(2.0), EPS);
    }

    @Test
    void modelCTradesPrecisionForRecall() {
        ClassificationMetrics c = new ClassificationMetrics(95, 905, 5, 8995);
        assertEquals(0.909, c.accuracy(), EPS);
        assertEquals(0.095, c.precision(), EPS);
        assertEquals(0.95, c.recall(), EPS);
        assertEquals(190.0 / 1100, c.f1(), EPS);
    }

    @Test
    void flaggingEverythingHasPerfectRecallButTinyF1() {
        ClassificationMetrics all = new ClassificationMetrics(100, 9900, 0, 0);
        assertEquals(0.01, all.precision(), EPS);
        assertEquals(1.0, all.recall(), EPS);
        assertEquals(200.0 / 10100, all.f1(), EPS);
        assertTrue(all.f1() < 0.02, "harmonic mean must punish the weak side");
    }

    @Test
    void f1LiesBetweenMinAndArithmeticMeanOfPrecisionAndRecall() {
        ClassificationMetrics[] cases = {
                new ClassificationMetrics(80, 70, 20, 9830),
                new ClassificationMetrics(95, 905, 5, 8995),
                new ClassificationMetrics(100, 9900, 0, 0),
                new ClassificationMetrics(10, 0, 90, 0)
        };
        for (ClassificationMetrics m : cases) {
            double p = m.precision(), r = m.recall(), f1 = m.f1();
            assertTrue(f1 >= Math.min(p, r) - EPS, "f1 below min");
            assertTrue(f1 <= (p + r) / 2 + EPS, "f1 above arithmetic mean");
        }
    }

    @Test
    void thresholdSweepMatchesTheDryRun() {
        double[] scores = {0.95, 0.90, 0.80, 0.70, 0.40, 0.30, 0.20, 0.10};
        boolean[] actual = {true, true, false, true, false, true, false, false};

        assertSweep(scores, actual, 0.85, 2, 0, 2, 4, 2.0 / 3);
        assertSweep(scores, actual, 0.60, 3, 1, 1, 3, 0.75);
        assertSweep(scores, actual, 0.25, 4, 2, 0, 2, 0.8);
        assertSweep(scores, actual, 0.05, 4, 4, 0, 0, 2.0 / 3);
    }

    @Test
    void zeroDenominatorsReturnZeroInsteadOfNaN() {
        ClassificationMetrics noPredictions = new ClassificationMetrics(0, 0, 5, 5);
        assertEquals(0.0, noPredictions.precision(), EPS);

        ClassificationMetrics noRealPositives = new ClassificationMetrics(0, 3, 0, 7);
        assertEquals(0.0, noRealPositives.recall(), EPS);
        assertEquals(0.0, noRealPositives.f1(), EPS);

        ClassificationMetrics empty = new ClassificationMetrics(0, 0, 0, 0);
        assertEquals(0.0, empty.accuracy(), EPS);
        assertEquals(0.0, empty.f1(), EPS);
        assertFalse(Double.isNaN(empty.baselineAccuracy()));
    }

    @Test
    void invalidInputIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ClassificationMetrics(-1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> ClassificationMetrics.from(new boolean[]{true}, new boolean[]{true, false}));
        assertThrows(IllegalArgumentException.class, () -> new ClassificationMetrics(1, 1, 1, 1).fBeta(0));
    }

    private static void assertSweep(double[] scores, boolean[] actual, double threshold,
                                    long tp, long fp, long fn, long tn, double expectedF1) {
        boolean[] predicted = new boolean[scores.length];
        for (int i = 0; i < scores.length; i++) {
            predicted[i] = scores[i] >= threshold;
        }
        ClassificationMetrics m = ClassificationMetrics.from(actual, predicted);
        assertEquals(new ClassificationMetrics(tp, fp, fn, tn), m, "counts at threshold " + threshold);
        assertEquals(expectedF1, m.f1(), EPS, "f1 at threshold " + threshold);
    }
}
