package net.shuko.shukoboss.effect;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class InariBlessingLevelTest {
    @Test
    void stacksBeyondOldPoisonAndCurseLimits() {
        assertEquals(10, InariBlessingEffect.nextAmplifier(9, 4));
        assertEquals(5, InariBlessingEffect.nextAmplifier(4, 0));
        assertEquals(4, InariBlessingEffect.nextAmplifier(0, 4));
    }

    @Test
    void preservesSaveableBoundaryAndExistingCommandLevel() {
        assertEquals(127, InariBlessingEffect.nextAmplifier(126, 0));
        assertEquals(127, InariBlessingEffect.nextAmplifier(127, 0));
        assertEquals(255, InariBlessingEffect.nextAmplifier(255, 0));
    }
}
