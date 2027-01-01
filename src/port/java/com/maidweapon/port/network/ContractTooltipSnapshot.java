package com.maidweapon.port.network;

import com.maidweapon.port.ability.progression.BlackFoxSwordCoreGrowth;
import com.maidweapon.port.ability.progression.ContractAbilityDefinition;
import com.maidweapon.port.ability.progression.ContractAbilityProgressionService;
import com.maidweapon.port.ability.progression.ContractAbilityRegistry;
import com.maidweapon.port.ability.progression.WhiteFoxBlessingGrowth;
import com.maidweapon.port.fox.challenge.NativeBlackFoxEscrow;
import com.maidweapon.port.fox.shrine.NativeShrineOffering;
import com.maidweapon.port.init.PortDataTypes;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Read-only projection of one verified carrier's growth route. Never grants abilities or writes a lease. */
public record ContractTooltipSnapshot(Kind kind, boolean active, CompoundTag route) {
    public enum Kind { ORDINARY, WHITE, BLACK, TRANSFERRED_WHITE }
    static final ContractTooltipSnapshot NONE = new ContractTooltipSnapshot(Kind.ORDINARY, false, new CompoundTag());
    private static final ResourceLocation BLACK_ORIGIN = ResourceLocation.parse("maid_weapon:black_fox");

    public ContractTooltipSnapshot {
        java.util.Objects.requireNonNull(kind);
        route = route.copy();
        if ((kind == Kind.ORDINARY || kind == Kind.TRANSFERRED_WHITE) && !route.isEmpty()
                || active && !route.getBoolean("known"))
            throw new IllegalArgumentException("Invalid contract growth display");
    }

    @Override public CompoundTag route() { return route.copy(); }

    /** Only called after the exact selected ticket and ledger origin have passed the hover request checks. */
    static ContractTooltipSnapshot describe(ServerPlayer owner, ItemStack stack, int level, boolean available) {
        var channels = stack.get(PortDataTypes.CONTRACT_CHANNELS.get());
        if (channels == null || channels.selectedIntrinsic().isEmpty()) return NONE;
        var origin = channels.selectedIntrinsic().get();
        Kind kind;
        if (NativeShrineOffering.WHITE_ID.equals(origin)) {
            if (!NativeShrineOffering.originalHome(owner, stack))
                return new ContractTooltipSnapshot(Kind.TRANSFERRED_WHITE, false, new CompoundTag());
            kind = Kind.WHITE;
        } else if (BLACK_ORIGIN.equals(origin) && NativeBlackFoxEscrow.isHomeCarrier(stack)) {
            kind = Kind.BLACK;
        } else return NONE; // External maids and unimplemented/add-on routes never inherit fox abilities.
        // Keep the legacy spirit identity and recovery UI, but do not advertise disabled growth.
        if (!com.maidweapon.port.fox.FoxSlashBladeAdmission.enabled())
            return new ContractTooltipSnapshot(kind, false, new CompoundTag());
        var id = kind == Kind.WHITE ? WhiteFoxBlessingGrowth.ID : BlackFoxSwordCoreGrowth.ABILITY;
        var definition = ContractAbilityRegistry.definition(id);
        var projection = project(definition, level);
        boolean held = owner.getMainHandItem() == stack || (kind == Kind.WHITE && owner.getOffhandItem() == stack);
        boolean active = false;
        // For a live lease, the caller has ALREADY found the actual maid without acknowledging any transfer.
        if (held && available && projection.getBoolean("known")) {
            var result = ContractAbilityProgressionService.query(owner, stack, id);
            active = kind == Kind.WHITE ? result.status() == ContractAbilityProgressionService.Status.READY
                    : BlackFoxSwordCoreGrowth.ready(result) != null;
        }
        return new ContractTooltipSnapshot(kind, active, projection);
    }

    static CompoundTag project(ContractAbilityDefinition definition, int level) {
        var route = new CompoundTag();
        if (definition == null || level < 1 || level > 10) return route;
        route.putBoolean("known", true);
        var resolved = definition.resolve(level);
        resolved.features().forEach(id -> route.putBoolean(id.getPath(), true));
        var numbers = new CompoundTag();
        resolved.parameters().forEach((id, value) -> numbers.putDouble(id.getPath(), value));
        route.put("values", numbers);
        for (var milestone : definition.milestones()) {
            if (milestone.level() <= level) continue;
            var upcoming = new ListTag();
            milestone.features().stream().filter(id -> !resolved.has(id)).sorted()
                    .forEach(id -> upcoming.add(StringTag.valueOf(id.getPath())));
            if (upcoming.isEmpty()) continue; // A numerical tuning milestone need not unlock another action.
            route.putInt("next_level", milestone.level());
            route.put("next_features", upcoming);
            break;
        }
        return route;
    }

    public static boolean unlocked(CompoundTag route, String feature) {
        return route.getBoolean("known") && route.getBoolean(feature);
    }
    public static double value(CompoundTag route, String name) { return value(route, name, 0); }
    public static double value(CompoundTag route, String name, double fallback) {
        var numbers = route.getCompound("values");
        return numbers.contains(name) ? numbers.getDouble(name) : fallback;
    }

    static void write(ByteBuf buffer, ContractTooltipSnapshot snapshot) {
        buffer.writeByte(snapshot.kind().ordinal());
        if (snapshot.kind() == Kind.WHITE || snapshot.kind() == Kind.BLACK) {
            buffer.writeBoolean(snapshot.active());
            FriendlyByteBuf.writeNbt(buffer, snapshot.route);
        }
    }

    static ContractTooltipSnapshot read(ByteBuf buffer) {
        int kind = buffer.readUnsignedByte();
        if (kind >= Kind.values().length) throw new IllegalArgumentException("Unknown contract route");
        var origin = Kind.values()[kind];
        if (origin == Kind.ORDINARY) return NONE;
        if (origin == Kind.TRANSFERRED_WHITE) return new ContractTooltipSnapshot(origin, false, new CompoundTag());
        boolean active = buffer.readBoolean();
        var data = FriendlyByteBuf.readNbt(buffer, new NbtAccounter(16_384, 6));
        if (!(data instanceof CompoundTag route)) throw new IllegalArgumentException("Missing contract route data");
        return new ContractTooltipSnapshot(origin, active, route);
    }
}
