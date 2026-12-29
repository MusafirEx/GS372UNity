package com.musafirex.gs37.herolauncher;

/**
 * Experimental accelerometer-only prototypes. Thresholds need real GS37 CSV calibration.
 * Sit-up: gravity-direction excursion and return. Punch: impulse and recovery.
 * Squat/push-up: isolated motion bouts between stable pauses, not pose recognition.
 */
final class GS37RepEstimator {
    private final GS37ActivityEngine.Mode mode;
    private long last;
    private double gx, gy, gz, bx, by, bz, elapsed, quiet, began, lastRep, peak;
    private boolean initialized, calibrated, moving;
    GS37RepEstimator(GS37ActivityEngine.Mode mode) { this.mode = mode; resetSignal(); }

    void resetSignal() {
        last = 0; elapsed = quiet = began = peak = 0;
        lastRep = -100;
        initialized = calibrated = moving = false;
    }
    private static double norm(double x, double y, double z) {
        return Math.sqrt(x*x + y*y + z*z);
    }

    int push(float x, float y, float z, long ns) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z) || ns <= 0) return 0;
        if (initialized && ns == last) return 0;
        if (initialized && (ns < last || ns - last > 500_000_000L)) resetSignal();
        if (!initialized) {
            gx = x; gy = y; gz = z; last = ns; initialized = true;
            return 0;
        }
        double dt = (ns - last) * 1e-9;
        last = ns;
        elapsed += dt;
        // Slow gravity estimate; high-pass residual represents motion.
        double alpha = 1 - Math.exp(-dt / 0.45);
        gx += alpha*(x-gx); gy += alpha*(y-gy); gz += alpha*(z-gz);
        double motion = norm(x-gx, y-gy, z-gz);
        if (!calibrated) {
            quiet = motion < 0.8 && norm(gx,gy,gz) > 5 ? quiet+dt : 0;
            if (quiet >= 0.55) {
                bx = gx; by = gy; bz = gz; calibrated = true; quiet = 0;
            }
            return 0;
        }
        if (mode == GS37ActivityEngine.Mode.SIT_UP) {
            double denom = norm(gx,gy,gz)*norm(bx,by,bz);
            if (denom < 1) return 0;
            double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1,
                    (gx*bx + gy*by + gz*bz)/denom))));
            if (!moving && angle >= 45 && elapsed-lastRep >= 0.65) {
                moving = true; began = elapsed;
            }
            if (!moving) return 0;
            if (elapsed-began > 12) { moving = false; return 0; }
            if (angle <= 20 && elapsed-began >= 0.30) {
                moving = false; lastRep = elapsed; return 1;
            }
            return 0;
        }
        boolean punch = mode == GS37ActivityEngine.Mode.PUNCHING;
        double high = punch ? 5.0 : mode == GS37ActivityEngine.Mode.SQUAT ? 1.35 : 1.15;
        double low = punch ? 1.7 : 0.55;
        double settle = punch ? 0.10 : 0.35;
        double minDuration = punch ? 0.08 : 0.45;
        double maxDuration = punch ? 1.6 : 8.0;
        double refractory = punch ? 0.24 : 0.65;
        if (!moving) {
            if (motion >= high && elapsed-lastRep >= refractory) {
                moving = true; began = elapsed; peak = motion; quiet = 0;
            }
            return 0;
        }
        peak = Math.max(peak, motion);
        quiet = motion <= low ? quiet+dt : 0;
        double duration = elapsed-began;
        if (duration > maxDuration) { moving = false; quiet = 0; return 0; }
        if (quiet >= settle) {
            moving = false; quiet = 0;
            if (duration >= minDuration && peak >= high) {
                lastRep = elapsed; return 1;
            }
        }
        return 0;
    }
}
