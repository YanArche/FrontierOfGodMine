package win.noboredgames.frontier.gifts;
import java.time.Instant;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("frontier_holiday_gift")
public final class HolidayGift {
    public static final String BAG_TAG="frontier_winter_gift_2026";
    public static final ResourceKey<LootTable> GIFT_LOOT=ResourceKey.create(Registries.LOOT_TABLE,
        ResourceLocation.fromNamespaceAndPath("frontier_holiday_gift","gameplay/gift"));
    private static final String PLAYER_PERSISTED="PlayerPersisted";
    private static final String CLAIM_KEY="frontier_winter_gift_2026_claimed";
    private static final Instant START=Instant.parse("2026-12-22T23:00:00Z");
    private static final Instant END=Instant.parse("2027-01-31T23:00:00Z");
    private static final ResourceLocation BAG=ResourceLocation.fromNamespaceAndPath("thaumaturge","loot_bag_common");
    public HolidayGift() {
        NeoForge.EVENT_BUS.addListener(this::onLogin);
        NeoForge.EVENT_BUS.addListener(this::retry);
    }
    private void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) award(player);
    }
    private void retry(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount()%600==0)
            for(var player:event.getServer().getPlayerList().getPlayers()) award(player);
    }
    private void award(ServerPlayer player) {
        Instant now=Instant.now();
        if (now.isBefore(START)||!now.isBefore(END)||player.isFakePlayer()||player.isSpectator()||!player.isAlive()) return;
        var state=player.getPersistentData();
        var persisted=state.getCompound(PLAYER_PERSISTED);
        if (persisted.getBoolean(CLAIM_KEY))return;
        int slot=player.getInventory().getFreeSlot();
        if (slot<0)return; // Retry; never drop someone's unopened gift on the ground.
        var item=BuiltInRegistries.ITEM.get(BAG);
        if (item==Items.AIR)return;
        var gift=new ItemStack(item,1);
        var custom=new CompoundTag();custom.putBoolean(BAG_TAG,true);
        gift.set(DataComponents.CUSTOM_DATA,CustomData.of(custom));
        gift.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(12025));
        gift.set(DataComponents.CUSTOM_NAME,Component.literal("Новогодний мешочек"));
        player.getInventory().setItem(slot,gift);
        player.getInventory().setChanged();
        persisted.putBoolean(CLAIM_KEY,true);state.put(PLAYER_PERSISTED,persisted);
        player.sendSystemMessage(Component.empty().append(player.getDisplayName())
            .append(", с Новым годом! Твой подарочный мешочек уже в инвентаре."));
    }
    public static boolean holidayBag(ItemStack stack) {
        var tag=stack.get(DataComponents.CUSTOM_DATA);
        return tag!=null&&tag.copyTag().getBoolean(BAG_TAG);
    }
}
