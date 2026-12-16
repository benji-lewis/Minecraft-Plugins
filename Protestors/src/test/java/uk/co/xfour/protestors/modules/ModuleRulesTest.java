package uk.co.xfour.protestors.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.GameMode;
import org.junit.jupiter.api.Test;

class ModuleRulesTest {
    @Test
    void carryingNoAsbestosAppliesNoPoison() {
        assertEquals(-1, AsbestosHazardModule.poisonAmplifier(0));
    }

    @Test
    void poisonScalesWithAsbestosAndIsCapped() {
        assertEquals(0, AsbestosHazardModule.poisonAmplifier(1));
        assertEquals(0, AsbestosHazardModule.poisonAmplifier(3));
        assertEquals(1, AsbestosHazardModule.poisonAmplifier(4));
        assertEquals(3, AsbestosHazardModule.poisonAmplifier(12));
        assertEquals(3, AsbestosHazardModule.poisonAmplifier(640));
    }

    @Test
    void survivalPlayerBelowThresholdIsChased() {
        assertTrue(DebtCollectorModule.shouldChase(4, 5.0, GameMode.SURVIVAL, false));
        assertTrue(DebtCollectorModule.shouldChase(0, 5.0, GameMode.ADVENTURE, false));
    }

    @Test
    void playerAtOrAboveThresholdIsLeftAlone() {
        assertFalse(DebtCollectorModule.shouldChase(5, 5.0, GameMode.SURVIVAL, false));
        assertFalse(DebtCollectorModule.shouldChase(30, 5.0, GameMode.SURVIVAL, false));
    }

    @Test
    void creativeSpectatorAndDeadPlayersAreNeverChased() {
        assertFalse(DebtCollectorModule.shouldChase(0, 5.0, GameMode.CREATIVE, false));
        assertFalse(DebtCollectorModule.shouldChase(0, 5.0, GameMode.SPECTATOR, false));
        assertFalse(DebtCollectorModule.shouldChase(0, 5.0, GameMode.SURVIVAL, true));
    }
}
