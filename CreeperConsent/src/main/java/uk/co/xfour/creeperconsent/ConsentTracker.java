package uk.co.xfour.creeperconsent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Tracks which creepers are waiting for a player's answer, which players last attacked a creeper
 * and which creepers have been given permission to explode.
 *
 * <p>The tracker only stores entity identifiers, never entity instances, so it cannot keep unloaded
 * entities alive and can be unit tested without a running server. It is not thread safe and must
 * only be used from the server thread.</p>
 */
public final class ConsentTracker {
    private final Map<UUID, UUID> pendingByCreeper = new LinkedHashMap<>();
    private final Map<UUID, UUID> lastAttackerByCreeper = new HashMap<>();
    private final Set<UUID> approvedCreepers = new HashSet<>();

    /**
     * Records the player that most recently attacked a creeper.
     *
     * @param creeperId the creeper that was attacked
     * @param playerId the attacking player
     */
    public void recordAttacker(UUID creeperId, UUID playerId) {
        lastAttackerByCreeper.put(creeperId, playerId);
    }

    /**
     * Returns the player that most recently attacked a creeper.
     *
     * @param creeperId the creeper to look up
     * @return the last attacking player, or empty when no player has attacked the creeper
     */
    public Optional<UUID> lastAttacker(UUID creeperId) {
        return Optional.ofNullable(lastAttackerByCreeper.get(creeperId));
    }

    /**
     * Marks a creeper as waiting for an answer from a player.
     *
     * @param creeperId the waiting creeper
     * @param playerId the player being asked
     */
    public void setPending(UUID creeperId, UUID playerId) {
        pendingByCreeper.put(creeperId, playerId);
    }

    /**
     * Checks whether a creeper is waiting for an answer.
     *
     * @param creeperId the creeper to check
     * @return {@code true} when the creeper is waiting
     */
    public boolean isPending(UUID creeperId) {
        return pendingByCreeper.containsKey(creeperId);
    }

    /**
     * Returns the player a waiting creeper has asked.
     *
     * @param creeperId the creeper to look up
     * @return the asked player, or empty when the creeper is not waiting
     */
    public Optional<UUID> pendingPlayer(UUID creeperId) {
        return Optional.ofNullable(pendingByCreeper.get(creeperId));
    }

    /**
     * Lists the creepers waiting on a player, oldest request first.
     *
     * @param playerId the player to look up
     * @return the waiting creepers, never {@code null}
     */
    public List<UUID> pendingFor(UUID playerId) {
        List<UUID> creepers = new ArrayList<>();
        for (Map.Entry<UUID, UUID> entry : pendingByCreeper.entrySet()) {
            if (entry.getValue().equals(playerId)) {
                creepers.add(entry.getKey());
            }
        }
        return creepers;
    }

    /**
     * Lists every creeper that is waiting for an answer.
     *
     * @return a snapshot of the waiting creepers, oldest request first
     */
    public List<UUID> pendingCreepers() {
        return new ArrayList<>(pendingByCreeper.keySet());
    }

    /**
     * Stops a creeper waiting without approving it.
     *
     * @param creeperId the creeper to release
     * @return {@code true} when the creeper had been waiting
     */
    public boolean clearPending(UUID creeperId) {
        return pendingByCreeper.remove(creeperId) != null;
    }

    /**
     * Grants a creeper permission for its next explosion and stops it waiting.
     *
     * @param creeperId the approved creeper
     */
    public void approve(UUID creeperId) {
        pendingByCreeper.remove(creeperId);
        approvedCreepers.add(creeperId);
    }

    /**
     * Uses up a creeper's permission to explode.
     *
     * @param creeperId the creeper about to explode
     * @return {@code true} when the creeper had permission, which is now spent
     */
    public boolean consumeApproval(UUID creeperId) {
        return approvedCreepers.remove(creeperId);
    }

    /**
     * Forgets everything known about a creeper, for example once it has died or been unloaded.
     *
     * @param creeperId the creeper to forget
     */
    public void forget(UUID creeperId) {
        pendingByCreeper.remove(creeperId);
        lastAttackerByCreeper.remove(creeperId);
        approvedCreepers.remove(creeperId);
    }

    /**
     * Forgets a player, releasing every creeper that was waiting on them.
     *
     * @param playerId the player to forget
     * @return the creepers that had been waiting on the player
     */
    public List<UUID> forgetPlayer(UUID playerId) {
        List<UUID> released = pendingFor(playerId);
        released.forEach(pendingByCreeper::remove);
        lastAttackerByCreeper.values().removeIf(playerId::equals);
        return released;
    }

    /**
     * Forgets all tracked state.
     */
    public void clear() {
        pendingByCreeper.clear();
        lastAttackerByCreeper.clear();
        approvedCreepers.clear();
    }
}
