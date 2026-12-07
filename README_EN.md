# Shuko Boss (`shuko_boss`)

[日本語 (Japanese)](README.md) | **English**

An end-game fox-girl boss mod for **Minecraft 1.20.1** (Forge `47.3.0` / GeckoLib 4), adding **Shuko, Guardian of the Shrine and Foxes**.

## Overview

- **Minecraft / Forge**: `1.20.1` / `47.3.0` (`[47,)`)
- **Mod ID**: `shuko_boss`
- **Mod Name**: English `"Shuko Boss"` / Japanese `"酒狐ボス"`
- **Required Dependency**: GeckoLib 4 (`geckolib-forge-1.20.1:4.4.9` or newer)

## Gameplay Specifications

### Summoning
- Defeating vanilla foxes (`Fox`) drops **Fox's Sacred Sake (`shuko_boss:fox_sacred_sake`)**. Right-click with it in hand to summon Shuko.

### Boss: "Shuko, Guardian of the Shrine and Foxes" (`shuko_boss:shuko`)
- **Boss Bar**: Red (`BossBarColor.RED`)
  - English: `Shuko, Guardian of the Shrine and Foxes`
  - Japanese: `神社と狐の守人　酒狐`
- **Hitbox Size**: Width `0.6` × Height `1.8` (same as a player)
- **Max Health**: `1000`
- **Defense**: `ARMOR = 20`, `ARMOR_TOUGHNESS = 8` (equivalent to full Diamond Armor)
- **Movement Speed / Knockback**: Faster than a player / takes normal knockback
- **Terrain Destruction & Fire Spread**: **None** (never breaks or ignites blocks)
- **XP Reward**: `100,000`
- **Multiplayer Support**: Full multiplayer support for nearby boss bar tracking, phase announcements, multi-target AoE telegraphs, and custom battle BGM

### Phase Progression (Irreversible)
| Phase | HP Threshold | Inflicted *Shuko's Curse* | Shuko's Regeneration | Unlocked Moves |
| --- | --- | --- | --- | --- |
| **Phase 1** | `1000` – `501` | Lv 1 (2× Poison & Fire damage) | Regeneration III | Melee, Bow Barrage, Global Spiritual Burst, **Moonlight Slash**, **Sake Puddle → Foxfire Detonation**, Backstep, Teleport |
| **Phase 2** | `500` – `101` | Lv 2 (3× Poison & Fire damage) | Regeneration III | Unlocks **Foxfire Rain**, **Torii Barrier: Foxfire Laser**, **Chidori Fivefold Teleport Slash**, **Shadow Fox Clones (2)** |
| **Final Phase** | `100` or below *(never reverts even if healed)* | Lv 3 (4× Poison & Fire damage) | Regeneration IV | Unlocks **Grand Shrine Banquet: Hyakki Foxfire Array**, 3-clone summon, faster attack cadence *(no boss break or self-stun)* |

### Attack Patterns (Zero Terrain Damage / Zero Fire Spread)
- **Melee Slash (within 8 blocks)**: Equips a Netherite Sword and slashes (`15` damage + Fire [10s] + Poison V [30s] + *Shuko's Curse* [60s]).
- **Homing Bow Barrage (beyond 8 blocks)**: Draws a bow and fires a fan of homing Spirit Arrows (`12` damage per arrow + Fire [10s] + Poison V [30s] + *Shuko's Curse* [60s]).
- **Bewitched Sake: Moonlight Slash (Phase 1+ / 10s CD)**: Swings her Netherite Sword 3 times in succession, sending out 3 ground-hugging crescent slash waves (`18` damage + Poison V [30s] + current phase's *Shuko's Curse* [60s]).
- **Sake Puddle → Foxfire Detonation (Phase 1+ / 15s CD)**: Generates multiple 4-block-radius **Bewitched Sake Puddles** (purple-to-amber swirling particles; stepping inside inflicts Slowness II) beneath targets. After 3 seconds, Shuko plunges her sword into the ground, detonating all puddles simultaneously into blue foxfire pillars (`22` damage + *Severe Burn* [20s] + knockback).
- **Foxfire Rain (Phase 2+)**: Showers a 12-block radius with falling foxfire for 15 seconds (`6` fire projectile damage + *Severe Burn* [20s] + Fire [10s] + Poison V [30s] + *Shuko's Curse* [60s]).
- **Torii Barrier: Foxfire Laser (Phase 2+ / 20s CD)**: Deploys 2–3 floating vermilion Torii gates around Shuko and in mid-air. After a 2-second sight-line telegraph, all gates fire piercing blue-white foxfire lasers simultaneously (`20` damage [0.5s hit interval] + *Severe Burn* [20s] + *Shuko's Curse* [60s]).
- **Chidori Fivefold Teleport Slash (Phase 2+ / 18s CD)**: Vanishes in purple smoke and teleports into the target's blind spots (Behind → Right → Left → Behind → Front) every ~0.55 seconds for a 5-hit Netherite Sword combo. Hits 1–4 deal `12` damage; the 5th hit deals `20` damage + heavy knockback + **Stun (2s)**.
- **Shadow Fox Clones (Phase 2+ / 35s CD, max 3 active)**: Summons 2 semi-transparent foxfire-wreathed clones of Shuko (`40` HP each; 3 clones in the Final Phase). Left alive, they fire the same homing Spirit Arrow barrages as the real Shuko.
- **Grand Shrine Banquet: Hyakki Foxfire Array (Final Phase Exclusive)**: Shuko levitates into the air, expanding a rotating 15-block ring of foxfire orbs around the arena while calling down visual-only lightning strikes (no fire or block damage) at targets' feet and raining homing Spirit Arrows from above. Direct hits from either the rotating ring or lightning deal `20` damage + *Severe Burn* (20s) + **Stun (3s)**, while Shuko maintains Regeneration IV without any self-break or stun vulnerability.
- **Global Spiritual Burst (30s CD / 100-block radius)**: Converges `ENCHANT` warning particles from the surroundings before unleashing a shield-piercing spiritual blast (`30` damage + Fire [10s] + Poison V [30s] + current phase's *Shuko's Curse* [60s]).
- **Mobility**: Mixes quick backsteps (followed by instant bow barrages) with gap-closing and blind-spot teleports.

### Custom Status Effects (Affect Both Players & Mobs / Curable with Milk)
- **Shuko's Curse (`shuko_boss:shuko_curse`)**: Multiplies poison damage and every fire damage source (burning, lava, *Severe Burn*, foxfire) by **2×** at Lv 1, **3×** at Lv 2, and **4×** at Lv 3 on both players and mobs. Against mobs immune to vanilla Poison (such as undead or spiders), the curse itself inflicts amplified spiritual-poison damage pulses.
- **Severe Burn (`shuko_boss:severe_burn`)**: Deals lava-equivalent fire damage (`4` damage every 0.5 seconds, `+2` per additional level) to both players and mobs. Uses the `minecraft:lava` (`#minecraft:is_fire`) damage type, so Fire Resistance or fire immunity completely negates its damage.
- **Stun (`shuko_boss:stun`)**: Binding debuff affecting both players and mobs (excluding Shuko herself), curable with milk. While active, sets `Attributes.MOVEMENT_SPEED` to `0` (`MULTIPLY_TOTAL -1.0`, halting mob AI navigation and disabling jumping) and `Attributes.ATTACK_DAMAGE` to `0` (`MULTIPLY_TOTAL -1.0`, while also canceling all outgoing melee, bow, and projectile damage to `0`), surrounded by yellow-to-purple spiritual binding particles. Grants a **5-second stun-immunity cooldown** upon expiration or removal to prevent stun-locking.
- **Inari's Blessing (`shuko_boss:inari_blessing`)**: Granted for 10 minutes (`12,000 ticks`) by eating **Special Inari Sushi**. Every hit (melee, bow, or any projectile) inflicts Poison V, *Severe Burn*, *Shuko's Curse*, Fire, and *Stun* (2s, respecting the 5s immunity window) on the target, escalating both the amplifier level and remaining duration with consecutive hits.

### Boss Drop
- **Special Inari Sushi (`shuko_boss:special_inari_sushi`)**: Drops `10–15` per kill (restores `8` hunger and `12.8` saturation — equivalent to steak — and grants 10 minutes of *Inari's Blessing*).

## YSM (Yes Steve Model) Conversion & Asset Pipeline

Shuko's model (`shuko.geo.json`), texture (`shuko.png`), and animations (`shuko.animation.json`) are converted directly from the official Yes Steve Model built-in pack **`wine_fox` ("Wine Fox / 酒狐")** into GeckoLib 4 format (licensed under CC BY-NC-SA 4.0; see [CREDITS_YSM_WINE_FOX.md](CREDITS_YSM_WINE_FOX.md) for full original author credits).

You can also convert and hot-swap any unencrypted YSM 1.x / 2.x model folder or `.zip` archive into GeckoLib 4 assets using either the bundled Java `YsmModelConverter` or the Python CLI tool:

```bash
python3 tools/ysm2geckolib/convert.py /path/to/ysm_model_folder_or_zip --name shuko
```

See [tools/ysm2geckolib/README.md](tools/ysm2geckolib/README.md) for details.

## Building from Source

```bash
./gradlew build
```

The built mod JAR is output to `build/libs/shuko_boss-1.0.0.jar`.
