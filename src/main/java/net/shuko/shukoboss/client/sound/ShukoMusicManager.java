package net.shuko.shukoboss.client.sound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.shuko.shukoboss.entity.ShukoEntity;
import net.shuko.shukoboss.registry.ModSounds;

import javax.annotation.Nullable;

/**
 * Plays the looping battle BGM while a living Shuko is near the local player, and silences the vanilla
 * background music during the fight. Fades in / out smoothly.
 */
public final class ShukoMusicManager {
    private static final double MUSIC_RANGE = 96.0;

    @Nullable
    private static BattleMusic current;

    private ShukoMusicManager() {
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            if (current != null) {
                mc.getSoundManager().stop(current);
                current = null;
            }
            return;
        }

        boolean bossNearby = false;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof ShukoEntity shuko && shuko.isAlive() && shuko.distanceToSqr(mc.player) <= MUSIC_RANGE * MUSIC_RANGE) {
                bossNearby = true;
                break;
            }
        }

        if (bossNearby) {
            if (current == null || current.isStopped() || current.fadingOut || !mc.getSoundManager().isActive(current)) {
                if (current != null) {
                    mc.getSoundManager().stop(current);
                }
                current = new BattleMusic();
                mc.getSoundManager().play(current);
            }
            Music situational = mc.getSituationalMusic();
            if (mc.getMusicManager().isPlayingMusic(situational)) {
                mc.getMusicManager().stopPlaying();
            }
        } else if (current != null) {
            current.fadeOut();
            if (current.isStopped()) {
                current = null;
            }
        }
    }

    static final class BattleMusic extends AbstractTickableSoundInstance {
        private boolean fadingOut;

        BattleMusic() {
            super(ModSounds.BATTLE_MUSIC.get(), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.volume = 0.05F;
            this.x = 0.0;
            this.y = 0.0;
            this.z = 0.0;
        }

        void fadeOut() {
            this.fadingOut = true;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (this.fadingOut) {
                this.volume -= 0.02F;
                if (this.volume <= 0.0F) {
                    this.volume = 0.0F;
                    this.stop();
                }
            } else if (this.volume < 1.0F) {
                this.volume = Math.min(1.0F, this.volume + 0.04F);
            }
        }
    }
}
