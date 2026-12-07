package net.shuko.shukoboss.registry;

import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.shuko.shukoboss.ShukoBoss;
import net.shuko.shukoboss.effect.InariBlessingEffect;
import net.shuko.shukoboss.effect.SevereBurnEffect;
import net.shuko.shukoboss.effect.ShukoCurseEffect;
import net.shuko.shukoboss.effect.StunEffect;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, ShukoBoss.MOD_ID);

    /** 酒狐の呪い : amplifies poison & fire damage (Lv1 x2 / Lv2 x3 / Lv3 x4 ...). */
    public static final RegistryObject<MobEffect> SHUKO_CURSE = EFFECTS.register("shuko_curse", ShukoCurseEffect::new);
    /** 大火傷 : lava-equivalent damage (4 per 0.5s), blocked by Fire Resistance. */
    public static final RegistryObject<MobEffect> SEVERE_BURN = EFFECTS.register("severe_burn", SevereBurnEffect::new);
    /** 稲荷の加護 : granted by Special Inari Sushi; every hit stacks Shuko's debuffs on the victim. */
    public static final RegistryObject<MobEffect> INARI_BLESSING = EFFECTS.register("inari_blessing", InariBlessingEffect::new);
    /** スタン : zeroes player movement speed & outgoing attack/projectile damage; milk-curable with 5s immunity cooldown. */
    public static final RegistryObject<MobEffect> STUN = EFFECTS.register("stun", StunEffect::new);

    private ModEffects() {
    }
}
