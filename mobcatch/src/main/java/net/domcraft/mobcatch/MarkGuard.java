package net.domcraft.mobcatch;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 「他のプラグインが機能に使っている実体」を捕獲対象から外すための判定。
 *
 * <p><b>種類（EntityType）では弾けない。</b>釣りの交換 NPC は「ただの村人」なので、
 * 村人を丸ごと禁止にすると普通の村人まで捕まえられなくなる。
 * そこで、実体そのものに付いている<b>印</b>を見る。
 *
 * <p>見る印は3種類。どれも<b>プラグインが付けるもの</b>で、プレイヤーの操作では付かない。
 * <ul>
 *   <li><b>PDC</b>（PersistentDataContainer）の名前空間:キー。自作プラグインはほぼこれ</li>
 *   <li><b>メタデータ</b>（{@code Entity#hasMetadata}）。Citizens の {@code NPC} など</li>
 *   <li><b>スコアボードタグ</b>（{@code Entity#getScoreboardTags}）。コマンド系の目印</li>
 * </ul>
 *
 * <p>印を<b>持っていない</b>機能 NPC（DomCore の武器鑑定士・NationSystem の国家役人）のために、
 * 受け皿を2つ用意してある。
 * <ul>
 *   <li><b>特徴</b>: <b>AI 無効 かつ 無敵 かつ 名前付き</b>。
 *       AI 無効と無敵は<b>プレイヤーの操作では作れない</b>（コマンドか プラグインだけ）。
 *       名札を付けただけの動物は AI も生きているし無敵でもないので、巻き込まれない</li>
 *   <li><b>座標の登録</b>: 「この座標にいる実体は捕獲不可」を config に並べる。最後の手段</li>
 * </ul>
 *
 * <p><b>名前の中身は一切見ない。</b>「名前が付いているか」を特徴の3条件の1つとして使うだけで、
 * 「国家役人」といった文字列との照合はしない。名札を付けただけの牛は AI が生きていて無敵でもないので、
 * どんな名前を付けても当たらない。
 *
 * <p>判定の本体 {@link #match(Collection, Collection, Collection)} は Bukkit の実体に触らない
 * 純粋なメソッドにしてある（SelfTest がサーバー無しで叩けるように）。
 * 実体から印を取り出すのは {@link #problem(Entity)} だけ。
 */
public final class MarkGuard {

    /** PDC の照合規則。{@code ns:key} か、末尾 {@code *} の前方一致（{@code ns:*} など）。 */
    private final List<Rule> pdcRules;
    /** メタデータのキー（大文字小文字は無視）。 */
    private final Set<String> metadataKeys;
    /** スコアボードタグ（大文字小文字は無視）。 */
    private final Set<String> scoreboardTags;
    /** 印を持たない機能 NPC を「特徴」で拾うか。 */
    private final boolean traitsEnabled;
    private final boolean traitNoAi;
    private final boolean traitInvulnerable;
    private final boolean traitNamed;
    /** 座標の登録（最後の手段）。 */
    private final List<Spot> spots;

    public MarkGuard(Collection<String> pdcKeys,
                     Collection<String> metadataKeys,
                     Collection<String> scoreboardTags) {
        this(pdcKeys, metadataKeys, scoreboardTags, false, true, true, true, List.of());
    }

    public MarkGuard(Collection<String> pdcKeys,
                     Collection<String> metadataKeys,
                     Collection<String> scoreboardTags,
                     boolean traitsEnabled,
                     boolean traitNoAi,
                     boolean traitInvulnerable,
                     boolean traitNamed,
                     Collection<String> spots) {
        this.pdcRules = new ArrayList<>();
        for (String raw : pdcKeys) {
            Rule rule = Rule.parse(raw);
            if (rule != null) {
                this.pdcRules.add(rule);
            }
        }
        this.metadataKeys = lower(metadataKeys);
        this.scoreboardTags = lower(scoreboardTags);
        this.traitsEnabled = traitsEnabled;
        // 3つとも false だと「全部の実体」に当たってしまうので、その場合は特徴の判定を切る
        this.traitNoAi = traitNoAi;
        this.traitInvulnerable = traitInvulnerable;
        this.traitNamed = traitNamed;
        this.spots = new ArrayList<>();
        for (String raw : spots) {
            Spot spot = Spot.parse(raw);
            if (spot != null) {
                this.spots.add(spot);
            }
        }
    }

    /** 特徴で拾う設定が有効か（条件が1つも無いときは無効扱い）。 */
    public boolean traitsActive() {
        return traitsEnabled && (traitNoAi || traitInvulnerable || traitNamed);
    }

    /** 何も設定されていない（＝この判定が無効）か。 */
    public boolean isEmpty() {
        return pdcRules.isEmpty() && metadataKeys.isEmpty() && scoreboardTags.isEmpty()
                && !traitsActive() && spots.isEmpty();
    }

    public int ruleCount() {
        return pdcRules.size() + metadataKeys.size() + scoreboardTags.size()
                + spots.size() + (traitsActive() ? 1 : 0);
    }

    /**
     * 印を持たない機能 NPC を「特徴」で拾う。
     *
     * <p><b>AI 無効・無敵は、プレイヤーが名札や繁殖で作れない。</b>
     * だから名札付きの動物（AI あり・無敵でない）は、名前が何であっても当たらない。
     *
     * @return 当たった理由。当たらなければ null
     */
    public String traitProblem(boolean noAi, boolean invulnerable, boolean named) {
        if (!traitsActive()) {
            return null;
        }
        if (traitNoAi && !noAi) {
            return null;
        }
        if (traitInvulnerable && !invulnerable) {
            return null;
        }
        if (traitNamed && !named) {
            return null;
        }
        return "trait:" + (traitNoAi ? "no-ai " : "") + (traitInvulnerable ? "invulnerable " : "")
                + (traitNamed ? "named" : "");
    }

    /** 座標の登録に当たるか。 */
    public String spotProblem(String world, double x, double y, double z) {
        if (world == null) {
            return null;
        }
        for (Spot spot : spots) {
            if (spot.matches(world, x, y, z)) {
                return "spot:" + spot;
            }
        }
        return null;
    }

    /**
     * 印に当たるものがあるか。
     *
     * @return 当たった規則の文字列。無ければ null
     */
    public String match(Collection<String> pdcKeys,
                        Collection<String> metadataKeys,
                        Collection<String> scoreboardTags) {
        if (pdcKeys != null) {
            for (String key : pdcKeys) {
                if (key == null) {
                    continue;
                }
                String lowered = key.toLowerCase(Locale.ROOT);
                for (Rule rule : pdcRules) {
                    if (rule.matches(lowered)) {
                        return "pdc:" + key;
                    }
                }
            }
        }
        if (metadataKeys != null) {
            for (String key : metadataKeys) {
                if (key != null && this.metadataKeys.contains(key.toLowerCase(Locale.ROOT))) {
                    return "metadata:" + key;
                }
            }
        }
        if (scoreboardTags != null) {
            for (String tag : scoreboardTags) {
                if (tag != null && this.scoreboardTags.contains(tag.toLowerCase(Locale.ROOT))) {
                    return "tag:" + tag;
                }
            }
        }
        return null;
    }

    /**
     * 実体から印を取り出して照合する。<b>捕獲を試みた瞬間に呼ぶ。</b>
     *
     * @return 当たった規則の文字列。捕まえてよければ null
     */
    public String problem(Entity entity) {
        if (entity == null || isEmpty()) {
            return null;
        }
        List<String> keys = null;
        if (!pdcRules.isEmpty()) {
            keys = new ArrayList<>();
            for (NamespacedKey key : entity.getPersistentDataContainer().getKeys()) {
                keys.add(key.toString());
            }
        }
        List<String> metadata = null;
        if (!metadataKeys.isEmpty()) {
            metadata = new ArrayList<>();
            for (String key : metadataKeys) {
                // hasMetadata は完全一致でしか引けないので、設定された分だけ問い合わせる
                if (entity.hasMetadata(key)) {
                    metadata.add(key);
                }
            }
        }
        Set<String> tags = scoreboardTags.isEmpty() ? null : entity.getScoreboardTags();
        String mark = match(keys, metadata, tags);
        if (mark != null) {
            return mark;
        }

        // 印が無い機能 NPC の受け皿
        boolean noAi = !(entity instanceof LivingEntity living) || !living.hasAI();
        String trait = traitProblem(noAi, entity.isInvulnerable(), entity.customName() != null);
        if (trait != null) {
            return trait;
        }

        Location location = entity.getLocation();
        return location.getWorld() == null ? null
                : spotProblem(location.getWorld().getName(),
                        location.getX(), location.getY(), location.getZ());
    }

    private static Set<String> lower(Collection<String> values) {
        Set<String> out = new LinkedHashSet<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                out.add(value.trim().toLowerCase(Locale.ROOT));
            }
        }
        return out;
    }

    /** {@code world,x,y,z[,半径]}。半径の既定は 2 ブロック。 */
    private record Spot(String world, double x, double y, double z, double radius) {

        static Spot parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String[] parts = raw.trim().split("\\s*,\\s*");
            if (parts.length < 4) {
                return null;
            }
            try {
                double radius = parts.length >= 5 ? Double.parseDouble(parts[4]) : 2;
                return new Spot(parts[0], Double.parseDouble(parts[1]), Double.parseDouble(parts[2]),
                        Double.parseDouble(parts[3]), Math.max(0.5, radius));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        boolean matches(String otherWorld, double ox, double oy, double oz) {
            if (!world.equals(otherWorld)) {
                return false;
            }
            double dx = ox - x;
            double dy = oy - y;
            double dz = oz - z;
            return dx * dx + dy * dy + dz * dz <= radius * radius;
        }

        @Override
        public String toString() {
            return world + "," + x + "," + y + "," + z;
        }
    }

    /** {@code namespace:key}。key の末尾が {@code *} なら前方一致。 */
    private record Rule(String namespace, String keyPrefix, boolean wildcard) {

        static Rule parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return null;
            }
            String text = raw.trim().toLowerCase(Locale.ROOT);
            int colon = text.indexOf(':');
            if (colon <= 0 || colon == text.length() - 1) {
                // 名前空間の無い書き方は誤爆のもとなので受け付けない
                return null;
            }
            String namespace = text.substring(0, colon);
            String key = text.substring(colon + 1);
            if (key.endsWith("*")) {
                return new Rule(namespace, key.substring(0, key.length() - 1), true);
            }
            return new Rule(namespace, key, false);
        }

        boolean matches(String loweredKey) {
            int colon = loweredKey.indexOf(':');
            if (colon <= 0) {
                return false;
            }
            if (!namespace.equals(loweredKey.substring(0, colon))) {
                return false;
            }
            String key = loweredKey.substring(colon + 1);
            return wildcard ? key.startsWith(keyPrefix) : key.equals(keyPrefix);
        }
    }
}
