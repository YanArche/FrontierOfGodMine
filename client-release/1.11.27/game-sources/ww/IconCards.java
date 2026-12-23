package ww;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Card art must be the published, rendered SKU icon, never a UV atlas. */
final class IconCards {
  static ResourceLocation icon(String id) {
    if (id==null || !id.matches("[a-z0-9_]+")) return null;
    var icon=ResourceLocation.fromNamespaceAndPath("woidwatch_wardrobe", "textures/wardrobe-icons/"+id+".png");
    return Minecraft.getInstance().getResourceManager().getResource(icon).isPresent()?icon:null;
  }
  static void draw(GuiGraphics g,String id,String slot,int x,int y,int w) {
    ResourceLocation icon=icon(id);
    if(icon!=null) {g.blit(icon,x+(w-23)/2,y+2,23,23,0.0f,0.0f,96,96,96,96);return;}
    Item item=switch(slot) {
      case "hat" -> Items.LEATHER_HELMET;
      case "cape" -> Items.ELYTRA;
      case "face" -> Items.SPYGLASS;
      case "torso" -> Items.LEATHER_CHESTPLATE;
      case "legs" -> Items.LEATHER_LEGGINGS;
      case "feet" -> Items.LEATHER_BOOTS;
      case "hands" -> Items.LEATHER;
      case "accessory" -> Items.AMETHYST_SHARD;
      case "bundle" -> Items.CHEST;
      default -> Items.NAME_TAG;
    };
    g.renderItem(new ItemStack(item),x+(w-16)/2,y+5);
  }
}
