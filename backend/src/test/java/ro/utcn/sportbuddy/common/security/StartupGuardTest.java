package ro.utcn.sportbuddy.common.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StartupGuardTest {

    private static final String GOOD = "x7Qm2LpV9sRt4WzK8nBc3HyJ6dFg1AeU";

    @Test
    void devProfileAlwaysPasses() {
        assertDoesNotThrow(() -> StartupGuard.check(false, true, "scurt"));
    }

    @Test
    void prodWithGoodSecretPasses() {
        assertDoesNotThrow(() -> StartupGuard.check(true, false, GOOD));
    }

    @Test
    void prodTogetherWithDevIsRefused() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> StartupGuard.check(true, true, GOOD));
        assertTrue(e.getMessage().contains("dev"));
    }

    @Test
    void prodRefusesShortOrMissingSecret() {
        assertThrows(IllegalStateException.class, () -> StartupGuard.check(true, false, "prea-scurt"));
        assertThrows(IllegalStateException.class, () -> StartupGuard.check(true, false, null));
    }

    @Test
    void prodRefusesTheSecretsCommittedInTheRepo() {
        assertThrows(IllegalStateException.class, () -> StartupGuard.check(true, false,
                "sportbuddy-dev-secret-schimba-in-local-minim-32-caractere"));
        assertThrows(IllegalStateException.class, () -> StartupGuard.check(true, false,
                "schimba-cu-un-secret-lung-de-minim-32-de-caractere"));
    }
}
