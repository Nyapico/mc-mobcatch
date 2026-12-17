# mobcatch

**リードを持ってスニーク＋右クリック**すると、そのモブがスポーンエッグになる。
置けば、捕まえたときの状態でそのまま戻る。

HorseMaster が馬に対して持っている機能を、**馬以外のモブへ広げたもの**。

## 何が保存されるか

状態の保存は `Entity#createSnapshot()` に任せている（HorseMaster と同じやり方）。
スナップショットをスポーンエッグの NBT に入れるだけなので、**こちらで項目を選んで写す処理は無い**。

名前・体力・年齢・なつき度・飼い主・持ち物・効果・模様や色など、
そのモブが持っているものが丸ごと乗り、使ったときにバニラが復元する。

## 捕まえられないもの

| | 理由 |
|---|---|
| エンダードラゴン / ウィザー / ウォーデン | `denied-types`。**1.21.8 ではこの3種にもスポーンエッグが存在する**ので、この設定だけが歯止めになっている |
| 馬・ロバ・ラバ・ラマ・ラクダ など | HorseMaster の担当（`skip-horses: true`） |
| プレイヤー・アーマースタンド・額縁・トロッコ など | スポーンエッグが存在しない |
| 誰かが乗っているモブ / リードで繋がれているモブ | 事故防止 |

## 他のプラグインの機能 NPC は捕まえられない（1.2.0〜）

釣りの交換 NPC は「ただの村人」なので、**種類（`denied-types`）では守れない**。
村人を丸ごと禁止にすると普通の村人まで捕まえられなくなる。
そこで、実体に付いている**印**を見て弾く（`protected-entities`）。

見る印は3種類。どれも**プラグインが付けるもので、プレイヤーの操作では付かない**。

| 印 | 例 |
|---|---|
| PDC の 名前空間:キー | `fishingsystem:is_fishing_npc` |
| Bukkit のメタデータ | Shopkeepers の `shopkeeper` / Citizens の `NPC` |
| スコアボードタグ | `mobcatch_protected`（手動で守りたいとき） |

**表示名の中身は一切見ない。** 名札を付けただけの動物（「釣り交換所」という名前の牛でも）は今までどおり捕まえられる。
弾いたときは本人へ理由を出し、**サーバーログに「誰が・何を」まで残す**（`protected-entities.log`）。

**捕獲が成立したときもログに残す**（`log-captures`、既定で有効）。
捕獲は `entity.remove()` なので **CoreProtect には一切残らない**。このログが唯一の追跡手段になる。

### 既定で守るもの

| プラグイン | 守るもの | 印 |
|---|---|---|
| FishingSystem | 交換所・ショップの村人 | `fishingsystem:is_fishing_npc` / `:npc_type` |
| mining | 原石ショップの村人 | `mining:npc` |
| CasinoPlugin | ディーラー・テーブルの実体 | `casinoplugin:owner` / `:npc_uuid` / `:table_uuid` |
| DomCore | 武器鑑定士・武器商人・**修理NPC**・サンドバッグ・投げ槍の表示 | `domcore:appraiser_npc` / `:shop_npc` / `:repair_npc` / `:sandbag_entity` / `:spear_display` |
| domeconomy | ATM | `money:is_atm`（**名前空間はプラグイン名ではない**） |
| CookingPlugin | 設置した調理器具 | `cookingplugin:utensil_loc` / `:utensil_id` |
| QuickShop-Hikari | 商品の表示実体 | `quickshop:shopprotectionflag` |
| Shopkeepers | 店員 | メタデータ `shopkeeper`（PDC は使っていない） |
| Citizens | NPC 全般 | メタデータ `NPC` / `citizens:*` |

### 印を持たない機能 NPC（1.2.0〜）

**DomCore の武器鑑定士 と NationSystem の国家役人 は PDC を持たない**。
この2つのために、印以外の受け皿を2段用意してある。

1. **特徴**（`protected-entities.traits`、既定で有効）
   **AI 無効 かつ 無敵 かつ 名前付き** の実体は捕獲不可。
   実際にこの2体はどちらも `setAI(false)` + `setInvulnerable(true)` + 名前付きで湧いている。
   **AI 無効と無敵はプレイヤーには作れない**（コマンドかプラグインだけ）ので、
   名札を付けただけの動物は AI が生きていて無敵でもなく、**どんな名前を付けても当たらない**。
   **名前の文字列は照合しない**（「国家役人」との一致は見ない。名札で偽装できるし、
   プラグイン側が名前を変えたら素通りするため、単独では使わない）。
   展示用に「動かない・無敵・名前付き」のモブを置いている場合はそれも捕れなくなる。条件は個別に切れる。
2. **座標の登録**（`protected-entities.locations`、既定は空）
   `"ワールド名,x,y,z[,半径]"` を並べる。動かない NPC の最後の手段。

一時しのぎとしては、その実体に `/tag <対象> add mobcatch_protected` を付けてもよい（既定で守る）。
**恒久的には DomCore / NationSystem 側に PDC の印を付けるのが本筋**だが、
別プラグインの改修になるので、この修正には含めていない。

### 新しいプラグインを足す

`config.yml` の `protected-entities.pdc-keys` に1行足して `/mobcatch` で読み直すだけ。**jar の作り直しは要らない。**

```yaml
protected-entities:
  pdc-keys:
    - "newplugin:guide_npc"   # 完全一致
    - "newplugin:npc_*"       # 末尾 * は前方一致
```

- **名前空間を省いた書き方（`npc` だけ等）は誤爆するので無視される。**
- 印の調べ方: `/mobcatch check [半径]`（コンソールからは `/mobcatch check <world> <x> <y> <z> [半径]`）。
  周りの実体それぞれについて「捕獲できる / 保護（どの印に当たったか）」を出す。
  生の NBT は `/data get entity <selector> BukkitValues`（**エンティティは `PublicBukkitValues` ではない**）。
- 1.0.0 から上げるとき、**既存の `config.yml` を書き換える必要はない**。
  項目が無ければ jar の既定値が使われる（開発サーバーで確認済み）。

### 戻し方

- 一時的に切る: `config.yml` の `protected-entities` の3つのリストを空（`[]`）にして `/mobcatch`
- 特徴の判定だけ切る: `protected-entities.traits.enabled: false` にして `/mobcatch`
- 版ごと戻す: `plugins/mobcatch-1.2.0.jar` を消して 1.0.0 の jar に差し替え、再読み込み
  （**ただし 1.0.0 は機能 NPC を捕獲できてしまう版**）

## 盗難対策

- **テイム済み**（犬・猫など）は**飼い主だけ**（`require-owner`）
- **Towny の町の中**では、**その町に入っている人だけ**（`towny-check`）。野外は誰でも可
- `mobcatch.bypass` を持っていれば両方とも無視できる
- Towny が入っていないサーバーでは町の判定は自動的に無効になる

## 複製させないための順番

```java
if (!entity.isValid() || entity.isDead()) return;   // 同じ tick に2回届いたときの保険
…
entity.remove();          // 先に消す
player.getInventory().addItem(egg);   // それから渡す
```

逆にすると、消し損ねたときにモブとエッグが両方残る。

## ビルドと検証

```bash
bash build.sh
java -cp dist/mobcatch-1.2.0.jar:<purpur-api>:<guava>:<adventure 一式>:<bungeecord-chat> \
     net.domcraft.mobcatch.SelfTest
```

判定（種類・飼い主・町・スポーンエッグの対応・**機能 NPC の印**）をサーバー無しで確認する。
`EntityType` は adventure と guava に、実体の差し替え（Proxy）は bungeecord-chat に依存するので、
classpath に足す必要がある。

**同じ検査は起動時にも走る**（`SelfTest.runQuiet`）。実際に読み込んだ `protected-entities` で判定するので、
書き方を間違えるとログに `自己検査に失敗しました` が出る。
