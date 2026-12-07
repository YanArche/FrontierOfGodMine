package ww.android.controls.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = KeyboardHandler.class, remap = false)
abstract class OffhandSignalMixin {
    @Inject(method = "keyPress(JIIII)V", at = @At("HEAD"), cancellable = true, require = 1, remap = false)
    private void woidwatchSwapHands(long window, int key, int scan, int action, int modifiers, CallbackInfo ci) {
        if (!Boolean.getBoolean("woidwatch.android") || key != -1 || scan != 0x574F4A) return;
        ci.cancel();
        if (action != 1) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow().getWindow() != window || mc.screen != null || mc.getOverlay() != null
                || mc.player == null || mc.gameMode == null || mc.player.isSpectator() || !mc.player.isAlive()
                || mc.getConnection() == null) return;
        // Exact vanilla swap operation, without dispatching F or a configurable key mapping.
        mc.getConnection().send(new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
    }
}
