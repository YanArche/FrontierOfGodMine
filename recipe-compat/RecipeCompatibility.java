package ww.recipes;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.AddPackFindersEvent;

@Mod("frontier_recipe_compat")
public final class RecipeCompatibility {
    public RecipeCompatibility(IEventBus bus){
        bus.addListener(this::register);
    }

    private void register(AddPackFindersEvent event){
        event.addPackFinders(ResourceLocation.fromNamespaceAndPath("frontier_recipe_compat","resourcepacks/frontier_recipes"),
            PackType.SERVER_DATA,Component.literal("Frontier Recipe Compatibility"),PackSource.BUILT_IN,true,Pack.Position.TOP);
    }
}
