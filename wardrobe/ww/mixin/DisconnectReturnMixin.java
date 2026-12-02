package ww.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value=DisconnectedScreen.class, remap=false)
abstract class DisconnectReturnMixin {
    @Redirect(method="lambda$init$3", at=@At(value="INVOKE",
        target="Lnet/minecraft/client/Minecraft;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
    private void frontierReturn(Minecraft game, Screen next) {
        if (next instanceof JoinMultiplayerScreen && !System.getProperty("woidwatch.community","").isBlank())
            next=new TitleScreen();
        game.setScreen(next);
    }
}
