package uk.co.xfour.creeperconsent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConsentTrackerTest {
    private final ConsentTracker tracker = new ConsentTracker();
    private final UUID creeper = UUID.randomUUID();
    private final UUID otherCreeper = UUID.randomUUID();
    private final UUID player = UUID.randomUUID();
    private final UUID otherPlayer = UUID.randomUUID();

    @Test
    void pendingCreeperRemembersWhoWasAsked() {
        tracker.setPending(creeper, player);

        assertTrue(tracker.isPending(creeper));
        assertEquals(Optional.of(player), tracker.pendingPlayer(creeper));
        assertFalse(tracker.isPending(otherCreeper));
    }

    @Test
    void pendingForListsOnlyThatPlayersCreepersOldestFirst() {
        tracker.setPending(creeper, player);
        tracker.setPending(UUID.randomUUID(), otherPlayer);
        tracker.setPending(otherCreeper, player);

        assertEquals(List.of(creeper, otherCreeper), tracker.pendingFor(player));
    }

    @Test
    void approvalIsSpentByTheFirstExplosion() {
        tracker.setPending(creeper, player);
        tracker.approve(creeper);

        assertFalse(tracker.isPending(creeper));
        assertTrue(tracker.consumeApproval(creeper));
        assertFalse(tracker.consumeApproval(creeper));
    }

    @Test
    void unapprovedCreeperHasNoApprovalToSpend() {
        tracker.setPending(creeper, player);

        assertFalse(tracker.consumeApproval(creeper));
    }

    @Test
    void forgetDropsAllStateForCreeper() {
        tracker.recordAttacker(creeper, player);
        tracker.setPending(creeper, player);
        tracker.approve(otherCreeper);

        tracker.forget(creeper);
        tracker.forget(otherCreeper);

        assertFalse(tracker.isPending(creeper));
        assertEquals(Optional.empty(), tracker.lastAttacker(creeper));
        assertFalse(tracker.consumeApproval(otherCreeper));
    }

    @Test
    void forgetPlayerReleasesTheirCreepersAndAttackRecords() {
        tracker.setPending(creeper, player);
        tracker.setPending(otherCreeper, otherPlayer);
        tracker.recordAttacker(otherCreeper, player);

        List<UUID> released = tracker.forgetPlayer(player);

        assertEquals(List.of(creeper), released);
        assertFalse(tracker.isPending(creeper));
        assertTrue(tracker.isPending(otherCreeper));
        assertEquals(Optional.empty(), tracker.lastAttacker(otherCreeper));
    }

    @Test
    void latestAttackerReplacesEarlierOne() {
        tracker.recordAttacker(creeper, player);
        tracker.recordAttacker(creeper, otherPlayer);

        assertEquals(Optional.of(otherPlayer), tracker.lastAttacker(creeper));
    }

    @Test
    void promptSlotsMapToActions() {
        assertEquals(PromptAction.ACCEPT, PromptAction.fromSlot(3));
        assertEquals(PromptAction.DENY, PromptAction.fromSlot(5));
        assertEquals(PromptAction.NONE, PromptAction.fromSlot(4));
        assertEquals(PromptAction.NONE, PromptAction.fromSlot(-999));
        assertEquals(PromptAction.NONE, PromptAction.fromSlot(PromptAction.PROMPT_SIZE + 3));
    }
}
