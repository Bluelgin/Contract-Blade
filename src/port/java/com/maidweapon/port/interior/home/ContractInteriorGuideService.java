package com.maidweapon.port.interior.home;

import com.maidweapon.port.interior.ContractInteriorSavedData;
import java.util.ArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

public final class ContractInteriorGuideService {
    private ContractInteriorGuideService() {}
    public static void give(ServerPlayer player, ContractInteriorSavedData saved, ContractInteriorSavedData.Plot plot) {
        if (!plot.hasTerrainTheme() || plot.generatedStage()==0 || plot.home().guideReceived
                || !plot.owner().equals(player.getUUID())) return;
        var pages = new ArrayList<Filterable<Component>>();
        for (int i=1; i<=7; i++) pages.add(Filterable.passThrough(Component.translatable("maid_weapon.home.guide.page."+i)));
        var letter = new ItemStack(Items.WRITTEN_BOOK);
        letter.set(DataComponents.WRITTEN_BOOK_CONTENT,new WrittenBookContent(
                Filterable.passThrough(Component.translatable("maid_weapon.home.letter.title").getString()),
                Component.translatable("maid_weapon.home.letter.author").getString(),0,pages,true));
        if (player.getInventory().add(letter)) {
            plot.home().guideReceived=true;
            saved.setDirty();
        }
    }
}
