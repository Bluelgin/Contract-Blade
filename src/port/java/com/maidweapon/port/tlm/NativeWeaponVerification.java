package com.maidweapon.port.tlm;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.compat.NativeWeaponProviders;
import com.maidweapon.port.compat.NativeWeaponProviders.Kind;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.item.NativeCarriers;
import com.maidweapon.port.menu.NativeMaidInjectorMenu;
import com.maidweapon.port.projection.NativeProjection;
import com.maidweapon.port.storage.NativeChannelService;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Opt-in dedicated-server proof of real provider carrier intake and lifecycle. */
final class NativeWeaponVerification {
    private record Fixture(String id, Kind kind) {}
    private static final List<Fixture> FIXTURES = List.of(
        new Fixture("tacz:modern_kinetic_gun", Kind.TACZ),
        new Fixture("slashblade:slashblade", Kind.NONE),
        new Fixture("irons_spellbooks:blood_staff", Kind.IRONS),
        new Fixture("goety:dark_wand", Kind.GOETY),
        new Fixture("goety:blazing_focus", Kind.GOETY),
        new Fixture("touhou_little_maid_spell:rock_crystal", Kind.MAID_SPELL));

    static int run(CommandSourceStack command) {
        var level = command.getLevel();
        var player = FakePlayerFactory.get(level, new GameProfile(
                UUID.fromString("ceff2a2e-2a23-4557-8725-9cfc7e2039a9"), "WeaponProbe"));
        var pos = level.getSharedSpawnPos().above(24);
        level.getChunkAt(pos);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5, 0, 0);
        level.setBlockAndUpdate(pos, NativeContent.INJECTOR.get().defaultBlockState());
        var hand = player.getMainHandItem();
        try {
            for (var fixture : FIXTURES) {
                var id = ResourceLocation.parse(fixture.id());
                if (!ModList.get().isLoaded(id.getNamespace())) continue;
                var item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow();
                var stack = fixture.kind() == Kind.TACZ && com.maidweapon.port.compat.NativeTaczProjection.compatible()
                    ? NativeTaczVerification.rifle() : item.getDefaultInstance();
                if (fixture.id().startsWith("slashblade:")) NativeBladeProjectionVerification.prepare(stack);
                check(NativeWeaponProviders.classify(stack) == fixture.kind(), "wrong real provider: " + id);
                lifecycle(player, pos, stack);
                LogUtils.getLogger().info("NATIVE_OPTIONAL_WEAPON_PASS: {}", id);
            }
            var custom = new ItemStack(Items.STICK);
            custom.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                        ResourceLocation.parse("maid_weapon:fixture_attack"), 2, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND).build());
            check(!NativeCarriers.tableWeapon(new ItemStack(Items.STICK))
                && !NativeCarriers.tableWeapon(NativeProjection.copy(custom)), "plain item or projection accepted");
            lifecycle(player, pos, custom);
            LogUtils.getLogger().info("NATIVE_WEAPON_ATTRIBUTES_PASS");
            return 1;
        } catch (RuntimeException | LinkageError failure) {
            LogUtils.getLogger().error("NATIVE_OPTIONAL_WEAPON_FAIL", failure);
            return 0;
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, hand);
            level.removeBlock(pos, false);
        }
    }

    private static void lifecycle(net.minecraft.server.level.ServerPlayer player,
                                  net.minecraft.core.BlockPos pos, ItemStack source) {
        var level = player.serverLevel();
        var maid = new EntityMaid(level);
        maid.setOwnerUUID(player.getUUID());
        var id = maid.getUUID();
        maid.setPos(player.getX() + 1, player.getY(), player.getZ());
        check(level.addFreshEntity(maid), "native maid spawn");
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, source);
            var click = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, maid);
            NeoForge.EVENT_BUS.post(click);
            check(!click.isCanceled() && !maid.isRemoved(), "ordinary or optional weapon acquired direct capture");
            var slab = BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")).getDefaultInstance();
            player.setItemInHand(InteractionHand.MAIN_HAND, slab);
            player.getCooldowns().removeCooldown(slab.getItem());
            NeoForge.EVENT_BUS.post(new InteractMaidEvent(player, maid, slab));
            var filled = player.getMainHandItem();
            check(NativeSoulSlabService.filled(filled), "native soul slab");
            var menu = new NativeMaidInjectorMenu(72, player.getInventory(), pos);
            check(menu.getSlot(0).mayPlace(source), "slot rejects eligible provider");
            menu.getSlot(0).setByPlayer(source.copy()); menu.getSlot(1).setByPlayer(filled);
            check(menu.canInject() && menu.clickMenuButton(player, 0), "altar bind");
            var bound = menu.getSlot(2).getItem();
            var empty = menu.getSlot(3).getItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, bound);
            check(NativeCompanionService.manifestRequested(player, bound), "manifest via contract");
            var live = NativeChannelService.selectedLive(level.getServer(), player.getUUID(), bound);
            check(live != null && id.equals(live.getUUID()), "exact same maid");
            var kind = NativeWeaponProviders.classify(source);
            if (NativeWeaponProviders.isMagic(kind) && ModList.get().isLoaded("touhou_little_maid_spell"))
                verifyMagicHand(player, live, bound);
            if (com.maidweapon.port.fox.shrine.NativeSlashBladeSupport.isBlade(source))
                NativeBladeProjectionVerification.run(player, live, bound);
            if (kind == Kind.TACZ && com.maidweapon.port.compat.NativeTaczProjection.compatible())
                NativeTaczVerification.run(player, live, bound);
            check(NativeCompanionService.recallRequested(player, bound, live), "recall via contract");
            menu.getSlot(2).set(ItemStack.EMPTY); menu.getSlot(3).set(ItemStack.EMPTY);
            menu.getSlot(0).setByPlayer(bound); menu.getSlot(1).setByPlayer(empty);
            check(menu.isExtracting() && menu.clickMenuButton(player, 0), "return to native slab");
            check(ItemStack.isSameItemSameComponents(source, menu.getSlot(2).getItem())
                    && NativeSoulSlabService.filled(menu.getSlot(3).getItem()), "items or provider components changed");
        } finally {
            if (!maid.isRemoved()) maid.discard();
        }
    }

    private static void verifyMagicHand(net.minecraft.server.level.ServerPlayer owner, EntityMaid maid, ItemStack source) {
        var old = new ItemStack(Items.IRON_SWORD);
        var off = new ItemStack(Items.SHIELD);
        maid.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, old);
        maid.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, off);
        maid.getMaidBauble().setStackInSlot(0, NativeContent.TASSEL.get().getDefaultInstance());
        var task = maid.getTask();
        check(com.maidweapon.port.projection.NativeProjectionService.maintain(owner, maid, source)
                && maid.getMainHandItem().is(source.getItem()) && NativeProjection.isCopy(maid.getMainHandItem())
                && maid.getOffhandItem() == off && maid.getTask() == task, "magic projection or original task/offhand");
        check(com.maidweapon.port.compat.NativeSpellProjection.refresh(maid)
                && com.github.tartaricacid.touhoulittlemaid.entity.task.TaskManager.findTask(
                    ResourceLocation.parse("maidspell:spell_combat_far")).isPresent(), "real Maid Spell task and loadout manager");
        check(com.maidweapon.port.projection.NativeProjectionService.clear(maid)
                && ItemStack.isSameItemSameComponents(maid.getMainHandItem(), old)
                && maid.getOffhandItem() == off && maid.getTask() == task, "magic cleanup restored genuine gear");
        LogUtils.getLogger().info("NATIVE_MAGIC_LOADOUT_PASS: {}", BuiltInRegistries.ITEM.getKey(source.getItem()));
    }
    private static void check(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException("Native weapon verification: " + detail);
    }

    private NativeWeaponVerification() {}
}
