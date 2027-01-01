package com.maidweapon.port.fox.shrine;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;

/** Optional class-loading boundary. Native persistent blade component, never legacy ForgeCaps/NBT. */
public final class NativeSlashBladeSupport {
    public static boolean loaded(){return ModList.get().isLoaded("slashblade");}
    public static boolean isBlade(ItemStack stack){return loaded()&&Api.isBlade(stack);}
    public static boolean isWhite(ItemStack stack){return loaded()&&Api.isWhite(stack);}
    public static boolean isBlack(ItemStack stack){return loaded()&&Api.isBlack(stack);}
    public static boolean isStand(Entity entity){return loaded()&&Api.isStand(entity);}
    public static int kills(ItemStack stack){return loaded()?Api.kills(stack):0;}
    public static ItemStack newBlack(RegistryAccess registries){return loaded()?Api.newBlack(registries):ItemStack.EMPTY;}
    public static ItemStack newWhite(RegistryAccess registries){return loaded()?Api.newWhite(registries):ItemStack.EMPTY;}
    static void fixtureKills(ItemStack stack,int kills){if(!loaded())throw new IllegalStateException("SlashBlade missing");Api.fixtureKills(stack,kills);}
    public static final ResourceLocation PURIFYING_EDGE=ResourceLocation.parse("maid_weapon:purifying_edge");
    public static void registerOptional(net.neoforged.bus.api.IEventBus bus){if(loaded())Api.register(bus);}
    public static void ensurePurifyingEdge(ItemStack stack){if(com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled()&&loaded()&&NativeShrineOffering.isHomeCarrier(stack))Api.ensureEffect(stack);}
    public static boolean hasPurifyingEdge(ItemStack stack){return loaded()&&NativeShrineOffering.isHomeCarrier(stack)&&Api.hasEffect(stack);}
    public static double strength(ItemStack stack){return loaded()?Api.strength(stack):0;}

    private static final class Api {
        private static final ResourceLocation WHITE=ResourceLocation.parse("slashblade:fox_white");
        static boolean isBlade(ItemStack stack){
            return stack!=null&&!stack.isEmpty()&&stack.getItem() instanceof mods.flammpfeil.slashblade.item.ItemSlashBlade;
        }
        static boolean isWhite(ItemStack stack){
            return stack!=null&&!stack.isEmpty()&&stack.getItem() instanceof mods.flammpfeil.slashblade.item.ItemSlashBlade
                &&mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.getData(stack)
                    .filter(d->"item.slashblade.fox_white".equals(d.translationKey())).isPresent();
        }
        static boolean isBlack(ItemStack stack){
            return stack!=null&&!stack.isEmpty()&&stack.getItem() instanceof mods.flammpfeil.slashblade.item.ItemSlashBlade
                &&mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.getData(stack)
                    .filter(d->"item.slashblade.fox_black".equals(d.translationKey())).isPresent();
        }
        static boolean isStand(Entity entity){return entity instanceof mods.flammpfeil.slashblade.entity.BladeStandEntity;}
        static int kills(ItemStack stack){
            if(stack==null||stack.isEmpty()||!(stack.getItem() instanceof mods.flammpfeil.slashblade.item.ItemSlashBlade)
                ||com.maidweapon.port.projection.NativeProjection.isCopy(stack))return 0;
            return mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.getData(stack)
                .map(d->Math.max(0,d.killCount())).orElse(0);
        }
        static ItemStack newBlack(RegistryAccess registries){
            var registry=registries.registryOrThrow(mods.flammpfeil.slashblade.registry.slashblade.SlashBladeDefinition.REGISTRY_KEY);
            var definition=registry.get(ResourceLocation.parse("slashblade:fox_black"));
            if(definition==null)return ItemStack.EMPTY;
            var blade=definition.getBlade(registries);return isBlack(blade)?blade:ItemStack.EMPTY;
        }
        static ItemStack newWhite(RegistryAccess registries){
            var registry=registries.registryOrThrow(mods.flammpfeil.slashblade.registry.slashblade.SlashBladeDefinition.REGISTRY_KEY);
            var definition=registry.get(WHITE);
            if(definition==null)return ItemStack.EMPTY;
            var blade=definition.getBlade(registries);
            return isWhite(blade)?blade:ItemStack.EMPTY;
        }
        static void fixtureKills(ItemStack stack,int kills){
            mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.of(stack).orElseThrow().setKillCount(kills);
        }
        static void ensureEffect(ItemStack stack){
            var access=mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.of(stack).orElseThrow();
            if(!access.hasSpecialEffect(PURIFYING_EDGE))access.addSpecialEffect(PURIFYING_EDGE);
        }
        static boolean hasEffect(ItemStack stack){
            return mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.getData(stack)
                .map(d->d.specialEffects().contains(PURIFYING_EDGE)).orElse(false);
        }
        static double strength(ItemStack stack){
            if(stack==null||stack.isEmpty()||!(stack.getItem() instanceof mods.flammpfeil.slashblade.item.ItemSlashBlade)
                ||com.maidweapon.port.projection.NativeProjection.isCopy(stack))return 0;
            return mods.flammpfeil.slashblade.capability.slashblade.BladeStateAccess.getData(stack)
                .map(d->d.broken()||d.sealed()?0d:NativePurifyingEdge.strength(d.baseAttackModifier(),d.refine(),d.killCount())).orElse(0d);
        }
        static void register(net.neoforged.bus.api.IEventBus bus){
            bus.addListener(Api::registerEffect);
            com.maidweapon.port.fox.challenge.BlackFoxBossCompat.register(bus);
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,NativePurifyingEdge::incoming);
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,NativePurifyingEdge::beforeHealth);
            NeoForge.EVENT_BUS.addListener(NativePurifyingEdge::stop);
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,Api::attack);
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,Api::scopedUpdate);
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.fox.challenge.NativeBlackCombatScope::joined);
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,com.maidweapon.port.fox.challenge.NativeBlackCombatScope::incoming);
            NeoForge.EVENT_BUS.addListener(com.maidweapon.port.fox.challenge.NativeBlackCombatScope::stopped);
        }
        static void scopedUpdate(mods.flammpfeil.slashblade.event.SlashBladeEvent.UpdateEvent event){
            if(com.maidweapon.port.fox.challenge.NativeBlackCombatScope.actor(event.getEntity()))event.setCanceled(true);
        }
        static void registerEffect(net.neoforged.neoforge.registries.RegisterEvent event){
            var key=mods.flammpfeil.slashblade.registry.specialeffects.SpecialEffect.REGISTRY_KEY;
            if(event.getRegistryKey().equals(key))event.register(key, PURIFYING_EDGE,()->new mods.flammpfeil.slashblade.registry.specialeffects.SpecialEffect(0,false,false));
        }
        static void attack(mods.flammpfeil.slashblade.event.SlashBladeEvent.BladeStandAttackEvent event){
            if(NativeShrineOffering.isProtected(event.getBladeStand())||com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow.protectedStand(event.getBladeStand()))event.setCanceled(true);
        }
    }
    private NativeSlashBladeSupport(){}
}
