#!/usr/bin/env python3
"""
YSM (Yes Steve Model) -> GeckoLib 4 converter for the Shuko Boss mod.

Converts an unencrypted YSM 1.x or 2.x model pack (such as the official Yes Steve Model
`builtin/wine_fox/01_taisho_maid` "Wine Fox / 酒狐" pack) into GeckoLib 4 assets:
  - assets/shuko_boss/geo/entity/<name>.geo.json          (Bedrock 1.12.0 geometry)
  - assets/shuko_boss/animations/entity/<name>.animation.json (GeckoLib format v2 animations)
  - assets/shuko_boss/textures/entity/<name>.png          (model texture)
  - assets/shuko_boss/geckolib_config/shuko.json          (runtime bone/scale/animation config)

Key YSM -> GeckoLib 4 conversions performed:
  1. Applies YSM's default 0.7 humanoid render scale when `height_scale` is omitted in `ysm.json`.
  2. Prunes YSM GUI-only / alternate-form / emote-popup / Molang-carrier subtrees (`Backgrounds`,
     `FOX`, `Expression`, `molang*`) so only the humanoid model renders in-world.
  3. Promotes Bedrock `locators` to real child bones if `RightHandLocator` / `LeftHandLocator` are
     not already bones, so `BlockAndItemGeoLayer` attaches Shuko's Netherite Sword and Bow cleanly.
  4. Converts Bedrock `pre`/`post`/`lerp_mode` keyframes into native GeckoLib v2 `{"vector": ..., "easing": ...}`
     keyframes, strips YSM `timeline`/`sound_effects`/`particle_effects` script arrays, and rewrites
     YSM/Bedrock Molang (`q.` -> `query.`, `v.` -> `variable.`, 2-branch `a ? b` -> `a ? b : 0`, etc.)
     so every keyframe parses cleanly in GeckoLib 4's `mclib`-based `MolangParser`.
  5. Builds a continuous `"parallel"` ambient clip (eye blinking + fox ear twitching + tail/hair sway)
     and clean one-shot combat clips (`melee`, `bow`, `cast`, `charge`, `release`, `backstep`,
     `teleport`, `phase`) mapped in `geckolib_config/shuko.json`.

Usage:
    python3 tools/ysm2geckolib/convert.py <path/to/ysm_pack_dir_or_zip> [--name shuko] \
        [--extra-anim path/to/arm.animation.json] [--extra-anim path/to/iss.animation.json]
"""
from __future__ import annotations

import argparse
import copy
import json
import math
import re
import shutil
import sys
import tempfile
import zipfile
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "shuko_boss"

# YSM's default player model scale (com.elfmcys.ysm.format.parser.pojo.manifest.settings.ModelProperties)
YSM_DEFAULT_SCALE = 0.7

# Subtrees in YSM Wine Fox / humanoid models that are GUI-only, alternate forms, or hidden overlays
PRUNE_ROOT_BONES = {"Backgrounds", "FOX", "Expression", "molang", "molang2", "molang3"}

HEAD_ROTATOR_CANDIDATES = ("MHead", "Head", "head", "bipedHead", "AllHead")
RIGHT_ARM_CANDIDATES = ("RightArm", "right_arm", "bipedArmRight", "ArmRight")
LEFT_ARM_CANDIDATES = ("LeftArm", "left_arm", "bipedArmLeft", "ArmLeft")
RIGHT_HAND_CANDIDATES = (
    "RightHandLocator", "right_item", "RightItem", "right_hand", "RightHand", "bipedHandRight",
)
LEFT_HAND_CANDIDATES = (
    "LeftHandLocator", "left_item", "LeftItem", "left_hand", "LeftHand", "bipedHandLeft",
)

YSM_ANIM_CANDIDATES: dict[str, tuple[str, ...]] = {
    "idle": ("idle", "animation.shuko.idle", "misc.idle"),
    "walk": ("walk", "animation.shuko.walk", "move.walk"),
    "run": ("run", "sprint", "walk", "animation.shuko.run"),
    "death": ("death", "die", "sleep", "animation.shuko.death"),
    "parallel": ("shuko.parallel", "pre_parallel3", "idle"),
    "melee": ("shuko.melee", "swing_hand", "iss:horizontal_slash_one_handed", "attack"),
    "bow": ("shuko.bow", "use_mainhand:bow", "iss:charge_arrow", "use_mainhand", "swing_hand"),
    "cast": ("shuko.cast", "extra6", "iss:charge_raised_hand", "extra0", "use_offhand"),
    "charge": ("shuko.charge", "extra0", "iss:long_cast", "glide", "idle"),
    "release": ("shuko.release", "iss:long_cast_finish", "extra2", "swing_hand"),
    "backstep": ("shuko.backstep", "jump", "sneak", "extra3", "walk"),
    "teleport": ("shuko.teleport", "attacked", "jump", "idle"),
    "phase": ("shuko.phase", "iss:stomp", "extra1", "extra0", "swing_hand"),
}

MOLANG_PREFIX_RE = [
    (re.compile(r"\bq\.([A-Za-z0-9_]+)"), r"query.\1"),
    (re.compile(r"\bv\.([A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)*)"), lambda m: "variable." + m.group(1).replace(".", "_")),
    (re.compile(r"\bvariable\.([A-Za-z0-9_]+)\.([A-Za-z0-9_]+)"), r"variable.\1_\2"),
    (re.compile(r"\bt\.([A-Za-z0-9_]+)"), r"temp.\1"),
    (re.compile(r"\bc\.([A-Za-z0-9_]+)"), r"context.\1"),
    (re.compile(r"\bMath\.([A-Za-z0-9_]+)"), lambda m: "math." + m.group(1).lower()),
]


def strip_json_comments(raw: str) -> str:
    out = re.sub(r"/\*.*?\*/", "", raw, flags=re.DOTALL)
    out = re.sub(r"(?m)^\s*//.*$", "", out)
    return out


def load_json(path: Path) -> dict[str, Any]:
    return json.loads(strip_json_comments(path.read_text(encoding="utf-8-sig")))


def fix_two_branch_ternary(expr: str) -> str:
    """
    Bedrock Molang allows `cond ? true_expr` (implicitly `: 0`), whereas GeckoLib's mclib
    requires a 3-branch `cond ? true_expr : false_expr`. Walk top-level / parenthesized groups
    recursively and append `:0` whenever a `?` has no matching `:`.
    """
    def process_group(s: str) -> str:
        # First recursively process inner (...) groups
        out: list[str] = []
        i = 0
        n = len(s)
        while i < n:
            if s[i] == "(":
                depth = 1
                j = i + 1
                while j < n and depth > 0:
                    if s[j] == "(":
                        depth += 1
                    elif s[j] == ")":
                        depth -= 1
                    j += 1
                inner = process_group(s[i + 1 : j - 1])
                out.append(f"({inner})")
                i = j
            else:
                out.append(s[i])
                i += 1
        flat = "".join(out)
        # Check top-level `?` vs `:` (outside parentheses)
        depth = 0
        q_pos = -1
        has_colon = False
        for idx, ch in enumerate(flat):
            if ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
            elif depth == 0:
                if ch == "?" and q_pos == -1:
                    q_pos = idx
                elif ch == ":" and q_pos != -1:
                    has_colon = True
                    break
        if q_pos != -1 and not has_colon:
            # Handle comma arguments inside math.*(a, b, c) where a?b might precede a comma
            depth = 0
            comma_pos = -1
            for idx in range(q_pos + 1, len(flat)):
                if flat[idx] == "(":
                    depth += 1
                elif flat[idx] == ")":
                    depth -= 1
                elif depth == 0 and flat[idx] == ",":
                    comma_pos = idx
                    break
            if comma_pos != -1:
                return flat[:comma_pos] + ":0" + process_group(flat[comma_pos:])
            return flat + ":0"
        return flat

    return process_group(expr)


SECOND_ORDER_RE = re.compile(r"\bysm\.second_order\(\s*['\"][^'\"]*['\"]\s*,\s*([^,]+?)\s*(?:,[^)]*)?\)")


def rewrite_geckolib_cmp_operators(expr: str) -> str:
    """
    GeckoLib 4.4.9 overrides `MolangParser.isOperator("=")` to return true without patching
    mclib's `breakdownChars`, which causes `<=`, `>=`, and `==` to throw
    `StringIndexOutOfBoundsException` when `buffer` is empty. Rewrite them into their exact
    equivalents using `!`, `<`, `>`, and `!=`:
      `a <= b` -> `(!(a>b))`
      `a >= b` -> `(!(a<b))`
      `a == b` -> `(!(a!=b))`
    """
    def rewrite_segment(seg: str) -> str:
        depth = 0
        for i in range(len(seg) - 1):
            ch = seg[i]
            if ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
            elif depth == 0:
                two = seg[i : i + 2]
                if two == "<=":
                    return f"(!({seg[:i].strip()}>{rewrite_segment(seg[i + 2:].strip())}))"
                if two == ">=":
                    return f"(!({seg[:i].strip()}<{rewrite_segment(seg[i + 2:].strip())}))"
                if two == "==":
                    return f"(!({seg[:i].strip()}!={rewrite_segment(seg[i + 2:].strip())}))"
        return seg

    def process_group(s: str) -> str:
        # Recursively rewrite inner (...) groups first
        buf: list[str] = []
        i = 0
        n = len(s)
        while i < n:
            if s[i] == "(":
                depth = 1
                j = i + 1
                while j < n and depth > 0:
                    if s[j] == "(":
                        depth += 1
                    elif s[j] == ")":
                        depth -= 1
                    j += 1
                buf.append(f"({process_group(s[i + 1 : j - 1])})")
                i = j
            else:
                buf.append(s[i])
                i += 1
        flat = "".join(buf)

        # Split at depth-0 delimiters of lower precedence than comparisons: &&, ||, ?, :, ,
        parts: list[str] = []
        depth = 0
        last = 0
        i = 0
        m = len(flat)
        while i < m:
            ch = flat[i]
            if ch == "(":
                depth += 1
                i += 1
            elif ch == ")":
                depth -= 1
                i += 1
            elif depth == 0 and flat[i : i + 2] in ("&&", "||"):
                parts.append(rewrite_segment(flat[last:i]))
                parts.append(flat[i : i + 2])
                i += 2
                last = i
            elif depth == 0 and ch in ("?", ":", ","):
                parts.append(rewrite_segment(flat[last:i]))
                parts.append(ch)
                i += 1
                last = i
            else:
                i += 1
        parts.append(rewrite_segment(flat[last:]))
        return "".join(parts)

    return process_group(expr)


def rewrite_molang_expr(expr: str) -> float | str:
    s = expr.strip().rstrip(";").strip()
    s = SECOND_ORDER_RE.sub(r"(\1)", s)
    if not s or s.startswith("'") or "'" in s or ";" in s:
        return 0.0
    # Strip standalone variable assignment `v.foo = rhs` -> evaluate `rhs` (or 0)
    if re.match(r"^(?:v|variable|t|temp)\.[A-Za-z0-9_.]+\s*=(?!=)", s):
        s = s.split("=", 1)[1].strip()
    if "??" in s:
        s = s.split("??", 1)[1].strip()
    for pattern, repl in MOLANG_PREFIX_RE:
        s = pattern.sub(repl, s)
    s = fix_two_branch_ternary(s)
    s = rewrite_geckolib_cmp_operators(s)
    try:
        return float(s)
    except ValueError:
        return s


def normalize_vec3(val: Any, default_scalar: float = 0.0) -> list[Any]:
    if isinstance(val, list):
        items = [rewrite_molang_expr(v) if isinstance(v, str) else v for v in val]
        while len(items) < 3:
            items.append(default_scalar)
        return items[:3]
    if isinstance(val, str):
        e = rewrite_molang_expr(val)
        return [e, e, e]
    if isinstance(val, (int, float)):
        return [val, val, val]
    return [default_scalar, default_scalar, default_scalar]


def normalize_channel_keyframes(channel: Any, is_scale: bool = False) -> dict[str, Any]:
    """Convert any Bedrock channel representation into native GeckoLib v2 keyframes."""
    default_s = 1.0 if is_scale else 0.0
    if isinstance(channel, (list, int, float, str)):
        return {"vector": normalize_vec3(channel, default_s)}
    if not isinstance(channel, dict):
        return {"vector": [default_s, default_s, default_s]}
    if "vector" in channel:
        res: dict[str, Any] = {"vector": normalize_vec3(channel["vector"], default_s)}
        if "easing" in channel:
            res["easing"] = channel["easing"]
        return res

    out: dict[str, Any] = {}
    # Sort numeric timestamps so GeckoLib's keyframe stack is strictly ordered
    def sort_key(k: str) -> float:
        try:
            return float(k)
        except ValueError:
            return 0.0

    for t in sorted(channel.keys(), key=sort_key):
        frame = channel[t]
        if isinstance(frame, (list, int, float, str)):
            out[t] = {"vector": normalize_vec3(frame, default_s)}
        elif isinstance(frame, dict):
            vec_raw = frame.get("post", frame.get("vector", frame.get("pre", [default_s, default_s, default_s])))
            if isinstance(vec_raw, dict) and "vector" in vec_raw:
                vec_raw = vec_raw["vector"]
            entry: dict[str, Any] = {"vector": normalize_vec3(vec_raw, default_s)}
            easing = frame.get("easing")
            lerp = frame.get("lerp_mode")
            if easing:
                entry["easing"] = easing
            elif lerp == "catmullrom":
                entry["easing"] = "catmullrom"
            out[t] = entry
    return out


def upgrade_and_prune_geometry(geo: dict[str, Any]) -> tuple[dict[str, Any], set[str]]:
    if "minecraft:geometry" in geo and isinstance(geo["minecraft:geometry"], list):
        result = copy.deepcopy(geo)
        result["format_version"] = "1.12.0"
    else:
        geometries = []
        for key, val in geo.items():
            if key.startswith("geometry.") and isinstance(val, dict):
                desc = {
                    "identifier": key,
                    "texture_width": val.get("texturewidth", 64),
                    "texture_height": val.get("textureheight", 64),
                    "visible_bounds_width": val.get("visible_bounds_width", 3),
                    "visible_bounds_height": val.get("visible_bounds_height", 3.5),
                    "visible_bounds_offset": val.get("visible_bounds_offset", [0, 1.25, 0]),
                }
                geometries.append({"description": desc, "bones": copy.deepcopy(val.get("bones", []))})
        if not geometries:
            raise ValueError("No valid Bedrock geometry found in model JSON.")
        result = {"format_version": "1.12.0", "minecraft:geometry": geometries}

    bones: list[dict[str, Any]] = result["minecraft:geometry"][0].get("bones", [])
    pruned: set[str] = set()
    changed = True
    while changed:
        changed = False
        for b in bones:
            name = b.get("name", "")
            parent = b.get("parent")
            if name not in pruned and (name in PRUNE_ROOT_BONES or (parent and parent in pruned)):
                pruned.add(name)
                changed = True

    kept = [b for b in bones if b.get("name") not in pruned]
    result["minecraft:geometry"][0]["bones"] = kept
    valid_names = {b["name"] for b in kept if "name" in b}
    return result, valid_names


def find_bone_name(bones: list[dict[str, Any]], candidates: tuple[str, ...]) -> str | None:
    by_exact = {b["name"]: b["name"] for b in bones if "name" in b}
    for c in candidates:
        if c in by_exact:
            return by_exact[c]
    by_lower = {b["name"].lower(): b["name"] for b in bones if "name" in b}
    for c in candidates:
        if c.lower() in by_lower:
            return by_lower[c.lower()]
    return None


def ensure_hand_bones(geo: dict[str, Any], valid_names: set[str]) -> tuple[str, str, str]:
    bones: list[dict[str, Any]] = geo["minecraft:geometry"][0].setdefault("bones", [])
    new_bones: list[dict[str, Any]] = []
    for bone in bones:
        locators = bone.get("locators")
        if isinstance(locators, dict):
            for loc_name, loc_val in locators.items():
                if loc_name in valid_names:
                    continue
                pivot = loc_val if isinstance(loc_val, list) and len(loc_val) == 3 else loc_val.get("offset") if isinstance(loc_val, dict) else None
                if isinstance(pivot, list) and len(pivot) == 3:
                    new_bones.append({"name": loc_name, "parent": bone["name"], "pivot": pivot})
                    valid_names.add(loc_name)
    bones.extend(new_bones)

    head = find_bone_name(bones, HEAD_ROTATOR_CANDIDATES) or "Head"

    right_hand = find_bone_name(bones, RIGHT_HAND_CANDIDATES)
    if not right_hand:
        right_arm = find_bone_name(bones, RIGHT_ARM_CANDIDATES)
        right_hand = "right_item"
        if right_arm:
            arm_bone = next(b for b in bones if b["name"] == right_arm)
            px, py, pz = arm_bone.get("pivot", [-5, 22, 0])
            bones.append({"name": right_hand, "parent": right_arm, "pivot": [px - 1, py - 10, pz]})
            valid_names.add(right_hand)

    left_hand = find_bone_name(bones, LEFT_HAND_CANDIDATES)
    if not left_hand:
        left_arm = find_bone_name(bones, LEFT_ARM_CANDIDATES)
        left_hand = "left_item"
        if left_arm:
            arm_bone = next(b for b in bones if b["name"] == left_arm)
            px, py, pz = arm_bone.get("pivot", [5, 22, 0])
            bones.append({"name": left_hand, "parent": left_arm, "pivot": [px + 1, py - 10, pz]})
            valid_names.add(left_hand)

    return head, right_hand, left_hand


def discover_ysm_pack(pack_dir: Path) -> tuple[Path, list[Path], Path, float]:
    for yes_file in pack_dir.glob("*.yes"):
        raise RuntimeError(
            f"Encrypted .yes archive detected ({yes_file.name}). Please supply an unencrypted YSM folder or .zip."
        )

    ysm_meta = pack_dir / "ysm.json"
    if ysm_meta.is_file():
        meta = load_json(ysm_meta)
        props = meta.get("properties", {})
        scale = float(props.get("height_scale", YSM_DEFAULT_SCALE))
        player_files = meta.get("files", {}).get("player", {})

        model_def = player_files.get("model", {})
        main_model_rel = model_def.get("main", "models/main.json") if isinstance(model_def, dict) else str(model_def)
        geo_path = pack_dir / main_model_rel

        anim_paths: list[Path] = []
        anim_def = player_files.get("animation", {})
        if isinstance(anim_def, dict):
            for key in ("main", "arm", "extra", "iss"):
                if key in anim_def:
                    p = pack_dir / anim_def[key]
                    if p.is_file():
                        anim_paths.append(p)
        for fallback_rel in ("animations/main.animation.json", "animations/arm.animation.json", "animations/extra.animation.json", "animations/iss.animation.json"):
            p = pack_dir / fallback_rel
            if p.is_file() and p not in anim_paths:
                anim_paths.append(p)

        textures = player_files.get("texture", [])
        tex_path: Path | None = None
        if isinstance(textures, list) and textures:
            first = textures[0]
            tex_rel = first.get("uv", first) if isinstance(first, dict) else str(first)
            tex_path = pack_dir / tex_rel
        elif isinstance(textures, str):
            tex_path = pack_dir / textures
        if tex_path is None or not tex_path.is_file():
            for cand in (pack_dir / "textures" / "skin.png", pack_dir / "textures" / "default.png", *sorted(pack_dir.rglob("*.png"))):
                if cand.is_file():
                    tex_path = cand
                    break
        if tex_path is None:
            raise FileNotFoundError("No .png texture found in YSM 2.x pack.")
        return geo_path, anim_paths, tex_path, scale

    scale = YSM_DEFAULT_SCALE
    info_file = pack_dir / "info.json"
    if info_file.is_file():
        scale = float(load_json(info_file).get("scale", YSM_DEFAULT_SCALE))

    geo_path = next((p for p in (pack_dir / "main.json", *sorted(pack_dir.glob("*.geo.json"))) if p.is_file()), None)
    if geo_path is None:
        raise FileNotFoundError(f"Could not find main.json or ysm.json inside {pack_dir}")

    anim_paths = [
        p for p in (
            pack_dir / "main.animation.json",
            pack_dir / "arm.animation.json",
            pack_dir / "extra.animation.json",
            *sorted(pack_dir.glob("*.animation.json")),
        )
        if p.is_file() and not p.name.startswith("fp.")
    ]
    seen: set[Path] = set()
    anim_paths = [p for p in anim_paths if not (p in seen or seen.add(p))]

    tex_path = next((p for p in (pack_dir / "default.png", pack_dir / "skin.png", *sorted(pack_dir.glob("*.png"))) if p.is_file()), None)
    if tex_path is None:
        raise FileNotFoundError(f"Could not find any .png texture inside {pack_dir}")
    return geo_path, anim_paths, tex_path, scale


def build_tail_and_blink_parallel(merged: dict[str, Any], valid_bones: set[str]) -> dict[str, Any]:
    """
    Combines YSM's parallel blinking (`pre_parallel3`) + ear twitching (`pre_parallel0`)
    with gentle procedural tail/hair wave (replacing YSM's multi-statement spring timeline).
    """
    bones_out: dict[str, Any] = {}
    for src_key in ("pre_parallel0", "pre_parallel3"):
        if src_key in merged:
            for bname, ch in merged[src_key].get("bones", {}).items():
                if bname in valid_bones:
                    bones_out[bname] = copy.deepcopy(ch)

    # Gentle tail sway across the 8.0s loop so the fluffy fox tail stays lively without v.L* spring scripts
    tail_bones = [b for b in ("Tail", "Tail2", "Tail3", "Tail4", "Tail5", "Tail6") if b in valid_bones]
    for idx, tb in enumerate(tail_bones):
        phase = idx * 35
        amp_y = 6.0 + idx * 2.5
        amp_x = 2.5 + idx * 1.0
        bones_out[tb] = {
            "rotation": {
                "vector": [
                    f"math.sin({phase}+query.anim_time*90)*{amp_x:.1f}",
                    f"math.cos({phase}+query.anim_time*90)*{amp_y:.1f}",
                    0.0,
                ]
            }
        }
    for idx, hb in enumerate(("MLongHair", "MLongLeftHair", "MLongRightHair")):
        if hb in valid_bones:
            bones_out[hb] = {
                "rotation": {
                    "vector": [
                        f"2+math.sin({idx * 40}+query.anim_time*90)*2.5",
                        0.0,
                        0.0,
                    ]
                }
            }
    return {"loop": True, "animation_length": 8.0, "bones": bones_out}


def make_oneshot_with_return(anim: dict[str, Any], target_len: float) -> dict[str, Any]:
    """Ensure a triggered combat animation plays once and blends smoothly back to neutral at `target_len`."""
    out = copy.deepcopy(anim)
    out.pop("loop", None)
    orig_len = float(out.get("animation_length", target_len))
    end_t = f"{max(target_len, orig_len + 0.15):.4g}"
    out["animation_length"] = float(end_t)
    for bname, channels in list(out.get("bones", {}).items()):
        # Keep hand-item locator scale at 1 so held Sword / Bow never warps in size
        if bname in ("RightHandLocator", "LeftHandLocator") and "scale" in channels:
            channels["scale"] = {"vector": [1.0, 1.0, 1.0]}
        for ch_name, ch_val in list(channels.items()):
            default_v = [1.0, 1.0, 1.0] if ch_name == "scale" else [0.0, 0.0, 0.0]
            if isinstance(ch_val, dict) and "vector" not in ch_val and ch_val:
                last_t = max(float(k) for k in ch_val.keys())
                if float(end_t) - last_t >= 0.08:
                    ch_val[end_t] = {"vector": default_v}
    return out


def repeat_loop_as_oneshot(anim: dict[str, Any], cycles: int, return_pad: float = 0.2) -> dict[str, Any]:
    """Unroll a short looping YSM extra animation (like `extra6` Gohei Waving) into a clean one-shot cast."""
    period = float(anim.get("animation_length", 0.6667))
    bones_out: dict[str, Any] = {}
    for bname, channels in anim.get("bones", {}).items():
        new_ch: dict[str, Any] = {}
        for ch_name, ch_val in channels.items():
            default_v = [1.0, 1.0, 1.0] if ch_name == "scale" else [0.0, 0.0, 0.0]
            if isinstance(ch_val, dict) and "vector" not in ch_val:
                frames: dict[str, Any] = {}
                for c in range(cycles):
                    for k, v in ch_val.items():
                        t = c * period + float(k)
                        frames[f"{t:.4f}".rstrip("0").rstrip(".") if "." in f"{t:.4f}" else f"{t}.0"] = copy.deepcopy(v)
                total = cycles * period + return_pad
                frames[f"{total:.4g}"] = {"vector": default_v}
                new_ch[ch_name] = frames
            else:
                new_ch[ch_name] = copy.deepcopy(ch_val)
        bones_out[bname] = new_ch
    return {"animation_length": round(cycles * period + return_pad, 4), "bones": bones_out}


def convert_animations(anim_paths: list[Path], valid_bones: set[str]) -> tuple[dict[str, Any], dict[str, str]]:
    raw_merged: dict[str, Any] = {}
    for p in anim_paths:
        raw = load_json(p)
        for name, anim in raw.get("animations", {}).items():
            if not isinstance(anim, dict) or name.startswith("——") or name == "gui":
                continue
            # Skip YSM spring-physics script timelines (`parallel3`, `parallel4`, etc.)
            if "timeline" in anim and not anim.get("bones"):
                continue
            norm_bones: dict[str, Any] = {}
            for bname, channels in anim.get("bones", {}).items():
                if bname not in valid_bones or not isinstance(channels, dict):
                    continue
                norm_ch: dict[str, Any] = {}
                for ch_name in ("rotation", "position", "scale"):
                    if ch_name in channels:
                        norm_ch[ch_name] = normalize_channel_keyframes(channels[ch_name], is_scale=(ch_name == "scale"))
                if norm_ch:
                    norm_bones[bname] = norm_ch
            if not norm_bones and name not in ("idle", "new_idle_empty"):
                continue
            cleaned: dict[str, Any] = {}
            if "loop" in anim:
                cleaned["loop"] = anim["loop"]
            if "animation_length" in anim:
                cleaned["animation_length"] = anim["animation_length"]
            cleaned["bones"] = norm_bones
            # Earlier files (pack's own main/extra) take priority over fallback arm/iss files
            if name not in raw_merged:
                raw_merged[name] = cleaned

    # Build curated Shuko boss clips from the converted YSM animations
    raw_merged["shuko.parallel"] = build_tail_and_blink_parallel(raw_merged, valid_bones)

    if "swing_hand" in raw_merged:
        raw_merged["shuko.melee"] = make_oneshot_with_return(raw_merged["swing_hand"], 0.55)
    elif "iss:horizontal_slash_one_handed" in raw_merged:
        raw_merged["shuko.melee"] = make_oneshot_with_return(raw_merged["iss:horizontal_slash_one_handed"], 1.0)

    if "use_mainhand:bow" in raw_merged:
        raw_merged["shuko.bow"] = make_oneshot_with_return(raw_merged["use_mainhand:bow"], 1.3)
    elif "iss:charge_arrow" in raw_merged:
        raw_merged["shuko.bow"] = make_oneshot_with_return(raw_merged["iss:charge_arrow"], 1.3)

    if "extra6" in raw_merged:
        raw_merged["shuko.cast"] = repeat_loop_as_oneshot(raw_merged["extra6"], cycles=2, return_pad=0.17)

    if "extra0" in raw_merged:
        charge_clip = copy.deepcopy(raw_merged["extra0"])
        charge_clip["loop"] = "hold_on_last_frame"
        raw_merged["shuko.charge"] = charge_clip

    if "iss:long_cast_finish" in raw_merged:
        raw_merged["shuko.release"] = make_oneshot_with_return(raw_merged["iss:long_cast_finish"], 1.0)

    if "jump" in raw_merged:
        back = copy.deepcopy(raw_merged["jump"])
        back.pop("loop", None)
        back["animation_length"] = 0.6
        raw_merged["shuko.backstep"] = back

    if "attacked" in raw_merged:
        raw_merged["shuko.teleport"] = make_oneshot_with_return(raw_merged["attacked"], 0.5)

    if "iss:stomp" in raw_merged:
        raw_merged["shuko.phase"] = make_oneshot_with_return(raw_merged["iss:stomp"], 1.5)

    # Keep only the animations needed at runtime (+ standard YSM clips) so the JSON stays lean & clean
    keep_prefixes = ("shuko.", "idle", "walk", "run", "death", "die", "sneak", "jump", "attacked", "swing_hand", "use_mainhand", "extra0", "extra1", "extra2", "extra5", "extra6")
    final_anims = {
        k: v for k, v in raw_merged.items()
        if k.startswith(keep_prefixes) and not k.startswith(("pre_parallel", "parallel"))
    }
    if not final_anims:
        final_anims = {"idle": {"loop": True, "animation_length": 2.0, "bones": {}}}

    mapping: dict[str, str] = {}
    default_clip = next(iter(final_anims.keys()))
    for slot, candidates in YSM_ANIM_CANDIDATES.items():
        mapping[slot] = next((c for c in candidates if c in final_anims), default_clip)

    return {
        "format_version": "1.8.0",
        "animations": final_anims,
        "geckolib_format_version": 2,
    }, mapping


def convert_pack(
    source: Path,
    model_name: str = "shuko",
    assets_dir: Path = DEFAULT_ASSETS,
    extra_anim_files: list[Path] | None = None,
    activate: bool = True,
) -> dict[str, Any]:
    temp_ctx = None
    try:
        if source.is_file() and zipfile.is_zipfile(source):
            temp_ctx = tempfile.TemporaryDirectory()
            with zipfile.ZipFile(source, "r") as zf:
                zf.extractall(temp_ctx.name)
            pack_root = Path(temp_ctx.name)
            subdirs = [p for p in pack_root.iterdir() if not p.name.startswith(".")]
            if len(subdirs) == 1 and subdirs[0].is_dir():
                pack_root = subdirs[0]
        elif source.is_dir():
            pack_root = source
        else:
            raise FileNotFoundError(f"Input {source} is neither a directory nor a .zip archive.")

        geo_path, anim_paths, tex_path, scale = discover_ysm_pack(pack_root)
        if extra_anim_files:
            for extra in extra_anim_files:
                if extra.is_file() and extra not in anim_paths:
                    anim_paths.append(extra)

        geo, valid_bones = upgrade_and_prune_geometry(load_json(geo_path))
        head_bone, right_hand_bone, left_hand_bone = ensure_hand_bones(geo, valid_bones)
        anim_doc, anim_map = convert_animations(anim_paths, valid_bones)

        out_geo = assets_dir / "geo" / "entity" / f"{model_name}.geo.json"
        out_anim = assets_dir / "animations" / "entity" / f"{model_name}.animation.json"
        out_tex = assets_dir / "textures" / "entity" / f"{model_name}.png"
        out_cfg = assets_dir / "geckolib_config" / "shuko.json"

        out_geo.parent.mkdir(parents=True, exist_ok=True)
        out_anim.parent.mkdir(parents=True, exist_ok=True)
        out_tex.parent.mkdir(parents=True, exist_ok=True)
        out_cfg.parent.mkdir(parents=True, exist_ok=True)

        out_geo.write_text(json.dumps(geo, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        out_anim.write_text(json.dumps(anim_doc, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        shutil.copy2(tex_path, out_tex)

        config = {
            "model": f"shuko_boss:geo/entity/{model_name}.geo.json",
            "texture": f"shuko_boss:textures/entity/{model_name}.png",
            "animation": f"shuko_boss:animations/entity/{model_name}.animation.json",
            "scale": scale,
            "bones": {
                "head": head_bone,
                "right_hand": right_hand_bone,
                "left_hand": left_hand_bone,
            },
            "animations": anim_map,
        }
        if activate:
            out_cfg.write_text(json.dumps(config, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

        return config
    finally:
        if temp_ctx is not None:
            temp_ctx.cleanup()


def main() -> int:
    ap = argparse.ArgumentParser(description="Convert a YSM (Yes Steve Model) pack to GeckoLib 4 assets for Shuko Boss.")
    ap.add_argument("source", type=Path, help="Path to an unencrypted YSM model directory or .zip file.")
    ap.add_argument("--name", default="shuko", help="Output asset base name (default: shuko).")
    ap.add_argument("--output-assets", type=Path, default=DEFAULT_ASSETS, help="Target assets/shuko_boss directory.")
    ap.add_argument("--extra-anim", type=Path, action="append", default=[], help="Additional YSM animation JSON files (e.g. default arm.animation.json or iss.animation.json).")
    ap.add_argument("--no-activate", action="store_true", help="Do not overwrite geckolib_config/shuko.json.")
    args = ap.parse_args()

    cfg = convert_pack(
        args.source,
        model_name=args.name,
        assets_dir=args.output_assets,
        extra_anim_files=args.extra_anim,
        activate=not args.no_activate,
    )
    print("Converted YSM pack successfully:")
    print(json.dumps(cfg, indent=2, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
