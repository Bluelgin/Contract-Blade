package com.maidweapon.port.companion;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.oath.NativeOathService;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.tlm.PortContractLifecycleTrial;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** Recall a critically injured maid into the one authoritative carried weapon. Never invent a carrier. */
public final class NativeLethalRecall {
    static final int REST_TICKS = 300;
    private static final Map<MinecraftServer, Map<UUID, Long>> RESTING = new WeakHashMap<>();

    public static void beforeDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof EntityMaid maid) || !(maid.level() instanceof ServerLevel level)
                || maid.getOwnerUUID() == null || !critical(event)) return;
        var owner = level.getServer().getPlayerList().getPlayer(maid.getOwnerUUID());
        if(com.maidweapon.port.interior.NativeSharedInterior.resident(maid)){
            if(owner!=null&&com.maidweapon.port.interior.NativeSharedInterior.rescue(event,owner))return;
            // A shared home resident with an absent original carrier cannot be
            // safely recalled; retain the actual entity rather than kill it.
            event.setNewDamage(0);return;
        }
        if (owner != null) rescue(event, owner);
    }

    private static boolean critical(LivingDamageEvent.Pre event) {
        float damage = event.getNewDamage();
        float healthDamage = damage - event.getEntity().getAbsorptionAmount();
        return Float.isFinite(damage) && healthDamage > 0 && event.getEntity().getHealth() - healthDamage <= 1f
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    static boolean rescue(LivingDamageEvent.Pre event, ServerPlayer owner) {
        if (!(event.getEntity() instanceof EntityMaid maid) || !(maid.level() instanceof ServerLevel level)
                || !critical(event) || !maid.isAlive() || !owner.isAlive() || owner.isSpectator() || owner.level() != level
                || !owner.getUUID().equals(maid.getOwnerUUID()) || !maid.hasData(PortDataTypes.MAID_BINDING)) return false;
        var server = level.getServer();
        if (!server.isSameThread() || level.getEntity(maid.getUUID()) != maid
                || NativeOathService.burning(server, owner.getUUID(), maid.getUUID(), maid.getData(PortDataTypes.MAID_BINDING)))
            return false;
        ItemStack carrier = null;
        var inv = owner.getInventory();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            var stack = inv.getItem(slot);
            var ref = NativeChannelService.displayReference(stack);
            if (ref == null || !ref.maid().equals(maid.getUUID()) || !ref.owner().equals(owner.getUUID())
                    || !ref.binding().equals(maid.getData(PortDataTypes.MAID_BINDING))
                    || NativeChannelService.selectedLive(server, owner.getUUID(), stack) != maid) continue;
            if (carrier != null) return false; // Same current ticket in two physical slots is ambiguous.
            carrier = stack;
        }
        if (carrier == null) return false;
        float previousHealth = maid.getHealth(), previousAbsorption = maid.getAbsorptionAmount();
        // NeoForge Pre runs before the vanilla absorption debit. The saved snapshot
        // must not get to spend those same hearts on the next manifestation.
        maid.setHealth(1f);
        maid.setAbsorptionAmount(0f);
        if (!PortContractLifecycleTrial.capture(level, maid, owner.getUUID(), owner.getScoreboardName(), carrier)) {
            if (!maid.isRemoved()) { maid.setHealth(previousHealth); maid.setAbsorptionAmount(previousAbsorption); }
            return false;
        }
        // Preserve the original one HP and block a premature re-deploy without applying oath backlash.
        long now = server.overworld().getGameTime();
        var deadlines = RESTING.computeIfAbsent(server, ignored -> new HashMap<>());
        deadlines.values().removeIf(time -> time <= now);
        deadlines.put(maid.getUUID(), now + REST_TICKS);
        event.setNewDamage(0f);
        return true;
    }

    /** Short-lived server-tick cooldown (same lifetime as the old Forge cooldown). */
    public static boolean resting(MinecraftServer server, UUID maid) {
        var deadlines = RESTING.get(server);
        if (deadlines == null) return false;
        Long expires = deadlines.get(maid);
        if (expires == null) return false;
        if (expires > server.overworld().getGameTime()) return true;
        deadlines.remove(maid);
        return false;
    }

    private NativeLethalRecall() {}
}
