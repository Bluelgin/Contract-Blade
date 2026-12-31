package com.maidweapon.port.companion;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskManager;
import com.maidweapon.port.config.MaidWeaponConfig;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.storage.ContractReference;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.storage.NativeContractStore;
import java.util.HashSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Gives stored contract maids a restrained way to ask for attention.
 *
 * <p>Time advances only while the real contract item is carried by its owner.
 * The first stage is a one-shot text/chime reminder. TLM voice is played only
 * after the maid has actually manifested and exists on the client.</p>
 */
@EventBusSubscriber(modid = "maid_weapon")
public final class MaidAttentionSystem {
    private static final int COUNTER_INTERVAL = 200;
    private static final int SAFE_AFTER_COMBAT_TICKS = 100;
    private static final double DANGER_RADIUS = 12.0;

    private record PendingVoice(UUID maidId, long playAt) {
    }

    private static final Map<UUID, Long> LAST_COMBAT = new HashMap<>();
    private static final Map<UUID, PendingVoice> PENDING_VOICES = new HashMap<>();

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !MaidWeaponConfig.SPEC.isLoaded()) return;
        if (player.tickCount % 20 == 0) playPendingVoice(player);
        if (player.tickCount % COUNTER_INTERVAL != 0 || !MaidWeaponConfig.ENABLE_ATTENTION_REMINDERS.get()) return;

        var store = NativeContractStore.get(player.serverLevel().getServer());
        var seen = new HashSet<UUID>();
        ContractReference due = null;
        boolean anotherContractAlreadySpoke = false;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack weapon = player.getInventory().getItem(slot);
            if (NativeChannelService.displayReference(weapon) == null || !NativeCarriers.formalWeapon(weapon)) continue;
            var ref = NativeChannelService.selected(player.getServer(), player.getUUID(), weapon);
            if (ref == null || !seen.add(ref.maid())) continue;
            var state = store.advanceAttention(ref, COUNTER_INTERVAL, MaidWeaponConfig.ATTENTION_DELAY_TICKS.get());
            if (state == NativeContractStore.Attention.NOTIFIED) anotherContractAlreadySpoke = true;
            if (state == NativeContractStore.Attention.DUE && due == null) due = ref;
        }
        if (anotherContractAlreadySpoke || due == null || !isSafeToNotify(player)) return;

        String name = store.readStoredDisplayName(due, player.registryAccess());
        player.displayClientMessage(Component.translatable("maid_weapon.message.attention." + player.getRandom().nextInt(3),
                name.isBlank() ? Component.translatable("entity.touhou_little_maid.maid") : Component.literal(name)), true);
        if (MaidWeaponConfig.ATTENTION_CHIME.get()) {
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.PLAYERS, 0.28f, 1.55f);
        }
        store.markAttentionNotified(due);
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof Player player) markCombat(player);
        if (event.getSource().getEntity() instanceof Player player) markCombat(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID playerId = event.getEntity().getUUID();
        LAST_COMBAT.remove(playerId);
        PENDING_VOICES.remove(playerId);
    }

    /**
     * Called only after a stored maid has successfully become a real entity.
     * Merely selecting or scrolling over a weapon never resets attention time.
     */
    static void onManifested(ServerPlayer owner, EntityMaid maid, boolean wantedAttention, boolean guard) {
        PENDING_VOICES.remove(owner.getUUID());
        if (!wantedAttention || guard || !MaidWeaponConfig.ENABLE_ATTENTION_REMINDERS.get()
                || !isSafeToNotify(owner)) return;
        owner.displayClientMessage(Component.translatable(
                "maid_weapon.message.attention_response." + owner.getRandom().nextInt(3), maid.getName()), true);
        if (MaidWeaponConfig.ATTENTION_VOICE_ON_MANIFEST.get()) {
            // Wait for the maid's spawn packet to reach the client. TLM's custom
            // voice packet resolves the sound pack through the live entity ID.
            PENDING_VOICES.put(owner.getUUID(),
                    new PendingVoice(maid.getUUID(), owner.level().getGameTime() + 10));
        }
    }

    private static void playPendingVoice(ServerPlayer owner) {
        PendingVoice pending = PENDING_VOICES.get(owner.getUUID());
        if (pending == null || owner.level().getGameTime() < pending.playAt()) return;
        PENDING_VOICES.remove(owner.getUUID());
        if (!MaidWeaponConfig.ATTENTION_VOICE_ON_MANIFEST.get()
                || !isSafeToNotify(owner)) return;

        if (MaidWeaponConfig.ENABLE_ATTENTION_REMINDERS.get()
                && owner.serverLevel().getEntity(pending.maidId()) instanceof EntityMaid maid
                && maid.isAlive() && owner.getUUID().equals(maid.getOwnerUUID())) {
            TaskManager.findTask(ResourceLocation.parse("touhou_little_maid:idle"))
                    .map(task -> task.getAmbientSound(maid))
                    .ifPresent(sound -> maid.playSound(sound, 0.65f, 1f));
        }
    }

    private static void markCombat(Player player) {
        if (!player.level().isClientSide) {
            LAST_COMBAT.put(player.getUUID(), player.level().getGameTime());
        }
    }

    private static boolean isSafeToNotify(Player player) {
        if (!player.isAlive() || player.isSpectator() || player.isSleeping()
                || player.isOnFire()
                || player.getHealth() <= player.getMaxHealth() * 0.35f) return false;
        if (player.getActiveEffects().stream()
                .anyMatch(effect -> effect.getEffect().value().getCategory()
                        == MobEffectCategory.HARMFUL)) return false;

        long lastCombat = LAST_COMBAT.getOrDefault(
                player.getUUID(), Long.MIN_VALUE / 2);
        if (player.level().getGameTime() - lastCombat < SAFE_AFTER_COMBAT_TICKS) {
            return false;
        }

        return player.level().getEntitiesOfClass(
                Mob.class, player.getBoundingBox().inflate(DANGER_RADIUS),
                mob -> mob.isAlive() && (mob instanceof Enemy
                        || mob.getTarget() == player))
                .isEmpty();
    }

    private MaidAttentionSystem() {
    }
}
