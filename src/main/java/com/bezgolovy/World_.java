package com.bezgolovy;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SkullBlock;
import net.minecraft.block.StandingSignBlock;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.DyeColor;
import net.minecraft.state.properties.BlockStateProperties;
import net.minecraft.tileentity.SignTileEntity;
import net.minecraft.tileentity.SkullTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceContext;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.world.server.ServerWorld;

import java.util.Random;

/** Поиск мест, таблички и структуры. */
public class World_ {
    public static final String MARK = "bezgolovy";
    public static final int FRONT = 0;
    public static final int BEHIND = 1;
    private static final Random RND = new Random();

    private static final String[][] TEXTS = {
            {"ЗРЯ ВЫ", "ЭТО", "СДЕЛАЛИ"}, {"Я ПРИДУ"}, {"ИЛЬХАМ"}, {"ТОПОР"},
            {"ОГЛЯНИСЬ"}, {"НЕ СПИ"}, {"Я ВСЁ ЕЩЁ", "ЗДЕСЬ"}, {"ГДЕ МОЯ", "ГОЛОВА?"},
            {"ТЫ", "СЛЕДУЮЩИЙ"}, {"Я СМОТРЮ", "НА ТЕБЯ"}
    };

    public static String[] randomText() {
        return TEXTS[RND.nextInt(TEXTS.length)];
    }

    public static boolean sees(ServerWorld level, ServerPlayerEntity p, BlockPos pos) {
        Vector3d target = new Vector3d(pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5);
        return level.clip(new RayTraceContext(p.getEyePosition(1.0F), target,
                RayTraceContext.BlockMode.COLLIDER, RayTraceContext.FluidMode.NONE, p))
                .getType() == RayTraceResult.Type.MISS;
    }

    private static boolean passable(ServerWorld level, BlockPos pos, boolean water) {
        BlockState s = level.getBlockState(pos);
        if (water && s.getMaterial() == Material.WATER) return true;
        return s.getCollisionShape(level, pos).isEmpty() && s.getFluidState().isEmpty();
    }

    /** Свободное место высотой 2 блока на твёрдой земле (или на воде). Работает и в пещерах. */
    public static BlockPos findSpot(ServerWorld level, ServerPlayerEntity p, int min, int max,
                                    int side, boolean needSight, boolean water) {
        for (int i = 0; i < 80; i++) {
            double spread = side == BEHIND ? 180 + RND.nextInt(141) - 70 : RND.nextInt(141) - 70;
            double angle = Math.toRadians(p.yRot + 90 + spread);
            double dist = min + RND.nextInt(max - min + 1);
            int x = (int) Math.floor(p.getX() + Math.cos(angle) * dist);
            int z = (int) Math.floor(p.getZ() + Math.sin(angle) * dist);
            for (int step = 0; step <= 32; step++) {
                int dy = step % 2 == 0 ? step / 2 : -(step + 1) / 2;
                BlockPos pos = new BlockPos(x, p.blockPosition().getY() + dy, z);
                if (!level.isLoaded(pos)) break;
                Material ground = level.getBlockState(pos.below()).getMaterial();
                boolean floor = ground.isSolid() || (water && ground == Material.WATER);
                if (floor && passable(level, pos, water) && passable(level, pos.above(), water)
                        && (!needSight || sees(level, p, pos))) {
                    return pos;
                }
            }
        }
        return null;
    }

    private static int signRotation(ServerPlayerEntity p, BlockPos pos) {
        double yaw = Math.toDegrees(Math.atan2(pos.getZ() + 0.5 - p.getZ(), pos.getX() + 0.5 - p.getX())) - 90;
        return (int) Math.floor((180 + yaw) * 16 / 360 + 0.5) & 15;
    }

    /** Ставит блок только в пустое место, чтобы не ломать постройки. */
    private static boolean put(ServerWorld level, BlockPos pos, BlockState state) {
        BlockState old = level.getBlockState(pos);
        if (!old.getMaterial().isReplaceable() || !old.getFluidState().isEmpty()) return false;
        level.setBlockAndUpdate(pos, state);
        return true;
    }

    public static void sign(ServerWorld level, ServerPlayerEntity p, BlockPos pos, String... lines) {
        if (!level.getBlockState(pos.below()).getMaterial().isSolid()) return;
        BlockState state = Blocks.OAK_SIGN.defaultBlockState()
                .setValue(StandingSignBlock.ROTATION, signRotation(p, pos));
        if (!put(level, pos, state)) return;
        TileEntity te = level.getBlockEntity(pos);
        if (te instanceof SignTileEntity) {
            SignTileEntity sign = (SignTileEntity) te;
            for (int i = 0; i < lines.length && i < 3; i++) {
                sign.setMessage(i + 1, new StringTextComponent(lines[i]));
            }
            sign.setColor(DyeColor.RED);
            sign.getTileData().putBoolean(MARK, true);
            sign.setChanged();
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }

    public static void structure(ServerWorld level, ServerPlayerEntity p, BlockPos c) {
        BlockState fence = Blocks.DARK_OAK_FENCE.defaultBlockState();
        // табличка ставится на стороне игрока
        int dx = Integer.signum(p.blockPosition().getX() - c.getX());
        BlockPos front = Math.abs(p.getX() - c.getX()) > Math.abs(p.getZ() - c.getZ())
                ? c.offset(dx * 2, 0, 0)
                : c.offset(0, 0, Integer.signum(p.blockPosition().getZ() - c.getZ()) * 2);
        switch (RND.nextInt(5)) {
            case 0: // могила с именем игрока
                put(level, c, Blocks.COBBLESTONE_WALL.defaultBlockState());
                put(level, c.above(), Blocks.COBBLESTONE_WALL.defaultBlockState());
                put(level, c.east(), Blocks.SOUL_TORCH.defaultBlockState());
                put(level, c.west(), Blocks.SOUL_TORCH.defaultBlockState());
                sign(level, p, front, "ЗДЕСЬ ЛЕЖИТ", p.getName().getString());
                break;
            case 1: // плаха
                put(level, c, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
                put(level, c.east(), Blocks.COBWEB.defaultBlockState());
                put(level, c.west(), Blocks.REDSTONE_TORCH.defaultBlockState());
                sign(level, p, front, "ТОПОР", "ЖДЁТ");
                break;
            case 2: // голова игрока на колу
                put(level, c, fence);
                put(level, c.above(), fence);
                int rot = (signRotation(p, c) + 8) & 15;
                if (put(level, c.above(2), Blocks.PLAYER_HEAD.defaultBlockState().setValue(SkullBlock.ROTATION, rot))) {
                    TileEntity te = level.getBlockEntity(c.above(2));
                    if (te instanceof SkullTileEntity) {
                        ((SkullTileEntity) te).setOwner(p.getGameProfile());
                        te.getTileData().putBoolean(MARK, true);
                        te.setChanged();
                    }
                }
                sign(level, p, front, "Я НАШЁЛ", "ГОЛОВУ");
                break;
            case 3: // алтарь
                for (int x = -1; x <= 1; x++) {
                    for (int z = -1; z <= 1; z++) {
                        if (x != 0 && z != 0) {
                            put(level, c.offset(x, 0, z), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                            put(level, c.offset(x, 1, z), Blocks.REDSTONE_TORCH.defaultBlockState());
                        }
                    }
                }
                put(level, c, Blocks.NETHER_BRICK_FENCE.defaultBlockState());
                sign(level, p, front, "ИЛЬХАМ");
                break;
            default: // крест
                put(level, c, fence);
                put(level, c.above(), fence.setValue(BlockStateProperties.EAST, true)
                        .setValue(BlockStateProperties.WEST, true));
                put(level, c.above().east(), fence.setValue(BlockStateProperties.WEST, true));
                put(level, c.above().west(), fence.setValue(BlockStateProperties.EAST, true));
                put(level, c.above(2), fence);
                sign(level, p, front, randomText());
        }
    }
}
