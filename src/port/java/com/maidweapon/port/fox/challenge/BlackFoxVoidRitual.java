package com.maidweapon.port.fox.challenge;

import static com.maidweapon.port.fox.challenge.BlackFoxRitualTiming.*;
import static com.maidweapon.port.network.BlackFoxRitualNetwork.*;

import com.maidweapon.port.companion.NativeCompanionService;
import com.maidweapon.port.fox.shrine.NativeSlashBladeSupport;
import com.maidweapon.port.storage.NativeChannelService;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

/** Shrine offer → invite → proximity → fully-masked admission. All real transfers run on the server thread. */
final class BlackFoxVoidRitual {
    static final String OFFERER = "MaidWeaponBlackFoxOfferer";
    private static final int MAX_PARTY = 4, MAX_LOBBIES = 32, ARM_LIFE = 1200;
    private static final DustParticleOptions EMBER = new DustParticleOptions(new Vector3f(.58f, .08f, .19f), .62f);
    private static final Map<MinecraftServer, State> STATES = new WeakHashMap<>();

    private static final class State {
        final Map<UUID, Lobby> lobbies = new LinkedHashMap<>();
        final Map<UUID, UUID> activeGuests = new HashMap<>();
        final Map<UUID, BlackFoxReturnPoint> guestRoutes = new HashMap<>();
        final Set<UUID> checkedRoutes = new LinkedHashSet<>();
    }

    private static final class Lobby {
        final UUID owner, stand;
        final BlockPos anchor;
        final BlackFoxWorldRift rift;
        final ResourceKey<Level> dimension;
        final long expires;
        final Set<UUID> invited = new LinkedHashSet<>(), party = new LinkedHashSet<>();
        final Map<UUID, Integer> previews = new HashMap<>();
        final Map<UUID, Vec3> previous = new HashMap<>();
        final Map<UUID, Long> ceremony = new HashMap<>();
        final Set<UUID> crossed = new LinkedHashSet<>();
        long starts = -1;
        Lobby(ServerPlayer owner, ItemFrame stand, BlackFoxWorldRift rift, long now) {
            this.owner = owner.getUUID(); this.stand = stand.getUUID(); this.anchor = stand.getPos().immutable();
            this.dimension = stand.level().dimension(); this.expires = now + ARM_LIFE;
            this.rift=rift; party.add(this.owner);
        }
    }

    private static State state(MinecraftServer server) { return STATES.computeIfAbsent(server, ignored -> new State()); }
    private static boolean enabled() { return BlackFoxChallengeLifecycle.admissionEnabled(); }
    private static void tell(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("maid_weapon.fox.ritual." + key), true);
    }
    private static boolean survival(ServerPlayer p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && !p.isPassenger()
                && !p.isSleeping() && !p.level().dimension().equals(BlackFoxReturnPoint.ARENA);
    }
    static boolean offeredBy(ItemFrame stand, UUID owner) {
        return stand.getPersistentData().hasUUID(OFFERER) && owner.equals(stand.getPersistentData().getUUID(OFFERER));
    }
    static boolean protectsOffering(ItemFrame stand) {
        return stand.getPersistentData().hasUUID(OFFERER) && NativeBlackFoxEscrow.plainBlack(stand.getItem());
    }

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGH, BlackFoxVoidRitual::interact);
        bus.addListener(BlackFoxVoidRitual::tick);
        bus.addListener(BlackFoxVoidRitual::guestTick);
        bus.addListener(BlackFoxVoidRitual::logout);
        bus.addListener(BlackFoxVoidRitual::commands);
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> STATES.remove(event.getServer()));
    }

    private static void interact(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getEntity() instanceof ServerPlayer player) || !(e.getTarget() instanceof ItemFrame stand)
                || !NativeSlashBladeSupport.isStand(stand) || !survival(player)
                || player.distanceToSqr(stand) > 36) return;
        var server = player.getServer();
        var escrow = NativeBlackFoxEscrow.get(server);
        if (escrow.locked(stand) || NativeBlackFoxEscrow.isHomeCarrier(stand.getItem())) return;
        var hand = e.getItemStack();
        var s = state(server);
        var lobby = s.lobbies.get(stand.getUUID());
        if (protectsOffering(stand)) {
            deny(e);
            if (e.getHand() != InteractionHand.MAIN_HAND) return;
            if (offeredBy(stand, player.getUUID())) {
                if (player.isShiftKeyDown() && hand.isEmpty()) {
                    if (lobby != null) remove(server, s, lobby, true);
                    var offered = stand.getItem();
                    if (player.getInventory().getFreeSlot() < 0) { tell(player, "inventory"); return; }
                    // Same vanilla inventory/stand move as the ordinary display; no second reward or snapshot.
                    stand.setItem(ItemStack.EMPTY);
                    stand.getPersistentData().remove(OFFERER);
                    player.setItemInHand(InteractionHand.MAIN_HAND, offered);
                    tell(player, "withdrawn");
                } else if (enabled() && hand.is(Items.GHAST_TEAR) && lobby == null
                        && s.lobbies.size() < MAX_LOBBIES && seated(s, player.getUUID()) == null
                        && escrow.canBeginRitual(player, stand)) {
                    var rift=BlackFoxWorldRift.locate(player,stand);
                    if (rift==null) { tell(player,"blocked"); return; }
                    lobby = new Lobby(player, stand, rift, server.overworld().getGameTime());
                    s.lobbies.put(stand.getUUID(), lobby);
                    sound(player.serverLevel(), stand.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, .5f, .62f);
                    tell(player, "armed");
                } else if (hand.is(Items.GHAST_TEAR) && lobby == null) tell(player, "blocked");
            } else if (lobby != null && lobby.starts < 0 && lobby.invited.contains(player.getUUID())
                    && seated(s, player.getUUID()) == null && lobby.party.size() < MAX_PARTY) {
                lobby.party.add(player.getUUID());
                tell(player, "joined");
                var host = server.getPlayerList().getPlayer(lobby.owner);
                if (host != null) tell(host, "guest_joined");
            } else tell(player, "private_offering");
            return;
        }
        if (!enabled() || e.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()
                || !stand.getItem().isEmpty() || !NativeBlackFoxEscrow.plainBlack(hand)
                || !NativeShrineRitualSites.nearby(player.serverLevel(), stand.getPos()).contains(stand.getPos())
                || !NativeBlackFoxEscrow.supportsClaim(player)) return;
        deny(e);
        stand.setItem(hand.split(1));
        stand.getPersistentData().putUUID(OFFERER, player.getUUID());
        tell(player, "offered");
    }

    private static void deny(PlayerInteractEvent.EntityInteract event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static Lobby seated(State s, UUID player) {
        for (Lobby l : s.lobbies.values()) if (l.party.contains(player)) return l;
        return null;
    }

    private static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("foxchallenge")
            .then(Commands.literal("invite").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                var guest = EntityArgument.getPlayer(ctx, "player");
                var l = seated(state(player.getServer()), player.getUUID());
                if (l == null || !l.owner.equals(player.getUUID()) || l.starts >= 0 || guest == player
                        || l.invited.size() >= MAX_PARTY - 1 || !survival(guest)
                        || guest.level() != player.level() || guest.distanceToSqr(player) > 144) {
                    tell(player, "invite_failed"); return 0;
                }
                l.invited.add(guest.getUUID());
                guest.sendSystemMessage(Component.translatable("maid_weapon.fox.ritual.invited", player.getDisplayName()));
                tell(player, "invited_ok");
                return 1;
            })))
            .then(Commands.literal("unready").executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                var server = player.getServer(); var s = state(server);
                var l = seated(s, player.getUUID());
                if (l == null) {
                    boolean declined = false;
                    for (var open : s.lobbies.values()) declined |= open.invited.remove(player.getUUID());
                    if (declined) tell(player,"declined");
                    return declined ? 1 : 0;
                }
                if (l.owner.equals(player.getUUID()) || l.starts >= 0) remove(server, s, l, true);
                else {
                    l.party.remove(player.getUUID()); l.invited.remove(player.getUUID());
                    l.previews.remove(player.getUUID()); l.previous.remove(player.getUUID()); l.crossed.remove(player.getUUID()); l.ceremony.remove(player.getUUID()); send(player, CLEAR, 0);
                }
                tell(player, "canceled"); return 1;
            })));
    }

    private static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        var s = STATES.get(server); if (s == null || s.lobbies.isEmpty()) return;
        long now = server.overworld().getGameTime();
        for (var l : List.copyOf(s.lobbies.values())) advance(server, s, l, now);
    }

    private static void advance(MinecraftServer server, State s, Lobby l, long now) {
        var level = server.getLevel(l.dimension);
        var owner = server.getPlayerList().getPlayer(l.owner);
        if (!enabled() || now >= l.expires || owner == null || !survival(owner) || level == null
                || owner.level() != level || !(level.getEntity(l.stand) instanceof ItemFrame stand)
                || !stand.getPos().equals(l.anchor) || !protectsOffering(stand) || !offeredBy(stand, l.owner)) {
            remove(server, s, l, true); return;
        }
        if (now % 8 == 0) level.sendParticles(EMBER, stand.getX(), stand.getY() + .25, stand.getZ(), 2, .1, .06, .1, .008);
        boolean ready = findTear(owner) != null && l.party.containsAll(l.invited);
        for (var id : l.party) {
            var p = server.getPlayerList().getPlayer(id);
            double distance = p != null && p.level() == level && survival(p) ? p.distanceToSqr(stand) : Double.POSITIVE_INFINITY;
            int edge = inside(distance, OUTER) ? coverage(Math.sqrt(distance)) : 0;
            Long started = l.ceremony.get(id);
            boolean begins = false;
            if (!inside(distance, OUTER)) {
                l.previous.remove(id);
                l.crossed.remove(id);
                l.ceremony.remove(id);
                started = null;
            } else if (started==null && edge>=START_COVERAGE) {
                l.ceremony.put(id, now);
                started = now;
                begins = true;
            }
            int age = ritualAge(now,started);
            boolean stabilizes=started!=null && now-started==STABLE_TICKS;
            if (p!=null && inside(distance,OUTER)) {
                if (stabilizes) tell(p,"stable");
                var before = l.previous.put(id,p.position());
                boolean forward = before!=null && l.rift.crossed(before,p.position());
                if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT && forward) BlackFoxVoidVerification.recordCrossing(p,age,admitsCrossing(age,true));
                if (admitsCrossing(age,forward)) {
                    if (l.crossed.add(id)) tell(p,"crossed");
                } else if (forward) tell(p,"too_early");
                if (!l.rift.staysBeyond(p.position())) l.crossed.remove(id);
            }
            if (!l.crossed.contains(id) || p == null
                    || !BlackFoxChallengeTravel.safe(p, level, p.getX(), p.getY(), p.getZ())) ready = false;
            if (p != null && l.starts < 0 && (begins || stabilizes || now % 3 == 0)) {
                var prev=l.previews.put(id,edge);
                if (edge > 0) preview(p,edge,l.rift,age);
                else if (prev != null && prev > 0) send(p,CLEAR,0);
            }
        }
        if (l.starts < 0 && ready) {
            l.starts = now;
            for (var id : l.party) {
                var p = server.getPlayerList().getPlayer(id);
                if (p != null) {
                    send(p, SWALLOW, 0);
                    p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, .55f, .7f);
                }
            }
        } else if (l.starts >= 0) {
            if (!ready) {
                l.starts=-1;
                for (var id:l.party) {
                    var p=server.getPlayerList().getPlayer(id);
                    if (p!=null) {
                        int edge=p.level()==level&&survival(p)?coverage(Math.sqrt(p.distanceToSqr(stand))):0;
                        if (edge>0) preview(p,edge,l.rift,ritualAge(now,l.ceremony.get(id)));
                        else send(p,CLEAR,0);
                    }
                }
                tell(owner, "canceled");
            }
            else if (now - l.starts == CUT) for (var id : l.party) {
                var p = server.getPlayerList().getPlayer(id);
                if (p != null) p.playNotifySound(SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, .75f, .57f);
            } else if (now - l.starts >= TRANSFER) {
                try {
                    if (!admit(server, s, l, owner, stand)) {
                        tell(owner, "blocked"); remove(server, s, l, true);
                    } else remove(server, s, l, false);
                } catch (IOException | RuntimeException problem) {
                    com.mojang.logging.LogUtils.getLogger().error("Black Fox ritual interrupted", problem);
                    if (owner.level().dimension().equals(BlackFoxReturnPoint.ARENA)) BlackFoxChallengeLifecycle.leave(owner);
                    tell(owner, "blocked"); remove(server, s, l, true);
                }
            }
        }
    }

    private static ItemStack findTear(ServerPlayer player) {
        if (player.getMainHandItem().is(Items.GHAST_TEAR)) return player.getMainHandItem();
        if (player.getOffhandItem().is(Items.GHAST_TEAR)) return player.getOffhandItem();
        for (int i = 0; i < 36; i++) {
            var stack = player.getInventory().getItem(i); if (stack.is(Items.GHAST_TEAR)) return stack;
        }
        return null;
    }

    private static boolean admit(MinecraftServer server, State s, Lobby l, ServerPlayer owner, ItemFrame stand)
            throws IOException {
        var escrow = NativeBlackFoxEscrow.get(server);
        var arena = server.getLevel(BlackFoxReturnPoint.ARENA);
        var tear = findTear(owner);
        if (arena == null || tear == null || !escrow.canBeginRitual(owner, stand)) return false;
        var origin = FoxChallengeArena.origin(FoxChallengeSavedData.get(server).durableCell(server, l.owner));
        var entry = FoxChallengeArena.entry(origin);
        FoxChallengeArena.build(arena, origin);
        var home = point(owner, origin);
        var guests = new LinkedHashMap<ServerPlayer, BlackFoxReturnPoint>();
        var arrivals = new LinkedHashMap<ServerPlayer, Vec3>();
        int i = 0;
        for (var id : l.party) {
            var player = server.getPlayerList().getPlayer(id);
            if (player == null || !survival(player)) return false;
            double x = entry.getX() + .5 + switch (i++) { case 1 -> -1.2; case 2 -> 1.2; case 3 -> 2.4; default -> 0; };
            var at = new Vec3(x, entry.getY(), entry.getZ() + .5);
            if (!BlackFoxChallengeTravel.safe(player, arena, at.x, at.y, at.z)) return false;
            arrivals.put(player, at);
            if (player != owner) guests.put(player, point(player, origin));
        }
        // Write only return coordinates before any travel. A guest can never recover the host's sword from this record.
        for (var guest : guests.entrySet()) BlackFoxGuestRoute.prepare(guest.getKey(), guest.getValue());
        if (!escrow.beginRitual(owner, stand, home)) return false;
        try {
            for (var arrival : arrivals.entrySet()) {
                var p = arrival.getKey(); var at = arrival.getValue();
                if (p != owner) {
                    s.guestRoutes.put(p.getUUID(), guests.get(p)); s.checkedRoutes.add(p.getUUID());
                    s.activeGuests.put(p.getUUID(), l.owner);
                }
                BlackFoxChallengeTravel.move(p, arena, at.x, at.y, at.z, 0, 0);
                if (p.serverLevel() != arena || !home.contains(p)) return false;
            }
            var boss = BlackFoxBossCompat.spawnTrial(owner, origin);
            if (boss == null) return false;
            BlackFoxEncounters.addGuests(boss, guests.keySet());
            if (com.maidweapon.port.NativeBuildProfile.DEVELOPMENT) BlackFoxVoidVerification.recordParty(owner,guests.keySet().size());
            tear.shrink(1);
            for (var p : arrivals.keySet()) send(p, ARRIVE, 0);
            return true;
        } finally {
            if (BlackFoxEncounters.get(owner) == null) {
                if (owner.serverLevel() == arena) BlackFoxChallengeLifecycle.leave(owner);
                else escrow.settle(server, l.owner);
                for (var guest : guests.keySet()) {
                    if (guest.serverLevel() == arena) leaveGuest(guest);
                    else s.activeGuests.remove(guest.getUUID());
                }
            }
        }
    }

    private static BlackFoxReturnPoint point(ServerPlayer p, BlockPos origin) {
        return new BlackFoxReturnPoint(p.level().dimension(), p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), origin);
    }

    private static void remove(MinecraftServer server, State s, Lobby l, boolean clear) {
        if (!s.lobbies.remove(l.stand, l)) return;
        if (clear) for (var id : l.party) {
            var p = server.getPlayerList().getPlayer(id);
            if (p != null) send(p, CLEAR, 0);
        }
    }

    private static void sound(ServerLevel level, BlockPos at, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at, sound, SoundSource.BLOCKS, volume, pitch);
    }

    private static BlackFoxReturnPoint guestRoute(ServerPlayer guest) {
        var s = state(guest.getServer()); var id = guest.getUUID();
        if (s.checkedRoutes.add(id)) {
            var found = BlackFoxGuestRoute.load(guest);
            if (found != null) s.guestRoutes.put(id, found);
        }
        return s.guestRoutes.get(id);
    }

    static boolean isGuest(ServerPlayer guest) {
        if (!guest.level().dimension().equals(BlackFoxReturnPoint.ARENA)) return false;
        var route = guestRoute(guest); var ownerRoute = NativeBlackFoxEscrow.get(guest.getServer()).returnPoint(guest.getUUID());
        return route != null && route.contains(guest) && (ownerRoute == null || !ownerRoute.contains(guest));
    }

    static boolean inLiveParty(ServerPlayer guest) {
        var s = state(guest.getServer());
        var host = s.activeGuests.get(guest.getUUID());
        if (host == null) return false;
        var leader = guest.getServer().getPlayerList().getPlayer(host);
        var encounter = leader == null ? null : BlackFoxEncounters.get(leader);
        // Combat permission also tests the current entity and coordinates. Those can be temporarily
        // unready during dimension loading and must not eject a legitimately admitted guest.
        var route = guestRoute(guest);
        return encounter != null && route != null && route.arena().equals(encounter.arenaOrigin())
                && BlackFoxEncounters.members(encounter).contains(guest);
    }

    static boolean leaveGuest(ServerPlayer guest) {
        if (!guest.isAlive() || !isGuest(guest)) return false;
        var route = guestRoute(guest);
        for (int slot = 0; slot < guest.getInventory().getContainerSize(); slot++) {
            var stack = guest.getInventory().getItem(slot);
            var maid = NativeChannelService.selectedLive(guest.getServer(), guest.getUUID(), stack);
            if (maid != null && maid.level() == guest.level()
                    && !NativeCompanionService.recallRequested(guest, stack, maid)) return false;
        }
        if (!BlackFoxChallengeTravel.returnRoute(guest, route)) return false;
        state(guest.getServer()).activeGuests.remove(guest.getUUID());
        BlackFoxEncounters.removeGuest(guest);
        return true;
    }

    private static void guestTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer guest) || guest.tickCount % 20 != 0
                || !isGuest(guest) || inLiveParty(guest)) return;
        leaveGuest(guest);
    }

    private static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        var server = p.getServer(); var s = state(server);
        var l = seated(s, p.getUUID());
        if (l != null) {
            if (l.owner.equals(p.getUUID()) || l.starts >= 0) remove(server, s, l, true);
            else { l.party.remove(p.getUUID()); l.previews.remove(p.getUUID()); l.invited.remove(p.getUUID()); l.previous.remove(p.getUUID()); l.crossed.remove(p.getUUID()); l.ceremony.remove(p.getUUID()); }
        }
        s.activeGuests.remove(p.getUUID());
        s.checkedRoutes.remove(p.getUUID());
        s.guestRoutes.remove(p.getUUID());
        BlackFoxEncounters.removeGuest(p);
    }

    private BlackFoxVoidRitual() {}
}
