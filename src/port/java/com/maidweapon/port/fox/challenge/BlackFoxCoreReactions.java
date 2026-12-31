package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth.*;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;

/** Runtime-only reaction state belonging to a single summoned Core. Ticks are world ticks. */
final class BlackFoxCoreReactions {
    private final Map<UUID, Long> marks = new HashMap<>();
    private final ArrayDeque<Vec3> chains = new ArrayDeque<>(2);
    private UUID attacker;
    private long chainReady, retaliationUntil, retaliateReady;

    void tick(long now, Profile profile) {
        if (!profile.has(MARK)) marks.clear();
        else marks.values().removeIf(expiry -> expiry <= now);
        if (!profile.has(CHAIN)) chains.clear();
        if (!profile.has(RETALIATE) || now >= retaliationUntil) attacker = null;
    }

    boolean marked(UUID target, long now) { return marks.getOrDefault(target, 0L) > now; }
    boolean retaliating(UUID target, long now) { return target.equals(attacker) && now < retaliationUntil; }

    void mark(UUID target, long now, Profile profile) {
        if (profile.has(MARK) && (marks.size() < 64 || marks.containsKey(target)))
            marks.put(target, now + profile.count("mark_duration", 80));
    }

    void death(UUID target, Vec3 at, long now, Profile profile, boolean inRange) {
        Long expiry = marks.remove(target);
        if (expiry == null || expiry <= now || !inRange || !profile.has(CHAIN)
                || now < chainReady || chains.size() >= 2) return;
        chains.addLast(at);
        chainReady = now + profile.count("chain_cooldown", 40);
    }

    Vec3 nextChain() { return chains.pollFirst(); }

    boolean hitOwner(UUID source, long now, Profile profile) {
        if (!profile.has(RETALIATE)) return false;
        attacker = source;
        retaliationUntil = now + profile.count("retaliate_window", 60);
        if (now < retaliateReady) return false;
        retaliateReady = now + profile.count("retaliate_cooldown", 24);
        return true;
    }
}
