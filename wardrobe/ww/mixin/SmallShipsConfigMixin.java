package ww.mixin;

import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.talhanation.smallships.neoforge.common.CommonModBus", remap=false)
abstract class SmallShipsConfigMixin {
    @Inject(method="initRegisterConfigs", at=@At("HEAD"), cancellable=true, require=0)
    private static void skipDiskMigrationForSyncedConfig(ModConfigEvent event, CallbackInfo callback) {
        if (!(event instanceof ModConfigEvent.Reloading) || event.getConfig().getType()!=ModConfig.Type.SERVER) return;
        try {
            event.getConfig().getFullPath();
        } catch (IllegalStateException filelessConfig) {
            // NeoForge already applied the synced values. There is no local TOML to migrate.
            callback.cancel();
        }
    }
}
