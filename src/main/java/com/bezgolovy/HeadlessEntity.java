package com.bezgolovy;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.attributes.AttributeModifierMap;
import net.minecraft.entity.ai.attributes.Attributes;
import net.minecraft.entity.monster.MonsterEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particles.ParticleTypes;
import net.minecraft.potion.EffectInstance;
import net.minecraft.potion.Effects;
import net.minecraft.util.DamageSource;
import net.minecraft.util.Hand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.server.ServerWorld;

import java.util.UUID;

public class HeadlessEntity extends MonsterEntity {
    public enum Mode { STALK, ATTACK, WATCH }

    private Mode mode = Mode.STALK;
    private UUID targetId;
    private int age;
    private int lookedAt;
    private int cooldown;

    public HeadlessEntity(EntityType<? extends HeadlessEntity> type, World world) {
        super(type, world);
        setItemSlot(EquipmentSlotType.MAINHAND, new ItemStack(Items.IRON_AXE));
        setDropChance(EquipmentSlotType.MAINHAND, 0.0F);
        setPersistenceRequired();
        maxUpStep = 1.0F;
    }

    public static AttributeModifierMap.MutableAttribute attributes() {
        return MonsterEntity.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 80.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D)
                .add(Attributes.ATTACK_DAMAGE, 1.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    public void setup(ServerPlayerEntity player, Mode newMode) {
        targetId = player.getUUID();
        mode = newMode;
        setNoAi(newMode != Mode.ATTACK);
        face(player);
    }

    public Mode getMode() {
        return mode;
    }

    private void face(PlayerEntity p) {
        float yaw = (float) (Math.atan2(p.getZ() - getZ(), p.getX() - getX()) * 180.0D / Math.PI) - 90.0F;
        yRot = yaw;
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide || !isAlive()) return;

        // после перезагрузки мира старые Безголовые исчезают
        ServerPlayerEntity p = targetId == null ? null
                : ((ServerWorld) level).getServer().getPlayerList().getPlayer(targetId);
        if (p == null || !p.isAlive() || p.level != level || distanceTo(p) > 128) {
            remove();
            return;
        }
        age++;

        if (mode == Mode.WATCH) {
            face(p);
            if (age > 10 && !p.isSleeping()) vanish(false);
        } else if (mode == Mode.STALK) {
            face(p);
            if (isLookedAtBy(p)) lookedAt++;
            if (distanceTo(p) < 7 || lookedAt > 40 || age > 900) vanish(lookedAt > 40);
        } else {
            chase(p);
        }
    }

    private void chase(ServerPlayerEntity p) {
        if (cooldown > 0) cooldown--;
        if (age > 1200 || p.isCreative() || p.isSpectator()) {
            vanish(true);
            return;
        }
        if (age % 10 == 0) getNavigation().moveTo(p, 1.0D);
        getLookControl().setLookAt(p, 30.0F, 30.0F);

        // застрял или игрок убежал: появляется у него за спиной
        if (age % 100 == 0 && (distanceTo(p) > 14 || !World_.sees((ServerWorld) level, p, blockPosition()))) {
            BlockPos spot = World_.findSpot((ServerWorld) level, p, 6, 12, World_.BEHIND, false, false);
            if (spot != null) {
                moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, yRot, 0);
                getNavigation().stop();
                playSound(SoundEvents.ENDERMAN_TELEPORT, 0.6F, 0.4F);
            }
        }

        if (cooldown == 0 && distanceTo(p) < 2.2F && World_.sees((ServerWorld) level, p, blockPosition())) {
            cooldown = 25;
            swing(Hand.MAIN_HAND);
            doHurtTarget(p);
        }
    }

    private boolean isLookedAtBy(ServerPlayerEntity p) {
        net.minecraft.util.math.vector.Vector3d view = p.getViewVector(1.0F).normalize();
        net.minecraft.util.math.vector.Vector3d to = new net.minecraft.util.math.vector.Vector3d(
                getX() - p.getX(), getY() + 1.0D - p.getEyeY(), getZ() - p.getZ()).normalize();
        return view.dot(to) > 0.97D && World_.sees((ServerWorld) level, p, blockPosition());
    }

    public void vanish(boolean scare) {
        ServerWorld world = (ServerWorld) level;
        world.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.8, getZ(), 30, 0.2, 0.5, 0.2, 0.01);
        if (scare) {
            world.playSound(null, blockPosition(), SoundEvents.AMBIENT_CAVE, SoundCategory.HOSTILE, 2.0F, 0.6F);
            ServerPlayerEntity p = world.getServer().getPlayerList().getPlayer(targetId);
            if (p != null) p.addEffect(new EffectInstance(Effects.BLINDNESS, 40, 0));
        }
        remove();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level.isClientSide && mode != Mode.ATTACK && source.getEntity() instanceof PlayerEntity) {
            vanish(true);
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level.isClientSide) {
            Haunt.broadcastChat((ServerWorld) level, "нельзя убить то, у чего нет головы");
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // не мешает лечь спать
    public boolean isPreventingPlayerRest(PlayerEntity player) {
        return false;
    }
}
