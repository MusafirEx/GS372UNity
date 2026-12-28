using NUnit.Framework;

namespace MusafirEx.GS37.Tests
{
    public sealed class GS37HealthTests
    {
        static GS37SensorData Sample(int type, int accuracy, params float[] values)
        {
            return new GS37SensorData
            {
                sensorId = 2, type = type, accuracy = accuracy, timestampNanoseconds = 123L,
                values = values
            };
        }

        [Test]
        public void VendorHeartRateUsesIndexOne()
        {
            var sample = Sample(GS37SensorType.VendorHeartRate, 3, 1, 72, 22, 33, 44);
            Assert.That(GS37Health.TryDecode(sample, out var result), Is.True);
            Assert.That(result.Metric, Is.EqualTo(GS37HealthMetric.HeartRate));
            Assert.That(result.PrimaryValue, Is.EqualTo(72f));
            Assert.That(result.HasSecondaryValue, Is.False);
            Assert.That(result.ContactKnown && result.HasContact, Is.True);
            Assert.That(result.SensorId, Is.EqualTo(2));
            Assert.That(result.SourceType, Is.EqualTo(GS37SensorType.VendorHeartRate));
            Assert.That(result.TimestampNanoseconds, Is.EqualTo(123L));
            Assert.That(sample.values, Is.EqualTo(new float[] { 1, 72, 22, 33, 44 }));
            Assert.That(sample.IsUsableHeartRate, Is.True);
        }

        [Test]
        public void VendorOxygenUsesIndexTwo()
        {
            var result = GS37Health.Decode(Sample(GS37SensorType.VendorSpO2, 3, 1, 23, 96, 34, 45));
            Assert.That(result.IsAvailable, Is.True);
            Assert.That(result.Metric, Is.EqualTo(GS37HealthMetric.OxygenSaturation));
            Assert.That(result.PrimaryValue, Is.EqualTo(96f));
        }

        [Test]
        public void VendorPressureUsesIndicesThreeAndFour()
        {
            var result = GS37Health.Decode(Sample(GS37SensorType.VendorVP, 3, 1, 19, 29, 118, 76));
            Assert.That(result.IsAvailable, Is.True);
            Assert.That(result.PrimaryValue, Is.EqualTo(118f));
            Assert.That(result.SecondaryValue, Is.EqualTo(76f));
            Assert.That(result.HasSecondaryValue, Is.True);
        }

        [Test]
        public void AndroidHeartRateUsesIndexZero()
        {
            var result = GS37Health.Decode(Sample(GS37SensorType.HeartRate, 3, 74));
            Assert.That(result.IsAvailable, Is.True);
            Assert.That(result.PrimaryValue, Is.EqualTo(74f));
            Assert.That(result.ContactKnown, Is.False);
        }

        [TestCase(0f, 3, 80f, GS37HealthStatus.NoContact)]
        [TestCase(2f, 3, 80f, GS37HealthStatus.UnknownContact)]
        [TestCase(1f, 0, 80f, GS37HealthStatus.Unreliable)]
        [TestCase(1f, 3, 0f, GS37HealthStatus.WaitingForValue)]
        [TestCase(1f, 3, -1f, GS37HealthStatus.WaitingForValue)]
        [TestCase(1f, 3, float.NaN, GS37HealthStatus.InvalidPayload)]
        [TestCase(1f, 3, float.PositiveInfinity, GS37HealthStatus.InvalidPayload)]
        public void InvalidReadingNeverReturnsAvailable(float flag, int accuracy, float value, GS37HealthStatus status)
        {
            Assert.That(GS37Health.TryDecode(Sample(GS37SensorType.VendorHeartRate, accuracy, flag, value), out var result), Is.False);
            Assert.That(result.Status, Is.EqualTo(status));
        }

        [Test]
        public void MissingUnsupportedAndTruncatedPayloads()
        {
            Assert.That(GS37Health.Decode(null).Status, Is.EqualTo(GS37HealthStatus.NoSample));
            Assert.That(GS37Health.Decode(Sample(GS37SensorType.Accelerometer, 3, 1, 2, 3)).Status,
                Is.EqualTo(GS37HealthStatus.UnsupportedSensor));
            Assert.That(GS37Health.Decode(Sample(GS37SensorType.VendorVP, 3, 1, 0, 0, 112)).Status,
                Is.EqualTo(GS37HealthStatus.InvalidPayload));
            Assert.That(GS37Health.Decode(Sample(GS37SensorType.VendorSpO2, 3, 1, 0, 101)).Status,
                Is.EqualTo(GS37HealthStatus.InvalidPayload));
            Assert.That(GS37Health.Decode(Sample(GS37SensorType.VendorVP, 3, 1, 0, 0, 112, 0)).Status,
                Is.EqualTo(GS37HealthStatus.WaitingForValue));
        }
    }
}
