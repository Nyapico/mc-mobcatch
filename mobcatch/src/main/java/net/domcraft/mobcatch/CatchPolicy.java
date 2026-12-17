package net.domcraft.mobcatch;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.Locale;
import java.util.Set;

/**
 * 「そのモブを捕まえてよいか」の判定。
 *
 * <p><b>Bukkit のイベントに触らない純粋な判定だけを置く。</b>
 * ここが緩むと他人の家畜を持ち去れてしまうので、SelfTest の本命にしている。
 */
public final class CatchPolicy {

    /** 捕獲できない種類（設定で増やせる）。 */
    private final Set<EntityType> denied;
    /** 馬は HorseMaster が持っているので、こちらでは触らない。 */
    private final boolean skipHorses;

    public CatchPolicy(Set<EntityType> denied, boolean skipHorses) {
        this.denied = denied;
        this.skipHorses = skipHorses;
    }

    /** 捕獲できない理由。null なら（種類としては）捕獲できる。 */
    public Reason typeProblem(EntityType type) {
        if (type == null) {
            return Reason.NOT_A_MOB;
        }
        if (denied.contains(type)) {
            return Reason.DENIED_TYPE;
        }
        if (skipHorses && isHorse(type)) {
            return Reason.HORSE;
        }
        if (eggOf(type) == null) {
            // スポーンエッグが無いものは、そもそも卵に詰められない
            return Reason.NO_EGG;
        }
        return null;
    }

    /** 馬系（HorseMaster の担当）。 */
    public static boolean isHorse(EntityType type) {
        return switch (type) {
            case HORSE, DONKEY, MULE, SKELETON_HORSE, ZOMBIE_HORSE, LLAMA, TRADER_LLAMA, CAMEL -> true;
            default -> false;
        };
    }

    /** その種類のスポーンエッグ。無ければ null。 */
    public static Material eggOf(EntityType type) {
        if (type == null) {
            return null;
        }
        Material egg = Material.matchMaterial(type.name().toLowerCase(Locale.ROOT) + "_spawn_egg");
        return egg == null || !egg.name().endsWith("_SPAWN_EGG") ? null : egg;
    }

    /**
     * 持ち主・場所の条件をまとめて判定する。
     *
     * @param tamed       テイム済みか
     * @param owner       実行者が飼い主か
     * @param insideTown  誰かの町の中か
     * @param townMember  その町に入っている人か
     * @param bypass      権限で無視できるか
     */
    public Reason accessProblem(boolean tamed, boolean owner, boolean insideTown,
                                boolean townMember, boolean bypass) {
        if (bypass) {
            return null;
        }
        if (tamed && !owner) {
            return Reason.NOT_OWNER;
        }
        if (insideTown && !townMember) {
            return Reason.OTHER_TOWN;
        }
        return null;
    }

    /** 断る理由。文言は config で差し替えられる。 */
    public enum Reason {
        NOT_A_MOB("そのモブは捕まえられません"),
        /** 他のプラグインの機能 NPC（印が付いている）。文言は config の protected-entities.message で差し替える */
        PROTECTED("これは他のプラグインが使っている NPC なので捕まえられません"),
        DENIED_TYPE("この種類は捕まえられません"),
        HORSE("馬はリードでそのまま捕まえられます"),
        NO_EGG("この生き物のスポーンエッグはありません"),
        NOT_OWNER("飼い主だけが捕まえられます"),
        OTHER_TOWN("よその町の中では捕まえられません"),
        HAS_PASSENGER("誰か乗っているので捕まえられません"),
        LEASHED("リードで繋がれています"),
        NO_PERMISSION("権限がありません");

        private final String message;

        Reason(String message) {
            this.message = message;
        }

        public String message() {
            return message;
        }
    }
}
