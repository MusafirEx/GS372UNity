using System;

namespace MusafirEx.GS37
{
    /// <summary>
    /// Experimental, orientation-independent step estimate from accelerometer magnitude.
    /// Feed ordered raw sensor timestamps in nanoseconds. No hardware step sensor is required.
    /// </summary>
    public sealed class GS37StepEstimator
    {
        // Initial tuning values, not validated on all wrist placements or GS37 firmware.
        const double MinInterval = 0.28;
        const double MaxInterval = 1.5;
        const double WarmupSeconds = 0.5;
        const int RequiredCadence = 3;
        const double MaxSampleGap = 0.5;

        double threshold = 0.65;
        double smooth, baseline, elapsed, lastCandidate = double.NegativeInfinity;
        long lastTimestamp;
        int cadence;
        bool initialized, armed, cadenceConfirmed;

        public int Steps { get; private set; }
        public long Samples { get; private set; }
        public double EstimatedHz { get; private set; }
        public double Magnitude { get; private set; }
        public double FilteredMagnitude { get; private set; }

        /// <summary>Minimum positive deviation in m/s². Lower is more sensitive.</summary>
        public double Threshold
        {
            get => threshold;
            set
            {
                if (double.IsNaN(value) || double.IsInfinity(value)) return;
                threshold = Math.Max(0.2, Math.Min(3.0, value));
                ResetSignal();
            }
        }

        /// <summary>Resets count, sample statistics and filter, retaining the sensitivity setting.</summary>
        public void Reset()
        {
            Steps = 0;
            Samples = 0;
            ResetSignal();
        }

        /// <summary>Reset only the filter and unfinished cadence, e.g. after an interruption.</summary>
        public void ResetSignal()
        {
            initialized = armed = cadenceConfirmed = false;
            lastCandidate = double.NegativeInfinity;
            cadence = 0;
            elapsed = smooth = baseline = EstimatedHz = Magnitude = FilteredMagnitude = 0;
            lastTimestamp = 0;
        }

        static bool Finite(float value) => !float.IsNaN(value) && !float.IsInfinity(value);

        /// <returns>Number of newly confirmed steps. The first confirmed cadence may return 3.</returns>
        public int Push(GS37SensorData sample)
        {
            if (sample == null || sample.type != GS37SensorType.Accelerometer ||
                sample.values == null || sample.values.Length < 3) return 0;
            return Push(sample.values[0], sample.values[1], sample.values[2], sample.timestampNanoseconds);
        }

        public int Push(float x, float y, float z, long timestampNanoseconds)
        {
            if (!Finite(x) || !Finite(y) || !Finite(z) || timestampNanoseconds <= 0) return 0;
            double magnitude = Math.Sqrt((double)x * x + (double)y * y + (double)z * z);
            if (initialized && timestampNanoseconds <= lastTimestamp)
            {
                // Ignore duplicate / overlapping events. A reversed clock is a discontinuity.
                if (timestampNanoseconds < lastTimestamp) ResetSignal();
                else return 0;
            }
            Samples++;
            if (!initialized)
            {
                Begin(magnitude, timestampNanoseconds);
                return 0;
            }

            double dt = (timestampNanoseconds - lastTimestamp) * 1e-9;
            if (dt > MaxSampleGap)
            {
                ResetSignal();
                Begin(magnitude, timestampNanoseconds);
                return 0;
            }
            lastTimestamp = timestampNanoseconds;
            elapsed += dt;
            Magnitude = magnitude;
            double rate = 1.0 / dt;
            EstimatedHz = EstimatedHz <= 0 ? rate : EstimatedHz + 0.1 * (rate - EstimatedHz);

            // Fast low-pass magnitude and a slower trend remove noise and the gravity/DC baseline.
            smooth += (1 - Math.Exp(-dt / 0.055)) * (magnitude - smooth);
            baseline += (1 - Math.Exp(-dt / 0.8)) * (smooth - baseline);
            double signal = smooth - baseline;
            FilteredMagnitude = signal;
            if (elapsed < WarmupSeconds) return 0;

            // Hysteresis: rearm only after a negative excursion; one candidate per cycle.
            if (signal <= -threshold * 0.4) armed = true;

            if (cadence > 0 && elapsed - lastCandidate > MaxInterval)
            {
                cadence = 0;
                cadenceConfirmed = false;
            }
            if (!armed || signal < threshold) return 0;
            armed = false;
            double interval = elapsed - lastCandidate;
            if (interval < MinInterval) return 0;
            if (cadence == 0)
            {
                cadence = 1;
                lastCandidate = elapsed;
                return 0;
            }
            lastCandidate = elapsed;
            if (!cadenceConfirmed)
            {
                cadence++;
                if (cadence < RequiredCadence) return 0;
                cadenceConfirmed = true;
                Steps += RequiredCadence;
                return RequiredCadence;
            }
            Steps++;
            return 1;
        }

        void Begin(double magnitude, long timestamp)
        {
            initialized = true;
            lastTimestamp = timestamp;
            smooth = baseline = Magnitude = magnitude;
        }
    }
}
