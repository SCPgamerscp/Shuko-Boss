package net.shuko.shukoboss.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.shuko.shukoboss.entity.ShukoEntity;
import net.shuko.shukoboss.registry.ModEntities;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 狐の御神酒 (Fox's Sacred Sake) - dropped by vanilla foxes. Right-click to summon Shuko.
 */
public class FoxSacredSakeItem extends Item {
    private static final double SUMMON_DISTANCE = 4.0;
    private static final double NEARBY_BOSS_CHECK = 64.0;

    public FoxSacredSakeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.success(stack);
        }
        if (server.getDifficulty() == Difficulty.PEACEFUL) {
            player.displayClientMessage(Component.translatable("message.shuko_boss.peaceful").withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!server.getEntitiesOfClass(ShukoEntity.class, player.getBoundingBox().inflate(NEARBY_BOSS_CHECK), ShukoEntity::isAlive).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.shuko_boss.already_present").withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        ShukoEntity shuko = ModEntities.SHUKO.get().create(server);
        if (shuko == null) {
            return InteractionResultHolder.fail(stack);
        }
        Vec3 look = player.getLookAngle().multiply(1.0, 0.0, 1.0);
        look = look.lengthSqr() < 1.0E-4 ? Vec3.ZERO : look.normalize();
        Vec3 spawn = player.position().add(look.scale(SUMMON_DISTANCE));
        if (!server.noCollision(shuko, shuko.getType().getAABB(spawn.x, spawn.y, spawn.z))) {
            spawn = player.position();
        }
        shuko.moveTo(spawn.x, spawn.y, spawn.z, player.getYRot() + 180.0F, 0.0F);
        shuko.setYHeadRot(player.getYRot() + 180.0F);
        shuko.finalizeSpawn(server, server.getCurrentDifficultyAt(BlockPos.containing(spawn)), MobSpawnType.MOB_SUMMONED, null, null);
        server.addFreshEntity(shuko);
        shuko.onSummoned(player);

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        player.getCooldowns().addCooldown(this, 100);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.shuko_boss.fox_sacred_sake.desc").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.shuko_boss.fox_sacred_sake.warn").withStyle(ChatFormatting.DARK_RED));
    }
}
