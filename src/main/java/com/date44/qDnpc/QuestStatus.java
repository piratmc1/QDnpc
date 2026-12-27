package com.date44.qDnpc;

/**
 * Computed availability of a quest for a player.
 *
 * @param availability            current quest state
 * @param remainingCooldownSeconds cooldown left before a repeatable quest can be accepted
 */
public record QuestStatus(
        QuestAvailability availability,
        long remainingCooldownSeconds) {
}
