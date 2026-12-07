package net.shuko.shukoboss.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 特製稲荷寿司 (Special Inari Sushi) - Shuko's reward. Eats like a steak (8 hunger / 12.8 saturation)
 * and grants 10 minutes of Inari's Blessing (see {@link net.shuko.shukoboss.registry.ModItems#SPECIAL_INARI_SUSHI_FOOD}).
 */
public class SpecialInariSushiItem extends Item {
    public SpecialInariSushiItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.shuko_boss.special_inari_sushi.desc").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.shuko_boss.special_inari_sushi.desc2").withStyle(ChatFormatting.GRAY));
    }
}
