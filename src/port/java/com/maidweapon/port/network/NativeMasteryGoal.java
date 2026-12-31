package com.maidweapon.port.network;

import com.maidweapon.port.config.NativeRules;
import com.maidweapon.port.domain.mastery.MasteryProgress;
import io.netty.buffer.ByteBuf;
import java.util.Collection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

/** One owner-only next-level description for /maidweapon mastery and the bound-weapon tooltip. */
public record NativeMasteryGoal(int tier, int requiredKills, int progress, String entityTargets) {
    static final NativeMasteryGoal DEFAULT = new NativeMasteryGoal(-1,0,0,"");
    static final int MAX_TARGET_TEXT = 192;
    private static final String PREFIX = "maid_weapon.native.tip.contract.upgrade.";

    public NativeMasteryGoal {
        if (tier < -1 || tier > 5 || requiredKills < 0 || requiredKills > 1_000_000 ||
            progress < 0 || progress > 1_000_000 || entityTargets == null || entityTargets.length() > MAX_TARGET_TEXT ||
            (requiredKills == 0 && (tier != -1 || progress != 0 || !entityTargets.isEmpty())) ||
            (tier >= 0 && !entityTargets.isEmpty()))
            throw new IllegalArgumentException("Invalid mastery goal");
    }

    public static NativeMasteryGoal forPlayer(MasteryProgress mastery) {
        return mastery == null || mastery.level() >= MasteryProgress.MAX_LEVEL ? DEFAULT :
                of(mastery,NativeRules.masteryRule(mastery.level()+1));
    }

    static NativeMasteryGoal of(MasteryProgress mastery, MasteryProgress.Rule rule) {
        if (rule == null || mastery.level() >= MasteryProgress.MAX_LEVEL) return DEFAULT;
        return new NativeMasteryGoal(rule.entityMode() ? -1 : rule.tier(),rule.kills(),
                mastery.progress().get(mastery.level()+1),rule.entityMode() ? targets(rule.entities()) : "");
    }

    /** Arbitrary server configurations must not make inventory hovers carry unbounded lists. */
    private static String targets(Collection<String> ids) {
        var sorted = ids.stream().sorted().limit(13).toList();
        var text = new StringBuilder();
        for (int i = 0; i < sorted.size(); i++) {
            var id = sorted.get(i);
            if (i == 12 || text.length() + (i == 0 ? 0 : 3) + (long)id.length() > MAX_TARGET_TEXT-2) {
                if (text.isEmpty()) text.append(id,0,Math.min(id.length(), MAX_TARGET_TEXT-2));
                return text.append(" …").toString();
            }
            if (i > 0) text.append(" / ");
            text.append(id);
        }
        return text.toString();
    }

    public Component description(int level) {
        if (level >= MasteryProgress.MAX_LEVEL) return Component.translatable("maid_weapon.tooltip.upgrade.max");
        if (requiredKills > 0) {
            if (tier < 0 && entityTargets.isEmpty()) return Component.translatable(PREFIX+"empty");
            Component target = tier < 0 ? Component.literal(entityTargets)
                    : tier == 0 ? Component.translatable(PREFIX+"any")
                    : Component.translatable(PREFIX+"at_least",Component.translatable("maid_weapon.tooltip.tier."+tier));
            return Component.translatable(PREFIX+"configured",target,progress,requiredKills);
        }
        return switch (level) {
            case 5 -> Component.translatable(PREFIX+"dragon");
            case 6 -> Component.translatable(PREFIX+"wither");
            case 7 -> Component.translatable(PREFIX+"each_three");
            case 8 -> Component.translatable(PREFIX+"combined",5);
            case 9 -> Component.translatable(PREFIX+"combined",10);
            default -> Component.translatable(PREFIX+"tier",level);
        };
    }

    static void write(ByteBuf buffer, NativeMasteryGoal goal) {
        var b = new FriendlyByteBuf(buffer);
        b.writeVarInt(goal.requiredKills);
        if (goal.requiredKills == 0) return;
        b.writeByte(goal.tier).writeVarInt(goal.progress);
        if (goal.tier < 0) b.writeUtf(goal.entityTargets,MAX_TARGET_TEXT);
    }

    static NativeMasteryGoal read(ByteBuf buffer) {
        var b = new FriendlyByteBuf(buffer);
        int kills = b.readVarInt();
        if (kills == 0) return DEFAULT;
        int tier = b.readByte(), progress = b.readVarInt();
        return new NativeMasteryGoal(tier,kills,progress,tier < 0 ? b.readUtf(MAX_TARGET_TEXT) : "");
    }
}
