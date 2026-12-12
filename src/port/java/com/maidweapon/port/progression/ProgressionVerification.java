package com.maidweapon.port.progression;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Called only from the isolated gameplay verification world. */
public final class ProgressionVerification {
    private ProgressionVerification() {}

    public static void verify(ServerPlayer player, ItemStack weapon) {
        var server=player.server;
        for (String id:java.util.List.of("root","capture_maid","level_5","level_10","max_favorability","tutorial_altar_crafted")) {
            if (server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("maid_weapon",id))==null)
                throw new IllegalStateException("Missing advancement "+id);
        }
        var previous=player.getMainHandItem();
        // NeoForge refuses FakePlayer advancement awards.
        var subject=new ServerPlayer(server,player.serverLevel(),player.getGameProfile(),
                net.minecraft.server.level.ClientInformation.createDefault());
        subject.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,weapon);
        ContractMilestones.evaluate(subject);
        var capture=server.getAdvancements().get(ResourceLocation.parse("maid_weapon:capture_maid"));
        if (!subject.getAdvancements().getOrStartProgress(capture).isDone())
            throw new IllegalStateException("Missing contract advancement");

        var book=ContractHandbookService.createBook();
        boolean patchouli=net.neoforged.fml.ModList.get().isLoaded("patchouli");
        if (patchouli!=ContractHandbookService.isHandbook(book)
                || patchouli!=server.getRecipeManager().byKey(ResourceLocation.parse("maid_weapon:contract_fragments")).isPresent())
            throw new IllegalStateException("Invalid optional Patchouli integration");
        if (patchouli) {
            for(int i=0;i<36;i++) player.getInventory().setItem(i,new ItemStack(Items.STONE,64));
            ContractHandbookService.earned(player);
            player.getInventory().clearContent();
            ContractHandbookService.earned(player);
            ContractHandbookService.earned(player);
            if (player.getInventory().items.stream().filter(ContractHandbookService::isHandbook).count()!=1)
                throw new IllegalStateException("Handbook missing or duplicated");
            player.getInventory().clearContent();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,previous);
        }
        com.mojang.logging.LogUtils.getLogger().info("NATIVE_MILESTONES_PASS: progression loaded, authorized capture, patchouli={}",patchouli);
    }
}
