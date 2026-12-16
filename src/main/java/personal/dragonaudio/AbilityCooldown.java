package personal.dragonaudio;

/** A snapshot is server state at send time. Only elapsed seconds are predicted. */
final class AbilityCooldown {
    enum State { ESTIMATE, WAITING, UNCONFIRMED, ACTIVE, ENDED }
    private int ticks = -1, charges;
    private boolean active, ended, pending;
    private long changed, requested, windowStart;
    private int windowTicks;
    private double millisPerTick;

    void request(long now) {
        pending = true;
        requested = now;
        ended = false;
    }

    void sample(int remaining, int count, boolean running, long now, double nominal) {
        boolean newCycle = ticks < 0 || remaining > ticks;
        if (newCycle || remaining != ticks) {
            if (newCycle) {
                millisPerTick = nominal;
                windowStart = now;
                windowTicks = remaining;
            } else if (windowTicks - remaining >= 5 && now - windowStart >= 500) {
                double measured = (double)(now - windowStart) / (windowTicks - remaining);
                millisPerTick = (millisPerTick + measured) / 2;
                windowStart = now;
                windowTicks = remaining;
            }
            changed = now;
        }
        if (ticks >= 0 && (remaining > ticks || running != active || (count >= 0 && count < charges))) {
            pending = false;
        }
        if (remaining > 0 || running) ended = false;
        else if (ticks > 0 && !pending) ended = true;
        ticks = remaining;
        charges = count;
        active = running;
    }

    void refused() {
        if (pending) {
            pending = false;
            ended = false;
        }
    }

    State state(long now, int ping) {
        long age = now - changed;
        if (ticks > 0) {
            if (age > Math.max(1000, 4 * millisPerTick + ping) || estimateMillis(now, ping) <= 0)
                return State.WAITING;
            return State.ESTIMATE;
        }
        if (pending) return now - requested <= Math.max(1500L, 2L * ping + 500)
                ? State.WAITING : State.UNCONFIRMED;
        if (active) return State.ACTIVE;
        return ended ? State.ENDED : State.UNCONFIRMED;
    }

    double estimateMillis(long now, int ping) {
        return ticks * millisPerTick - (now - changed) - ping * 0.5;
    }
}
