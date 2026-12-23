package win.noboredgames.frontier.winter;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.domains.Association;
import com.sk89q.worldguard.protection.association.RegionAssociable;
import com.sk89q.worldguard.protection.flags.Flags;
import de.kuro.worldguard.api.WorldGuardNeoForge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import sereneseasons.api.season.Season;
import sereneseasons.api.season.SeasonHelper;
import sereneseasons.season.SeasonHandler;
import sereneseasons.season.SeasonHooks;

@Mod("frontier_winter_event")
public final class WinterEvent {
    private static final Clock CLOCK = Clock.systemUTC();
    private static final Instant START = Instant.parse("2026-12-22T23:00:00Z");
    private static final Instant END = Instant.parse("2027-01-31T23:00:00Z");
    private static final int CHECK_INTERVAL = 200, SPAWN_INTERVAL = 2400, SOFT_CAP = 10;
    private static final long LIFETIME_TICKS = 7200;
    private static final String EXPIRY_KEY = "frontier_holiday_golem_expiry";
    private final Map<UUID,SnowGolem> spawned = new HashMap<>();
    private static final String RESTORE_KEY="frontier_winter_previous_season_2026";

    private static final class SeasonRestore extends SavedData {
        private static final SavedData.Factory<SeasonRestore> FACTORY=new SavedData.Factory<>(SeasonRestore::new,SeasonRestore::load);
        private boolean captured;
        private int previousCycle;
        private static SeasonRestore load(CompoundTag tag,HolderLookup.Provider provider) {
            var out=new SeasonRestore();
            out.captured=tag.getBoolean("captured");
            out.previousCycle=tag.getInt("previousCycle");
            return out;
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
            tag.putBoolean("captured",captured);
            tag.putInt("previousCycle",previousCycle);
            return tag;
        }
    }

    private void updateSeason(ServerLevel level,boolean active) {
        var restore=level.getDataStorage().computeIfAbsent(SeasonRestore.FACTORY,RESTORE_KEY);
        if (!active && !restore.captured) return;
        var data=SeasonHandler.getSeasonSavedData(level);
        if (!active) {
            data.seasonCycleTicks=restore.previousCycle;
            data.setDirty();
            restore.captured=false;restore.setDirty();
            SeasonHandler.sendSeasonUpdate(level);
            return;
        }
        if (!restore.captured) {
            restore.previousCycle=data.seasonCycleTicks;restore.captured=true;restore.setDirty();
        }
        var state=SeasonHelper.getSeasonState(level);
        if (state.getSubSeason() != Season.SubSeason.MID_WINTER) {
            data.seasonCycleTicks=state.getSubSeasonDuration()*Season.SubSeason.MID_WINTER.ordinal();
            data.setDirty();
            SeasonHandler.sendSeasonUpdate(level);
        }
    }

    public WinterEvent() {
        NeoForge.EVENT_BUS.addListener(this::onTick);
        NeoForge.EVENT_BUS.addListener(this::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(this::onStop);
    }

    private boolean winterActive() {
        var now = CLOCK.instant();
        return !now.isBefore(START) && now.isBefore(END);
    }

    private void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof SnowGolem golem
            && golem.getPersistentData().contains(EXPIRY_KEY)) {
            if (!winterActive() || golem.level().getGameTime() >= golem.getPersistentData().getLong(EXPIRY_KEY)) {
                event.setCanceled(true);
                return;
            }
            spawned.put(golem.getUUID(),golem);
        }
    }

    private void onStop(ServerStoppedEvent event) { spawned.clear(); }

    private void onTick(ServerTickEvent.Post event) {
        var server = event.getServer();
        var level = server.overworld();
        int tick = server.getTickCount();
        if (tick % CHECK_INTERVAL != 0) return;
        boolean active = winterActive();
        for (var it = spawned.values().iterator(); it.hasNext();) {
            var golem = it.next();
            if (golem.isRemoved()) it.remove();
            else if (!active || golem.level().getGameTime() >= golem.getPersistentData().getLong(EXPIRY_KEY)) {
                golem.discard();
                it.remove();
            }
        }
        updateSeason(level,active);
        if (!active) return;

        if (tick % SPAWN_INTERVAL != 0 || spawned.size() >= SOFT_CAP) return;
        var candidates = new ArrayList<ServerPlayer>();
        for (var player: level.players()) if (!player.isSpectator()) candidates.add(player);
        if (candidates.isEmpty() || !WorldGuardNeoForge.isReady()) return;
        var viewer = candidates.get(level.random.nextInt(candidates.size()));
        if (level.random.nextInt(3)==0) return; // up to two chances per three pulses, not constant.
        tryNear(level,viewer);
    }

    private void tryNear(ServerLevel level, ServerPlayer player) {
        var origin = player.blockPosition();
        for (int i=0;i<6;i++) {
            double angle=level.random.nextDouble()*2*Math.PI;
            double radius=18+level.random.nextDouble()*14;
            var at=origin.offset((int)Math.round(Math.cos(angle)*radius),0,(int)Math.round(Math.sin(angle)*radius));
            if (!level.hasChunkAt(at)) continue;
            var pos=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,at);
            // The heightmap may return the snow layer itself, not air above it.
            // Permit only natural snow on a solid substrate; do not remove or alter the layer.
            final double y=spawnY(level,pos);
            if (!Double.isFinite(y) || !level.getWorldBorder().isWithinBounds(pos) || !level.canSeeSky(pos)
                || !level.isEmptyBlock(pos.above())
                || SeasonHooks.getPrecipitationAtSeasonal(level,level.getBiome(pos),pos)!=Biome.Precipitation.SNOW
                || !mayBuild(level,pos)) continue;
            if (!level.getEntitiesOfClass(SnowGolem.class,new net.minecraft.world.phys.AABB(pos).inflate(24),
                    golem->golem.getPersistentData().contains(EXPIRY_KEY)).isEmpty()) return;
            var golem=EntityType.SNOW_GOLEM.create(level);
            if (golem==null) return;
            golem.moveTo(pos.getX()+.5,y,pos.getZ()+.5,0,0);
            if (!level.noCollision(golem)) continue;
            golem.getPersistentData().putLong(EXPIRY_KEY,level.getGameTime()+LIFETIME_TICKS);
            if (level.addFreshEntity(golem)) return;
        }
    }

    static double spawnY(ServerLevel level,BlockPos pos) {
        if (!level.getBlockState(pos.below()).isSolidRender(level,pos.below())) return Double.NaN;
        if (level.isEmptyBlock(pos)) return pos.getY();
        var state=level.getBlockState(pos);
        if (!state.is(net.minecraft.world.level.block.Blocks.SNOW)) return Double.NaN;
        var shape=state.getCollisionShape(level,pos);
        return pos.getY()+(shape.isEmpty()?0.0:shape.max(net.minecraft.core.Direction.Axis.Y));
    }

    private boolean mayBuild(ServerLevel level,BlockPos pos) {
        final var query=WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
        final var at=new Location(WorldGuardNeoForge.world(level),pos.getX(),pos.getY(),pos.getZ());
        final RegionAssociable actorless=regions->Association.NON_MEMBER;
        return query.testBuild(at,actorless,Flags.BLOCK_PLACE);
    }
}
