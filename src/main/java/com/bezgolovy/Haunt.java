package com.bezgolovy;

import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.HorizontalBlock;
import net.minecraft.command.CommandSource;
import net.minecraft.command.Commands;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Direction;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ChatType;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.server.FMLServerStoppingEvent;

import java.util.*;
import java.util.function.Consumer;

/** "Режиссёр" хоррора: решает, что и когда происходит. */
@Mod.EventBusSubscriber(modid = Bezgolovy.ID)
public class Haunt {
    private static final Random RND = new Random();
    private static final Map<UUID, HeadlessEntity> ACTIVE = new HashMap<>();
    private static final Set<UUID> SLEEPERS = new HashSet<>();
    private static final List<Task> TASKS = new ArrayList<>();

    private static final String[] CHAT = {
            "я приду", "топор уже наточен", "зря вы это сделали", "почему ты не оглядываешься?",
            "отдай голову", "я за стеной", "ты меня видел", "ильхам"
    };

    private static class Task {
        int ticks;
        final Runnable action;

        Task(int ticks, Runnable action) {
            this.ticks = ticks;
            this.action = action;
        }
    }

    private static CompoundNBT data(PlayerEntity p) {
        CompoundNBT root = p.getPersistentData();
        CompoundNBT d = root.getCompound(PlayerEntity.PERSISTED_NBT_TAG);
        root.put(PlayerEntity.PERSISTED_NBT_TAG, d);
        return d;
    }

    private static long day(ServerPlayerEntity p) {
        return p.getLevel().getServer().overworld().getDayTime() / 24000L + 1;
    }

    private static double attackChance(ServerPlayerEntity p) {
        long day = day(p);
        double base = day == 1 ? 0.03 : day <= 3 ? 0.08 : Math.min(0.30, 0.12 + 0.02 * (day - 3));
        return Math.min(0.5, base + data(p).getInt("bzAnger") * 0.04);
    }

    private static boolean busy(ServerPlayerEntity p) {
        HeadlessEntity e = ACTIVE.get(p.getUUID());
        return e != null && e.isAlive() && e.level == p.level;
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayerEntity)) return;
        ServerPlayerEntity p = (ServerPlayerEntity) e.player;
        if (p.isSpectator() || !p.isAlive()) return;

        if (p.isSleeping()) {
            if (SLEEPERS.add(p.getUUID()) && RND.nextFloat() < 0.4F) watchSleeper(p);
            return;
        }
        if (SLEEPERS.remove(p.getUUID()) && RND.nextFloat() < 0.2F) {
            signNear(p, "Я СМОТРЕЛ", "КАК ТЫ", "СПИШЬ");
        }

        if (p.tickCount % 20 != 0) return;
        CompoundNBT d = data(p);
        if (!d.contains("bzTimer")) {
            d.putInt("bzTimer", 60 + RND.nextInt(60)); // первый визит уже в первый день
            return;
        }
        int timer = d.getInt("bzTimer") - 1;
        if (timer <= 0) {
            randomEvent(p);
            int min = Bezgolovy.MIN_DELAY.get();
            int max = Math.max(min, Bezgolovy.MAX_DELAY.get());
            timer = min + RND.nextInt(max - min + 1);
        }
        d.putInt("bzTimer", timer);
    }

    private static void randomEvent(ServerPlayerEntity p) {
        if (busy(p)) return;
        if (RND.nextDouble() < attackChance(p) && attack(p)) return;
        int r = RND.nextInt(100);
        if (r < 35) stalk(p);
        else if (r < 55) signNear(p, World_.randomText());
        else if (r < 70) structure(p);
        else if (r < 82) chat(p);
        else if (r < 90) knock(p);
        else if (r < 96) darkness(p);
        else if (day(p) < 2 || !breakBed(p)) stalk(p);
    }

    private static HeadlessEntity spawn(ServerPlayerEntity p, double x, double y, double z, HeadlessEntity.Mode mode) {
        HeadlessEntity old = ACTIVE.get(p.getUUID());
        if (old != null && old.isAlive()) old.remove();
        ServerWorld level = p.getLevel();
        HeadlessEntity e = Bezgolovy.HEADLESS.get().create(level);
        if (e == null) return null;
        e.moveTo(x, y, z, 0, 0);
        e.setup(p, mode);
        level.addFreshEntity(e);
        ACTIVE.put(p.getUUID(), e);
        return e;
    }

    private static boolean spawnAt(ServerPlayerEntity p, BlockPos pos, HeadlessEntity.Mode mode) {
        return pos != null && spawn(p, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, mode) != null;
    }

    private static boolean stalk(ServerPlayerEntity p) {
        ServerWorld level = p.getLevel();
        BlockPos pos = World_.findSpot(level, p, 18, 40, World_.FRONT, true, true);
        if (pos == null) pos = World_.findSpot(level, p, 8, 20, World_.FRONT, true, true); // шахты
        if (pos == null) pos = World_.findSpot(level, p, 8, 20, World_.BEHIND, true, true);
        return spawnAt(p, pos, HeadlessEntity.Mode.STALK);
    }

    private static boolean attack(ServerPlayerEntity p) {
        if (p.isCreative()) return false;
        BlockPos pos = World_.findSpot(p.getLevel(), p, 10, 22, World_.BEHIND, false, false);
        if (!spawnAt(p, pos, HeadlessEntity.Mode.ATTACK)) return false;
        sound(p, pos, net.minecraft.util.SoundEvents.ENDERMAN_STARE, 0.5F);
        return true;
    }

    private static void watchSleeper(ServerPlayerEntity p) {
        BlockPos bed = p.getSleepingPos().orElse(null);
        if (bed == null) return;
        BlockState state = p.getLevel().getBlockState(bed);
        if (!(state.getBlock() instanceof BedBlock)) return;
        Direction feet = state.getValue(HorizontalBlock.FACING).getOpposite();
        for (int i = 2; i <= 3; i++) {
            BlockPos pos = bed.relative(feet, i);
            if (p.getLevel().getBlockState(pos).getCollisionShape(p.getLevel(), pos).isEmpty()
                    && p.getLevel().getBlockState(pos.above()).getCollisionShape(p.getLevel(), pos.above()).isEmpty()) {
                spawnAt(p, pos, HeadlessEntity.Mode.WATCH);
                return;
            }
        }
        // места нет: стоит прямо на кровати
        BlockPos foot = bed.relative(feet);
        spawn(p, foot.getX() + 0.5, foot.getY() + 0.6, foot.getZ() + 0.5, HeadlessEntity.Mode.WATCH);
    }

    private static void signNear(ServerPlayerEntity p, String... text) {
        BlockPos pos = World_.findSpot(p.getLevel(), p, 4, 12, World_.BEHIND, false, false);
        if (pos == null) return;
        World_.sign(p.getLevel(), p, pos, text);
        sound(p, pos, SoundEvents.WOOD_PLACE, 0.6F);
    }

    private static void structure(ServerPlayerEntity p) {
        BlockPos pos = World_.findSpot(p.getLevel(), p, 18, 36, World_.BEHIND, false, false);
        if (pos != null) World_.structure(p.getLevel(), p, pos);
    }

    private static void sound(ServerPlayerEntity p, BlockPos pos, net.minecraft.util.SoundEvent s, float pitch) {
        p.getLevel().playSound(null, pos, s, SoundCategory.HOSTILE, 1.5F, pitch);
    }

    /** Шаги за спиной, стук в дверь, открытые двери. */
    private static void knock(ServerPlayerEntity p) {
        ServerWorld level = p.getLevel();
        BlockPos c = p.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-10, -3, -10), c.offset(10, 3, 10))) {
            BlockState s = level.getBlockState(pos);
            if (s.getBlock() instanceof DoorBlock && !s.getValue(DoorBlock.OPEN)) {
                BlockPos door = pos.immutable();
                sound(p, door, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.6F);
                later(50, () -> {
                    BlockState now = level.getBlockState(door);
                    if (now.getBlock() instanceof DoorBlock) {
                        level.setBlock(door, now.setValue(DoorBlock.OPEN, true), 10);
                        sound(p, door, SoundEvents.WOODEN_DOOR_OPEN, 0.5F);
                    }
                });
                return;
            }
        }
        BlockPos behind = World_.findSpot(level, p, 3, 6, World_.BEHIND, false, false);
        if (behind == null) return;
        for (int i = 0; i < 4; i++) {
            later(i * 9, () -> sound(p, behind, SoundEvents.GRAVEL_STEP, 0.7F));
        }
    }

    /** Гасит (выбивает) факелы рядом. */
    private static void darkness(ServerPlayerEntity p) {
        ServerWorld level = p.getLevel();
        BlockPos c = p.blockPosition();
        int broken = 0;
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-9, -4, -9), c.offset(9, 4, 9))) {
            BlockState s = level.getBlockState(pos);
            if (s.getBlock() == Blocks.TORCH || s.getBlock() == Blocks.WALL_TORCH) {
                level.destroyBlock(pos.immutable(), true);
                if (++broken >= 4) break;
            }
        }
        sound(p, c, SoundEvents.AMBIENT_CAVE, 0.5F);
    }

    private static boolean breakBed(ServerPlayerEntity p) {
        if (!Bezgolovy.BREAK_BEDS.get()) return false;
        ServerWorld level = p.getLevel();
        BlockPos bed = p.getRespawnPosition();
        if (bed == null || !level.dimension().equals(p.getRespawnDimension()) || !level.isLoaded(bed)) return false;
        if (!(level.getBlockState(bed).getBlock() instanceof BedBlock) || bed.distSqr(p.blockPosition()) < 100) return false;
        level.destroyBlock(bed, true);
        World_.sign(level, p, bed, "ЗРЯ ВЫ", "ЭТО", "СДЕЛАЛИ");
        sound(p, p.blockPosition(), SoundEvents.AMBIENT_CAVE, 0.7F);
        return true;
    }

    private static void broadcast(ServerWorld level, StringTextComponent text) {
        level.getServer().getPlayerList().broadcastMessage(text, ChatType.SYSTEM, Util.NIL_UUID);
    }

    public static void broadcastChat(ServerWorld level, String text) {
        broadcast(level, new StringTextComponent("<Ilkham> " + text));
    }

    private static void yellow(ServerWorld level, String text) {
        level.getServer().getPlayerList().broadcastMessage(
                new StringTextComponent(text).withStyle(TextFormatting.YELLOW), ChatType.SYSTEM, Util.NIL_UUID);
    }

    private static void chat(ServerPlayerEntity p) {
        ServerWorld level = p.getLevel();
        yellow(level, "Ilkham joined the game");
        later(80 + RND.nextInt(60), () -> broadcastChat(level, CHAT[RND.nextInt(CHAT.length)]));
        if (RND.nextBoolean()) {
            later(220, () -> broadcastChat(level, CHAT[RND.nextInt(CHAT.length)]));
        }
        later(340, () -> {
            yellow(level, "Ilkham left the game");
            if (p.isAlive() && !busy(p) && RND.nextDouble() < attackChance(p)) attack(p);
        });
    }

    private static void later(int ticks, Runnable action) {
        TASKS.add(new Task(ticks, action));
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || TASKS.isEmpty()) return;
        List<Task> ready = new ArrayList<>();
        for (Task t : TASKS) {
            if (--t.ticks <= 0) ready.add(t);
        }
        TASKS.removeAll(ready);
        ready.forEach(t -> t.action.run());
    }

    @SubscribeEvent
    public static void blockBreak(BlockEvent.BreakEvent e) {
        if (!(e.getPlayer() instanceof ServerPlayerEntity)) return;
        TileEntity te = e.getWorld().getBlockEntity(e.getPos());
        if (te == null || !te.getTileData().getBoolean(World_.MARK)) return;
        ServerPlayerEntity p = (ServerPlayerEntity) e.getPlayer();
        CompoundNBT d = data(p);
        d.putInt("bzAnger", Math.min(8, d.getInt("bzAnger") + 1));
        d.putInt("bzTimer", 15);
        later(40, () -> broadcastChat(p.getLevel(), "ЗРЯ ВЫ ЭТО СДЕЛАЛИ"));
    }

    @SubscribeEvent
    public static void stopping(FMLServerStoppingEvent e) {
        TASKS.clear();
        ACTIVE.clear();
        SLEEPERS.clear();
    }

    // команды для проверки: /bezgolovy stalk|attack|sign|structure|chat|knock|darkness|bed
    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        Map<String, Consumer<ServerPlayerEntity>> actions = new LinkedHashMap<>();
        actions.put("stalk", Haunt::stalk);
        actions.put("attack", Haunt::attack);
        actions.put("sign", p -> signNear(p, World_.randomText()));
        actions.put("structure", Haunt::structure);
        actions.put("chat", Haunt::chat);
        actions.put("knock", Haunt::knock);
        actions.put("darkness", Haunt::darkness);
        actions.put("bed", Haunt::breakBed);

        actions.forEach((name, action) -> e.getDispatcher().register(
                Commands.literal("bezgolovy").requires((CommandSource s) -> s.hasPermission(2))
                        .then(Commands.literal(name).executes(ctx -> {
                            action.accept(ctx.getSource().getPlayerOrException());
                            return 1;
                        }))));
    }
}
