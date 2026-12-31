package com.maidweapon.port.tlm;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.maidweapon.port.content.NativeContent;
import com.maidweapon.port.init.PortDataTypes;
import com.maidweapon.port.menu.NativeMaidInjectorMenu;
import com.maidweapon.port.storage.NativeChannelService;
import com.maidweapon.port.resonance.NativeResonanceService;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Opt-in disposable native fixture; never invoked during normal gameplay. */
final class NativeGameplayVerification {
 static final UUID MASTERY_OWNER=UUID.fromString("1588ff1d-cac3-42eb-baa8-5daa112384b3");
 static void run(ServerLevel level)throws Exception{
  // Standard FakePlayer is unconditionally invulnerable. This disposable subclass
  // uses the actual native hurt pipeline so health-loss regression is meaningful.
  var p=new net.neoforged.neoforge.common.util.FakePlayer(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"NativeAltarFixture")){
   @Override public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source){return false;}
  };
  p.getInventory().clearContent();p.getInventory().selected=0;
  var pos=level.getSharedSpawnPos().above(24);level.getChunkAt(pos);p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+1.5,0,0);
  verifyPets(level,p,pos);
  level.setBlockAndUpdate(pos,NativeContent.INJECTOR.get().defaultBlockState());
  var altarState=level.getBlockState(pos);
  check(altarState.requiresCorrectToolForDrops() && altarState.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)
      && altarState.is(net.minecraft.tags.BlockTags.NEEDS_IRON_TOOL)
      && new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(altarState)
      && !new ItemStack(Items.STONE_PICKAXE).isCorrectToolForDrops(altarState),"altar mining tier");
  var maid=new EntityMaid(level);maid.setOwnerUUID(p.getUUID());maid.setModelId("contract_fox:fox_white");maid.moveTo(pos.above(),0,0);
  maid.getMaidInv().setStackInSlot(0,new ItemStack(Items.DIAMOND,19));maid.setExperience(47);
  var id=maid.getUUID();check(level.addFreshEntity(maid)&&level.getEntity(id)==maid,"source entity publication");
  var emptyInput=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")));
  p.setItemInHand(InteractionHand.MAIN_HAND,emptyInput);
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent(p,maid,emptyInput));
  var slab=p.getMainHandItem();check(NativeSoulSlabService.filled(slab)&&maid.isRemoved(),"native TLM soul slab interaction");var nativeCopy=slab.copy();
  p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
  var menu=new NativeMaidInjectorMenu(80,p.getInventory(),pos);
  menu.getSlot(0).set(new ItemStack(NativeContent.SWORD.get()));menu.getSlot(1).set(slab);
  check(menu.stillValid(p)&&menu.canInject(),"formal altar inputs");
  p.moveTo(pos.getX()+100,pos.getY(),pos.getZ(),0,0);
  check(!menu.clickMenuButton(p,0)&&slab.getCount()==1,"remote menu denied without consuming slab");
  p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+1.5,0,0);
  check(menu.clickMenuButton(p,0),"normal native slab infusion");
  check(!menu.clickMenuButton(p,0),"duplicate button not paid/imported twice");
  var weapon=menu.getSlot(2).getItem();var empty=menu.getSlot(3).getItem();
  check(weapon.is(NativeContent.SWORD.get())&&NativeSoulSlabService.empty(empty),"formal outputs");
  check(!weapon.has(com.github.tartaricacid.touhoulittlemaid.init.InitDataComponent.MAID_INFO.get()),"full snapshot leaked into weapon");
  var original=NativeChannelService.selected(level.getServer(),p.getUUID(),weapon);
  check(original!=null&&original.maid().equals(id),"import identity");
  com.maidweapon.port.progression.ProgressionVerification.verify(p,weapon);
  check(!NativeSoulSlabService.importInto(p,new ItemStack(NativeContent.SWORD.get()),nativeCopy.copy()),"duplicate native slab reimport");
  p.setItemInHand(InteractionHand.MAIN_HAND,nativeCopy.copy());
  var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
  var blocked=new PlayerInteractEvent.RightClickBlock(p,InteractionHand.MAIN_HAND,pos.below(),new BlockHitResult(Vec3.atCenterOf(pos.below()),Direction.UP,pos.below(),false));
  NativeSoulSlabService.interact(blocked);check(blocked.isCanceled(),"stale native slab cannot bypass ledger");
  var payment=NativeResonanceService.payStored(level.getServer(),p.getUUID(),weapon,125,NativeResonanceService.newAttempt());
  check(payment==com.maidweapon.port.domain.resonance.ResonanceRules.Payment.PAID,"formal payment");
  var input=CraftingInput.of(2,1,java.util.List.of(new ItemStack(Items.DIAMOND),weapon));
  var recipe=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
  var upgraded=recipe.value().assemble(input,level.registryAccess());
  check(upgraded.is(NativeContent.HEAVY.get())&&original.equals(NativeChannelService.displayReference(upgraded)),"native weapon upgrade lost contract components");
  menu.getSlot(2).set(ItemStack.EMPTY);menu.getSlot(3).set(ItemStack.EMPTY);
  menu.getSlot(0).set(upgraded);menu.getSlot(1).set(empty);
  var staleWeapon=upgraded.copy();
  check(menu.isExtracting()&&menu.clickMenuButton(p,0),"ordinary soul slab export");
  var blank=menu.getSlot(2).getItem();var transferred=menu.getSlot(3).getItem();
  check(transferred.get(com.github.tartaricacid.touhoulittlemaid.init.InitDataComponent.MAID_INFO.get()).copyTag().getString("model_id").equals("contract_fox:fox_white"),"native soul slab appearance preview lost model");
  p.setItemInHand(InteractionHand.MAIN_HAND,transferred);
  var openTable=new PlayerInteractEvent.RightClickBlock(p,InteractionHand.MAIN_HAND,pos,hit);
  NativeSoulSlabService.interact(openTable);check(!openTable.isCanceled(),"transferred soul slab stole the binding-table interaction");
  p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
  check(NativeChannelService.displayReference(blank)==null&&NativeSoulSlabService.filled(transferred),"extraction outputs");
  check(NativeChannelService.selected(level.getServer(),p.getUUID(),staleWeapon)==null,"old weapon copy remained authorized");
  check(NativeResonanceService.currentStored(level.getServer(),p.getUUID(),transferred)==875,"export reset resonance");
  menu.getSlot(2).set(ItemStack.EMPTY);menu.getSlot(3).set(ItemStack.EMPTY);
  menu.getSlot(0).set(blank);menu.getSlot(1).set(transferred);
  check(menu.clickMenuButton(p,0),"transferred slab rebind");
  var rebound=menu.getSlot(2).getItem();menu.getSlot(2).set(ItemStack.EMPTY);
  var ref=NativeChannelService.selected(level.getServer(),p.getUUID(),rebound);
  check(ref!=null&&ref.binding().equals(original.binding())&&ref.maid().equals(id)&&NativeResonanceService.currentStored(level.getServer(),p.getUUID(),rebound)==875,"rebind reset identity or resources");
  p.setItemInHand(InteractionHand.MAIN_HAND,rebound);
  var place=pos.offset(2,1,0);level.getChunkAt(place);
  var target=new BlockHitResult(Vec3.atCenterOf(place.below()),Direction.UP,place.below(),false);
  check(rebound.getItem().useOn(new net.minecraft.world.item.context.UseOnContext(p,InteractionHand.MAIN_HAND,target))==InteractionResult.PASS
    &&rebound.getItem().use(level,p,InteractionHand.MAIN_HAND).getResult()==InteractionResult.PASS
    &&NativeChannelService.selected(level.getServer(),p.getUUID(),rebound)!=null,"right click bypassed maintained companion input");
  check(com.maidweapon.port.companion.NativeCompanionService.manifestRequested(p,rebound),"formal companion manifestation");
  var live=NativeChannelService.selectedLive(level.getServer(),p.getUUID(),rebound);
  check(live!=null&&live.getUUID().equals(id)&&live.getMaidInv().getStackInSlot(0).getCount()==19&&live.getExperience()==47&&live.getModelId().equals("contract_fox:fox_white"),"formal live inventory, model or XP changed");
  live=com.maidweapon.port.projection.NativeProjectionVerification.run(p,live,rebound);
  live=com.maidweapon.port.companion.NativeGuardVerification.run(p,live,rebound);
  live=com.maidweapon.port.mastery.NativeEmblemVerification.run(p,live,rebound);
  var illegalSlab=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")));
  var steal=new com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent(p,live,illegalSlab);
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(steal);
  check(steal.isCanceled()&&!live.isRemoved()&&level.getEntity(id)==live,"native TLM slab capture bypassed live lease");
  check(rebound.getItem().interactLivingEntity(rebound,p,live,InteractionHand.MAIN_HAND)==InteractionResult.PASS,"bound blade intercepted native maid GUI");
  check(com.maidweapon.port.companion.NativeCompanionService.recallRequested(p,rebound,live),"formal companion recall");
  check(level.getEntity(id)==null&&NativeResonanceService.currentStored(level.getServer(),p.getUUID(),rebound)==875,"formal recall lost entity identity or balance");
  var releaseInput=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("touhou_little_maid:smart_slab_empty")));
  var releasedSlab=NativeSoulSlabService.extract(p,rebound,releaseInput);check(!releasedSlab.isEmpty(),"release slab extraction");
  var oldSlab=releasedSlab.copy();p.setItemInHand(InteractionHand.MAIN_HAND,releasedSlab);
  var releaseHit=new BlockHitResult(Vec3.atCenterOf(place.below()),Direction.UP,place.below(),false);
  var release=new PlayerInteractEvent.RightClickBlock(p,InteractionHand.MAIN_HAND,place.below(),releaseHit);
  NativeSoulSlabService.interact(release);
  var free=level.getEntity(id);
  check(release.isCanceled()&&free instanceof EntityMaid&&NativeSoulSlabService.empty(p.getMainHandItem()),"native soul slab release did not return an empty slab");
  var freeMaid=(EntityMaid)free;check(freeMaid.getMaidInv().getStackInSlot(0).getCount()==19,"release lost inventory");
  check(!NativeSoulSlabService.importInto(p,new ItemStack(NativeContent.SWORD.get()),oldSlab),"released soul slab copy revived");
  // The same ordinary interaction must support a second release, not only a rebind.
  EntityMaid current=freeMaid;
  ItemStack recaptured=ItemStack.EMPTY;
  for(int cycle=0;cycle<2;cycle++){
   p.getCooldowns().removeCooldown(p.getMainHandItem().getItem());
   var recapture=new com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent(p,current,p.getMainHandItem());
   net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(recapture);
   recaptured=p.getMainHandItem();
   check(recapture.isCanceled()&&NativeSoulSlabService.filled(recaptured)&&current.isRemoved()
      &&NativeChannelService.selected(level.getServer(),p.getUUID(),recaptured)!=null,"released maid could not be recaptured to an authorized soul slab");
   if(cycle==0){
    var beforeSecondRelease=recaptured.copy();
    var secondRelease=new PlayerInteractEvent.RightClickBlock(p,InteractionHand.MAIN_HAND,place.below(),releaseHit);
    NativeSoulSlabService.interact(secondRelease);
    var secondMaid=level.getEntity(id);
    check(secondRelease.isCanceled()&&secondRelease.getCancellationResult()==InteractionResult.SUCCESS
        &&secondMaid instanceof EntityMaid&&NativeSoulSlabService.empty(p.getMainHandItem()),"repeated release did not restore the same maid");
    current=(EntityMaid)secondMaid;
    check(current.getMaidInv().getStackInSlot(0).getCount()==19&&current.getExperience()==47
        &&current.getModelId().equals("contract_fox:fox_white"),"second release changed maid data");
    check(!NativeSoulSlabService.importInto(p,new ItemStack(NativeContent.SWORD.get()),beforeSecondRelease),"second release left an authorized old copy");
   }
  }
  com.mojang.logging.LogUtils.getLogger().info("NATIVE_REPEAT_SOUL_SLAB_PASS");
  var finalWeapon=new ItemStack(NativeContent.SWORD.get());check(NativeSoulSlabService.importInto(p,finalWeapon,recaptured),"released native maid rebind failed");
  check(NativeResonanceService.currentStored(level.getServer(),p.getUUID(),finalWeapon)==875,"native slab round trip reset pool");
  com.maidweapon.port.resonance.NativeBondVerification.run(p,finalWeapon);
  NativeConfigurationVerification.run(p,finalWeapon);
  com.maidweapon.port.danmaku.NativeMankaVerification.run(p,finalWeapon);
  p.setItemInHand(InteractionHand.MAIN_HAND,finalWeapon);
  check(com.maidweapon.port.companion.NativeCompanionService.manifestRequested(p,finalWeapon),"prepare lethal recall");
  var injured=NativeChannelService.selectedLive(level.getServer(),p.getUUID(),finalWeapon);
  check(injured!=null,"prepare real injured maid");
  com.maidweapon.port.companion.NativeLethalRecallVerification.run(p,injured,finalWeapon);
  com.maidweapon.port.interior.NativeInteriorVerification.run(p,finalWeapon);
  verifyMastery(level,pos.above());
  com.maidweapon.port.recovery.NativePhotoVerification.run(level,pos.offset(-8,2,0));
  try{com.maidweapon.port.recovery.NativePhotoVerification.runExtended(level,pos.offset(-8,4,0));}
  catch(Exception failure){throw new IllegalStateException("Extended destruction recovery fixture",failure);}
  menu.removed(p);check(menu.slots.subList(0,4).stream().noneMatch(s->s.hasItem()),"closing menu did not clear/return contents");
  p.getInventory().clearContent();
  var dropArea=new AABB(pos).inflate(2);
  var itemClass=net.minecraft.world.entity.item.ItemEntity.class;
  var beforeDrops=level.getEntitiesOfClass(itemClass,dropArea);
  check(level.destroyBlock(pos,true,p),"placed altar did not break");
  var drops=level.getEntitiesOfClass(itemClass,dropArea,item->!beforeDrops.contains(item));
  check(drops.size()==1&&drops.getFirst().getItem().is(NativeContent.INJECTOR_ITEM.get())
      &&drops.getFirst().getItem().getCount()==1,"breaking the altar must drop exactly one real altar item");
  drops.getFirst().discard();
  com.mojang.logging.LogUtils.getLogger().info("NATIVE_ALTAR_DROP_PASS: breaking the placed altar returned one actual item");
  com.mojang.logging.LogUtils.getLogger().info("NATIVE_FORMAL_ALTAR_PASS: native TLM slab, distance/replay denial, upgrade components, transfer/rebind, 19 diamonds, 47 XP, 875 resonance, formal companion deployment, native GUI pass-through and recall");
 }
 /** Exercises actual NeoForge damage/death subscriptions with a world-backed contract. */
 private static void verifyMastery(ServerLevel level,net.minecraft.core.BlockPos pos)throws Exception{
  var owner=new net.neoforged.neoforge.common.util.FakePlayer(level,new com.mojang.authlib.GameProfile(MASTERY_OWNER,"MasteryFixture"));
  owner.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+1.5,0,0);
  level.addNewPlayer(owner); // A real level index is needed for the maid to resolve her owner.
  try{
  var server=level.getServer();var resident=new EntityMaid(level);
  resident.setOwnerUUID(owner.getUUID());resident.moveTo(pos,0,0);
  check(level.addFreshEntity(resident),"maiden for mastery");
  var carrier=new ItemStack(NativeContent.SWORD.get());
  check(PortContractLifecycleTrial.capture(level,resident,owner.getUUID(),"MasteryFixture",carrier),"capture in mastery setup");
  check(NativeChannelService.convertExternal(server,owner.getUUID(),carrier),"convert fixture carrier");
  var mastery=com.maidweapon.port.mastery.NativeMasteryData.get(server);
  check(mastery.read(owner.getUUID()).level()==1&&mastery.read(owner.getUUID()).totalKills()==0,"fresh mastery state");
  owner.setItemInHand(InteractionHand.MAIN_HAND,carrier);
  check(NativeChannelService.selected(server,owner.getUUID(),carrier)!=null,"stored mastery fixture");
  var source=owner.damageSources().playerAttack(owner);
  var first=killZombie(owner,source);
  check(mastery.read(owner.getUUID()).level()==2&&mastery.read(owner.getUUID()).totalKills()==1,"stored blade kill did not advance Level 2");
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(first,source));
  check(mastery.read(owner.getUUID()).totalKills()==1,"duplicate death credited twice");
  first.discard();
  check(com.maidweapon.port.companion.NativeCompanionService.manifestRequested(owner,carrier),"work through normal manifestation for mastery");
  var maid=NativeChannelService.selectedLive(server,owner.getUUID(),carrier);
  check(maid!=null,"live mastery fixture");
  killZombie(owner,source).discard();
  var manifested=mastery.read(owner.getUUID());
  check(manifested.totalKills()==2,"active contract blade kill did not count");
  check(manifested.level()==2,"zombie bypassed Tier 2 requirement");
  owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.TORCH));
  killZombie(owner,source).discard();
  check(mastery.read(owner.getUUID()).totalKills()==2,"unrelated torch kill credited mastery");
  owner.getInventory().setItem(1,carrier);
  check(maid.level().getPlayerByUUID(maid.getOwnerUUID())==owner,"native maid owner not in the level player index");
  killZombie(owner,maid.damageSources().mobAttack(maid)).discard();
  var completed=mastery.read(owner.getUUID());
  check(completed.totalKills()==3&&completed.level()==2,"maid kill lost after switching to a torch");
  owner.getInventory().setItem(1,ItemStack.EMPTY);
  owner.setItemInHand(InteractionHand.MAIN_HAND,carrier);
  check(com.maidweapon.port.companion.NativeCompanionService.recallRequested(owner,carrier,maid),"restore fixture to stored");
  var dispatcher=server.getCommands().getDispatcher();
  var sourceStack=owner.createCommandSourceStack().withSuppressedOutput();
  check(dispatcher.execute("maidweapon mastery",sourceStack.withPermission(0))==1,"non-op could not view own mastery");
  try{
   dispatcher.execute("maidweapon level 10",sourceStack.withPermission(0));
   throw new IllegalStateException("non-op level change command resolved");
  }catch(com.mojang.brigadier.exceptions.CommandSyntaxException expected){}
  check(mastery.read(owner.getUUID()).equals(completed),"level command changed data as non-op");
  check(dispatcher.execute("maidweapon level 10",sourceStack.withPermission(2))==1
      &&mastery.read(owner.getUUID()).level()==10&&mastery.read(owner.getUUID()).totalKills()==3,"op level correction replaced progression");
  check(dispatcher.execute("maidweapon level 2",sourceStack.withPermission(2))==1
      &&mastery.read(owner.getUUID()).equals(completed),"op level correction could not restore baseline");
  com.mojang.logging.LogUtils.getLogger().info("NATIVE_MASTERY_COMMAND_PASS: non-op read, no non-op write, op write preserves counters");
  com.mojang.logging.LogUtils.getLogger().info("NATIVE_MASTERY_COMBAT_PASS: stored and manifested blade, maid kill after switching to torch, tier gate and duplicate/unbound rejection");
  }finally{
   owner.getInventory().clearContent();
   level.removePlayerImmediately(owner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
  }
 }
 private static net.minecraft.world.entity.monster.Zombie killZombie(
     net.minecraft.server.level.ServerPlayer owner,net.minecraft.world.damagesource.DamageSource source){
  var level=owner.serverLevel();
  var zombie=new net.minecraft.world.entity.monster.Zombie(level);
  zombie.moveTo(owner.blockPosition().offset(2,0,0),0,0);
  zombie.setNoAi(true);
  check(level.addFreshEntity(zombie),"mastery zombie spawn");
  check(zombie.hurt(source,1000)&&zombie.isDeadOrDying(),"mastery zombie death");
  return zombie;
 }
 private static void verifyPets(ServerLevel level,net.minecraft.server.level.ServerPlayer owner,net.minecraft.core.BlockPos pos) {
  var platform=pos.offset(-1,-1,1);
  var previous=level.getBlockState(platform);
  level.setBlockAndUpdate(platform,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
  try {
   for (var item:java.util.List.of(NativeContent.CAT.get(),NativeContent.DOG.get())) {
    var blade=new ItemStack(item);
    check(!com.maidweapon.port.item.NativeCarriers.tableWeapon(blade),"pet weapon must reject maid infusion");
    var pet=item.kind().type().create(level);
    pet.moveTo(pos.above(),0,0);
    pet.setTame(true,true);
    pet.setOwnerUUID(UUID.randomUUID());
    pet.setCustomName(net.minecraft.network.chat.Component.literal("Test companion"));
    check(level.addFreshEntity(pet),"pet spawned");
    check(!com.maidweapon.port.item.PetWeaponSystem.capture(owner,blade,pet) && !pet.isRemoved(),"foreign pet");
    pet.setOwnerUUID(owner.getUUID());
    check(com.maidweapon.port.item.PetWeaponSystem.capture(owner,blade,pet) && pet.isRemoved(),"pet capture");
    var stale=blade.copy();
    check(com.maidweapon.port.item.PetWeaponSystem.release(owner,blade),"pet release");
    var live=(net.minecraft.world.entity.TamableAnimal)level.getEntity(pet.getUUID());
    check(live!=null && owner.getUUID().equals(live.getOwnerUUID()) && live.getName().getString().equals("Test companion"),"pet identity");
    check(com.maidweapon.port.item.PetWeaponSystem.capture(owner,blade,live),"pet recapture");
    check(!com.maidweapon.port.item.PetWeaponSystem.release(owner,stale),"stale pet duplicate");
   }
  } finally { level.setBlockAndUpdate(platform,previous); }
  com.mojang.logging.LogUtils.getLogger().info("NATIVE_PET_PASS: cat and wolf capture, release, same owner and UUID, stale copy rejected");
 }
 private static void check(boolean value,String message){if(!value)throw new IllegalStateException("Formal gameplay fixture: "+message);}
}
