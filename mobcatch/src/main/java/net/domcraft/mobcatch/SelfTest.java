package net.domcraft.mobcatch;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * サーバーを立てずに走らせる検証。
 *
 * <pre>
 *   java -cp dist/mobcatch-1.0.0.jar:…/paper-api-*.jar net.domcraft.mobcatch.SelfTest
 * </pre>
 *
 * <p>見るのは「捕まえてよいかの判定」。ここが緩むと他人の家畜を持ち去れてしまう。
 */
public final class SelfTest {

    private static int ok;
    private static int ng;
    /** 起動時に走らせるときは OK を出さない（ログが流れるので）。 */
    private static boolean quiet;

    public static void main(String[] args) {
        types();
        access();
        eggs();
        marks(defaultGuard());
        marksAlwaysTrue(defaultGuard());
        traitsAndSpots(defaultGuard());
        marksFromEntity(defaultGuard());

        System.out.printf("%n== selftest: OK %d / NG %d%n", ok, ng);
        if (ng > 0) {
            System.exit(1);
        }
    }

    /**
     * サーバー起動時に走らせる版。**実際に読み込んだ設定の印**で検査する。
     *
     * @param guard config.yml から組み立てた MarkGuard
     * @return NG の件数（0 なら合格）
     */
    public static int runQuiet(MarkGuard guard) {
        ok = 0;
        ng = 0;
        quiet = true;
        try {
            types();
            access();
            eggs();
            // 設定にどう書かれていても壊れてはいけないこと
            marksAlwaysTrue(guard);
            // 既定の印が効くか（既定から外している場合はここで気付ける）
            marks(defaultGuard());
            traitsAndSpots(defaultGuard());
            marksFromEntity(defaultGuard());
            return ng;
        } finally {
            quiet = false;
        }
    }

    /** config.yml の protected-entities の既定値を写したもの。ここが本体ではない。 */
    static MarkGuard defaultGuard() {
        return new MarkGuard(
                List.of("fishingsystem:is_fishing_npc", "fishingsystem:npc_type",
                        "mining:npc",
                        "casinoplugin:owner", "casinoplugin:npc_uuid", "casinoplugin:table_uuid",
                        "domcore:appraiser_npc", "domcore:shop_npc", "domcore:repair_npc",
                        "domcore:sandbag_entity", "domcore:spear_display",
                        "money:is_atm",
                        "cookingplugin:utensil_loc", "cookingplugin:utensil_id",
                        "quickshop:shopprotectionflag",
                        "shopkeepers:*", "citizens:*"),
                List.of("shopkeeper", "NPC"),
                List.of("mobcatch_protected", "npc"),
                true, true, true, true,
                List.of("selftest_world,100,64,-200", "selftest_world,0,70,0,4"));
    }

    private static CatchPolicy policy() {
        Set<EntityType> denied = EnumSet.of(EntityType.ENDER_DRAGON, EntityType.WITHER, EntityType.WARDEN);
        return new CatchPolicy(denied, true);
    }

    private static void types() {
        section("捕まえられる種類");
        CatchPolicy policy = policy();

        for (EntityType type : List.of(EntityType.COW, EntityType.PIG, EntityType.WOLF,
                EntityType.CAT, EntityType.VILLAGER, EntityType.ZOMBIE, EntityType.CREEPER,
                EntityType.AXOLOTL, EntityType.ALLAY, EntityType.IRON_GOLEM)) {
            check("捕まえられる: " + type, policy.typeProblem(type) == null);
        }

        // 指示どおり、この3種だけは対象外
        check("エンダードラゴンは不可",
                policy.typeProblem(EntityType.ENDER_DRAGON) == CatchPolicy.Reason.DENIED_TYPE);
        check("ウィザーは不可", policy.typeProblem(EntityType.WITHER) == CatchPolicy.Reason.DENIED_TYPE);
        check("ウォーデンは不可", policy.typeProblem(EntityType.WARDEN) == CatchPolicy.Reason.DENIED_TYPE);

        // 馬系は HorseMaster の担当
        for (EntityType type : List.of(EntityType.HORSE, EntityType.DONKEY, EntityType.MULE,
                EntityType.LLAMA, EntityType.CAMEL, EntityType.SKELETON_HORSE)) {
            check("馬系は触らない: " + type, policy.typeProblem(type) == CatchPolicy.Reason.HORSE);
        }

        // スポーンエッグが無いものは、そもそも詰められない
        check("プレイヤーは不可", policy.typeProblem(EntityType.PLAYER) != null);
        check("アーマースタンドは不可", policy.typeProblem(EntityType.ARMOR_STAND) != null);
        check("額縁は不可", policy.typeProblem(EntityType.ITEM_FRAME) != null);
        check("トロッコは不可", policy.typeProblem(EntityType.MINECART) != null);

        CatchPolicy allowHorses = new CatchPolicy(EnumSet.noneOf(EntityType.class), false);
        check("skip-horses を切れば馬も通る", allowHorses.typeProblem(EntityType.HORSE) == null);
    }

    private static void access() {
        section("飼い主と町の制限");
        CatchPolicy policy = policy();

        check("野生のモブは誰でも捕まえられる",
                policy.accessProblem(false, false, false, true, false) == null);
        check("テイム済みは飼い主なら捕まえられる",
                policy.accessProblem(true, true, false, true, false) == null);
        check("テイム済みを他人は捕まえられない",
                policy.accessProblem(true, false, false, true, false) == CatchPolicy.Reason.NOT_OWNER);

        check("自分の町の中なら捕まえられる",
                policy.accessProblem(false, false, true, true, false) == null);
        check("よその町の中では捕まえられない",
                policy.accessProblem(false, false, true, false, false) == CatchPolicy.Reason.OTHER_TOWN);
        check("町の外なら町の判定は効かない",
                policy.accessProblem(false, false, false, false, false) == null);

        check("よその町にある他人のペットも当然だめ",
                policy.accessProblem(true, false, true, false, false) != null);
        check("権限持ちは両方とも無視できる",
                policy.accessProblem(true, false, true, false, true) == null);
    }

    private static void eggs() {
        section("スポーンエッグの対応");
        check("牛 → COW_SPAWN_EGG",
                CatchPolicy.eggOf(EntityType.COW) == org.bukkit.Material.COW_SPAWN_EGG);
        check("村人 → VILLAGER_SPAWN_EGG",
                CatchPolicy.eggOf(EntityType.VILLAGER) == org.bukkit.Material.VILLAGER_SPAWN_EGG);
        check("プレイヤーにはエッグが無い", CatchPolicy.eggOf(EntityType.PLAYER) == null);
        check("null を渡しても落ちない", CatchPolicy.eggOf(null) == null);

        // 1.21.8 にはボスのスポーンエッグも存在する。
        // つまり**除外リストだけが歯止め**なので、外したら捕まえられてしまうことを明示しておく
        check("ボスのエッグは存在する（除外リストが歯止め）",
                CatchPolicy.eggOf(EntityType.ENDER_DRAGON) != null
                        && CatchPolicy.eggOf(EntityType.WITHER) != null
                        && CatchPolicy.eggOf(EntityType.WARDEN) != null);
        CatchPolicy noDeny = new CatchPolicy(EnumSet.noneOf(EntityType.class), true);
        check("除外リストを空にするとボスも通ってしまう",
                noDeny.typeProblem(EntityType.ENDER_DRAGON) == null);
    }

    /** 設定の中身に関係なく、必ず成り立っていないと困ること。 */
    private static void marksAlwaysTrue(MarkGuard guard) {
        section("普通のモブを巻き込まない");

        // 印の無い実体（野生の牛）。PDC も メタデータ も タグ も空
        check("印の無いモブは捕まえられる",
                guard.match(List.of(), List.of(), List.of()) == null);

        // **名札を付けただけの動物**。名前は MarkGuard が一切見ないので、印は空のまま
        check("名札付きの動物は捕まえられる（名前は見ない）",
                guard.match(List.of(), List.of(), List.of()) == null);

        // 他のプラグインが触っていても、指定していないキーなら通る
        check("関係ない PDC だけなら捕まえられる",
                guard.match(List.of("mobcatch_selftest_unrelated:color",
                        "minecraft:custom_data"), List.of(), List.of()) == null);

        check("null を渡しても落ちない", guard.match(null, null, null) == null);

        // DomCore はランダム武器などアイテム側にも印を付ける。**実体の印だけを見ていること**の確認
        check("関係ない名前空間のキーでは弾かない",
                guard.match(List.of("domcore_selftest:weapon_rank",
                        "fishingsystem_selftest:rod_id"), List.of(), List.of()) == null);

        MarkGuard empty = new MarkGuard(List.of(), List.of(), List.of());
        check("印を1件も設定しなければ何も弾かない",
                empty.isEmpty()
                        && empty.match(List.of("fishingsystem:is_fishing_npc"), List.of(), List.of()) == null);
    }

    /** 機能 NPC の印で弾けるか。 */
    private static void marks(MarkGuard guard) {
        section("機能 NPC の印");

        check("釣りの交換 NPC は弾く",
                guard.match(List.of("fishingsystem:is_fishing_npc",
                        "fishingsystem:npc_type"), List.of(), List.of()) != null);
        check("釣りの NPC は片方の印だけでも弾く",
                guard.match(List.of("fishingsystem:npc_type"), List.of(), List.of()) != null);

        check("採掘の原石ショップ NPC を弾く",
                guard.match(List.of("mining:npc"), List.of(), List.of()) != null);
        check("カジノのディーラーを弾く",
                guard.match(List.of("casinoplugin:owner", "casinoplugin:npc_uuid"),
                        List.of(), List.of()) != null);
        check("DomCore の鑑定士・商人を弾く",
                guard.match(List.of("domcore:appraiser_npc"), List.of(), List.of()) != null
                        && guard.match(List.of("domcore:shop_npc"), List.of(), List.of()) != null);
        check("DomCore の修理NPC を弾く",
                guard.match(List.of("domcore:repair_npc"), List.of(), List.of()) != null);
        check("domeconomy の ATM を弾く（名前空間は money）",
                guard.match(List.of("money:is_atm"), List.of(), List.of()) != null);
        check("Shopkeepers の店員はメタデータで弾く",
                guard.match(List.of(), List.of("shopkeeper"), List.of()) != null);
        check("Citizens の NPC はメタデータで弾く",
                guard.match(List.of(), List.of("NPC"), List.of()) != null);
        check("Shopkeepers の店員は名前空間まるごとで弾く",
                guard.match(List.of("shopkeepers:shopkeeper_id"), List.of(), List.of()) != null);
        check("QuickShop の表示実体を弾く",
                guard.match(List.of("quickshop:shopprotectionflag"), List.of(), List.of()) != null);

        check("スコアボードタグでも弾ける",
                guard.match(List.of(), List.of(), List.of("mobcatch_protected")) != null);

        check("大文字小文字は問わない",
                guard.match(List.of("FishingSystem:IS_FISHING_NPC"), List.of(), List.of()) != null);

        // 設定で足せること（jar を作り直さずに新しいプラグインへ対応するための本命）
        MarkGuard added = new MarkGuard(List.of("newplugin:guide_npc"), List.of(), List.of());
        check("設定に足した印で弾ける",
                added.match(List.of("newplugin:guide_npc"), List.of(), List.of()) != null);
        check("足した印に当たらないものは通る",
                added.match(List.of("newplugin:other"), List.of(), List.of()) == null);

        MarkGuard wildcard = new MarkGuard(List.of("newplugin:npc_*"), List.of(), List.of());
        check("末尾 * は前方一致",
                wildcard.match(List.of("newplugin:npc_trader"), List.of(), List.of()) != null);
        check("前方一致しないものは通る",
                wildcard.match(List.of("newplugin:shop_trader"), List.of(), List.of()) == null);
        check("名前空間が違えば通る",
                wildcard.match(List.of("other:npc_trader"), List.of(), List.of()) == null);

        // 名前空間の無い書き方は誤爆する（"npc" だけだと何にでも当たりうる）ので捨てる
        MarkGuard broken = new MarkGuard(List.of("npc", "", ":", "ns:"), List.of(), List.of());
        check("名前空間の無い書き方は無視する", broken.isEmpty());
    }

    /**
     * 実体から印を取り出すところ（{@link MarkGuard#problem}）まで通す。
     *
     * <p>Entity は差し替え（Proxy）で作る。サーバーが無くても
     * 「PDC のキーをどう読むか」「名前を見ていないか」まで確かめられる。
     */
    private static void marksFromEntity(MarkGuard guard) {
        section("実体から印を読む");

        check("釣りの NPC（実体）は弾く",
                guard.problem(fakeEntity(List.of("fishingsystem:is_fishing_npc",
                        "fishingsystem:npc_type"), List.of(), List.of())) != null);
        check("Shopkeepers の店員（メタデータ）は弾く",
                guard.problem(fakeEntity(List.of(), List.of("shopkeeper"), List.of())) != null);
        check("保護タグ付きの実体は弾く",
                guard.problem(fakeEntity(List.of(), List.of(), List.of("mobcatch_protected"))) != null);

        // **名札を付けただけの牛**。PDC もメタデータもタグも無い
        check("名札付きの牛（印なし）は捕まえられる",
                guard.problem(fakeEntity(List.of(), List.of(), List.of())) == null);
        check("関係ない PDC を持つ実体は捕まえられる",
                guard.problem(fakeEntity(List.of("oraxen:id"), List.of(), List.of())) == null);
        check("null 実体で落ちない", guard.problem(null) == null);

        // 印を持たない機能 NPC（DomCore の武器鑑定士・NationSystem の国家役人）
        check("AI 無効＋無敵＋名前付きの村人（印なし）は弾く",
                guard.problem(fakeEntity(List.of(), List.of(), List.of(),
                        false, true, "§6§l武器鑑定士")) != null);
        check("名札付きの牛（AI あり・無敵でない）は捕まえられる",
                guard.problem(fakeEntity(List.of(), List.of(), List.of(),
                        true, false, "§b釣り交換所")) == null);
        check("AI 無効でも無敵でなければ捕まえられる",
                guard.problem(fakeEntity(List.of(), List.of(), List.of(),
                        false, false, "ぬいぐるみ")) == null);
    }

    /** 印を持たない機能 NPC の受け皿（特徴・座標）。 */
    private static void traitsAndSpots(MarkGuard guard) {
        section("印を持たない機能 NPC");

        // DomCore の武器鑑定士 / NationSystem の国家役人 はどちらもこの形
        check("AI 無効＋無敵＋名前付き は弾く",
                guard.traitProblem(true, true, true) != null);

        // **名札を付けただけの動物**。AI は生きていて無敵でもない
        check("名札付きの動物は当たらない（AI あり・無敵でない）",
                guard.traitProblem(false, false, true) == null);
        check("名前だけでは当たらない",
                guard.traitProblem(false, false, true) == null
                        && guard.traitProblem(true, false, true) == null
                        && guard.traitProblem(false, true, true) == null);
        check("名前が無ければ当たらない（AI 無効の村人など）",
                guard.traitProblem(true, true, false) == null);

        MarkGuard off = new MarkGuard(List.of(), List.of(), List.of(),
                false, true, true, true, List.of());
        check("特徴の判定は設定で切れる", off.traitProblem(true, true, true) == null);

        MarkGuard loose = new MarkGuard(List.of(), List.of(), List.of(),
                true, false, false, true, List.of());
        check("条件を緩めれば名前付きだけでも弾ける",
                loose.traitProblem(false, false, true) != null);
        MarkGuard allFalse = new MarkGuard(List.of(), List.of(), List.of(),
                true, false, false, false, List.of());
        check("条件が全部 false なら（全部に当たらないよう）無効になる",
                !allFalse.traitsActive() && allFalse.traitProblem(true, true, true) == null);

        section("座標の登録");
        check("登録した座標の実体は弾く",
                guard.spotProblem("selftest_world", 100, 64, -200) != null);
        check("少しずれていても既定 2 ブロックまでは弾く",
                guard.spotProblem("selftest_world", 101, 64.5, -199) != null);
        check("離れていれば通る",
                guard.spotProblem("selftest_world", 120, 64, -200) == null);
        check("半径を指定できる",
                guard.spotProblem("selftest_world", 3, 70, 0) != null);
        check("ワールドが違えば通る",
                guard.spotProblem("other_world", 100, 64, -200) == null);
        check("登録が無ければ何も弾かない",
                new MarkGuard(List.of(), List.of(), List.of())
                        .spotProblem("selftest_world", 100, 64, -200) == null);
    }

    /** 印だけを持つ Entity の差し替え。 */
    private static Entity fakeEntity(Collection<String> pdcKeys,
                                     Collection<String> metadataKeys,
                                     Collection<String> tags) {
        // 既定は「普通の生きたモブ」: AI あり・無敵でない・名前は付いているが中身は見られない
        return fakeEntity(pdcKeys, metadataKeys, tags, true, false, "§b釣り交換所");
    }

    private static Entity fakeEntity(Collection<String> pdcKeys,
                                     Collection<String> metadataKeys,
                                     Collection<String> tags,
                                     boolean hasAi,
                                     boolean invulnerable,
                                     String customName) {
        Set<NamespacedKey> keys = new LinkedHashSet<>();
        for (String key : pdcKeys) {
            NamespacedKey parsed = NamespacedKey.fromString(key);
            if (parsed != null) {
                keys.add(parsed);
            }
        }
        Object container = Proxy.newProxyInstance(
                SelfTest.class.getClassLoader(),
                new Class<?>[]{org.bukkit.persistence.PersistentDataContainer.class},
                (proxy, method, args) -> "getKeys".equals(method.getName())
                        ? keys : fallback(method));
        return (Entity) Proxy.newProxyInstance(
                SelfTest.class.getClassLoader(),
                new Class<?>[]{org.bukkit.entity.LivingEntity.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getPersistentDataContainer" -> container;
                    case "hasMetadata" -> metadataKeys.contains((String) args[0]);
                    case "getScoreboardTags" -> new LinkedHashSet<>(tags);
                    case "hasAI" -> hasAi;
                    case "isInvulnerable" -> invulnerable;
                    // 名前の**中身**は見ていないことを確かめたいので、NPC らしい名前を返しておく
                    case "getCustomName" -> customName;
                    case "customName" -> customName == null ? null
                            : net.kyori.adventure.text.Component.text(customName);
                    // ワールドが null の Location。座標の登録に当たらないことの確認も兼ねる
                    case "getLocation" -> new org.bukkit.Location(null, 0, 0, 0);
                    default -> fallback(method);
                });
    }

    private static Object fallback(Method method) {
        Class<?> type = method.getReturnType();
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == void.class) {
            return null;
        }
        return null;
    }

    private static void section(String name) {
        if (quiet) {
            return;
        }
        System.out.println();
        System.out.println("== " + name);
    }

    private static void check(String label, boolean passed) {
        if (passed) {
            ok++;
            if (!quiet) {
                System.out.println("  OK   " + label);
            }
        } else {
            ng++;
            System.out.println("  NG   " + label);
        }
    }

    private SelfTest() {
    }
}
