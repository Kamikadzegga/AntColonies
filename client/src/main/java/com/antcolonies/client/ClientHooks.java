package com.antcolonies.client;

import com.antcolonies.content.block.ColonyEntityBlock;
import com.antcolonies.content.blockentity.DecorBlockEntity;
import com.antcolonies.content.blockentity.GeneticLabBlockEntity;
import com.antcolonies.content.blockentity.ConnectorSettings;
import com.antcolonies.content.blockentity.StructureBlockEntity;
import com.antcolonies.content.blockentity.TerrariumBlockEntity;
import com.antcolonies.client.screen.CompanionRosterScreen;
import com.antcolonies.client.screen.IdentificationBookScreen;
import com.antcolonies.companion.menu.RosterPayload;
import com.antcolonies.client.nest.NestLayout;
import com.antcolonies.client.nest.NestVisuals;
import com.antcolonies.client.renderer.StructureRenderer;
import com.antcolonies.client.terrarium.SiteVisuals;
import com.antcolonies.client.terrarium.TerrariumVisuals;
import com.antcolonies.colony.species.AntSpecies;
import com.antcolonies.content.block.ColonyPartBlock;
import com.antcolonies.colony.model.Colony;
import com.antcolonies.colony.research.KnowledgePayload;
import com.antcolonies.colony.model.DecorKind;
import com.antcolonies.colony.model.StructureKind;
import com.antcolonies.core.config.AntConfig;
import com.antcolonies.core.registry.ModParticles;
import com.antcolonies.core.registry.ModBlocks;
import com.antcolonies.core.registry.ModSounds;
import com.antcolonies.colony.species.AntLook;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.antcolonies.port.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.sounds.SoundSource;
import com.antcolonies.port.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The client-only calls common code makes. Only this class touches client classes; a dedicated server never calls it. */
public final class ClientHooks {
    /**
     * A clock for animations: game time plus the partial tick, wrapped every 2^18 ticks. A float of the whole game time
     * loses the partial tick on old worlds, and animations would stutter.
     */
    public static float animationTime(long gameTime, float partialTicks) {
        return (gameTime & ((1 << 18) - 1)) + partialTicks;
    }

    public static void terrariumTick(TerrariumBlockEntity terrarium) {
        Level level = terrarium.getLevel();
        if (level != null && ColonyPartBlock.upright(terrarium.getBlockState())) {
            // In a stack: an upright nest.
            nestTick(terrarium, level);
        } else {
            TerrariumVisuals visuals = visuals(terrarium);
            // The ants only move while someone is close enough to see them (they aren't drawn beyond the visual distance).
            visuals.tick(terrarium, near(terrarium.getBlockPos(), AntConfig.client(AntConfig.VISUAL_DISTANCE) + 8));
        }
        if (level != null && AntConfig.client(AntConfig.AMBIENT_SOUNDS) && terrarium.colony().adults() > 0
                && level.getRandom().nextInt(240) == 0 && near(terrarium.getBlockPos(), 12)) {
            level.playLocalSound(terrarium.getBlockPos(), ModSounds.COLONY_AMBIENCE.get(), SoundSource.BLOCKS, 0.25F,
                    0.9F + level.getRandom().nextFloat() * 0.2F, false);
        }
    }

    /** North, east, south and west: a Formicarium's sides in TerrariumVisuals' order. Never changed. */
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    public static TerrariumVisuals visuals(TerrariumBlockEntity terrarium) {
        BlockState state = terrarium.getBlockState();
        int front = switch (state.hasProperty(ColonyEntityBlock.FACING) ? state.getValue(ColonyEntityBlock.FACING) : Direction.NORTH) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        // The Queen's chamber goes on the side the Formicarium faces, or on the next open side if a chamber stands there.
        Direction[] sides = SIDES;
        if (state.getBlock() instanceof ColonyPartBlock && state.getValue(ColonyPartBlock.CONNECTED.get(sides[front]))) {
            for (int k = 1; k < 4; k++) {
                int side = (front + k) % 4;
                if (!state.getValue(ColonyPartBlock.CONNECTED.get(sides[side]))) {
                    front = side;
                    break;
                }
            }
        }
        if (!(terrarium.clientVisuals instanceof TerrariumVisuals visuals) || visuals.frontFace != front) {
            TerrariumVisuals created = new TerrariumVisuals(terrarium.getBlockPos().asLong(), front);
            terrarium.clientVisuals = created;
            return created;
        }
        return visuals;
    }

    // --- The upright nest (colony blocks in a stack) ---

    /**
     * A stacked block too far to be drawn looks round (its neighbours, its colony) only on the ticks its visuals follow the
     * colony; on the others only their clocks run. Whether it was left at that.
     */
    private static boolean idleFar(@Nullable Object clientVisuals, BlockPos pos) {
        if (clientVisuals instanceof NestVisuals nest && !nest.followsNext() && !near(pos, StructureRenderer.viewDistance() + 8)) {
            nest.idle();
            return true;
        }
        return false;
    }

    private static void nestTick(TerrariumBlockEntity terrarium, Level level) {
        if (idleFar(terrarium.clientVisuals, terrarium.getBlockPos())) {
            return;
        }
        BlockPos pos = terrarium.getBlockPos();
        Direction facing = facing(terrarium.getBlockState());
        Colony colony = terrarium.colony();
        AntSpecies species = ClientSpecies.get(colony.species());
        AntLook look = species == null ? AntLook.UNKNOWN : species.look();
        NestVisuals.Brief brief = new NestVisuals.Brief(NestLayout.Kind.FORMICARIUM, pos.asLong(), gates(level, pos, facing, pos), colony, 0,
                colony.adults() > 0, species != null && species.canHunt(), look.crystal().map(c -> 0xFF000000 | c).orElse(0xFFD9B26A),
                AntConfig.client(AntConfig.MAX_VISUAL_ANTS));
        NestVisuals visuals;
        if (terrarium.clientVisuals instanceof NestVisuals nest) {
            visuals = nest;
        } else {
            visuals = new NestVisuals(pos.asLong());
            terrarium.clientVisuals = visuals;
        }
        visuals.queenSize = look.size();
        visuals.tick(brief, host(level, pos, facing, pos), near(pos, AntConfig.client(AntConfig.VISUAL_DISTANCE) + 8));
    }

    /** A chamber's client tick. Only a chamber in a stack has anything to do: its nest follows the colony it is joined to. */
    public static void structureTick(StructureBlockEntity structure) {
        Level level = structure.getLevel();
        if (level == null) {
            return;
        }
        if (structure.kind() == StructureKind.COLONY_CONNECTOR) {
            connectorLinks(structure, level);
        }
        if (!ColonyPartBlock.upright(structure.getBlockState())) {
            flatSiteTick(structure);
            return;
        }
        if (idleFar(structure.clientVisuals, structure.getBlockPos())) {
            return;
        }
        BlockPos pos = structure.getBlockPos();
        Direction facing = facing(structure.getBlockState());
        BlockPos home = structure.terrarium();
        Colony colony = colonyOf(structure);
        AntSpecies species = colony == null ? null : ClientSpecies.get(colony.species());
        AntLook look = species == null ? AntLook.UNKNOWN : species.look();
        // What ants carry out of this chamber.
        int carry = switch (structure.kind()) {
            case LIQUID_CHAMBER -> 0xFF000000 | look.crop().orElse(0x9AD8FF);
            case HARVESTING_SITE -> 0xFF5DAA3C;
            case HUNTING_GROUND -> 0xFF9C3A32;
            case NETHER_FORAGING_SITE -> 0xFFE6DCD0;
            case END_FORAGING_SITE -> 0xFFB48CD9;
            default -> look.crystal().map(c -> 0xFF000000 | c).orElse(0xFFD9B26A);
        };
        boolean ants = colony != null && structure.clientLinked() && AntConfig.client(AntConfig.STRUCTURE_ANTS);
        NestVisuals.Brief brief = new NestVisuals.Brief(NestLayout.Kind.valueOf(structure.kind().name()), pos.asLong(), gates(level, pos, facing, home),
                colony, structure.assigned(), ants, species != null && species.canHunt(), carry, 8);
        NestVisuals visuals;
        if (structure.clientVisuals instanceof NestVisuals nest) {
            visuals = nest;
        } else {
            visuals = new NestVisuals(pos.asLong());
            structure.clientVisuals = visuals;
        }
        visuals.tick(brief, host(level, pos, facing, home), near(pos, AntConfig.client(AntConfig.VISUAL_DISTANCE) + 8));
    }

    /** Blocks between two sparks a link adds in one tick; each tick they start a quarter block further (one cycle: every quarter block). */
    private static final double LINK_SPACING = 3;
    /** Most link sparks added in a tick, so the live ones stay within a quarter of the particle limit every particle shares. */
    private static final int LINK_SPARKS_PER_TICK = 4096 / AntParticle.LINK_CYCLE;
    /** The game adds no particle further than this from the camera (ClientLevel), blocks. */
    private static final double PARTICLE_REACH = 32;
    /** The tick the link sparks below count, whether the player minds connectors in it, and the sparks wanted in it and in the last. */
    private static long linkTick = Long.MIN_VALUE;
    private static boolean mindsLinks;
    private static int linkSparksNow;
    private static int linkSparksLast;

    /** Sparks running from a sending Colony Connector to each connector it sends to, for a player holding or looking at one. */
    private static void connectorLinks(StructureBlockEntity connector, Level level) {
        ConnectorSettings settings = connector.connector();
        if (settings == null || settings.targets.isEmpty() || !AntConfig.client(AntConfig.PARTICLES)) {
            return;
        }
        long time = level.getGameTime();
        if (time != linkTick) {
            linkTick = time;
            mindsLinks = mindsConnectors(level);
            linkSparksLast = linkSparksNow;
            linkSparksNow = 0;
        }
        if (!mindsLinks) {
            return;
        }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        // Past the budget (by the last tick's count) only every k-th spot of each link is lit, so every link still shows.
        int stride = Math.max(1, Mth.ceil(linkSparksLast / (float) LINK_SPARKS_PER_TICK));
        int phase = (int) (time % AntParticle.LINK_CYCLE);
        ColorParticleOption spark = null;
        BlockPos from = connector.getBlockPos();
        for (BlockPos to : settings.targets) {
            double dx = to.getX() - from.getX();
            double dy = to.getY() - from.getY();
            double dz = to.getZ() - from.getZ();
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double arc = Math.min(2.5, length * 0.12);
            // Every spark is within the arc's height of the straight line: a line that far from the camera has none the game would add.
            if (fromLine(camera, from, dx, dy, dz) > PARTICLE_REACH + arc) {
                continue;
            }
            // A spark every three blocks, each a quarter block further every tick, on an arc over what stands between.
            int spot = phase;
            for (double at = phase * 0.25; at < length; at += LINK_SPACING, spot += AntParticle.LINK_CYCLE) {
                double along = at / length;
                double lift = Math.sin(Math.PI * along) * arc;
                double x = from.getX() + 0.5 + dx * along;
                double y = from.getY() + 1.1 + dy * along + lift;
                double z = from.getZ() + 0.5 + dz * along;
                if (camera.distanceToSqr(x, y, z) > PARTICLE_REACH * PARTICLE_REACH) {
                    continue;
                }
                linkSparksNow++;
                if (spot % stride != 0) {
                    continue;
                }
                if (spark == null) {
                    spark = ColorParticleOption.create(ModParticles.SPARKLE.get(), ARGB.opaque(dyeRgb(DyeColor.byId(settings.channel))));
                }
                AntParticle.addLinkSpark(level, spark, x, y, z);
            }
        }
    }

    /** How far the camera is from the straight line between a link's ends (its sparks start 1.1 above the block's middle), blocks. */
    private static double fromLine(Vec3 camera, BlockPos from, double dx, double dy, double dz) {
        double ox = camera.x - (from.getX() + 0.5);
        double oy = camera.y - (from.getY() + 1.1);
        double oz = camera.z - (from.getZ() + 0.5);
        double lengthSq = dx * dx + dy * dy + dz * dz;
        double t = lengthSq <= 0 ? 0 : Mth.clamp((ox * dx + oy * dy + oz * dz) / lengthSq, 0, 1);
        double ex = ox - dx * t;
        double ey = oy - dy * t;
        double ez = oz - dz * t;
        return Math.sqrt(ex * ex + ey * ey + ez * ez);
    }

    /** Whether the player holds a Colony Connector or looks at one. */
    private static boolean mindsConnectors(Level level) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return false;
        }
        Item item = ModBlocks.STRUCTURES.get(StructureKind.COLONY_CONNECTOR).get().asItem();
        return minecraft.player.getMainHandItem().is(item) || minecraft.player.getOffhandItem().is(item)
                || minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && level.getBlockEntity(hit.getBlockPos()) instanceof StructureBlockEntity looked && looked.kind() == StructureKind.COLONY_CONNECTOR;
    }

    /** A job site in a flat colony: its working ants go about their work while someone is near enough to see them. */
    private static void flatSiteTick(StructureBlockEntity structure) {
        StructureKind kind = structure.kind();
        boolean shown = kind.job().any() && kind != StructureKind.HUNTING_GROUND && structure.clientLinked() && structure.assigned() > 0
                && AntConfig.client(AntConfig.STRUCTURE_ANTS) && AntConfig.client(AntConfig.ANT_3D_MODELS)
                && near(structure.getBlockPos(), AntConfig.client(AntConfig.ANT_DETAIL_DISTANCE) + 4);
        if (!shown) {
            structure.clientVisuals = null;
            return;
        }
        SiteVisuals visuals;
        if (structure.clientVisuals instanceof SiteVisuals site) {
            visuals = site;
        } else {
            visuals = new SiteVisuals(structure.getBlockPos().asLong());
            structure.clientVisuals = visuals;
        }
        visuals.tick(kind, SiteVisuals.shown(structure.assigned()));
    }

    // --- Colony decorations ---

    /** Ants walking about a decorative block's glass case (its upright nest's own are in NestVisuals). */
    private static final int DECOR_ANTS = 2;

    /** A decorative block's client tick: whenever its colony has ants, some walk its nest or its case. */
    public static void decorTick(DecorBlockEntity decor) {
        Level level = decor.getLevel();
        if (level == null) {
            return;
        }
        BlockPos pos = decor.getBlockPos();
        if (ColonyPartBlock.upright(decor.getBlockState()) && idleFar(decor.clientVisuals, pos)) {
            return;
        }
        BlockPos home = decor.terrarium();
        Colony colony = colonyOf(decor);
        AntSpecies species = colony == null ? null : ClientSpecies.get(colony.species());
        boolean ants = colony != null && colony.adults() > 0 && AntConfig.client(AntConfig.STRUCTURE_ANTS);
        if (!ColonyPartBlock.upright(decor.getBlockState())) {
            boolean shown = ants && AntConfig.client(AntConfig.ANT_3D_MODELS) && near(pos, AntConfig.client(AntConfig.ANT_DETAIL_DISTANCE) + 4);
            if (!shown) {
                decor.clientVisuals = null;
                return;
            }
            SiteVisuals visuals = decor.clientVisuals instanceof SiteVisuals site ? site : new SiteVisuals(pos.asLong());
            decor.clientVisuals = visuals;
            visuals.tick(decor.kind(), DECOR_ANTS);
            return;
        }
        Direction facing = facing(decor.getBlockState());
        NestVisuals.Brief brief = new NestVisuals.Brief(NestLayout.Kind.valueOf(decor.kind().name()), pos.asLong(),
                gates(level, pos, facing, home), colony, 0, ants, species != null && species.canHunt(), decorCarry(decor.kind()), 8);
        NestVisuals visuals = decor.clientVisuals instanceof NestVisuals nest ? nest : new NestVisuals(pos.asLong());
        decor.clientVisuals = visuals;
        visuals.tick(brief, host(level, pos, facing, home), near(pos, AntConfig.client(AntConfig.VISUAL_DISTANCE) + 8));
    }

    /** What ants carry about a decorative block (0: nothing): soil, a leaf bit, a seed. */
    public static int decorCarry(DecorKind kind) {
        return switch (kind) {
            case FUNGUS_GARDEN -> 0xFF5DAA3C;
            case SEED_LARDER -> 0xFFD8C27A;
            case CRYSTAL_GROTTO -> 0;
            default -> 0xFF6B4A2E;
        };
    }

    public static @Nullable Colony colonyOf(DecorBlockEntity decor) {
        BlockPos home = decor.terrarium();
        return home != null && decor.getLevel() != null && decor.getLevel().getBlockEntity(home) instanceof TerrariumBlockEntity terrarium
                ? terrarium.colony() : null;
    }

    private static Direction facing(BlockState state) {
        return state.hasProperty(ColonyEntityBlock.FACING) ? state.getValue(ColonyEntityBlock.FACING) : Direction.NORTH;
    }

    public static @Nullable Colony colonyOf(StructureBlockEntity structure) {
        BlockPos home = structure.terrarium();
        return home != null && structure.getLevel() != null && structure.getLevel().getBlockEntity(home) instanceof TerrariumBlockEntity terrarium
                ? terrarium.colony() : null;
    }

    /** The Formicarium of the colony a block is part of: its own position for a Formicarium, null for a chamber joined to none. */
    private static @Nullable BlockPos home(@Nullable BlockEntity blockEntity) {
        return blockEntity instanceof TerrariumBlockEntity ? blockEntity.getBlockPos()
                : blockEntity instanceof StructureBlockEntity structure ? structure.terrarium()
                : blockEntity instanceof DecorBlockEntity decor ? decor.terrarium() : null;
    }

    /** The direction of a side of a block's face (NestLayout.LEFT..DOWN), as seen from in front of it. */
    private static Direction direction(Direction facing, int side) {
        return switch (side) {
            case NestLayout.LEFT -> facing.getClockWise();
            case NestLayout.RIGHT -> facing.getCounterClockWise();
            case NestLayout.UP -> Direction.UP;
            default -> Direction.DOWN;
        };
    }

    /** Whether the block at a position is an upright nest whose glasses look the same two ways as a block facing {@code facing}. */
    private static boolean nestBeside(Level level, BlockPos pos, Direction facing) {
        BlockState state = level.getBlockState(pos);
        return ColonyPartBlock.upright(state) && facing(state).getAxis() == facing.getAxis();
    }

    /** Where a stacked block's tunnels cross each side of its face (-1: none), worked out so both neighbours dig to the same spot. */
    private static int[] gates(Level level, BlockPos pos, Direction facing, @Nullable BlockPos home) {
        int[] gates = {-1, -1, -1, -1};
        for (int side = 0; side < 4; side++) {
            Direction direction = direction(facing, side);
            BlockPos other = pos.relative(direction);
            if (!nestBeside(level, other, facing)) {
                continue;
            }
            BlockPos theirs = home(level.getBlockEntity(other));
            if (home != null && theirs != null && !home.equals(theirs)) {
                continue;
            }
            BlockPos lower = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? pos : other;
            boolean vertical = direction.getAxis().isVertical();
            int at = NestLayout.GATE_MIN + NestLayout.crossing(lower.asLong(), direction.getAxis().ordinal() + (vertical ? 3 + facing.getAxis().ordinal() : 0));
            // Across the top or bottom the spot lies along a world axis, which u runs with (facing south or west) or against.
            gates[side] = !vertical || facing == Direction.SOUTH || facing == Direction.WEST ? at : 15 - at;
        }
        return gates;
    }

    private static NestVisuals.Host host(Level level, BlockPos pos, Direction facing, @Nullable BlockPos home) {
        return new NestVisuals.Host() {
            @Override
            public @Nullable NestVisuals neighbour(int side) {
                BlockPos at = pos.relative(direction(facing, side));
                BlockEntity other = level.getBlockEntity(at);
                if (other == null || home == null || !home.equals(home(other)) || !nestBeside(level, at, facing)) {
                    return null;
                }
                Object visuals = other instanceof TerrariumBlockEntity terrarium ? terrarium.clientVisuals
                        : other instanceof StructureBlockEntity structure ? structure.clientVisuals
                        : other instanceof DecorBlockEntity decor ? decor.clientVisuals : null;
                return visuals instanceof NestVisuals nest ? nest : null;
            }

            @Override
            public int homeward() {
                if (home == null || home.equals(pos)) {
                    return -1;
                }
                int best = -1;
                int nearest = pos.distManhattan(home);
                for (int side = 0; side < 4; side++) {
                    int distance = pos.relative(direction(facing, side)).distManhattan(home);
                    if (distance < nearest && neighbour(side) != null) {
                        nearest = distance;
                        best = side;
                    }
                }
                return best;
            }

            @Override
            public int entry(int side) {
                // The neighbour may face the other way: its own side that looks back at this block.
                Direction back = direction(facing, side).getOpposite();
                Direction theirs = facing(level.getBlockState(pos.relative(direction(facing, side))));
                for (int s = 0; s < 4; s++) {
                    if (direction(theirs, s) == back) {
                        return s;
                    }
                }
                return side ^ 1;
            }
        };
    }

    /** A point just outside one of a stacked block's two glasses (either, by chance): across it by {@code u} and up it by {@code v} (0 to 1). */
    private static double[] glass(Level level, BlockPos pos, RandomSource random, double u, double v) {
        Direction facing = facing(level.getBlockState(pos));
        Direction across = facing.getClockWise();
        double out = random.nextBoolean() ? 0.53 : -0.53;
        return new double[] {pos.getX() + 0.5 + facing.getStepX() * out + across.getStepX() * (u - 0.5), pos.getY() + v,
                pos.getZ() + 0.5 + facing.getStepZ() * out + across.getStepZ() * (u - 0.5)};
    }

    private static boolean near(BlockPos pos, double distance) {
        var player = Minecraft.getInstance().player;
        return player != null && player.blockPosition().distSqr(pos) < distance * distance;
    }

    public static void terrariumEvent(TerrariumBlockEntity terrarium, int id) {
        Level level = terrarium.getLevel();
        if (level == null) {
            return;
        }
        BlockPos pos = terrarium.getBlockPos();
        AntLook look = ClientSpecies.look(terrarium.colony().species());
        int color = look.crystal().orElse(look.gaster());
        RandomSource random = level.getRandom();
        switch (id) {
            case TerrariumBlockEntity.EVENT_EVOLVED -> {
                if (terrarium.clientVisuals instanceof NestVisuals nest) {
                    nest.evolved();
                } else {
                    visuals(terrarium).evolved();
                }
                for (int i = 0; i < 40; i++) {
                    burst(level, ModParticles.EVOLUTION.get(), color, pos, random, 0.08);
                }
                for (int i = 0; i < 20; i++) {
                    burst(level, ModParticles.SPARKLE.get(), 0xFFFFFF, pos, random, 0.05);
                }
            }
            case TerrariumBlockEntity.EVENT_ABSORBED -> {
                for (int i = 0; i < 8; i++) {
                    burst(level, ModParticles.GENE.get(), color, pos, random, 0.02);
                }
            }
            case TerrariumBlockEntity.EVENT_QUEEN -> {
                for (int i = 0; i < 12; i++) {
                    burst(level, ModParticles.SPARKLE.get(), 0xFFE070, pos, random, 0.03);
                }
            }
            case TerrariumBlockEntity.EVENT_QUEEN_GREW -> {
                // The Queen grew: genes in her colours, and gold sparkles.
                for (int i = 0; i < 16; i++) {
                    burst(level, ModParticles.GENE.get(), color, pos, random, 0.04);
                }
                for (int i = 0; i < 16; i++) {
                    burst(level, ModParticles.SPARKLE.get(), 0xFFE070, pos, random, 0.04);
                }
            }
            default -> {
            }
        }
    }

    public static void labEvent(GeneticLabBlockEntity lab, int id) {
        Level level = lab.getLevel();
        if (level == null) {
            return;
        }
        for (int i = 0; i < 24; i++) {
            burst(level, ModParticles.GENE.get(), i % 2 == 0 ? 0x4FE3FF : 0xE04FFF, lab.getBlockPos().above(), level.getRandom(), 0.05);
        }
    }

    private static void burst(Level level, ParticleType<ColorParticleOption> type, int rgb, BlockPos pos, RandomSource random, double speed) {
        if (!AntConfig.client(AntConfig.PARTICLES)) {
            return;
        }
        level.addParticle(ColorParticleOption.create(type, ARGB.opaque(rgb)), pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.8,
                pos.getY() + 0.5 + random.nextDouble() * 0.6, pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.8,
                (random.nextDouble() - 0.5) * speed, random.nextDouble() * speed, (random.nextDouble() - 0.5) * speed);
    }

    public static void terrariumParticles(Level level, BlockPos pos, RandomSource random) {
        if (!AntConfig.client(AntConfig.PARTICLES) || !(level.getBlockEntity(pos) instanceof TerrariumBlockEntity terrarium)) {
            return;
        }
        Colony colony = terrarium.colony();
        if (colony.adults() <= 0) {
            return;
        }
        if (ColonyPartBlock.upright(terrarium.getBlockState())) {
            // In a stack the soil is behind the glasses: a little falls before them.
            if (random.nextInt(4) == 0) {
                double[] at = glass(level, pos, random, 0.2 + random.nextDouble() * 0.6, 0.2 + random.nextDouble() * 0.5);
                level.addParticle(ColorParticleOption.create(ModParticles.SOIL.get(), 0xFF6B4A2E), at[0], at[1], at[2], 0, -0.01, 0);
            }
            AntLook nestLook = ClientSpecies.look(colony.species());
            if (colony.stage() >= 4 && nestLook.crystal().isPresent() && random.nextInt(2) == 0) {
                double[] at = glass(level, pos, random, 0.2 + random.nextDouble() * 0.6, 0.15 + random.nextDouble() * 0.3);
                level.addParticle(ColorParticleOption.create(ModParticles.SPARKLE.get(), ARGB.opaque(nestLook.crystal().get())), at[0], at[1], at[2], 0, 0.005, 0);
            }
            return;
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(ColorParticleOption.create(ModParticles.SOIL.get(), 0xFF6B4A2E), pos.getX() + 0.2 + random.nextDouble() * 0.6,
                    pos.getY() + 0.72, pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0.02, 0);
        }
        AntLook look = ClientSpecies.look(colony.species());
        if (colony.stage() >= 4 && look.crystal().isPresent() && random.nextInt(2) == 0) {
            level.addParticle(ColorParticleOption.create(ModParticles.SPARKLE.get(), ARGB.opaque(look.crystal().get())),
                    pos.getX() + 0.15 + random.nextDouble() * 0.7, pos.getY() + 0.75 + random.nextDouble() * 0.2,
                    pos.getZ() + 0.15 + random.nextDouble() * 0.7, 0, 0.005, 0);
        }
        if (colony.activity().laying() && random.nextInt(6) == 0) {
            level.addParticle(ColorParticleOption.create(ModParticles.CRUMB.get(), 0xFFF6F2E6), pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5,
                    0, 0.01, 0);
        }
    }

    public static void structureParticles(Level level, BlockPos pos, StructureKind kind, RandomSource random) {
        if (!AntConfig.client(AntConfig.PARTICLES) || !(level.getBlockEntity(pos) instanceof StructureBlockEntity structure)
                || !structure.clientLinked() || structure.assigned() <= 0) {
            return;
        }
        if (kind == StructureKind.LIQUID_CHAMBER) {
            return; // nothing is dug or cut there
        }
        int color = switch (kind) {
            case HARVESTING_SITE -> 0xFF5DAA3C;
            case HUNTING_GROUND -> 0xFF8A1F1F;
            default -> 0xFF6B4A2E;
        };
        if (ColonyPartBlock.upright(structure.getBlockState())) {
            if (random.nextInt(4) == 0) {
                double[] at = glass(level, pos, random, 0.2 + random.nextDouble() * 0.6, 0.25 + random.nextDouble() * 0.4);
                level.addParticle(ColorParticleOption.create(kind == StructureKind.HARVESTING_SITE ? ModParticles.CRUMB.get() : ModParticles.SOIL.get(), color),
                        at[0], at[1], at[2], 0, -0.01, 0);
            }
            return;
        }
        if (random.nextInt(2) == 0) {
            level.addParticle(ColorParticleOption.create(kind == StructureKind.HARVESTING_SITE ? ModParticles.CRUMB.get() : ModParticles.SOIL.get(), color),
                    pos.getX() + 0.15 + random.nextDouble() * 0.7, pos.getY() + 0.3, pos.getZ() + 0.15 + random.nextDouble() * 0.7, 0, 0.03, 0);
        }
    }

    public static void labParticles(Level level, BlockPos pos, RandomSource random) {
        if (!AntConfig.client(AntConfig.PARTICLES) || random.nextInt(3) != 0) {
            return;
        }
        int[] colors = {0xFF3FB8E0, 0xFF7FE04F, 0xFFE0B040, 0xFFE04FFF};
        int color = colors[random.nextInt(colors.length)];
        level.addParticle(ColorParticleOption.create(ModParticles.GENE.get(), color), pos.getX() + 0.2 + random.nextDouble() * 0.6,
                pos.getY() + 1.0, pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0.01, 0);
    }

    public static void nestParticles(Level level, BlockPos pos, RandomSource random) {
        if (AntConfig.client(AntConfig.PARTICLES) && random.nextInt(4) == 0) {
            level.addParticle(ColorParticleOption.create(ModParticles.SOIL.get(), 0xFF6B4A2E), pos.getX() + 0.3 + random.nextDouble() * 0.4,
                    pos.getY() + 0.6, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.02, 0);
        }
    }

    public static void knowledge(KnowledgePayload payload) {
        ClientResearch.accept(payload);
    }

    /** The server's list of this player's Guard Ants: shown, or put into the screen that is open. */
    public static void roster(RosterPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean answer = CompanionRosterScreen.answersCall();
        if (minecraft.screen instanceof CompanionRosterScreen screen) {
            screen.update(payload);
        } else if (!answer) {
            // An answer to a call does not open the roster again once its player has closed it.
            minecraft.setScreen(new CompanionRosterScreen(payload));
        }
    }

    public static void openBook() {
        Minecraft.getInstance().setScreen(new IdentificationBookScreen());
    }

    /** The colour dyed things show for a dye (0xRRGGBB), as the newer game's getTextureDiffuseColor. */
    private static int dyeRgb(DyeColor dye) {
        float[] c = dye.getTextureDiffuseColors();
        return Math.round(c[0] * 255) << 16 | Math.round(c[1] * 255) << 8 | Math.round(c[2] * 255);
    }

    private ClientHooks() {}
}
