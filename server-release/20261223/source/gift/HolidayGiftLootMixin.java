package win.noboredgames.frontier.gifts.mixin;
import com.leclowndu93150.thaumaturge.content.world.mound.LootBagItem;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.objectweb.asm.Opcodes;
import win.noboredgames.frontier.gifts.HolidayGift;
@Mixin(value=LootBagItem.class,remap=false)
abstract class HolidayGiftLootMixin {
    @Shadow @Final private ResourceKey<LootTable> lootTable;
    @Redirect(method="use",
        at=@At(value="FIELD",opcode=Opcodes.GETFIELD,remap=false,
            target="Lcom/leclowndu93150/thaumaturge/content/world/mound/LootBagItem;lootTable:Lnet/minecraft/resources/ResourceKey;"),
        require=1)
    private ResourceKey<LootTable> frontier$pickGiftTable(LootBagItem bag,Level level,Player player,InteractionHand hand) {
        return HolidayGift.holidayBag(player.getItemInHand(hand))?HolidayGift.GIFT_LOOT:this.lootTable;
    }
}
