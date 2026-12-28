using System;
using NUnit.Framework;

namespace MusafirEx.GS37.Tests
{
    public sealed class GS37StepEstimatorTests
    {
        static void Feed(GS37StepEstimator estimator, int rate, int seconds,
            Func<double, double> magnitude, long start = 1000000000L)
        {
            for (int i = 0; i < rate * seconds; i++)
            {
                double t = (double)i / rate;
                estimator.Push(0, 0, (float)magnitude(t),
                    start + (long)Math.Round(t * 1000000000.0));
            }
        }

        [TestCase(25)]
        [TestCase(50)]
        [TestCase(100)]
        public void StationaryNoiseDoesNotCountSteps(int rate)
        {
            var estimator = new GS37StepEstimator();
            Feed(estimator, rate, 10, t => 9.7 + 0.02 * Math.Sin(t * 19));
            Assert.That(estimator.Steps, Is.Zero);
            Assert.That(estimator.Samples, Is.EqualTo(rate * 10));
            Assert.That(estimator.EstimatedHz, Is.EqualTo(rate).Within(0.01));
        }

        [TestCase(25)]
        [TestCase(50)]
        [TestCase(100)]
        public void PeriodicAccelerationConfirmsCadence(int rate)
        {
            var estimator = new GS37StepEstimator();
            // Synthetic 2 Hz oscillation after a stationary warm-up, not real fitness data.
            Feed(estimator, rate, 12, t => t < 2 ? 9.5 : 9.5 + 1.7 * Math.Sin(4 * Math.PI * (t - 2)));
            Assert.That(estimator.Steps, Is.InRange(18, 20));
        }

        [TestCase(25)]
        [TestCase(50)]
        public void IsolatedMovementDoesNotConfirmCadence(int rate)
        {
            var estimator = new GS37StepEstimator();
            Feed(estimator, rate, 5, t => t >= 2 && t < 2.6
                ? 9.5 + 1.7 * Math.Sin(4 * Math.PI * (t - 2)) : 9.5);
            Assert.That(estimator.Steps, Is.Zero);
        }

        [Test]
        public void InvalidOrDuplicateDataDoesNotIncrementSamples()
        {
            var estimator = new GS37StepEstimator();
            estimator.Push(float.NaN, 0, 0, 1);
            estimator.Push(0, 0, 9.7f, 10);
            estimator.Push(0, 0, 9.7f, 10);
            Assert.That(estimator.Samples, Is.EqualTo(1));
            Assert.That(estimator.Steps, Is.Zero);
        }

        [Test]
        public void InterruptionRetainsConfirmedStepsButResetsSignal()
        {
            var estimator = new GS37StepEstimator();
            Feed(estimator, 25, 7, t => t < 2 ? 9.5 : 9.5 + 1.7 * Math.Sin(4 * Math.PI * (t - 2)));
            int steps = estimator.Steps;
            Assert.That(steps, Is.GreaterThan(0));
            estimator.Push(0, 0, 9.5f, 30000000000L);
            Assert.That(estimator.Steps, Is.EqualTo(steps));
            Assert.That(estimator.EstimatedHz, Is.Zero);
            estimator.Reset();
            Assert.That(estimator.Steps, Is.Zero);
            Assert.That(estimator.Samples, Is.Zero);
        }

        [Test]
        public void AndroidAccuracyZeroStillProcessesAccelerometer()
        {
            var estimator = new GS37StepEstimator();
            estimator.Push(new GS37SensorData
            {
                type = GS37SensorType.Accelerometer, accuracy = 0,
                timestampNanoseconds = 1000000000L, values = new[] { 0f, 0f, 9.7f }
            });
            Assert.That(estimator.Samples, Is.EqualTo(1));
        }
    }
}
