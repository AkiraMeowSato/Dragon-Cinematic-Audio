package personal.dragonaudio;

public class CooldownRegression {
    private static void expect(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        for (int ping : new int[]{0, 250, 900}) {
            for (int tickMs : new int[]{50, 100, 200}) {
                AbilityCooldown cd = new AbilityCooldown();
                cd.sample(0, 3, false, 0, 50);
                expect(cd.state(0, ping) == AbilityCooldown.State.UNCONFIRMED, "initial zero");
                cd.request(5);
                expect(cd.state(10, ping) == AbilityCooldown.State.WAITING, "outbound request");
                long last = 0;
                for (int elapsed = 0; elapsed < 100; elapsed += 3) {
                    long received = 1000 + elapsed * tickMs + ping / 2 + (elapsed % 2) * 75;
                    cd.sample(100 - elapsed, 2, false, received, 50);
                    expect(cd.state(received, ping) != AbilityCooldown.State.ENDED, "positive snapshot");
                    if (elapsed == 60) {
                        double error = cd.estimateMillis(received, ping) - (40 * tickMs - ping / 2);
                        expect(Math.abs(error) < 700, "estimated TPS under jitter: " + error);
                    }
                    last = received;
                }
                expect(cd.state(last + 5000, ping) == AbilityCooldown.State.WAITING, "stalled updates");
                cd.sample(0, 2, false, last + 6000, 50);
                expect(cd.state(last + 6000, ping) == AbilityCooldown.State.ENDED, "replicated zero");
                cd.request(last + 6001);
                cd.sample(0, 2, false, last + 6002, 50);
                expect(cd.state(last + 12000, ping) == AbilityCooldown.State.UNCONFIRMED, "missing reply");
                cd.sample(0, 1, true, last + 12100, 50);
                expect(cd.state(last + 12100, ping) == AbilityCooldown.State.ACTIVE, "observed activation");
                cd.sample(0, 1, false, last + 12200, 50);
                cd.request(last + 12300);
                cd.refused();
                expect(cd.state(last + 12301, ping) == AbilityCooldown.State.UNCONFIRMED, "refusal");
            }
        }
        System.out.println("PASS cooldown simulations: 3 RTTs x 3 server tick rates, jitter, stall, activation, refusal and missing reply");
    }
}
