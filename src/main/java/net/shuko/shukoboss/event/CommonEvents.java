package net.shuko.shukoboss.event;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.shuko.shukoboss.effect.InariBlessingEffect;
import net.shuko.shukoboss.effect.ShukoCurseEffect;
import net.shuko.shukoboss.registry.ModEffects;
import net.shuko.shukoboss.registry.ModItems;

/**
 * Forge-bus gameplay hooks:
 * <ul>
 *     <li>酒狐の呪い damage amplification (poison &amp; every fire damage type)</li>
 *     <li>稲荷の加護 on-hit debuff stacking for every attack of a blessed player</li>
 *     <li>狐の御神酒 drop from vanilla foxes</li>
 * </ul>
 */
public class CommonEvents {

    @SubscribeEvent
    public void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        DamageSource source = event.getSource();

        // ---- 酒狐の呪い : x2 / x3 / x4 poison and fire damage
        MobEffectInstance curse = victim.getEffect(ModEffects.SHUKO_CURSE.get());
        if (curse != null) {
            boolean fire = source.is(DamageTypeTags.IS_FIRE); // burning, in_fire, lava (Severe Burn), foxfire, fireballs ...
            boolean poison = source.is(DamageTypes.MAGIC) && source.getEntity() == null && source.getDirectEntity() == null
                    && victim.hasEffect(MobEffects.POISON) && Math.abs(event.getAmount() - 1.0F) < 0.01F;
            if (fire || poison) {
                event.setAmount(event.getAmount() * ShukoCurseEffect.multiplier(curse.getAmplifier()));
            }
        }

        // ---- 稲荷の加護 : every hit (melee / arrows / any projectile) stacks Shuko's debuffs
        Entity attacker = source.getEntity();
        if (attacker instanceof Player player && attacker != victim && player.hasEffect(ModEffects.INARI_BLESSING.get())) {
            InariBlessingEffect.stackOn(victim, player);
        }
    }

    @SubscribeEvent
    public void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Fox fox) || fox.level().isClientSide) {
            return;
        }
        int count = 1 + (event.getLootingLevel() > 0 ? fox.getRandom().nextInt(event.getLootingLevel() + 1) : 0);
        ItemEntity drop = new ItemEntity(fox.level(), fox.getX(), fox.getY() + 0.5, fox.getZ(),
                new ItemStack(ModItems.FOX_SACRED_SAKE.get(), count));
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }
}
