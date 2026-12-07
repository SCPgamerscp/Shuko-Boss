# YSM (Yes Steve Model) → GeckoLib 4 変換・読み込み構成

本Mod（`shuko_boss`）では、**Yes Steve Model (YSM)** 公式内蔵モデルパック **`wine_fox`（Wine Fox / 酒狐）** の実モデル・テクスチャ・アニメーションを GeckoLib 4 形式（`.geo.json` / `.animation.json`）へ変換して同梱しており、さらに任意の YSM モデルパック（1.x / 2.x）へ差し替え可能な変換・読み込みパイプラインを実装しています。

## 同梱済み変換アセット（YSM `wine_fox` 由来）

- ジオメトリ: `src/main/resources/assets/shuko_boss/geo/entity/shuko.geo.json`（165ボーン、`256x256` UV、Bedrock `1.12.0`）
- アニメーション: `src/main/resources/assets/shuko_boss/animations/entity/shuko.animation.json`（GeckoLib format v2：待機・歩行・疾走・瞬き/耳揺れ/尻尾揺れ並列アニメ・近接斬撃・弓引き狙い撃ち・御幣揺れ詠唱・妖気収束・解放・ステップ・フェーズ遷移・討伐）
- テクスチャ: `src/main/resources/assets/shuko_boss/textures/entity/shuko.png`
- ランタイム設定: `src/main/resources/assets/shuko_boss/geckolib_config/shuko.json`（`scale: 0.7`, `head: MHead`, `right_hand: RightHandLocator`, `left_hand: LeftHandLocator`）
- ライセンス・クレジット: [CREDITS_YSM_WINE_FOX.md](../../CREDITS_YSM_WINE_FOX.md)（CC BY-NC-SA 4.0）

## 変換処理の詳細（`tools/ysm2geckolib/convert.py` & `YsmModelConverter.java`）

1. **スケールと不要サブツリーの整理**
   - YSM 2.x の既定プレイヤースケール（`0.7`）を自動適用し、YSM の GUI 背景用ボーン（`Backgrounds`）・四足小狐形態（`FOX`）・エモートポップアップ（`Expression`）・物理スクリプト用ダミーボーン（`molang*`）を除去して人間形態のみを描画対象にします。
   - 手ロケータ（`RightHandLocator` / `LeftHandLocator`）をボーンとして保持・生成し、YSM の `CustomPlayerItemInHandLayer` と同一オフセットでネザライトの剣・弓を描画します。
2. **キーフレームと Molang 式の GeckoLib 4 (`mclib`) 互換変換**
   - Bedrock の `pre` / `post` / `lerp_mode` 表記を GeckoLib v2 ネイティブの `{"vector": ..., "easing": ...}` へ変換します。
   - Molang 短縮記法（`q.` → `query.`、`v.` → `variable.`、`Math.` → `math.`）および Bedrock の 2項条件式（`cond ? expr` → `cond ? expr : 0`）を正規化し、`ShukoModel#applyMolangQueries` 側から `ysm.head_pitch`, `ysm.head_yaw`, `ysm.has_mainhand`, `ysm.food_level` 等を供給します。

## 別の YSM モデルパックを変換して適用する場合

```bash
python3 tools/ysm2geckolib/convert.py /path/to/ysm_model_folder_or_zip --name shuko
```
