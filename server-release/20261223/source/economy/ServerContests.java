package ww.economy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Registered only by the authenticated, dedicated-only economy bridge. */
final class ServerContests {
    private enum Type { BLOCK, MOB, FISH }
    private record Objective(Type type, String key, String goal) {}
    private record Location(ResourceKey<Level> dimension, BlockPos pos) {}
    private static final List<Objective> OBJECTIVES = List.of(
        new Objective(Type.BLOCK, "minecraft:oak_log", "Срубите как можно больше дубовых брёвен"),
        new Objective(Type.BLOCK, "minecraft:spruce_log", "Срубите как можно больше еловых брёвен"),
        new Objective(Type.BLOCK, "minecraft:birch_log", "Срубите как можно больше берёзовых брёвен"),
        new Objective(Type.BLOCK, "minecraft:coal_ore", "Добудьте как можно больше обычной угольной руды"),
        new Objective(Type.BLOCK, "minecraft:copper_ore", "Добудьте как можно больше обычной медной руды"),
        new Objective(Type.MOB, "minecraft:zombie", "Победите как можно больше зомби"),
        new Objective(Type.MOB, "minecraft:skeleton", "Победите как можно больше скелетов"),
        new Objective(Type.MOB, "minecraft:spider", "Победите как можно больше пауков"),
        new Objective(Type.FISH, "fish", "Поймайте удочкой как можно больше рыбы")
    );
    private final Consumer<JsonObject> queue;
    private final Set<Location> used = new HashSet<>();
    private Objective objective;
    private ContestRound round;
    private long nextStart = Long.MAX_VALUE;
    private long nextTick;
    private boolean warned;

    ServerContests(Consumer<JsonObject> queue) { this.queue = queue; }

    @SubscribeEvent
    public void start(ServerStartedEvent event) {
        if (event.getServer().isDedicatedServer()) nextStart = Util.getMillis() + ContestRound.FIRST_MS;
    }

    @SubscribeEvent
    public void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (!server.isDedicatedServer()) return;
        long now = Util.getMillis();
        if (now < nextTick) return;
        nextTick = now + 1_000L;
        if (round != null) {
            var result = round.finish(now);
            if (result != null) {
                finish(server, result);
            } else if (!warned && round.endsAt - now <= 60_000L) {
                warned = true;
                announce(server, "Осталась одна минута: " + objective.goal() + ".");
            }
            return;
        }
        if (now < nextStart) return;
        int online = 0;
        for (var player : server.getPlayerList().getPlayers()) if (eligible(player)) ++online;
        if (!ContestRound.canStart(online, now, nextStart)) return;
        int choice = ThreadLocalRandom.current().nextInt(OBJECTIVES.size() - (objective == null ? 0 : 1));
        if (objective != null && choice >= OBJECTIVES.indexOf(objective)) ++choice;
        objective = OBJECTIVES.get(choice);
        round = new ContestRound(objective.key(), now);
        nextStart = now + ContestRound.INTERVAL_MS;
        warned = false;
        used.clear();
        announce(server, objective.goal() + " за 10 минут. Участие автоматическое, призовых мест от одного до трёх по числу набравших очки.");
    }

    private void finish(MinecraftServer server, ContestRound.Result result) {
        if (result.winners().isEmpty()) {
            announce(server, "Конкурс завершён. Никто не набрал очков, наград нет.");
        } else {
            var outcome = new JsonObject();
            outcome.addProperty("kind", "contest");
            outcome.addProperty("round", round.id.toString());
            outcome.addProperty("objective", round.objective);
            outcome.addProperty("competitors", result.competitors());
            var winners = new JsonArray();
            var places = new StringBuilder();
            int place = 0;
            for (var score : result.winners()) {
                winners.add(score.account().toString());
                if (place != 0) places.append("; ");
                places.append(++place).append(". ").append(score.name()).append(" (").append(score.points()).append(")");
            }
            outcome.add("winners", winners);
            queue.accept(outcome);
            announce(server, "Итоги: " + places + ". Монеты будут начислены на аккаунты победителей.");
        }
        round = null;
        used.clear();
    }

    private static void announce(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal("[Фронтир • Конкурс] " + text), false);
    }

    private static boolean eligible(ServerPlayer player) {
        return !(player instanceof FakePlayer) && !player.isCreative() && !player.isSpectator() && player.isAlive();
    }

    private boolean scoring(Type type, long now) {
        return round != null && objective.type() == type && round.accepts(now);
    }

    private void record(ServerPlayer player, long now, int points) {
        if (eligible(player) && player.server.isDedicatedServer())
            round.score(player.getUUID(), player.getGameProfile().getName(), now, points);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void placed(BlockEvent.EntityPlaceEvent event) {
        long now = Util.getMillis();
        if (!scoring(Type.BLOCK, now) || !(event.getLevel() instanceof Level level)) return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (var snapshot : multi.getReplacedBlockSnapshots())
                if (BuiltInRegistries.BLOCK.getKey(level.getBlockState(snapshot.getPos()).getBlock()).toString().equals(objective.key()))
                    used.add(new Location(level.dimension(), snapshot.getPos().immutable()));
        } else if (BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock()).toString().equals(objective.key())) {
            used.add(new Location(level.dimension(), event.getPos().immutable()));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void broken(BlockEvent.BreakEvent event) {
        long now = Util.getMillis();
        if (!scoring(Type.BLOCK, now) || !(event.getPlayer() instanceof ServerPlayer player)
            || !eligible(player) || !event.getState().canHarvestBlock(event.getLevel(), event.getPos(), player)
            || !BuiltInRegistries.BLOCK.getKey(event.getState().getBlock()).toString().equals(objective.key())) return;
        if (used.add(new Location(player.serverLevel().dimension(), event.getPos().immutable()))) record(player, now, 1);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void killed(LivingDeathEvent event) {
        long now = Util.getMillis();
        if (!scoring(Type.MOB, now) || !(event.getSource().getEntity() instanceof ServerPlayer player)
            || !BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()).toString().equals(objective.key())) return;
        record(player, now, 1);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void fished(ItemFishedEvent event) {
        long now = Util.getMillis();
        if (!scoring(Type.FISH, now) || !(event.getEntity() instanceof ServerPlayer player)) return;
        int points = 0;
        for (var drop : event.getDrops()) {
            if (drop.is(Items.COD) || drop.is(Items.SALMON) || drop.is(Items.TROPICAL_FISH) || drop.is(Items.PUFFERFISH))
                points += drop.getCount();
        }
        record(player, now, points);
    }
}
