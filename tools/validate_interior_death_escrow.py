"""Source-integrity checks, not a substitute for actual Forge runtime validation."""
from pathlib import Path
import json

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "src/main/java/com/maidweapon/forge"
service = (JAVA / "system/interior/ContractInteriorDeathRecovery.java").read_text()
events = (JAVA / "system/interior/ContractInteriorDeathEvents.java").read_text()
hook = (JAVA / "mixin/ContractInteriorDeathDropsMixin.java").read_text()
legacy = (JAVA / "system/deployment/ContractCarrierLossService.java").read_text()
res = ROOT / "src/main/resources"

assert "original.call(entity, source, drops, looting, recentlyHit)" in hook
assert hook.index("original.call(") < hook.index("ContractInteriorDeathRecovery.capture(")
assert "!canceled && qualified && entity instanceof ServerPlayer" in hook
assert "onLivingDeath(" in hook and "RULE_KEEPINVENTORY" in hook
assert hook.index("contractblade$qualifiedDeaths.remove(player)", hook.index("contractblade$escrow")) < hook.index("original.call(entity, source, drops")
assert "ContractInteriorDeathDropsMixin" in json.loads((res / "maid_weapon.mixins.json").read_text())["mixins"]
capture = service.split("public static void capture(", 1)[1].split("public static void copy(", 1)[0]
for guard in ("!player.isDeadOrDying()", "!ContractInteriorService.isInside(player)",
              "!player.getServer().isSameThread()", "drop.isRemoved()",
              "drop.level() != player.level()", "getEntity(drop.getUUID()) != null",
              "isProjectionPhantom", "captured.contains(drop)", "ItemStack.of(item.copy())"):
    assert guard in capture, guard
assert "getInventory()" not in capture
assert capture.index("drops.removeIf(captured::contains)") < capture.index("putState(player, next)") < capture.index("saveAndVerify(player)")
assert "setExperience" not in service and "setLevel" not in service
claim = service.split("public static int claim(", 1)[1].split("static void insert(", 1)[0]
assert claim.index("if (!owns(player, record))") < claim.index("saveAndVerify(player)") < claim.index("insert(player, stack)")
assert claim.index("insert(player, stack)") < claim.index("putState(player, next)") < claim.rindex("saveAndVerify(player)") < claim.index("broadcastChanges()")
assert "remaining.add(stack.save(new CompoundTag()))" in claim
assert "records.remove(key)" in claim and "if (remaining.isEmpty())" in claim
assert "player.getInventory().add(" not in service and "player.drop(" not in service
assert "Player.PERSISTED_NBT_TAG" in service and "NbtIo.readCompressed" in service
assert 'expected.equals(saved.getCompound("ForgeData")' in service
assert 'inventory.equals(saved.getList("Inventory", Tag.TAG_COMPOUND))' in service
assert "player.connection.disconnect(message)" in service
assert "escrowed.contains(binding)" in legacy and "escrowedBindings(player)" in legacy
assert "PlayerEvent.Clone" in events and "PlayerEvent.PlayerRespawnEvent" in events and "PlayerEvent.PlayerLoggedInEvent" in events
assert 'Commands.literal("claim-interior-death")' in events
assert 'Commands.literal("interior-death-claims")' in events
for locale in ("en_us", "zh_cn"):
    lang = json.loads((res / f"assets/maid_weapon/lang/{locale}.json").read_text())
    for key in ("pending", "button", "full", "complete", "partial", "unsafe"):
        assert "maid_weapon.interior.death." + key in lang
print("INTERIOR_DEATH_ESCROW_SOURCE_PASS: final event, scope, atomic owner state, partial claim, legacy guard, localization.")
