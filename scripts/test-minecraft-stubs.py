#!/usr/bin/env python3
"""Compile session/UI wiring against synthetic API mocks.
The fake NativeBrainSwap ALWAYS reports that AI execution is not simulated.
This harness is NOT evidence of any successful or failed native AI transfer.
Not a substitute for NeoForge binary linkage or a live game run.
"""
from pathlib import Path
import subprocess
import shutil
ROOT=Path(__file__).resolve().parent.parent
DEST=ROOT/'build'/'stub-harness'; STUB=DEST/'stubs'; OUT=DEST/'classes'
if DEST.exists(): shutil.rmtree(DEST)
STUB.mkdir(parents=True,exist_ok=True); OUT.mkdir(parents=True,exist_ok=True)
S={
'dev/freakyfriday/mind/NativeBrainSwap.java':'''package dev.freakyfriday.mind;
import net.minecraft.world.entity.LivingEntity;
/** Session-harness sentinel ONLY. Never simulates a successful AI exchange. */
public final class NativeBrainSwap {
 public static String exchange(LivingEntity a,LivingEntity b){
  return "HARNESS ONLY: native AI transfer is not executed by this test";
 }
}''',
'dev/freakyfriday/mind/PlayerPossessionState.java':'''package dev.freakyfriday.mind;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
/** Compile-only stand-in. Real player-body exchange is tested by the 26.2 dedicated server. */
public final class PlayerPossessionState {
 public static void begin(ServerPlayer player,Mob body) {}
 public static void endOnLogout(UUID id) {}
 public static boolean end(ServerPlayer player) { return false; }
 public static boolean isActive(ServerPlayer player) { return false; }
 public static boolean isSurrogate(ServerPlayer player) { return false; }
 public static boolean isPlayerControlledBody(Mob body) { return false; }
 public static ServerPlayer bodyForPlayer(UUID id) { return null; }
 public static Mob npcBodyForPlayer(ServerPlayer player) { return null; }
 public static Mob npcBodyForPlayer(UUID id) { return null; }
 public static ServerPlayer playerForNpcBody(Mob body) { return null; }
 public static Mob controllerForPlayerBody(ServerPlayer player) { return null; }
 public static void validateOrEnd(ServerPlayer player) {}
 public static void refreshCameraChunkTracking(ServerPlayer player) {}
 public static void syncInventoryFromAccount(ServerPlayer player) {}
 public static void syncInventoryToAccount(ServerPlayer player) {}
 public static ServerPlayer preparePlayerListRemoval(ServerPlayer player) { return player; }
}
''',
'dev/freakyfriday/mind/MindExchangeRuntime.java':'''package dev.freakyfriday.mind;
import net.minecraft.world.entity.LivingEntity;
/** Session-harness sentinel ONLY; never reports a successful AI exchange. */
public final class MindExchangeRuntime {
 public static String exchange(LivingEntity a,LivingEntity b) {
  return "HARNESS ONLY: native AI transfer is not executed by this test";
 }
}
''',
'dev/freakyfriday/CategoryPickerNetworking.java':'''package dev.freakyfriday;
import java.util.Map;
import dev.freakyfriday.core.CategoryOffers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
public final class CategoryPickerNetworking {
  public static void register(Object event) {}
  public static void open(ServerPlayer player,String name,Map<String,CategoryOffers.Offer> offers) {
    if(offers.isEmpty())throw new AssertionError("empty GUI offer snapshot");
    player.sendSystemMessage(Component.literal("Category GUI for " + name));
  }
}''',
'net/minecraft/world/entity/ai/goal/Goal.java':'''package net.minecraft.world.entity.ai.goal;
import java.util.EnumSet;
public class Goal {
 public enum Flag {MOVE,LOOK,JUMP,TARGET}
 private EnumSet<Flag> flags=EnumSet.noneOf(Flag.class);
 protected void setFlags(EnumSet<Flag> value){flags=value;}
 public boolean canUse(){return false;}
 public boolean canContinueToUse(){return canUse();}
 public void tick(){}
}''',
'net/minecraft/world/entity/ai/goal/GoalSelector.java':'''package net.minecraft.world.entity.ai.goal;
import java.util.*;import java.util.function.Predicate;
public class GoalSelector {
 private final List<Goal> goals=new ArrayList<>();
 public void addGoal(int priority,Goal goal){goals.add(goal);}
 public void removeAllGoals(Predicate<Goal> predicate){goals.removeIf(predicate);}
 public void tick(){}
 public void tickRunningGoals(boolean tickAll){}
}
''',
'net/minecraft/world/phys/Vec3.java':'''package net.minecraft.world.phys;
public final class Vec3 {
 public static final Vec3 ZERO=new Vec3(0,0,0);
 public final double x,y,z;
 public Vec3(double x,double y,double z){this.x=x;this.y=y;this.z=z;}
 public Vec3 subtract(Vec3 other){return new Vec3(x-other.x,y-other.y,z-other.z);}
}
''',
'net/minecraft/world/entity/ai/control/MoveControl.java':'''package net.minecraft.world.entity.ai.control;
public class MoveControl {
 public double wantedX,wantedY,wantedZ,wantedSpeed;public boolean wanted;
 public void tick(){}
 public void setWait(){wanted=false;}
 public boolean hasWanted(){return wanted;}
 public void setWantedPosition(double x,double y,double z,double speed){wantedX=x;wantedY=y;wantedZ=z;wantedSpeed=speed;wanted=true;}
}
''',
'net/minecraft/world/entity/ai/navigation/PathNavigation.java':'''package net.minecraft.world.entity.ai.navigation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Path;
public class PathNavigation {
 public void tick(){} public void stop(){}
 public boolean isInProgress(){return false;}
 public Path createPath(BlockPos target,int accuracy){return null;}
}
''',
'net/minecraft/world/level/pathfinder/Path.java':'''package net.minecraft.world.level.pathfinder;
public class Path {
 public boolean canReach(){return true;}
 public int getNodeCount(){return 1;}
}''',
'dev/freakyfriday/mind/DebugPlayerPossession.java':'''package dev.freakyfriday.mind;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
/** Synthetic-harness stand-in only; real live-server fixture is compiled by Gradle. */
public final class DebugPlayerPossession {
 public static String start(Object server, Object level, Object body) {
  return "HARNESS ONLY: live ServerPlayer fixture is not executed by synthetic tests";
 }
 public static String status() {
  return "HARNESS ONLY: live ServerPlayer fixture is not executed by synthetic tests";
 }
 public static String stop() {
  return "HARNESS ONLY: live ServerPlayer fixture is not executed by synthetic tests";
 }
 public static void recordControllerMovement(Object controller) {}
 public static void refreshControllerMovementProbe(Object controller) {}
 public static void watchNativeGoals(Mob controller) {}
 public static boolean isNativeGoalWatchEnabled(Mob controller) { return false; }
 public static void recordNativeGoalState(Mob controller,String kind,GoalSelector selector) {}
 public static void recordNativeAiPipeline(Mob controller,String stage) {}
 public static String nativeAiPipelineState(Mob controller) { return "synthetic"; }
 public static void recordBodyFacing(Mob controller,Mob body,Object displacement) {}
 public static void recordLookControlState(Mob owner,String stage,net.minecraft.world.entity.Entity target,double wantedX,double wantedY,double wantedZ,boolean looking) {}
 public static String nativeLookControlState(Mob controller) { return "synthetic"; }
 public static boolean shouldObserveMoveControl(Mob owner) { return false; }
 public static void recordMoveControlState(Mob owner,String stage,double x,double y,double z,double speed,float forwards,float right,String operation,boolean hasWanted) {}
 public static void recordMoveControlFacing(Mob owner,double wantedX,double wantedZ,boolean waypointWasActive,String operationAtTickStart) {}
 public static boolean nativeMoveControlFacingValid(Mob controller) { return true; }
 public static String nativeMoveControlFacingFirstInvalidState(Mob controller) { return "synthetic"; }
 public static String nativeMoveControlFacingState(Mob controller) { return "synthetic"; }
 public static String nativeMoveControlState(Mob controller) { return "synthetic"; }
 public static String nativeBodyFacingState(Mob controller) { return "synthetic"; }
 public static void recordMovementTranslation(Mob controller,Mob body,String stage,Object travelInput) {}
 public static String nativeMovementTranslationState(Mob controller) { return "synthetic"; }
 public static void recordEntityMoveTranslation(Mob controller,Mob body,String type,Object requested,Object before,Object after) {}
 public static String nativeEntityMoveTranslationState(Mob controller) { return "synthetic"; }
 public static void logNativeMovementTranslation(String label,String moveTrace,String translationTrace) {}
 public static boolean nativeBodyFacingValid(Mob controller) { return true; }
 public static void recordMeleeGoalProbe(Mob controller,String goalName,boolean canUse,long lastCanUseCheck) {}
 public static String nativeMeleeGoalProbe(Mob controller) { return "synthetic"; }
 public static String nativeGoalState(Mob controller) { return "synthetic"; }
 public static void stopNativeGoalsWatch(Mob controller) {}
}''',
'net/minecraft/resources/Identifier.java':'''package net.minecraft.resources;
public record Identifier(String id) { public static Identifier parse(String id){if(id==null||!id.contains(":"))throw new IllegalArgumentException("bad id");return new Identifier(id);} public static Identifier withDefaultNamespace(String path){return new Identifier("minecraft:"+path);} public static Identifier tryParse(String id){return parse(id);} public String toString(){return id;} }''',
'net/minecraft/core/Holder.java':'''package net.minecraft.core;
public record Holder<T>(T value) {}''',
'net/minecraft/world/entity/ai/attributes/Attribute.java':'''package net.minecraft.world.entity.ai.attributes;
public record Attribute(String name) {
public double getDefaultValue(){return 0.0;}
public double sanitizeValue(double v){return name.equals("minecraft:movement_speed") ? Math.max(0.0,Math.min(1.0,v)):v;}
}''',
'net/minecraft/world/entity/ai/attributes/AttributeModifier.java':'''package net.minecraft.world.entity.ai.attributes;
import net.minecraft.resources.Identifier;
public record AttributeModifier(Identifier id,double amount,Operation operation) {
  public enum Operation {ADD_VALUE,ADD_MULTIPLIED_BASE,ADD_MULTIPLIED_TOTAL}
}''',
'net/minecraft/world/entity/ai/attributes/AttributeInstance.java':'''package net.minecraft.world.entity.ai.attributes;
import java.util.*;import net.minecraft.resources.Identifier;
public final class AttributeInstance {public double value;public boolean failNext, failPermanentWrite;
private final Map<Identifier,AttributeModifier> permanent=new LinkedHashMap<>(),transientMods=new LinkedHashMap<>();
public AttributeInstance(double v){value=v;}public double getBaseValue(){return value;}
public void setBaseValue(double v){if(failNext){failNext=false;throw new IllegalStateException("injected write failure");}value=v;}
public Set<AttributeModifier> getPermanentModifiers(){return Set.copyOf(permanent.values());}
public Set<AttributeModifier> getModifiers(){Set<AttributeModifier> all=new HashSet<>(permanent.values());all.addAll(transientMods.values());return all;}
public boolean removeModifier(Identifier id){return permanent.remove(id)!=null||transientMods.remove(id)!=null;}
public void addPermanentModifier(AttributeModifier m){if(failPermanentWrite){failPermanentWrite=false;throw new IllegalStateException("injected permanent modifier failure");}
 if(permanent.containsKey(m.id())||transientMods.containsKey(m.id()))throw new IllegalStateException("modifier collision");permanent.put(m.id(),m);}
public void addTransientModifier(AttributeModifier m){if(permanent.containsKey(m.id())||transientMods.containsKey(m.id()))throw new IllegalStateException("modifier collision");transientMods.put(m.id(),m);}
public double getValue(){double v=value;for(var m:getModifiers())if(m.operation()==AttributeModifier.Operation.ADD_VALUE)v+=m.amount();
 for(var m:getModifiers())if(m.operation()==AttributeModifier.Operation.ADD_MULTIPLIED_BASE)v+=value*m.amount();
 for(var m:getModifiers())if(m.operation()==AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)v*=1+m.amount();return v;}
}''',
'net/minecraft/world/entity/ai/attributes/AttributeMap.java':'''package net.minecraft.world.entity.ai.attributes;
import java.util.*; import net.minecraft.core.Holder;
public final class AttributeMap { public final Map<Holder<Attribute>,AttributeInstance> map=new HashMap<>();
public AttributeInstance getInstance(Holder<Attribute> h){return map.get(h);} public boolean hasAttribute(Holder<Attribute> h){return map.containsKey(h);} public void put(Holder<Attribute> h,double v){map.put(h,new AttributeInstance(v));} }''',
'net/minecraft/core/registries/BuiltInRegistries.java':'''package net.minecraft.core.registries;
import java.util.*;import net.minecraft.core.Holder;import net.minecraft.resources.Identifier;import net.minecraft.world.entity.ai.attributes.Attribute;
public final class BuiltInRegistries {public static final AttributeRegistry ATTRIBUTE=new AttributeRegistry();
public static final class AttributeRegistry{private final Map<String,Holder<Attribute>> byId=new LinkedHashMap<>();
public Holder<Attribute> register(String id){return byId.computeIfAbsent(id,k->new Holder<>(new Attribute(k)));}
public java.util.Collection<Holder<Attribute>> listElements(){return byId.values();}
public Identifier getKey(Attribute v){for(var entry:byId.entrySet())if(entry.getValue().value().equals(v))return new Identifier(entry.getKey());return null;}
}}''',
'net/minecraft/ChatFormatting.java':'''package net.minecraft;public enum ChatFormatting {AQUA,GRAY}''',
'net/minecraft/network/chat/ClickEvent.java':'''package net.minecraft.network.chat;public interface ClickEvent{record RunCommand(String command) implements ClickEvent{}}''',
'net/minecraft/network/chat/Component.java':'''package net.minecraft.network.chat;
import java.util.function.UnaryOperator;import net.minecraft.ChatFormatting;
public class Component{private final String message; public Component(String msg){message=msg;}public static Component literal(String msg){return new Component(msg);}
public String getString(){return message;} public Component withStyle(ChatFormatting f){return this;}
public Component withStyle(UnaryOperator<Style> fn){fn.apply(new Style());return this;}
public static class Style{public Style withClickEvent(ClickEvent e){return this;}}
}''',
'net/minecraft/world/item/ItemStack.java':'''package net.minecraft.world.item;
public class ItemStack {
 public static final ItemStack EMPTY=new ItemStack(null,0);
 private final Object item;private int count;
 public ItemStack(Object item){this(item,1);}
 public ItemStack(Object item,int count){this.item=item;this.count=count;}
 public Object item(){return item;}public int getCount(){return count;}
 public boolean is(Object other){return item==other;}
 public boolean isEmpty(){return item==null||count<=0;}
 public ItemStack copy(){return new ItemStack(item,count);}
 public ItemStack split(int amount){int taken=Math.min(amount,count);count-=taken;return new ItemStack(item,taken);}
 public void shrink(int amount){count=Math.max(0,count-amount);}
}
''',
'net/minecraft/world/InteractionHand.java':'''package net.minecraft.world;public enum InteractionHand{MAIN_HAND,OFF_HAND}''',
'net/minecraft/world/InteractionResult.java':'''package net.minecraft.world;public enum InteractionResult{SUCCESS,PASS}''',
'net/minecraft/world/item/Item.java':'''package net.minecraft.world.item;
import net.minecraft.world.*;import net.minecraft.world.entity.*;import net.minecraft.world.entity.player.*;
public class Item {public static class Properties{public Properties stacksTo(int n){return this;}}public Item(Properties p){}
public InteractionResult interactLivingEntity(ItemStack stack,Player player,LivingEntity target, InteractionHand hand){return InteractionResult.SUCCESS;}}''',
'net/minecraft/network/protocol/Packet.java':'''package net.minecraft.network.protocol; public interface Packet<T> {}''',
'net/minecraft/network/Connection.java':'''package net.minecraft.network; public class Connection {}''',
'net/minecraft/network/protocol/game/ClientboundContainerSetSlotPacket.java':'''package net.minecraft.network.protocol.game;
import net.minecraft.network.protocol.Packet;import net.minecraft.world.item.ItemStack;
public class ClientboundContainerSetSlotPacket implements Packet<ClientGamePacketListener> {
 public int getContainerId(){return 0;}public int getSlot(){return 0;}public ItemStack getItem(){return ItemStack.EMPTY;}
}''',
'net/minecraft/network/protocol/game/ClientboundContainerSetContentPacket.java':'''package net.minecraft.network.protocol.game;
import java.util.List;import net.minecraft.network.protocol.Packet;import net.minecraft.world.item.ItemStack;
public class ClientboundContainerSetContentPacket implements Packet<ClientGamePacketListener> {
 public int containerId(){return 0;}public int stateId(){return 0;}public List<ItemStack> items(){return List.of();}
}''',
'net/minecraft/network/protocol/game/ClientGamePacketListener.java':'''package net.minecraft.network.protocol.game; public interface ClientGamePacketListener {}''',
'net/minecraft/network/protocol/game/ClientboundPlayerInfoUpdatePacket.java':'''package net.minecraft.network.protocol.game;
import java.util.Collection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
public class ClientboundPlayerInfoUpdatePacket implements Packet<ClientGamePacketListener> {
 public static Packet<?> createPlayerInitializing(Collection<ServerPlayer> players){return new ClientboundPlayerInfoUpdatePacket();}
}
''',
'net/minecraft/network/protocol/game/ClientboundPlayerInfoRemovePacket.java':'''package net.minecraft.network.protocol.game;
import java.util.List;import java.util.UUID;import net.minecraft.network.protocol.Packet;
public class ClientboundPlayerInfoRemovePacket implements Packet<ClientGamePacketListener> { public ClientboundPlayerInfoRemovePacket(List<UUID> ids){} }
''',
'net/minecraft/server/level/ServerEntity.java':'''package net.minecraft.server.level;
import java.util.function.Predicate;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.entity.Entity;
public class ServerEntity {
 public interface Synchronizer {
  void sendToTrackingPlayers(Packet<? super ClientGamePacketListener> packet);
  void sendToTrackingPlayersAndSelf(Packet<? super ClientGamePacketListener> packet);
  void sendToTrackingPlayersFiltered(Packet<? super ClientGamePacketListener> packet, Predicate<ServerPlayer> filter);
 }
 public ServerEntity(ServerLevel level, Entity entity, int interval, boolean trackDelta, Synchronizer sync) {}
 public void addPairing(ServerPlayer viewer) {}
 public void removePairing(ServerPlayer viewer) {}
}
''',
'net/minecraft/server/level/ServerLevel.java':'''package net.minecraft.server.level;
import net.minecraft.world.entity.Entity;import net.minecraft.resources.Identifier;import java.util.*;
public final class ServerLevel {public record Dimension(Identifier identifier){} private final Dimension dim;private final Map<UUID,Entity> entities=new HashMap<>();
private long time=0; public long getGameTime(){return time;} public void tick(){++time;}
public ServerLevel(String id){dim=new Dimension(new Identifier(id));}public Dimension dimension(){return dim;}public boolean isClientSide(){return false;}public void add(Entity e){entities.put(e.getUUID(),e);}
public Entity getEntity(UUID id){return entities.get(id);} }''',
'net/minecraft/world/entity/Entity.java':'''package net.minecraft.world.entity;
import java.util.UUID;import net.minecraft.server.level.ServerLevel;import net.minecraft.network.chat.Component;import net.minecraft.world.phys.Vec3;
public class Entity {private final UUID uuid=UUID.randomUUID();private final ServerLevel level;public final String name;
public int tickCount;public double xo,yo,zo,xOld,yOld,zOld;public float yRotO,xRotO,xRot;
public boolean horizontalCollision,verticalCollision;private boolean noGravity,onGround;
private float yaw;private double x,y,z;private Vec3 delta=Vec3.ZERO;
public Entity(String name,ServerLevel l){this.name=name;level=l;l.add(this);}public UUID getUUID(){return uuid;}public ServerLevel level(){return level;}
public float getYRot(){return yaw;}public void setYRot(float v){yaw=v;}public float getXRot(){return xRot;}public void setXRot(float v){xRot=v;}
public double getX(){return x;}public double getY(){return y;}public double getZ(){return z;}public void setPos(double a,double b,double c){x=a;y=b;z=c;}
public boolean isNoGravity(){return noGravity;}public void setNoGravity(boolean value){noGravity=value;}public boolean onGround(){return onGround;}
public Vec3 getDeltaMovement(){return delta;}public void setDeltaMovement(Vec3 value){delta=value;}
public void setDeltaMovement(double vx,double vy,double vz){delta=new Vec3(vx,vy,vz);}
public Component getDisplayName(){return Component.literal(name);} }''',
'net/minecraft/world/entity/LivingEntity.java':'''package net.minecraft.world.entity;
import net.minecraft.server.level.ServerLevel;import net.minecraft.world.entity.ai.attributes.*;import net.minecraft.core.registries.BuiltInRegistries;
public class LivingEntity extends Entity{public float xxa,yya,zza,yHeadRot,yBodyRot;private final AttributeMap attrs=new AttributeMap();private float health=20, absorption=0; private boolean alive=true; public float maxHealthPenalty=0;
public boolean isAlive(){return alive;}public void kill(){alive=false;} public void revive(){alive=true;} public void aiStep(){}
public LivingEntity(String name,ServerLevel l){super(name,l);} public AttributeMap getAttributes(){return attrs;}
public float getYHeadRot(){return yHeadRot;}public void setYHeadRot(float value){yHeadRot=value;}
 public void setYBodyRot(float value){yBodyRot=value;}public float getViewYRot(float partialTick){return getYRot();}
 public float getHealth(){return health;}public void setHealth(float value){health=Math.max(0,Math.min(value,getMaxHealth()));}
public float getMaxHealth(){var h=attrs.getInstance(BuiltInRegistries.ATTRIBUTE.register("minecraft:max_health"));return h==null?20:(float)h.getValue()-maxHealthPenalty;}
public float getAbsorptionAmount(){return absorption;}public void setAbsorptionAmount(float value){absorption=value;}
}''',
'net/minecraft/world/entity/Mob.java':'''package net.minecraft.world.entity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
public class Mob extends LivingEntity {
 public final GoalSelector goalSelector=new GoalSelector(),targetSelector=new GoalSelector();
 private final MoveControl moveControl=new MoveControl();
 private final PathNavigation navigation=new PathNavigation();
 public Mob(String name,ServerLevel l){super(name,l);}
 public MoveControl getMoveControl(){return moveControl;}
 public PathNavigation getNavigation(){return navigation;}
 public boolean isNoAi(){return false;}
private LivingEntity target;
 public LivingEntity getTarget(){return target;}
 public void setTarget(LivingEntity target){this.target=target;}
 }''',
'net/minecraft/world/level/entity/EntityTypeTest.java':'''package net.minecraft.world.level.entity;
public interface EntityTypeTest<B,T extends B> {
 T tryCast(Object value);
 static <B,T extends B> EntityTypeTest<B,T> forClass(Class<T> type) {
  return value -> type.isInstance(value) ? type.cast(value) : null;
 }
}''',
'net/minecraft/core/BlockPos.java':'''package net.minecraft.core; public record BlockPos(int x,int y,int z) { public BlockPos below(){return new BlockPos(x,y-1,z);} }''',
'net/minecraft/core/GlobalPos.java':'''package net.minecraft.core;
public record GlobalPos(Object dimension, BlockPos pos) {
 public static GlobalPos of(Object dimension, BlockPos pos){return new GlobalPos(dimension,pos);}
}''',
'net/minecraft/world/entity/schedule/Activity.java':'''package net.minecraft.world.entity.schedule;
public final class Activity { public static final Activity WORK=new Activity(); public static final Activity IDLE=new Activity(); }''',
'net/minecraft/world/entity/ai/Brain.java':'''package net.minecraft.world.entity.ai;
import java.util.Optional;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
public class Brain<E> {
 public <T> void setMemory(MemoryModuleType<T> type,T value){}
 public <T> Optional<T> getMemory(MemoryModuleType<T> type){return Optional.empty();}
 public <T> Optional<T> getMemoryInternal(MemoryModuleType<T> type){return Optional.empty();}
 public <T> void eraseMemory(MemoryModuleType<T> type){}
 public void stopAll(net.minecraft.server.level.ServerLevel level,E entity){}
 public void setActiveActivityIfPossible(net.minecraft.world.entity.schedule.Activity activity){}
 public java.util.Set<?> getActiveActivities(){return java.util.Collections.emptySet();}
}''',
'dev/freakyfriday/mixin/BrainBehaviorRegistryAccessMixin.java':'''package dev.freakyfriday.mixin;
public interface BrainBehaviorRegistryAccessMixin {
 java.util.Map<?,?> freakyfriday$getAvailableBehaviorsByPriority();
}''',
'dev/freakyfriday/mixin/MoveToTargetSinkStateAccessMixin.java':'''package dev.freakyfriday.mixin;
public interface MoveToTargetSinkStateAccessMixin {
 int freakyfriday$getRemainingCooldown();
 void freakyfriday$setRemainingCooldown(int value);
 void freakyfriday$setPath(Object path);
 void freakyfriday$setLastTargetPos(Object position);
}''',
'net/minecraft/world/entity/ai/memory/MemoryModuleType.java':'''package net.minecraft.world.entity.ai.memory;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
public final class MemoryModuleType<T> {
 public static final MemoryModuleType<WalkTarget> WALK_TARGET=new MemoryModuleType<>();
 public static final MemoryModuleType<net.minecraft.core.GlobalPos> JOB_SITE=new MemoryModuleType<>();
 public static final MemoryModuleType<Object> HURT_BY=new MemoryModuleType<>();
 public static final MemoryModuleType<LivingEntity> HURT_BY_ENTITY=new MemoryModuleType<>();
 public static final MemoryModuleType<Object> PATH=new MemoryModuleType<>();
 public static final MemoryModuleType<Object> LOOK_TARGET=new MemoryModuleType<>();
 public static final MemoryModuleType<LivingEntity> NEAREST_HOSTILE=new MemoryModuleType<>();
 public static final MemoryModuleType<LivingEntity> NEAREST_ATTACKABLE=new MemoryModuleType<>();
 public static final MemoryModuleType<LivingEntity> ATTACK_TARGET=new MemoryModuleType<>();
 public static final MemoryModuleType<LivingEntity> INTERACTION_TARGET=new MemoryModuleType<>();
 public static final MemoryModuleType<LivingEntity> NEAREST_VISIBLE_ADULT=new MemoryModuleType<>();
 public static final MemoryModuleType<Mob> NEAREST_VISIBLE_NEMESIS=new MemoryModuleType<>();
 public static final MemoryModuleType<LivingEntity> NEAREST_VISIBLE_ZOMBIFIED=new MemoryModuleType<>();
 public static final MemoryModuleType<Object> NEAREST_VISIBLE_LIVING_ENTITIES=new MemoryModuleType<>();
 public static final MemoryModuleType<List<LivingEntity>> NEAREST_LIVING_ENTITIES=new MemoryModuleType<>();
 public static final MemoryModuleType<List<Player>> NEAREST_PLAYERS=new MemoryModuleType<>();
}''',
'net/minecraft/world/entity/ai/behavior/PositionTracker.java':'''package net.minecraft.world.entity.ai.behavior;
import net.minecraft.core.BlockPos;
public interface PositionTracker { BlockPos currentBlockPosition(); }''',
'net/minecraft/world/entity/ai/memory/WalkTarget.java':'''package net.minecraft.world.entity.ai.memory;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
public final class WalkTarget {
 public WalkTarget(BlockPos target,float speed,int completionRange){}
 public PositionTracker getTarget(){return null;}
}''',
'net/minecraft/world/entity/npc/villager/Villager.java':'''package net.minecraft.world.entity.npc.villager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
public final class Villager extends Mob {
 private final Brain<Villager> brain=new Brain<>();
 public Villager(String name,ServerLevel level){super(name,level);}
 public Brain<Villager> getBrain(){return brain;}
}''',
'net/minecraft/world/entity/player/Player.java':'''package net.minecraft.world.entity.player;
import net.minecraft.server.level.ServerLevel;import net.minecraft.world.entity.LivingEntity;import net.minecraft.world.item.ItemStack;import net.minecraft.network.chat.Component;import java.util.*;
public class Player extends LivingEntity {private ItemStack main=new ItemStack(new Object()),off=new ItemStack(new Object()); public final List<String> messages=new ArrayList<>();
public Player(String name,ServerLevel l){super(name,l);}public ItemStack getMainHandItem(){return main;}
public ItemStack getOffhandItem(){return off;}public void setMainHand(Object o){main=new ItemStack(o);}public void setOffhand(Object o){off=new ItemStack(o);}public void sendSystemMessage(Component c){messages.add(c.getString());} }''',
'net/minecraft/server/level/ServerPlayer.java':'''package net.minecraft.server.level;
import net.minecraft.world.entity.player.Player;
public final class ServerPlayer extends Player {
public ServerPlayer(String name,ServerLevel l){super(name,l);}public ServerLevel serverLevel(){return level();}}''',
'dev/freakyfriday/FreakyFriday.java':'''package dev.freakyfriday;public final class FreakyFriday{public static final Ref BOOK=new Ref();
public static final class Ref {private final Object item=new Object();public Object get(){return item;}}}''',
}
for n,txt in S.items():
    file=STUB/n;file.parent.mkdir(parents=True,exist_ok=True);file.write_text(txt+'\n')
harness=STUB/'dev/freakyfriday/BridgeHarness.java'
harness.write_text('''package dev.freakyfriday;
import net.minecraft.core.Holder;import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.attributes.*;import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.*;import net.minecraft.world.InteractionHand;import net.minecraft.world.item.ItemStack;

public final class BridgeHarness {
static int checks;
static void eq(boolean v,String msg){checks++;if(!v)throw new AssertionError(msg);}
static Holder<Attribute> register(String id){return BuiltInRegistries.ATTRIBUTE.register(id);}
static void put(LivingEntity e,String id,double value){e.getAttributes().put(register(id),value);}
static double get(LivingEntity e,String id){return e.getAttributes().getInstance(register(id)).getBaseValue();}
static boolean received(ServerPlayer p,String token){return p.messages.stream().anyMatch(x->x.contains(token));}
public static void main(String[] args){
 ServerLevel world=new ServerLevel("minecraft:overworld");
 ServerPlayer p=new ServerPlayer("Player",world);p.setMainHand(FreakyFriday.BOOK.get());
 LivingEntity cow=new LivingEntity("Cow",world), bat=new LivingEntity("Bat",world);
 for(LivingEntity e:new LivingEntity[]{p,cow,bat}){
    put(e,"minecraft:max_health",20);put(e,"minecraft:movement_speed",.1);put(e,"minecraft:gravity",.06);
 }
 put(cow,"minecraft:movement_speed",.13);put(cow,"minecraft:gravity",.09);
 put(bat,"minecraft:movement_speed",.35);put(bat,"minecraft:gravity",.02);
 eq(AttributeCategorySwapper.availableCategories(cow).get("mobility")==2,"mobility has two values");
 eq(AttributeCategorySwapper.availableCategories(cow).get("vitality")==3,"vitality includes health and absorption");
 FreakyFridayBookItem book=new FreakyFridayBookItem(new net.minecraft.world.item.Item.Properties());
 SwapSessions.select(p,cow); // historical numerical-engine regression, not the new book
 eq(received(p,"Choose an entire category"),"first target selects category");
 SwapSessions.choose(p,"mobility");
 SwapSessions.select(p,bat); // old numerical transaction remains tested in isolation
 eq(get(cow,"minecraft:movement_speed")==.35 && get(cow,"minecraft:gravity")==.02,"entire mobility to cow");
 eq(get(bat,"minecraft:movement_speed")==.13 && get(bat,"minecraft:gravity")==.09,"entire mobility to bat");
 eq(received(p,"Swapped ENTIRE"),"success says category wide");
 // Reversing exchange restores all grouped attributes.
 SwapSessions.select(p,cow);SwapSessions.choose(p,"mobility");SwapSessions.select(p,bat);
 eq(get(cow,"minecraft:movement_speed")==.13 && get(bat,"minecraft:gravity")==.02,"reverse restores stats");
 // Include current health and absorption as vitality values.
 put(cow,"minecraft:max_health",40);put(bat,"minecraft:max_health",16);
 cow.setHealth(23);bat.setHealth(8);cow.setAbsorptionAmount(3);bat.setAbsorptionAmount(1);
 SwapSessions.select(p,cow);SwapSessions.choose(p,"vitality");SwapSessions.select(p,bat);
 eq(get(cow,"minecraft:max_health")==16 && cow.getHealth()==8 && cow.getAbsorptionAmount()==1,"vitality transferred to cow");
 eq(get(bat,"minecraft:max_health")==40 && bat.getHealth()==23 && bat.getAbsorptionAmount()==3,"vitality transferred to bat");
 // Different innate max-health modifiers may make a vitality exchange unsafe.
 // A rollback must restore BOTH recipients, even after a clamped health set.
 LivingEntity tall=new LivingEntity("Tall",world), shorty=new LivingEntity("Shorty",world);
 put(tall,"minecraft:max_health",30);put(shorty,"minecraft:max_health",10);
 tall.setHealth(28);shorty.maxHealthPenalty=5;shorty.setHealth(4);
 String err=AttributeCategorySwapper.exchange(tall,shorty,"vitality");
 eq(err!=null && err.contains("cannot be transferred"),"clamped health triggers whole-category rejection");
 eq(get(tall,"minecraft:max_health")==30 && tall.getHealth()==28 &&
    get(shorty,"minecraft:max_health")==10 && shorty.getHealth()==4,
    "vitality clamp restored both original categories");
 // Permanent maximum-health bonuses must move with the Vitality category,
 // and live health must remain exact after effective maximum-health changes.
 LivingEntity healthy=new LivingEntity("Healthy",world),sturdy=new LivingEntity("Sturdy",world);
 put(healthy,"minecraft:max_health",10);put(sturdy,"minecraft:max_health",30);
 var healthyMax=healthy.getAttributes().getInstance(register("minecraft:max_health"));
 var sturdyMax=sturdy.getAttributes().getInstance(register("minecraft:max_health"));
 AttributeModifier healthyBonus=new AttributeModifier(net.minecraft.resources.Identifier.parse("ff:innate_health"),10,AttributeModifier.Operation.ADD_VALUE);
 healthyMax.addPermanentModifier(healthyBonus);healthy.setHealth(15);sturdy.setHealth(24);
 err=AttributeCategorySwapper.exchange(healthy,sturdy,"vitality");
 eq(err==null,"vitality with permanent max-health bonus succeeds: "+err);
 eq(healthyMax.getBaseValue()==30&&healthyMax.getPermanentModifiers().isEmpty()&&healthy.getHealth()==24,"receiver gains base and live health from other entity");
 eq(sturdyMax.getBaseValue()==10&&sturdyMax.getPermanentModifiers().contains(healthyBonus)&&sturdy.getHealth()==15,"other entity gains permanent max-health modifier and exact live health");
 err=AttributeCategorySwapper.exchange(healthy,sturdy,"vitality");
 eq(err==null&&healthyMax.getPermanentModifiers().contains(healthyBonus)&&healthy.getHealth()==15&&sturdy.getHealth()==24,"vitality modifier reversal is lossless");
 // A different number of registered modded keys must REJECT the whole category.
 put(cow,"dragon:firepower",12);put(bat,"dragon:firepower",2);
 put(cow,"dragon:wingpower",16);
 err=AttributeCategorySwapper.exchange(cow,bat,"modded");
 eq(err!=null && err.contains("Incompatible category"),"reject asymmetry in live game rather than fake an ability");
 eq(err.contains("First entity only: dragon:wingpower"),"asymmetric schema names first-only capability");
 eq(err.contains("second entity only: none"),"asymmetric schema names second-only capability");
 eq(get(cow,"dragon:firepower")==12 && get(bat,"dragon:firepower")==2,"no partial modded exchange");
 put(bat,"dragon:wingpower",5);
 eq(AttributeCategorySwapper.exchange(cow,bat,"modded")==null,"modded full category successful when both compatible");
 eq(get(cow,"dragon:firepower")==2 && get(cow,"dragon:wingpower")==5,"modded category swaps both keys");
 // Complete numerical category must include PERMANENT modifiers, while
 // transient potion/equipment modifiers remain physically with the owner.
 LivingEntity knight=new LivingEntity("Knight",world),guard=new LivingEntity("Guard",world);
 for(LivingEntity e:new LivingEntity[]{knight,guard}) {put(e,"minecraft:armor",3);put(e,"minecraft:armor_toughness",1);}
 var knightArmor=knight.getAttributes().getInstance(register("minecraft:armor"));
 var guardArmor=guard.getAttributes().getInstance(register("minecraft:armor"));
 AttributeModifier knightPermanent=new AttributeModifier(net.minecraft.resources.Identifier.parse("ff:armor_hero"),2,AttributeModifier.Operation.ADD_VALUE);
 AttributeModifier guardPermanent=new AttributeModifier(net.minecraft.resources.Identifier.parse("ff:armor_guard"),4,AttributeModifier.Operation.ADD_VALUE);
 AttributeModifier knightSecond=new AttributeModifier(net.minecraft.resources.Identifier.parse("ff:armor_perk"),.25,AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
 AttributeModifier knightPotion=new AttributeModifier(net.minecraft.resources.Identifier.parse("ff:potion"),1,AttributeModifier.Operation.ADD_VALUE);
 AttributeModifier guardArmorItem=new AttributeModifier(net.minecraft.resources.Identifier.parse("ff:equipment"),3,AttributeModifier.Operation.ADD_VALUE);
 knightArmor.setBaseValue(4);guardArmor.setBaseValue(1);
 knightArmor.addPermanentModifier(knightPermanent);knightArmor.addPermanentModifier(knightSecond);guardArmor.addPermanentModifier(guardPermanent);
 knightArmor.addTransientModifier(knightPotion);guardArmor.addTransientModifier(guardArmorItem);
 eq(Math.abs(knightArmor.getValue()-8.0)<1e-6 && guardArmor.getValue()==8.0,"baseline effective armor counts permanent and transient bonuses");
 err=AttributeCategorySwapper.exchange(knight,guard,"defense");
 eq(err==null,"whole category with permanent modifiers transfers: "+err);
 eq(knightArmor.getPermanentModifiers().contains(guardPermanent)&&!knightArmor.getPermanentModifiers().contains(knightPermanent),"first receives second permanent bonus");
 eq(guardArmor.getPermanentModifiers().contains(knightPermanent)&&!guardArmor.getPermanentModifiers().contains(guardPermanent),"second receives first permanent bonus");
 eq(guardArmor.getPermanentModifiers().contains(knightSecond)&&guardArmor.getPermanentModifiers().size()==2,"second receives complete multi-modifier set");
 eq(Math.abs(knightArmor.getValue()-6)<1e-6 && Math.abs(guardArmor.getValue()-10)<1e-6,"effective values recomputed with received intrinsic and retained transient bonuses");
 eq(knightArmor.getModifiers().contains(knightPotion)&&guardArmor.getModifiers().contains(guardArmorItem),"transient modifiers stay with equipment/effects");
 eq(!knightArmor.getModifiers().contains(guardArmorItem)&&!guardArmor.getModifiers().contains(knightPotion),"transients never leak across category");
 eq(knightArmor.getBaseValue()==1&&guardArmor.getBaseValue()==4,"base values move with permanent modifiers");
 err=AttributeCategorySwapper.exchange(knight,guard,"defense");
 eq(err==null&&knightArmor.getPermanentModifiers().contains(knightPermanent)&&guardArmor.getPermanentModifiers().contains(guardPermanent),"permanent modifiers reverse precisely");
 eq(knightArmor.getPermanentModifiers().contains(knightSecond)&&Math.abs(knightArmor.getValue()-8)<1e-6,"modifier operations reverse with their original owner");
 eq(knightArmor.getBaseValue()==4&&guardArmor.getBaseValue()==1,"base values reverse precisely");
 // Preflight detects a modifier ID that an incoming permanent would collide
 // with on the OTHER mob's currently active transient effect.
 AttributeModifier collisionTransient=new AttributeModifier(knightPermanent.id(),5,AttributeModifier.Operation.ADD_VALUE);
 guardArmor.addTransientModifier(collisionTransient);
 err=AttributeCategorySwapper.exchange(knight,guard,"defense");
 eq(err!=null&&err.contains("Modifier collision"),"reject incoming permanent/transient collision before mutations");
 eq(knightArmor.getPermanentModifiers().contains(knightPermanent)&&guardArmor.getPermanentModifiers().contains(guardPermanent),"collision leaves both permanents intact");
 guardArmor.removeModifier(collisionTransient.id());
 // A failure halfway through the second modifier write must restore both mobs
 // including permanent and transient states.
 guardArmor.failPermanentWrite=true;
 err=AttributeCategorySwapper.exchange(knight,guard,"defense");
 eq(err!=null,"failed modifier write detected");
 eq(knightArmor.getPermanentModifiers().contains(knightPermanent)&&guardArmor.getPermanentModifiers().contains(guardPermanent),"both permanent sets rolled back after injected write failure");
 eq(knightArmor.getModifiers().contains(knightPotion)&&guardArmor.getModifiers().contains(guardArmorItem),"rollback did not strip temporary modifiers");
 // Incoming out-of-range attribute must fail PREFLIGHT before touching either side.
 put(bat,"minecraft:movement_speed",2.0);
 double beforeCow=get(cow,"minecraft:movement_speed");
 err=AttributeCategorySwapper.exchange(cow,bat,"mobility");
 eq(err!=null && err.contains("outside valid range"),"preflight detects clamped incoming values");
 eq(get(cow,"minecraft:movement_speed")==beforeCow && get(bat,"minecraft:movement_speed")==2.0,
    "preflight rejection did not mutate category");
 put(bat,"minecraft:movement_speed",.35);
 // Inject a failure during the second recipient write: the first side must be rolled back.
 double c0=get(cow,"minecraft:gravity"),b0=get(bat,"minecraft:gravity");
 bat.getAttributes().getInstance(register("minecraft:gravity")).failNext=true;
 err=AttributeCategorySwapper.exchange(cow,bat,"mobility");
 eq(err!=null,"injected fault reported");
 eq(get(cow,"minecraft:gravity")==c0 && get(bat,"minecraft:gravity")==b0,"failed exchange rolls back both recipients");
 // Ctrl+S reaches same session entrypoint; clicking a mob can select self as second.
 SwapSessions.select(p,p);SwapSessions.choose(p,"mobility");SwapSessions.select(p,cow);
 eq(get(p,"minecraft:movement_speed")==.13,"self first target receives cow movement");
 SwapSessions.select(p,bat);SwapSessions.choose(p,"mobility");SwapSessions.select(p,p);
 eq(get(p,"minecraft:movement_speed")==.35,"self second target receives bat movement");
 // A dead first selection must cancel instead of swapping stale attributes.
 SwapSessions.select(p,cow);SwapSessions.choose(p,"mobility");cow.kill();SwapSessions.select(p,bat);
 eq(received(p,"no longer alive or loaded"),"dead first target rejected");
 // Dead second entity must be refused as a target.
 SwapSessions.select(p,cow);eq(received(p,"Only living, active entities"),"dead second/first target rejected");
 cow.revive();
 // Reject same target, missing held book; multi-user session separation.
 SwapSessions.select(p,cow);SwapSessions.choose(p,"mobility");SwapSessions.select(p,cow);
 eq(received(p,"must be different"),"same target guarded");SwapSessions.cancel(p);
 p.setMainHand(new Object());SwapSessions.select(p,cow);
 eq(received(p,"Hold the Freaky Friday book"),"book prerequisite");
 ServerPlayer q=new ServerPlayer("Player2",world);q.setMainHand(FreakyFriday.BOOK.get());put(q,"minecraft:max_health",20);put(q,"minecraft:movement_speed",.6);put(q,"minecraft:gravity",.04);
 p.setMainHand(FreakyFriday.BOOK.get());SwapSessions.select(p,cow);SwapSessions.select(q,bat);
 SwapSessions.choose(p,"mobility");SwapSessions.choose(q,"vitality");
 eq(received(p,"Selected ENTIRE Movement & Body") && received(q,"Selected ENTIRE Vitality"),"independent player sessions");
 SwapSessions.cancel(p);SwapSessions.cancel(q);SwapSessions.clearOnLogout(p.getUUID());
 // No stat/ability fake for phase3 signature category.
 eq(!AttributeCategorySwapper.availableCategories(cow).containsKey("signature"),"incomplete signature category hidden");
 System.out.println("PASS BridgeHarness: "+checks+" assertions; real adapter + selection/command logic with synthetic Minecraft API");
}
}
''')
prod=[ROOT/'src/main/java/dev/freakyfriday/core/CategoryExchange.java',ROOT/'src/main/java/dev/freakyfriday/core/PermanentModifier.java',ROOT/'src/main/java/dev/freakyfriday/core/CategoryBundle.java',ROOT/'src/main/java/dev/freakyfriday/core/CategoryDefinitions.java',ROOT/'src/main/java/dev/freakyfriday/core/CategorySchema.java',ROOT/'src/main/java/dev/freakyfriday/core/CategoryOffers.java',ROOT/'src/main/java/dev/freakyfriday/AttributeModifierTransfer.java',ROOT/'src/main/java/dev/freakyfriday/AttributeCategorySwapper.java',ROOT/'src/main/java/dev/freakyfriday/SwapSessions.java',ROOT/'src/main/java/dev/freakyfriday/FreakyFridayBookItem.java',ROOT/'src/main/java/dev/freakyfriday/mind/MindSwapSessions.java']
cmd=['javac','-d',str(OUT)]+list(map(str,STUB.rglob('*.java')))+list(map(str,prod))
subprocess.run(cmd,check=True)
subprocess.run(['java','-ea','-cp',str(OUT),'dev.freakyfriday.BridgeHarness'],check=True)

# Second harness: compile EVERY production Java file with synthetic NeoForge/client APIs.
# This catches missing internal references and most Java source errors, but API signatures
# are synthetic and must NOT be represented as a real NeoForge compile.
FULL={
'org/spongepowered/asm/mixin/Mixin.java':'''package org.spongepowered.asm.mixin;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE)
public @interface Mixin { Class<?>[] value() default {}; String[] targets() default {}; }
''',
'org/objectweb/asm/Opcodes.java':'''package org.objectweb.asm; public interface Opcodes { int GETFIELD=180; int PUTFIELD=181; }''',
'org/spongepowered/asm/mixin/Shadow.java':'''package org.spongepowered.asm.mixin;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD,ElementType.METHOD})
public @interface Shadow {}
''',
'org/spongepowered/asm/mixin/Final.java':'''package org.spongepowered.asm.mixin;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.FIELD)
public @interface Final {}
''',
'org/spongepowered/asm/mixin/Unique.java':'''package org.spongepowered.asm.mixin;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD,ElementType.METHOD})
public @interface Unique {}
''',
'com/llamalad7/mixinextras/injector/wrapmethod/WrapMethod.java':'''package com.llamalad7.mixinextras.injector.wrapmethod;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
public @interface WrapMethod { String[] method(); }
''',
'com/llamalad7/mixinextras/injector/wrapoperation/WrapOperation.java':'''package com.llamalad7.mixinextras.injector.wrapoperation;
import java.lang.annotation.*;
import org.spongepowered.asm.mixin.injection.At;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
public @interface WrapOperation { String[] method(); At at(); }
''',
'com/llamalad7/mixinextras/injector/wrapoperation/Operation.java':'''package com.llamalad7.mixinextras.injector.wrapoperation;
public interface Operation<T> { T call(Object... args); }
''',
'org/spongepowered/asm/mixin/gen/Invoker.java':'''package org.spongepowered.asm.mixin.gen; public @interface Invoker { String value() default ""; }
''',
'org/spongepowered/asm/mixin/gen/Accessor.java':'''package org.spongepowered.asm.mixin.gen; public @interface Accessor { String value() default ""; }
''',
'org/spongepowered/asm/mixin/injection/At.java':'''package org.spongepowered.asm.mixin.injection;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target({ElementType.METHOD,ElementType.ANNOTATION_TYPE})
public @interface At { String value(); String target() default ""; int opcode() default -1; }
''',
'org/spongepowered/asm/mixin/injection/Inject.java':'''package org.spongepowered.asm.mixin.injection;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
public @interface Inject { String[] method(); At at(); boolean cancellable() default false; int require() default -1; }
''',
'org/spongepowered/asm/mixin/injection/Redirect.java':'''package org.spongepowered.asm.mixin.injection;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
public @interface Redirect { String[] method(); At at(); int require() default -1; }
''',
'org/spongepowered/asm/mixin/gen/Invoker.java':'''package org.spongepowered.asm.mixin.gen;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
public @interface Invoker { String value() default ""; }
''',
'org/spongepowered/asm/mixin/injection/callback/CallbackInfo.java':'''package org.spongepowered.asm.mixin.injection.callback;
public class CallbackInfo { public void cancel() {} }
''',
'org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable.java':'''package org.spongepowered.asm.mixin.injection.callback;
public class CallbackInfoReturnable<T> extends CallbackInfo {
 private T value;
 public void setReturnValue(T value){this.value=value;cancel();}
 public T getReturnValue(){return value;}
}
''',
'org/slf4j/Logger.java':'''package org.slf4j;
public interface Logger { default void debug(String message,Object... args) {} default void info(String message,Object... args) {} default void error(String message,Object... args) {} }
''',
'com/mojang/logging/LogUtils.java':'''package com.mojang.logging;
import org.slf4j.Logger;
public final class LogUtils { private static final Logger LOGGER=new Logger(){}; public static Logger getLogger(){return LOGGER;} }
''',
'net/minecraft/world/entity/MoverType.java':'''package net.minecraft.world.entity; public enum MoverType {SELF,PLAYER,PISTON,SHULKER}
''',
'net/minecraft/world/entity/Relative.java':'''package net.minecraft.world.entity; public enum Relative {X,Y,Z,Y_ROT,X_ROT,DELTA_X,DELTA_Y,DELTA_Z,ROTATE_DELTA}
''',
'net/minecraft/world/entity/player/Input.java':'''package net.minecraft.world.entity.player;
public record Input(boolean forward,boolean backward,boolean left,boolean right,boolean jump,boolean shift,boolean sprint) {
 public static final Input EMPTY=new Input(false,false,false,false,false,false,false);
}
''',
'net/minecraft/world/entity/player/Player.java':'''package net.minecraft.world.entity.player;
import net.minecraft.server.level.ServerLevel;import net.minecraft.world.entity.LivingEntity;import net.minecraft.world.item.ItemStack;
public class Player extends LivingEntity {
 private ItemStack main=new ItemStack(new Object()),off=new ItemStack(new Object());
 public Player(String name,ServerLevel l){super(name,l);}public Player(net.minecraft.world.entity.EntityType<? extends LivingEntity> type,net.minecraft.world.level.Level l){super(type,l);}
 public ItemStack getMainHandItem(){return main;}public ItemStack getOffhandItem(){return off;}
 public void setMainHand(Object o){main=new ItemStack(o);}public void setOffhand(Object o){off=new ItemStack(o);}
 public void tick(){super.tick();}public void aiStep(){super.aiStep();}
 public boolean isSpectator(){return false;}
}''',
'net/minecraft/server/level/ServerPlayer.java':'''package net.minecraft.server.level;
import java.util.*;import net.minecraft.world.entity.Entity;import net.minecraft.world.entity.LivingEntity;import net.minecraft.world.entity.player.*;
import net.minecraft.network.chat.Component;
public final class ServerPlayer extends Player {
 public final List<String> messages=new ArrayList<>();private Input last=Input.EMPTY;private Entity camera;
 public boolean failCameraNext;
 public final net.minecraft.server.network.ServerGamePacketListenerImpl connection = new net.minecraft.server.network.ServerGamePacketListenerImpl();
 public ServerPlayer(String name,ServerLevel l){super(name,l);connection.player=this;}public ServerPlayer(net.minecraft.world.entity.EntityType<? extends LivingEntity> t,net.minecraft.world.level.Level l){super(t,l);connection.player=this;}
 public ServerLevel serverLevel(){return (ServerLevel)level();}public void sendSystemMessage(Component c){messages.add(c.getString());}
 public void setLastClientInput(Input input){last=input;}public Input getLastClientInput(){return last;}
 public void setCamera(Entity entity){if(failCameraNext){failCameraNext=false;throw new IllegalStateException("injected camera failure");}camera=entity;}
 public Entity getCamera(){return camera==null?this:camera;}
 public boolean teleportTo(ServerLevel level,double x,double y,double z,Set<net.minecraft.world.entity.Relative> relatives,float yRot,float xRot,boolean resetCamera){return true;}
 public void resetLastActionTime(){}
}''',
'net/minecraft/network/protocol/PacketUtils.java':'''package net.minecraft.network.protocol;
public final class PacketUtils {public static void ensureRunningOnSameThread(Object packet,Object listener,Object level){}}
''',
'net/minecraft/network/protocol/game/ServerboundPlayerInputPacket.java':'''package net.minecraft.network.protocol.game;
import net.minecraft.world.entity.player.Input;
public record ServerboundPlayerInputPacket(Input input){}
''',
'net/minecraft/network/protocol/game/ServerboundAttackPacket.java':'''package net.minecraft.network.protocol.game; public class ServerboundAttackPacket {public int entityId(){return 0;}}
''',
'net/minecraft/network/protocol/game/ServerboundInteractPacket.java':'''package net.minecraft.network.protocol.game;
public class ServerboundInteractPacket {}
''',
'net/minecraft/network/protocol/game/ServerboundPlayerActionPacket.java':'''package net.minecraft.network.protocol.game;
public class ServerboundPlayerActionPacket {
 public enum Action {START_DESTROY_BLOCK,ABORT_DESTROY_BLOCK,STOP_DESTROY_BLOCK,DROP_ALL_ITEMS,DROP_ITEM,RELEASE_USE_ITEM,SWAP_ITEM_WITH_OFFHAND,STAB}
 private Action action=Action.START_DESTROY_BLOCK;
 public Action getAction(){return action;}
}
''',
'net/minecraft/network/protocol/game/ServerboundUseItemOnPacket.java':'''package net.minecraft.network.protocol.game;
public class ServerboundUseItemOnPacket {}
''',
'net/minecraft/network/protocol/game/ServerboundUseItemPacket.java':'''package net.minecraft.network.protocol.game;
public class ServerboundUseItemPacket {}
''',
'net/minecraft/network/protocol/game/ServerboundPlayerCommandPacket.java':'''package net.minecraft.network.protocol.game;
public class ServerboundPlayerCommandPacket {}
''',
'net/minecraft/network/protocol/game/ServerboundSwingPacket.java':'''package net.minecraft.network.protocol.game;
public class ServerboundSwingPacket {}
''',
'net/minecraft/network/protocol/game/ServerboundMovePlayerPacket.java':'''package net.minecraft.network.protocol.game;
public class ServerboundMovePlayerPacket {private float yaw,pitch;public boolean hasRotation(){return true;}public float getYRot(float fallback){return yaw;}public float getXRot(float fallback){return pitch;}}
''',
'net/minecraft/server/network/ServerGamePacketListenerImpl.java':'''package net.minecraft.server.network;
import net.minecraft.server.level.ServerPlayer;import net.minecraft.network.protocol.Packet;import net.minecraft.network.protocol.game.*;
public class ServerGamePacketListenerImpl {public ServerPlayer player;public void resetPosition(){} public void send(Packet<?> packet){}
public void handlePlayerInput(ServerboundPlayerInputPacket packet){} public void handleMovePlayer(ServerboundMovePlayerPacket packet){}
public void handleAttack(ServerboundAttackPacket packet){} public void handleInteract(ServerboundInteractPacket packet){}
public void handlePlayerAction(ServerboundPlayerActionPacket packet){} public void handleUseItemOn(ServerboundUseItemOnPacket packet){}
public void handleUseItem(ServerboundUseItemPacket packet){} public void handlePlayerCommand(ServerboundPlayerCommandPacket packet){}
public void handleAnimate(ServerboundSwingPacket packet){}
}
''','net/minecraft/world/entity/Entity.java':'''package net.minecraft.world.entity;
import java.util.UUID;import java.util.ArrayList;import java.util.List;import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;import net.minecraft.world.phys.*;import net.minecraft.core.BlockPos;
public class Entity {
 public enum Relative {X,Y,Z,Y_ROT,X_ROT}
 private final UUID uuid=UUID.randomUUID();private final ServerLevel level;public final String name;
 public final List<ItemStack> droppedItems=new ArrayList<>();
 public int tickCount;public double xo,yo,zo,xOld,yOld,zOld;public float yRotO,xRotO,xRot;
 public boolean horizontalCollision,verticalCollision;
 private Vec3 position=new Vec3(0,0,0), movement=new Vec3(0,0,0);private float yaw=0;private boolean removed,shift,sprinting,noGravity,onGround;private float fallDistance;
 public Entity(String name,ServerLevel l){this.name=name;level=l;l.add(this);}public UUID getUUID(){return uuid;}public ServerLevel level(){return level;}
 public void tick(){} public boolean isRemoved(){return removed;} public void discard(){removed=true;}
 public Vec3 position(){return position;} public BlockPos blockPosition(){return new BlockPos((int)position.x,(int)position.y,(int)position.z);}
 public AABB getBoundingBox(){return new AABB(position.x-.3,position.y,position.z-.3,position.x+.3,position.y+1.8,position.z+.3);}
 public double getX(){return position.x;}public double getY(){return position.y;}public double getZ(){return position.z;}
 public double getEyeY(){return getY()+1.6;}public float getEyeHeight(){return 1.6f;}public float getBbWidth(){return .6f;}public float getBbHeight(){return 1.8f;}
 public float getYRot(){return yaw;}public void setYRot(float v){yaw=v;}public float getXRot(){return xRot;}public void setXRot(float v){xRot=v;}public void turn(double xo,double yo){setYRot(getYRot()+(float)xo*.15F);setXRot(Math.max(-90.0F,Math.min(90.0F,getXRot()+(float)yo*.15F)));}
 public Vec3 getDeltaMovement(){return movement;}public void setDeltaMovement(Vec3 v){movement=v;}public void setDeltaMovement(double x,double y,double z){movement=new Vec3(x,y,z);}
 public void move(MoverType type,Vec3 amount){position=new Vec3(position.x+amount.x,position.y+amount.y,position.z+amount.z);}
public Object spawnAtLocation(net.minecraft.server.level.ServerLevel level,ItemStack stack){droppedItems.add(stack);return stack;}
 public void absSnapTo(double x,double y,double z,float yRot,float xRot){position=new Vec3(x,y,z);yaw=yRot;this.xRot=xRot;}
 public void setNoGravity(boolean value){noGravity=value;}public boolean isNoGravity(){return noGravity;}
 public void setOnGround(boolean value){onGround=value;}public boolean onGround(){return onGround;}
 public void resetFallDistance(){fallDistance=0.0f;}
 public void setShiftKeyDown(boolean value){shift=value;}public boolean isShiftKeyDown(){return shift;}
 public void setSprinting(boolean value){sprinting=value;}public boolean isSprinting(){return sprinting;}
 public Component getDisplayName(){return Component.literal(name);}
}''',
'net/minecraft/world/entity/ai/attributes/Attributes.java':'''package net.minecraft.world.entity.ai.attributes;
import net.minecraft.core.Holder;import net.minecraft.core.registries.BuiltInRegistries;
public final class Attributes {public static final Holder<Attribute> MOVEMENT_SPEED=BuiltInRegistries.ATTRIBUTE.register("minecraft:movement_speed");}
''',
'net/minecraft/world/entity/LivingEntity.java':'''package net.minecraft.world.entity;
import java.util.*;import net.minecraft.server.level.ServerLevel;import net.minecraft.world.level.Level;
import net.minecraft.world.entity.ai.attributes.*;import net.minecraft.core.registries.BuiltInRegistries;import net.minecraft.core.Holder;
import net.minecraft.world.InteractionHand;import net.minecraft.world.item.ItemStack;
public class LivingEntity extends Entity {
 public float xxa,yya,zza,yHeadRot,yBodyRot;
 private final AttributeMap attrs=new AttributeMap();private float health=20,absorption=0;private boolean alive=true,jumping,usingItem,blocking;
 public float maxHealthPenalty=0;private final EnumMap<EquipmentSlot,ItemStack> equipment=new EnumMap<>(EquipmentSlot.class);
 private InteractionHand usedHand=InteractionHand.MAIN_HAND;private ItemStack useItem=ItemStack.EMPTY;private int useRemaining;
 public boolean isAlive(){return alive;}public void kill(){alive=false;}public void revive(){alive=true;}
 public LivingEntity(String name,ServerLevel l){super(name,l);}
 protected LivingEntity(EntityType<? extends LivingEntity> type,Level level){super("mixin",(ServerLevel)level);}
 public AttributeMap getAttributes(){return attrs;}public AttributeInstance getAttribute(Holder<Attribute> attribute){return attrs.getInstance(attribute);}
 public double getAttributeValue(Holder<Attribute> attribute){AttributeInstance instance=attrs.getInstance(attribute);return instance==null?0.0:instance.getValue();}
 public float getYHeadRot(){return yHeadRot;}public void setYHeadRot(float value){yHeadRot=value;}public void setYBodyRot(float value){yBodyRot=value;}public float getFlyingSpeed(){return 0.1f;}
 public void tick(){super.tick();aiStep();}public void aiStep(){}
 public int swingCalls;public void swing(InteractionHand hand){swingCalls++;}public void swing(InteractionHand hand,boolean sendToEntity){swingCalls++;}
 public boolean hasLineOfSight(Entity target){return target!=null&&target.level()==level();}
 public void setJumping(boolean value){jumping=value;}public boolean isJumping(){return jumping;}
 public ItemStack getItemBySlot(EquipmentSlot slot){return equipment.getOrDefault(slot,ItemStack.EMPTY);}
 public void setItemSlot(EquipmentSlot slot,ItemStack stack){equipment.put(slot,stack==null?ItemStack.EMPTY:stack);}
 public ItemStack getItemInHand(InteractionHand hand){return getItemBySlot(hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);}
 public void setItemInHand(InteractionHand hand,ItemStack stack){setItemSlot(hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND,stack);}
 public boolean isUsingItem(){return usingItem;}public InteractionHand getUsedItemHand(){return usedHand;}
 public ItemStack getUseItem(){return useItem;}public int getUseItemRemainingTicks(){return useRemaining;}
 public int getTicksUsingItem(){return usingItem?Math.max(0,useItem.getCount()-useRemaining):0;}
 public float getTicksUsingItem(float partialTick){return getTicksUsingItem()+partialTick;}
 public void startUsingItem(InteractionHand hand){usedHand=hand;useItem=getItemInHand(hand);usingItem=!useItem.isEmpty();useRemaining=useItem.getCount();}
 public void stopUsingItem(){usingItem=false;useItem=ItemStack.EMPTY;useRemaining=0;}
 public void releaseUsingItem(){stopUsingItem();}
 public boolean isBlocking(){return blocking;}public ItemStack getItemBlockingWith(){return blocking?useItem:null;}
 public float getHealth(){return health;}public void setHealth(float value){health=Math.max(0,Math.min(value,getMaxHealth()));}
 public float getMaxHealth(){var h=attrs.getInstance(BuiltInRegistries.ATTRIBUTE.register("minecraft:max_health"));return h==null?20:(float)h.getValue()-maxHealthPenalty;}
 public float getAbsorptionAmount(){return absorption;}public void setAbsorptionAmount(float value){absorption=value;}
}''',
'net/minecraft/server/level/ServerChunkCache.java':'''package net.minecraft.server.level;
import dev.freakyfriday.mind.MindBodyContext;
public class ServerChunkCache {public Object lastViewCenter;
 public void move(ServerPlayer player){lastViewCenter=MindBodyContext.bodyFor(player);}
}
''',
'net/minecraft/server/level/ServerLevel.java':'''package net.minecraft.server.level;
import net.minecraft.world.entity.Entity;import net.minecraft.world.entity.player.Player;import net.minecraft.resources.Identifier;import java.util.*;import net.minecraft.world.level.Level;
public final class ServerLevel extends Level {public record Dimension(Identifier identifier){} private final Dimension dim;private final Map<UUID,Entity> entities=new HashMap<>();
private long time=0; private final ServerChunkCache chunkSource=new ServerChunkCache(); public long getGameTime(){return time;}public ServerChunkCache getChunkSource(){return chunkSource;}public void tick(){++time;}
public ServerLevel(String id){dim=new Dimension(new Identifier(id));}public Dimension dimension(){return dim;}public boolean isClientSide(){return false;}public void add(Entity e){entities.put(e.getUUID(),e);}
public Entity getEntity(UUID id){return entities.get(id);}
public Entity getEntityOrPart(int id){return null;}
public Iterable<Entity> getAllEntities(){return entities.values();}
public java.util.List<Entity> getEntities(Entity except,net.minecraft.world.phys.AABB bounds,java.util.function.Predicate<? super Entity> selector){
return entities.values().stream().filter(e->e!=except).filter(selector).toList();
} }''',
'net/minecraft/world/entity/monster/zombie/Zombie.java':'''package net.minecraft.world.entity.monster.zombie;
import net.minecraft.server.level.ServerLevel;import net.minecraft.world.entity.Mob;
public class Zombie extends Mob {public Zombie(String name,ServerLevel level){super(name,level);}}
''',
'net/minecraft/world/entity/monster/Creeper.java':'''package net.minecraft.world.entity.monster;
import net.minecraft.server.level.ServerLevel;import net.minecraft.world.entity.Mob;
public class Creeper extends Mob {private float swelling; public Creeper(String name,ServerLevel level){super(name,level);}
public void ignite(){} public boolean isIgnited(){return false;} public void setSwellDir(int direction){} public int getSwellDir(){return 0;} public float getSwelling(float partialTick){return swelling;}
}
''',
'net/minecraft/world/entity/Mob.java':'''package net.minecraft.world.entity;
import net.minecraft.server.level.ServerLevel;import net.minecraft.world.entity.ai.control.*;
import net.minecraft.world.entity.ai.navigation.PathNavigation;import net.minecraft.world.entity.ai.sensing.Sensing;
import dev.freakyfriday.mind.LivingEntityTickInvoker;
public class Mob extends LivingEntity implements LivingEntityTickInvoker {
 private final EntityType<Mob> type=new EntityType<>("test:mob");
 public final net.minecraft.world.entity.ai.goal.GoalSelector goalSelector=new net.minecraft.world.entity.ai.goal.GoalSelector();
 public final net.minecraft.world.entity.ai.goal.GoalSelector targetSelector=new net.minecraft.world.entity.ai.goal.GoalSelector();
 private final PathNavigation navigation=new PathNavigation();private final MoveControl move=new MoveControl();
 private final LookControl look=new LookControl();private final JumpControl jump=new JumpControl(this);private final Sensing sensing=new Sensing();
 private float speed;
 public Mob(String name,ServerLevel level){super(name,level);}public EntityType<Mob> getType(){return type;}
 public int concreteTickCalls;public void tick(){concreteTickCalls++;jump.tick();super.tick();}public void freakyfriday$invokeLivingEntityTick(){super.tick();}public PathNavigation getNavigation(){return navigation;}public MoveControl getMoveControl(){return move;}
 public LookControl getLookControl(){return look;}public JumpControl getJumpControl(){return jump;}public Sensing getSensing(){return sensing;}
 public void setZza(float v){zza=v;}public void setXxa(float v){xxa=v;}public void setYya(float v){yya=v;}public void setSpeed(float v){speed=v;setZza(v);}
 public float getZza(){return zza;}public float getXxa(){return xxa;}public float getSpeed(){return speed;}
  public boolean isNoAi(){return false;}
 private LivingEntity target;
 public LivingEntity getTarget(){return target;}
 public void setTarget(LivingEntity target){this.target=target;}
 public boolean canAttack(LivingEntity target){return target!=null&&target.isAlive();}
 public boolean isWithinMeleeAttackRange(LivingEntity target){return true;}
 public int attackCalls;public boolean attackResult=true;
 public boolean doHurtTarget(ServerLevel level,Entity target){attackCalls++;return attackResult;}

}''',
'net/minecraft/world/entity/ai/goal/GoalSelector.java':'''package net.minecraft.world.entity.ai.goal;
import java.util.*;import java.util.function.Predicate;
public class GoalSelector {
 private final List<Goal> goals=new ArrayList<>();
 public void addGoal(int priority,Goal goal){goals.add(goal);}
 public void removeAllGoals(Predicate<Goal> predicate){goals.removeIf(predicate);}
 public void tick(){} public void tickRunningGoals(boolean tickAll){}
}
''',
'net/minecraft/world/entity/ai/navigation/PathNavigation.java':'''package net.minecraft.world.entity.ai.navigation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Path;
public class PathNavigation {
 public void tick(){} public void stop(){}
 public boolean isInProgress(){return false;}
 public Path createPath(BlockPos target,int accuracy){return null;}
}
''',
'net/minecraft/world/entity/ai/navigation/FlyingPathNavigation.java':'''package net.minecraft.world.entity.ai.navigation; public class FlyingPathNavigation extends PathNavigation {}
''',
'net/minecraft/world/entity/ai/control/MoveControl.java':'''package net.minecraft.world.entity.ai.control;
public class MoveControl {
 public double wantedX,wantedY,wantedZ,wantedSpeed;
 public boolean wanted;
 public void tick(){}
 public void setWait(){wanted=false;}
 public boolean hasWanted(){return wanted;}
 public void setWantedPosition(double x,double y,double z,double speed){
  wantedX=x;wantedY=y;wantedZ=z;wantedSpeed=speed;wanted=true;
 }
}''',
'net/minecraft/world/entity/FlyingMob.java':'''package net.minecraft.world.entity; import net.minecraft.server.level.ServerLevel; public abstract class FlyingMob extends Mob { public FlyingMob(ServerLevel level){super("flying",level);} }
''',
'net/minecraft/world/entity/ai/control/LookControl.java':'''package net.minecraft.world.entity.ai.control;
public class LookControl {
 private int lookAtCooldown;
 public void tick(){}
 public void setLookAt(double x,double y,double z){lookAtCooldown=2;}
 public boolean isLookingAtTarget(){return lookAtCooldown>0;}
}
''',
'net/minecraft/world/entity/ai/control/JumpControl.java':'''package net.minecraft.world.entity.ai.control;
import net.minecraft.world.entity.Mob;
public class JumpControl {private final Mob mob;private boolean jump;
 public JumpControl(Mob mob){this.mob=mob;}
 public void jump(){jump=true;}
 public void tick(){if(mob!=null)mob.setJumping(jump);jump=false;}
}
''',
'net/minecraft/world/entity/ai/sensing/Sensing.java':'''package net.minecraft.world.entity.ai.sensing; public class Sensing {}
''',
'net/minecraft/world/level/LevelReader.java':'''package net.minecraft.world.level;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
public interface LevelReader {
 <T extends Entity> List<T> getEntitiesOfClass(Class<T> type,AABB bounds,Predicate<? super T> predicate);
}''',
'net/minecraft/world/level/Level.java':'''package net.minecraft.world.level;
import net.minecraft.world.level.border.WorldBorder;import net.minecraft.world.phys.AABB;import net.minecraft.world.entity.Entity;import java.util.List;import java.util.function.Predicate;
public class Level implements LevelReader {public <T extends Entity> List<T> getEntitiesOfClass(Class<T> type,AABB bounds,Predicate<? super T> predicate){return List.of();}
 public <T extends Entity> List<T> getEntities(net.minecraft.world.level.entity.EntityTypeTest<Entity,T> type,AABB bounds,Predicate<? super T> predicate){return List.of();}
 public List<Entity> getEntities(Entity except,AABB bounds,Predicate<? super Entity> predicate){return List.of();}public net.minecraft.world.level.block.state.BlockState getBlockState(net.minecraft.core.BlockPos pos){return new net.minecraft.world.level.block.state.BlockState();}public Object dimension(){return null;}public boolean isClientSide(){return false;}public WorldBorder getWorldBorder(){return new WorldBorder();}}
''',
'net/minecraft/world/level/block/state/BlockState.java':'''package net.minecraft.world.level.block.state; public class BlockState { public boolean isAir(){return false;} }''',
'net/minecraft/world/level/border/WorldBorder.java':'''package net.minecraft.world.level.border;
import net.minecraft.core.BlockPos;
public class WorldBorder {public boolean isWithinBounds(BlockPos pos){return true;}}
''',
'net/minecraft/world/phys/Vec3.java':'''package net.minecraft.world.phys; public class Vec3 {
 public static final Vec3 ZERO=new Vec3(0,0,0);
 public final double x,y,z;
 public Vec3(double x,double y,double z){this.x=x;this.y=y;this.z=z;}
 public Vec3 subtract(Vec3 other){return new Vec3(x-other.x,y-other.y,z-other.z);}
}
''',
'net/minecraft/world/phys/AABB.java':'''package net.minecraft.world.phys; public record AABB(double minX,double minY,double minZ,double maxX,double maxY,double maxZ) { public AABB inflate(double amount){return new AABB(minX-amount,minY-amount,minZ-amount,maxX+amount,maxY+amount,maxZ+amount);} }
''',
'net/minecraft/core/BlockPos.java':'''package net.minecraft.core; public record BlockPos(int x,int y,int z) { public BlockPos below(){return new BlockPos(x,y-1,z);} }
''',
'net/minecraft/world/entity/EquipmentSlot.java':'''package net.minecraft.world.entity;
public enum EquipmentSlot {MAINHAND,OFFHAND,FEET,LEGS,CHEST,HEAD,BODY,SADDLE}
''',
'net/minecraft/world/entity/EntityType.java':'''package net.minecraft.world.entity;
public final class EntityType<T extends LivingEntity>{
 public static final EntityType<LivingEntity> PLAYER=new EntityType<>("player");
 public final String name;public EntityType(String name){this.name=name;}
}
''',
'net/minecraft/world/entity/EntityTypes.java':'''package net.minecraft.world.entity;
public final class EntityTypes { public static final EntityType<LivingEntity> PLAYER=EntityType.PLAYER; }
''',
'net/neoforged/neoforge/event/entity/EntityAttributeModificationEvent.java':'''package net.neoforged.neoforge.event.entity;
import java.util.*;import net.minecraft.core.Holder;import net.minecraft.world.entity.*;import net.minecraft.world.entity.ai.attributes.*;
public class EntityAttributeModificationEvent {
public final Map<EntityType<? extends LivingEntity>,Map<Holder<Attribute>,Double>> types=new LinkedHashMap<>();
private final java.util.List<EntityType<? extends LivingEntity>> initialTypes;
public int additions;
public EntityAttributeModificationEvent(){initialTypes=List.of();}
public EntityAttributeModificationEvent(Map<EntityType<? extends LivingEntity>,Map<Holder<Attribute>,Double>> initial){
  types.putAll(initial);initialTypes=List.copyOf(initial.keySet());
}
public void type(EntityType<? extends LivingEntity> type,Holder<Attribute> attr,double value){types.computeIfAbsent(type,k->new LinkedHashMap<>()).put(attr,value);}
public java.util.List<EntityType<? extends LivingEntity>> getTypes(){return initialTypes;}
public boolean has(EntityType<? extends LivingEntity> type,Holder<Attribute> attribute){return types.getOrDefault(type,Map.of()).containsKey(attribute);}
public void add(EntityType<? extends LivingEntity> type,Holder<Attribute> attribute){add(type,attribute,attribute.value().getDefaultValue());}
public void add(EntityType<? extends LivingEntity> type,Holder<Attribute> attribute,double value){
  if(has(type,attribute))throw new IllegalArgumentException("duplicate attr");
  additions++;types.computeIfAbsent(type,k->new LinkedHashMap<>()).put(attribute,value);
}
}
''',
'net/neoforged/bus/api/IEventBus.java':'''package net.neoforged.bus.api;
import java.util.function.Consumer;
public interface IEventBus {default <T> void addListener(Consumer<T> cb) {}}''',
'net/neoforged/bus/api/SubscribeEvent.java':'''package net.neoforged.bus.api;
import java.lang.annotation.*;@Retention(RetentionPolicy.RUNTIME)@Target(ElementType.METHOD)
public @interface SubscribeEvent {}''',
'net/neoforged/api/distmarker/Dist.java':'''package net.neoforged.api.distmarker;public enum Dist{CLIENT,DEDICATED_SERVER}''',
'net/neoforged/fml/common/Mod.java':'''package net.neoforged.fml.common;
import java.lang.annotation.*;@Target(ElementType.TYPE) @Retention(RetentionPolicy.RUNTIME)
public @interface Mod{String value();}''',
'net/neoforged/fml/common/EventBusSubscriber.java':'''package net.neoforged.fml.common;
import java.lang.annotation.*;import net.neoforged.api.distmarker.Dist;
@Target(ElementType.TYPE) @Retention(RetentionPolicy.RUNTIME)
public @interface EventBusSubscriber{String modid();Dist value();}''',
'net/neoforged/neoforge/common/NeoForge.java':'''package net.neoforged.neoforge.common;
public class NeoForge {public static final Bus EVENT_BUS=new Bus();public static class Bus{public void register(Class<?> c){}}}''',
'net/neoforged/neoforge/event/BuildCreativeModeTabContentsEvent.java':'''package net.neoforged.neoforge.event;
import net.minecraft.resources.*;import net.neoforged.neoforge.registries.DeferredItem;
public class BuildCreativeModeTabContentsEvent{public ResourceKey getTabKey(){return new ResourceKey(Identifier.withDefaultNamespace("tools_and_utilities"));}
public void accept(DeferredItem<?> book){}}''',
'net/minecraft/resources/ResourceKey.java':'''package net.minecraft.resources;public record ResourceKey(Identifier identifier) {}''',
'net/neoforged/neoforge/registries/DeferredItem.java':'''package net.neoforged.neoforge.registries;
public final class DeferredItem<T>{private final T item;public DeferredItem(T v){item=v;}public T get(){return item;}}''',
'net/neoforged/neoforge/registries/DeferredRegister.java':'''package net.neoforged.neoforge.registries;
import java.util.function.Function;import net.neoforged.bus.api.IEventBus;import net.minecraft.world.item.Item;
public class DeferredRegister{public static Items createItems(String modid){return new Items();}
public static class Items{public <T extends Item> DeferredItem<T> registerItem(String name,Function<Item.Properties,T> factory){return new DeferredItem<>(factory.apply(new Item.Properties()));}
public void register(IEventBus bus){}}}''',
'net/minecraft/server/MinecraftServer.java':'''package net.minecraft.server;
import net.minecraft.server.level.ServerLevel;import java.util.List;
public class MinecraftServer {public Iterable<ServerLevel> getAllLevels(){return List.of(new ServerLevel("minecraft:overworld"));}}
''',
'net/minecraft/commands/CommandSourceStack.java':'''package net.minecraft.commands;
import net.minecraft.server.level.ServerLevel;import net.minecraft.world.phys.Vec3;import net.minecraft.server.permissions.PermissionSet;
public class CommandSourceStack {
 public Vec3 getPosition(){return new Vec3(0,0,0);}
 public ServerLevel getLevel(){return new ServerLevel("minecraft:overworld");}
 public net.minecraft.server.MinecraftServer getServer(){return new net.minecraft.server.MinecraftServer();}
 public PermissionSet permissions(){return permission->true;}
}
''',
'net/minecraft/commands/Commands.java':'''package net.minecraft.commands;
import java.util.function.*;import net.minecraft.server.level.ServerPlayer;import net.minecraft.network.chat.Component;import net.minecraft.server.permissions.PermissionSet;
public class Commands{public static Builder literal(String name){return new Builder();}
public static Builder argument(String name,Object type){return new Builder();}
public static class Context{public Source getSource(){return new Source();}}
public static class Source extends CommandSourceStack {public ServerPlayer getPlayerOrException(){return null;}public PermissionSet permissions(){return p->true;}
public net.minecraft.world.phys.Vec3 getPosition(){return new net.minecraft.world.phys.Vec3(0,0,0);}
public net.minecraft.server.level.ServerLevel getLevel(){return new net.minecraft.server.level.ServerLevel("minecraft:overworld");}
public void sendFailure(Component message){}public void sendSuccess(Supplier<Component> message,boolean broadcast){}}
@FunctionalInterface public interface Action{int run(Context ctx) throws Exception;}
public static class Builder{public Builder then(Builder child){return this;}public Builder executes(Action action){return this;}
public Builder requires(Predicate<Source> predicate){return this;}}}''',
'net/minecraft/server/permissions/Permission.java':'''package net.minecraft.server.permissions;
public interface Permission { record HasCommandLevel(PermissionLevel level) implements Permission {} }
''',
'net/minecraft/server/permissions/PermissionLevel.java':'''package net.minecraft.server.permissions;
public enum PermissionLevel { ALL, MODERATORS, GAMEMASTERS, ADMINS, OWNERS }
''',
'net/minecraft/server/permissions/PermissionSet.java':'''package net.minecraft.server.permissions;
public interface PermissionSet { boolean hasPermission(Permission permission); }
''',
'net/minecraft/commands/arguments/EntityArgument.java':'''package net.minecraft.commands.arguments;
import net.minecraft.commands.Commands;import net.minecraft.world.entity.Entity;
public final class EntityArgument {public static Object entity(){return new Object();}
public static Entity getEntity(Commands.Context ctx,String name){return null;}}''',
'com/mojang/brigadier/arguments/StringArgumentType.java':'''package com.mojang.brigadier.arguments;
public final class StringArgumentType {public static Object word(){return new Object();}
public static String getString(Object ctx,String name){return "mobility";}}''',
'net/neoforged/neoforge/event/RegisterCommandsEvent.java':'''package net.neoforged.neoforge.event;
import net.minecraft.commands.Commands;
public final class RegisterCommandsEvent{public Dispatcher getDispatcher(){return new Dispatcher();}
public static class Dispatcher{public void register(Commands.Builder b){}}}''',
'net/neoforged/neoforge/event/entity/player/PlayerEvent.java':'''package net.neoforged.neoforge.event.entity.player;
import net.minecraft.world.entity.player.Player;
public class PlayerEvent{public static class PlayerLoggedOutEvent{public Player getEntity(){return null;}}}''',
'com/mojang/blaze3d/platform/InputConstants.java':'''package com.mojang.blaze3d.platform;
public final class InputConstants{public enum Type{KEYSYM}}''',
'org/lwjgl/glfw/GLFW.java':'''package org.lwjgl.glfw;public class GLFW{public static final int GLFW_KEY_S=83;}''',
'net/neoforged/neoforge/client/settings/KeyConflictContext.java':'''package net.neoforged.neoforge.client.settings;public enum KeyConflictContext{IN_GAME}''',
'net/neoforged/neoforge/client/settings/KeyModifier.java':'''package net.neoforged.neoforge.client.settings;public enum KeyModifier{CONTROL}''',
'net/minecraft/client/KeyMapping.java':'''package net.minecraft.client;
import com.mojang.blaze3d.platform.InputConstants;import net.neoforged.neoforge.client.settings.*;
public class KeyMapping {public enum Category {MISC}private boolean clicked;
public final KeyModifier modifier;public final int key;
public KeyMapping(String name,KeyConflictContext ctx,KeyModifier modifier,InputConstants.Type type,int key,Category category){this.modifier=modifier;this.key=key;}
public void trigger(){clicked=true;}public boolean consumeClick(){boolean v=clicked;clicked=false;return v;}
public net.minecraft.network.chat.Component getTranslatedKeyMessage(){return net.minecraft.network.chat.Component.literal(display);}
public String display="Ctrl+S";}''',
'net/neoforged/neoforge/client/event/RegisterKeyMappingsEvent.java':'''package net.neoforged.neoforge.client.event;
import net.minecraft.client.KeyMapping;
public class RegisterKeyMappingsEvent{public KeyMapping registered;public void register(KeyMapping b){registered=b;}}''',
'net/neoforged/neoforge/client/event/ClientTickEvent.java':'''package net.neoforged.neoforge.client.event;public class ClientTickEvent{public static class Post{}}''',
'net/neoforged/neoforge/event/entity/player/PlayerInteractEvent.java':'''package net.neoforged.neoforge.event.entity.player;
import net.minecraft.world.InteractionResult;import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
public class PlayerInteractEvent {
 public static class EntityInteract {
  private final Player player;private final Entity target;private boolean canceled;
  private InteractionResult result;
  public EntityInteract(Player player,Entity target){this.player=player;this.target=target;}
  public Player getEntity(){return player;}
  public Entity getTarget(){return target;}
  public void setCanceled(boolean value){canceled=value;}
  public boolean isCanceled(){return canceled;}
  public void setCancellationResult(InteractionResult value){result=value;}
  public InteractionResult getCancellationResult(){return result;}
 }
}
''',

'dev/freakyfriday/ClientPossessionLookHarness.java':'''package dev.freakyfriday;
import dev.freakyfriday.mind.ClientPossessionLookRouter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
public final class ClientPossessionLookHarness {
 static int checks;
 static void ok(boolean v,String m){checks++;if(!v)throw new AssertionError(m);}
 static void eq(double a,double b,String m){ok(Math.abs(a-b)<1.0e-6,m+" expected="+b+" actual="+a);}
 public static void main(String[] args){
  Minecraft minecraft=Minecraft.getInstance();
  LocalPlayer account=new LocalPlayer();
  Mob bat=new Mob("Bat",new ServerLevel("minecraft:overworld"));
  minecraft.player=account;
  minecraft.setCameraEntity(bat);
  ok(ClientPossessionLookRouter.route(account,10.0,-6.0),
    "local mouse turn is consumed by non-player Mob camera");
  eq(bat.getYRot(),1.5,"positive horizontal mouse delta retains vanilla yaw direction");
  eq(bat.getXRot(),-0.9,"negative vertical mouse delta retains vanilla pitch direction");
  eq(bat.yHeadRot,1.5,"camera head yaw follows mouse look immediately");
  eq(bat.yBodyRot,1.5,"camera body yaw follows mouse look immediately");
  eq(account.getYRot(),0.0,"account yaw remains independent from possessed camera");
  eq(account.getXRot(),0.0,"account pitch remains independent from possessed camera");
  ok(!ClientPossessionLookRouter.route(bat,20.0,20.0),
    "camera Mob turn falls through without recursive routing");

  ok(ClientPossessionLookRouter.route(account,-4.0,4.0),
    "subsequent mouse deltas continue routing to the same Mob camera");
  eq(bat.getYRot(),0.9,"negative horizontal mouse delta decreases yaw from its prior value");
  eq(bat.getXRot(),-0.3,"positive vertical mouse delta increases pitch from its prior value");
  eq(account.getYRot(),0.0,"updated camera yaw still does not rotate account");
  eq(account.getXRot(),0.0,"updated camera pitch still does not rotate account");

  bat.setXRot(89.0f);
  ok(ClientPossessionLookRouter.route(account,0.0,20.0),
    "vertical-only mouse input routes to the Mob camera");
  eq(bat.getXRot(),90.0,"camera pitch is clamped to the vanilla upper limit");
  eq(account.getXRot(),0.0,"clamped camera pitch still does not rotate the account");

  minecraft.setCameraEntity(new net.minecraft.world.entity.player.Player(
    "PlayerCamera",new ServerLevel("minecraft:overworld")));
  ok(!ClientPossessionLookRouter.route(account,10.0,10.0),
    "non-Mob camera entities keep vanilla mouse handling");
  minecraft.setCameraEntity(bat);
  account.spectator=true;
  ok(!ClientPossessionLookRouter.route(account,10.0,10.0),
    "spectator accounts do not route mouse input into a stale Mob camera");
  account.spectator=false;

  minecraft.setCameraEntity(account);
  ok(!ClientPossessionLookRouter.route(account,20.0,20.0),
    "ordinary player camera retains vanilla mouse handling");
  minecraft.setCameraEntity(bat);
  minecraft.player=null;
  ok(!ClientPossessionLookRouter.route(account,20.0,20.0),
    "router safely declines when no local account exists");
  System.out.println("PASS ClientPossessionLookHarness: "+checks
    +" checks; mouse yaw/pitch, camera head/body alignment, independent account rotation and normal-camera fallback");
}
}''',
'net/minecraft/client/Minecraft.java':'''package net.minecraft.client;
import net.minecraft.world.entity.Entity;import net.minecraft.client.player.LocalPlayer;import net.minecraft.network.chat.Component;
public class Minecraft {private static final Minecraft SELF=new Minecraft();public net.minecraft.client.player.LocalPlayer player;public Object screen;private Entity camera;
public GUI gui=new GUI();
public static Minecraft getInstance(){return SELF;}
public Entity getCameraEntity(){return camera!=null?camera:player;}
public void setCameraEntity(Entity value){camera=value;}
public static class GUI{public HUD hud=new HUD();public Object screen(){return Minecraft.getInstance().screen;}}
public static class HUD{public void setOverlayMessage(Component msg,boolean actionbar){if(Minecraft.getInstance().player!=null)Minecraft.getInstance().player.hints.add(msg.getString());}}
public static class LocalPlayer extends net.minecraft.client.player.LocalPlayer {public LocalPlayer(){super();}}
}''',
'net/minecraft/client/player/LocalPlayer.java':'''package net.minecraft.client.player;
import java.util.*;import net.minecraft.server.level.ServerLevel;import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;import net.minecraft.network.chat.Component;
public class LocalPlayer extends Player {
 public boolean spectator;
 public boolean isSpectator(){return spectator;}
 public static class Connection{public final List<String> commands=new ArrayList<>();public void sendCommand(String command){commands.add(command);}}
 public final Connection connection=new Connection();
 public ItemStack main=new ItemStack(new Object()),off=new ItemStack(new Object());
 public final List<String> hints=new ArrayList<>();
 public LocalPlayer(){super("Client",new ServerLevel("minecraft:overworld"));}
 public ItemStack getMainHandItem(){return main;}public ItemStack getOffhandItem(){return off;}
 public void displayClientMessage(Component msg,boolean actionbar){hints.add(msg.getString());}
}
''',
}
for n,txt in FULL.items():
    file=STUB/n;file.parent.mkdir(parents=True,exist_ok=True);file.write_text(txt+'\n')
(STUB/'dev/freakyfriday/PortabilityHarness.java').write_text('''package dev.freakyfriday;
import net.minecraft.world.entity.*;import net.minecraft.world.entity.ai.attributes.*;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.*;
public class PortabilityHarness {
static int checks;
static void ok(boolean b,String msg){checks++;if(!b)throw new AssertionError(msg);}
public static void main(String[] args){
 var registry=BuiltInRegistries.ATTRIBUTE;
 var health=registry.register("minecraft:max_health");var armor=registry.register("minecraft:armor");
 var absorption=registry.register("minecraft:max_absorption");var oxygen=registry.register("minecraft:oxygen_bonus");
 var knockback=registry.register("minecraft:knockback_resistance");var toughness=registry.register("minecraft:armor_toughness");
 var explosion=registry.register("minecraft:explosion_knockback_resistance");
 var waypointReceive=registry.register("minecraft:waypoint_receive_range");
 var waypointTransmit=registry.register("minecraft:waypoint_transmit_range");
 var followRange=registry.register("minecraft:follow_range");
 var flight=registry.register("minecraft:flying_speed");var modded=registry.register("othermod:dragon_rage");
 var cow=new EntityType<LivingEntity>("cow"); var skeleton=new EntityType<LivingEntity>("skeleton");
 var event=new EntityAttributeModificationEvent();
 event.type(cow,health,10);event.type(cow,armor,7);
 event.type(skeleton,health,20);event.type(skeleton,flight,1);
 event= new EntityAttributeModificationEvent(event.types);
 PortableAttributes.addToEntityTypes(event);
 for(var type:new EntityType[]{cow,skeleton}){
   for(var attribute:new net.minecraft.core.Holder[]{health,armor,absorption,oxygen,knockback,toughness,explosion,waypointReceive,waypointTransmit,followRange,flight,modded})
     ok(event.has(type,attribute),type.name+" missing a registered attribute slot");
 }
 ok(event.has(skeleton,flight),"existing native flight stat remains present");
 ok(event.has(cow,flight),"the physical body has a default flight-speed slot for any controller that queries it");
 ok(event.types.get(cow).get(flight)==0.0,"missing flight speed uses its declared default and does not grant flying behavior");
 ok(event.has(cow,followRange),"cow exposes follow_range for any native target goal");
 ok(event.has(EntityTypes.PLAYER,followRange),"player body exposes follow_range for an NPC target goal");
 ok(event.has(EntityTypes.PLAYER,waypointReceive),"player has a waypoint receive range for ServerPlayer chunk tracking");
 ok(event.has(EntityTypes.PLAYER,waypointTransmit),"player has a waypoint transmit range");
 ok(event.types.get(EntityTypes.PLAYER).get(waypointReceive)==6.0E7,"player receive range preserves the vanilla 60-million-block default");
 ok(event.types.get(EntityTypes.PLAYER).get(waypointTransmit)==6.0E7,"player transmit range preserves the vanilla 60-million-block default");
 ok(event.types.get(cow).get(armor)==7.0,"native creature armor was preserved");
 // Simulate TWO spawned creatures built from different native type suppliers.
 // These initially differed by five defensive attributes, and that difference
 // is genuinely filled by the registered event BEFORE the instances spawn.
 var world = new net.minecraft.server.level.ServerLevel("minecraft:overworld");
 var a=new LivingEntity("Cow",world);var b=new LivingEntity("Skeleton",world);
 for(var x:event.types.get(cow).entrySet())a.getAttributes().put(x.getKey(),x.getValue());
 for(var x:event.types.get(skeleton).entrySet())b.getAttributes().put(x.getKey(),x.getValue());
 a.setHealth(8);b.setHealth(17);a.setAbsorptionAmount(2);b.setAbsorptionAmount(0);
 b.getAttributes().getInstance(explosion).setBaseValue(.55);
 ok(AttributeCategorySwapper.availableCategories(a).get("defense")==4,"defense on augmented cow is complete");
 ok(AttributeCategorySwapper.availableCategories(b).get("defense")==4,"defense on augmented skeleton is complete");
 String error=AttributeCategorySwapper.exchange(a,b,"defense");
 ok(error==null,"cross-species whole Defense category succeeds: "+error);
 ok(a.getAttributes().getInstance(armor).getBaseValue()==0,"cow received skeleton armor");
 ok(a.getAttributes().getInstance(explosion).getBaseValue()==.55,"cow received skeleton explosion resistance");
 ok(b.getAttributes().getInstance(armor).getBaseValue()==7,"skeleton received cow's native armor");
 ok(b.getAttributes().getInstance(explosion).getBaseValue()==0,"skeleton received cow explosion resistance");
 ok(AttributeCategorySwapper.exchange(a,b,"defense")==null,"reverse whole Defense succeeds");
 ok(a.getAttributes().getInstance(armor).getBaseValue()==7,"reverse restored original armor");
 ok(a.getAttributes().getInstance(explosion).getBaseValue()==0,"reverse restored original knockback");
 error=AttributeCategorySwapper.exchange(a,b,"vitality");
 ok(error==null,"cross-species whole Vitality succeeds: "+error);
 ok(a.getAttributes().getInstance(health).getBaseValue()==20 && a.getHealth()==17,"cow gains skeleton vitality");
 ok(b.getAttributes().getInstance(health).getBaseValue()==10 && b.getHealth()==8,"skeleton gains cow vitality");
 ok(a.getAbsorptionAmount()==0 && b.getAbsorptionAmount()==2,"current absorption swapped with whole category");
 ok(AttributeCategorySwapper.exchange(a,b,"vitality")==null,"reverse whole Vitality succeeds");
 error=AttributeCategorySwapper.exchange(a,b,"mobility");
 ok(error==null,"whole mobility schema is available to both bodies: "+error);
 ok(a.getAttributes().getInstance(flight).getBaseValue()==1.0,"native flight-speed value transfers without adding flight behavior");
 error=AttributeCategorySwapper.exchange(a,b,"modded");
 ok(error==null,"registered modded attribute is also available on both bodies: "+error);
 int additions=event.additions;
 PortableAttributes.addToEntityTypes(event);
 ok(additions==event.additions,"event hook must be idempotent");
 System.out.println("PASS PortabilityHarness: "+checks+" checks; complete registered attribute schema, native value preservation, player goal-query slots and idempotence");
}
}''')
(STUB/'dev/freakyfriday/FreakyFriday.java').unlink()
# The synthetic harness excludes the real input bridge because its
# movement/head-rotation API depends on the full 26.2 entity fields. Other
# production classes still reference that bridge, so provide a compile-only
# no-op stand-in here; the Gradle server test exercises the real implementation.
(STUB/'dev/freakyfriday/mind/PlayerInputBridge.java').write_text('''package dev.freakyfriday.mind;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;
public final class PlayerInputBridge {
 public static void begin(ServerPlayer player,Mob body){}
 public static void capture(ServerPlayer player,Input input){}
 public static void captureLook(ServerPlayer player,float yaw,float pitch){}
 public static void clear(UUID playerId){}
 public static void tickControlledMob(Mob body){}
 public static boolean shouldTickMoveControl(Mob body){return false;}
 public static Vec3 movementIntent(ServerPlayer player){return Vec3.ZERO;}
}
''')
# Full source compile from project, no fake project class.
# The real NeoForge CI build compiles network codecs and native Screen classes.
# They must not be passed to the legacy headless harness whose fake APIs do not
# implement actual packet serialization, GUI rendering or client registration.
for sentinel in ('NativeBrainSwap.java','MindExchangeRuntime.java'):
    sentinel_file = STUB/'dev/freakyfriday/mind'/sentinel
    if sentinel_file.exists():
        sentinel_file.unlink()
real_api_only = {'NativeBrainSwap.java', 'GoalMindRuntime.java', 'GoalSelectorState.java', 'DebugPlayerPossession.java',
                 'CategoryPickerPayload.java','CategoryPickerNetworking.java','CategoryPickerScreen.java','ClientCategoryPickerNetworking.java',
                 # These hooks use real 26.2 inherited fields/methods, Mixin field
                 # redirection and ASM/jspecify APIs. Their signatures are
                 # validated by the actual Gradle/NeoForge compile, not our
                 # intentionally incomplete headless Minecraft stubs.
                 'LivingEntityAiStepBodyBridgeMixin.java',
                 'MeleeAttackGoalProbeMixin.java',
                 'LivingEntityBodyContextMixin.java','LookControlBodyContextMixin.java',
                 'MobBodyServicesMixin.java','MobGoalSelectorAccessMixin.java','HudPossessionHealthMixin.java','PossessedLocalPlayerRenderMixin.java',
                  'PlayerPossessionState.java','BodyInventoryRegistry.java',
                  'PlayerPossessionTickMixin.java','ServerPlayerPossessionCameraMixin.java',
                  'ServerPlayerPossessionPacketMixin.java','PlayerListPossessionMixin.java',
                  'EntityRemovalInvoker.java','InventoryScreenPossessionPreviewMixin.java',
                  'ClientSetCameraPacketProbeMixin.java',
                  'ClientboundSetCameraPacketAccessor.java',
                  'BrainBehaviorRegistryAccessMixin.java','MoveToTargetSinkStateAccessMixin.java',
                  'PathNavigationOwnerAccessMixin.java','MoveToTargetSinkPathProbeMixin.java',
                  'ServerPlayerSurrogateInventoryMixin.java','ConnectedPossessionProbe.java',
                  'ChunkMapTrackedEntitySelfPairingMixin.java',
                 # Client startup diagnostics are validated by the real 26.2 compile;
                 # the synthetic headless stubs intentionally omit GUI/Quick Play APIs.
                 'ClientGameLoadProbeMixin.java','QuickPlayConnectProbeMixin.java',
                 'QuickPlayConnectScreenProbeMixin.java'}
# Compile the real PlayerInputBridge against the API stubs: its movement,
# look and species-tick behavior is explicitly exercised by PlayerPossessionHarness.
input_bridge_stub = STUB/'dev/freakyfriday/mind'/'PlayerInputBridge.java'
if input_bridge_stub.exists():
    input_bridge_stub.unlink()
all_prod=[p for p in (ROOT/'src/main/java').rglob('*.java') if p.name not in real_api_only] + list((ROOT/'src/platform/minecraft-26.2/java').rglob('*.java'))
full_cmd=['javac','-d',str(OUT)]+list(map(str,STUB.rglob('*.java')))+list(map(str,all_prod))
full_result=subprocess.run(full_cmd,text=True,capture_output=True)
if full_result.returncode:
    print("FULL JAVAC STDOUT:\\n"+full_result.stdout)
    print("FULL JAVAC STDERR:\\n"+full_result.stderr)
    raise SystemExit(full_result.returncode)
# Run the same simulation against the full mod class, not the surrogate book registrar.
subprocess.run(['java','-ea','-cp',str(OUT),'dev.freakyfriday.BridgeHarness'],check=True)
subprocess.run(['java','-ea','-cp',str(OUT),'dev.freakyfriday.PortabilityHarness'],check=True)
# Validate the EVENT path used before a villager's trading or an animal's feeding
# interaction could consume the right-click. The original Item handler is only a
# fallback when a foreign integration bypasses the event pipeline.
(STUB/'dev/freakyfriday/BookInteractionHarness.java').write_text('''package dev.freakyfriday;
import net.minecraft.server.level.*;import net.minecraft.world.entity.*;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.freakyfriday.mind.MindSwapSessions;
public class BookInteractionHarness {
 static int checks;
 static void ok(boolean x,String what){checks++;if(!x)throw new AssertionError(what);}
 static boolean received(ServerPlayer p,String phrase){
  return p.messages.stream().anyMatch(s->s.contains(phrase));
 }
 public static void main(String[] args) {
  ServerLevel w=new ServerLevel("minecraft:overworld");
  ServerPlayer p=new ServerPlayer("Player",w);p.setMainHand(FreakyFriday.BOOK.get());
  LivingEntity villager=new LivingEntity("Villager",w),cow=new LivingEntity("Cow",w);
  var armor=BuiltInRegistries.ATTRIBUTE.register("minecraft:armor");
  villager.getAttributes().put(armor,8);
  cow.getAttributes().put(armor,2);
  var first=new PlayerInteractEvent.EntityInteract(p,villager);
  BookInteractions.onInteract(first);
  ok(first.isCanceled()&&first.getCancellationResult()==InteractionResult.SUCCESS,
     "book consumes normal mob actions");
  ok(received(p,"First body:"),"first body selected without category menu");
  var second=new PlayerInteractEvent.EntityInteract(p,cow);
  BookInteractions.onInteract(second);
  ok(second.isCanceled(),"second click consumes normal interaction");
  ok(received(p,"This pairing is not a Mob-to-Mob or NPC-to-authenticated-Player exchange."),
     "generic LivingEntity fixtures are refused; production Mob/player pairs use the real exchange runtime");
  ok(villager.getAttributes().getInstance(armor).getBaseValue()==8
      && cow.getAttributes().getInstance(armor).getBaseValue()==2,
     "body stats are not silently exchanged alongside minds");

  // This harness cannot validate native AI. It only verifies that a rejected
  // test sentinel leaves the two-click selection available for another target.
  w.tick();
  LivingEntity anotherVillager=new LivingEntity("Villager",w);
  BookInteractions.onInteract(new PlayerInteractEvent.EntityInteract(p,villager));
  BookInteractions.onInteract(new PlayerInteractEvent.EntityInteract(p,anotherVillager));
  ok(received(p,"This pairing is not a Mob-to-Mob or NPC-to-authenticated-Player exchange."),
     "selection remains usable after rejecting a non-Mob test fixture");

  p.setMainHand(new Object());
  var noBook=new PlayerInteractEvent.EntityInteract(p,villager);
  BookInteractions.onInteract(noBook);
  ok(!noBook.isCanceled(),"normal interactions unaffected without book");
  p.setOffhand(FreakyFriday.BOOK.get());
  w.tick();
  var offhand=new PlayerInteractEvent.EntityInteract(p,villager);
  BookInteractions.onInteract(offhand);
  ok(offhand.isCanceled(),"offhand book selects before vanilla actions");
  ok(received(p,"First body:"),"offhand selection reaches server");

  long selections=p.messages.stream().filter(x->x.contains("First body:")).count();
  BookInteractions.onInteract(new PlayerInteractEvent.EntityInteract(p,villager));
  new FreakyFridayBookItem(new net.minecraft.world.item.Item.Properties())
      .interactLivingEntity(new net.minecraft.world.item.ItemStack(FreakyFriday.BOOK.get()),p,villager,
          net.minecraft.world.InteractionHand.OFF_HAND);
  ok(p.messages.stream().filter(x->x.contains("First body:")).count()==selections,
     "same-tick duplicate callbacks are deduplicated");
  w.tick();
  BookInteractions.onInteract(new PlayerInteractEvent.EntityInteract(p,villager));
  ok(received(p,"DIFFERENT second body"),"real subsequent click reaches active session");
  MindSwapSessions.cancel(p);
  w.tick();
  BookInteractions.onInteract(new PlayerInteractEvent.EntityInteract(p,villager));
  ok(p.messages.stream().filter(x->x.contains("First body:")).count()==selections+1,
     "after cancellation a new first body can be selected");
  MindSwapSessions.cancel(p);

  var nonliving=new PlayerInteractEvent.EntityInteract(p,new Entity("Minecart",w));
  BookInteractions.onInteract(nonliving);
  ok(!nonliving.isCanceled(),"nonliving entities unaffected");
  var client=new net.minecraft.world.entity.player.Player("ClientReplica",w);
  client.setMainHand(FreakyFriday.BOOK.get());
  var clientOnly=new PlayerInteractEvent.EntityInteract(client,cow);
  int serverMessagesBefore=p.messages.size();
  BookInteractions.onInteract(clientOnly);
  ok(clientOnly.isCanceled()&&clientOnly.getCancellationResult()==InteractionResult.SUCCESS,
     "client consumes predicted vanilla mob interaction after packet dispatch");
  ok(p.messages.size()==serverMessagesBefore,"client-side click does not mutate server selection state");
  System.out.println("PASS BookInteractionHarness: "+checks
    +" assertions; two-click mind workflow, whole-swap refusal, dedup, no-book and offhand");
 }
}
''')
subprocess.run(['javac','-cp',str(OUT),'-d',str(OUT),str(STUB/'dev/freakyfriday/BookInteractionHarness.java')],check=True)
subprocess.run(['java','-ea','-cp',str(OUT),'dev.freakyfriday.BookInteractionHarness'],check=True)

# The former possession harness tested the 0.13.x borrowed-player model.
# R0.14 has a different physical entity lifecycle and must be exercised against
# real 26.2 ServerPlayer/ServerLevel classes by the dedicated-server fixture.
# Keep the synthetic suite focused on the mind/body ledger and assert the
# required architecture here; do not simulate entity insertion with fake APIs.
player_state = (ROOT/'src/main/java/dev/freakyfriday/mind/PlayerPossessionState.java').read_text()
assert 'new ServerPlayer(' in player_state
assert 'level.removePlayerImmediately(account' in player_state
assert 'level.addNewPlayer(surrogate)' in player_state
assert 'connection.player != account' in player_state
assert 'account.getUUID().equals(surrogate.getUUID())' in player_state
assert 'account.setUUID(' not in player_state
assert 'account.setId(' not in player_state
assert 'freakyfriday$unsetRemoved' in player_state
assert 'BodyInventoryRegistry.syncFromAccount' in player_state
packet_source = (ROOT/'src/main/java/dev/freakyfriday/mixin/ServerPlayerPossessionPacketMixin.java').read_text()
assert 'method = "tickPlayer"' in packet_source
assert 'ServerPlayer;doTick()V' in packet_source
assert 'surrogate.doTick()' in packet_source
surrogate_inventory = (ROOT/'src/main/java/dev/freakyfriday/mixin/ServerPlayerSurrogateInventoryMixin.java').read_text()
assert 'PlayerPossessionState.isSurrogate(player)' in surrogate_inventory
assert 'broadcastChanges()' in surrogate_inventory
print("PASS SurrogateBodySourceContract: separate ServerPlayer object/UUID, account removed from level, original connection identity retained, reversible reinsertion")

(STUB/'dev/freakyfriday/ClientKeyHarness.java').write_text('''package dev.freakyfriday;
import net.minecraft.client.*;import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.settings.KeyModifier;
public class ClientKeyHarness{
public static void main(String[] args) throws Exception{
 Minecraft mc=Minecraft.getInstance();mc.player=new Minecraft.LocalPlayer();
 var registration=new RegisterKeyMappingsEvent();ClientBindings.registerKeys(registration);
 if(registration.registered==null||registration.registered.modifier!=KeyModifier.CONTROL||registration.registered.key!=83)
     throw new AssertionError("Ctrl+S default not registered");
 mc.player.main=new net.minecraft.world.item.ItemStack(FreakyFriday.BOOK.get());
 ClientBindings.tick(new ClientTickEvent.Post());
 if(mc.player.hints.isEmpty()||!mc.player.hints.get(0).contains("Ctrl+S"))throw new AssertionError("missing actionbar hint");
 for(int i=0;i<400;i++)ClientBindings.tick(new ClientTickEvent.Post());
 if(mc.player.hints.size()!=1)throw new AssertionError("book hint should not repeat while continuously held");
 // The hint must report a remapped key instead of hardcoding Ctrl+S.
 registration.registered.display="Alt+R";
 for(int i=0;i<201;i++)ClientBindings.tick(new ClientTickEvent.Post());
 if(!mc.player.hints.get(mc.player.hints.size()-1).contains("Alt+R"))throw new AssertionError("remapped hint not updated");
 if(mc.player.hints.size()!=2)throw new AssertionError("key remap should trigger exactly one new hint");
 registration.registered.trigger();ClientBindings.tick(new ClientTickEvent.Post());
 if(!mc.player.connection.commands.contains("freakyfriday self")) throw new AssertionError("Ctrl+S did not select self");
 mc.player.connection.commands.clear();mc.player.main=new net.minecraft.world.item.ItemStack(new Object());
 ClientBindings.tick(new ClientTickEvent.Post());
 mc.player.main=new net.minecraft.world.item.ItemStack(FreakyFriday.BOOK.get());
 ClientBindings.tick(new ClientTickEvent.Post());
 if(mc.player.hints.size()!=3)throw new AssertionError("re-equipping the book should show the hint again");
 mc.player.main=new net.minecraft.world.item.ItemStack(new Object());
 registration.registered.trigger();ClientBindings.tick(new ClientTickEvent.Post());
 if(!mc.player.connection.commands.isEmpty())throw new AssertionError("shortcut active without book");
 mc.player=null; ClientBindings.tick(new ClientTickEvent.Post());
 mc.player=new Minecraft.LocalPlayer();mc.player.main=new net.minecraft.world.item.ItemStack(FreakyFriday.BOOK.get());
 ClientBindings.tick(new ClientTickEvent.Post());
 if(mc.player.hints.isEmpty())throw new AssertionError("new client session hint missing");
 System.out.println("PASS ClientKeyHarness: mapping, remappable hint, self command, no-book guard, reconnect");
}
}''')
subprocess.run(['javac','-cp',str(OUT),'-d',str(OUT),str(STUB/'dev/freakyfriday/ClientKeyHarness.java')],check=True)
subprocess.run(['java','-ea','-cp',str(OUT),'dev.freakyfriday.ClientKeyHarness'],check=True)
subprocess.run(['javac','-cp',str(OUT),'-d',str(OUT),str(STUB/'dev/freakyfriday/ClientPossessionLookHarness.java')],check=True)
subprocess.run(['java','-ea','-cp',str(OUT),'dev.freakyfriday.ClientPossessionLookHarness'],check=True)
print('PASS full-source synthetic API compilation ('+str(len(all_prod))+' production Java files); NOT a real NeoForge build')
