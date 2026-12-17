package net.domcraft.mobcatch;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** config.yml を読む。 */
public final class CatchConfig {

    private final JavaPlugin plugin;
    private Material triggerItem;
    private boolean requireSneak;
    private boolean consumeTrigger;
    private boolean requireOwner;
    private boolean townCheck;
    private boolean showLore;
    private boolean skipHorses;
    /** 中身だけ入れ替える。**新しい Set に差し替えると、reload しても CatchPolicy 側が古いままになる。** */
    private final Set<EntityType> denied = EnumSet.noneOf(EntityType.class);
    private MarkGuard markGuard = new MarkGuard(List.of(), List.of(), List.of());
    private String protectedMessage;
    private boolean logProtected;
    private boolean logCaptures;

    public CatchConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        plugin.reloadConfig();
        var config = plugin.getConfig();
        Material trigger = Material.matchMaterial(config.getString("trigger-item", "LEAD"));
        triggerItem = trigger == null ? Material.LEAD : trigger;
        requireSneak = config.getBoolean("require-sneak", true);
        consumeTrigger = config.getBoolean("consume-trigger", true);
        requireOwner = config.getBoolean("require-owner", true);
        townCheck = config.getBoolean("towny-check", true);
        showLore = config.getBoolean("show-lore", true);
        skipHorses = config.getBoolean("skip-horses", true);

        protectedMessage = config.getString("protected-entities.message",
                "これは他のプラグインが使っている NPC なので捕まえられません");
        logProtected = config.getBoolean("protected-entities.log", true);
        logCaptures = config.getBoolean("log-captures", true);
        markGuard = new MarkGuard(
                config.getStringList("protected-entities.pdc-keys"),
                config.getStringList("protected-entities.metadata-keys"),
                config.getStringList("protected-entities.scoreboard-tags"),
                config.getBoolean("protected-entities.traits.enabled", true),
                config.getBoolean("protected-entities.traits.require-no-ai", true),
                config.getBoolean("protected-entities.traits.require-invulnerable", true),
                config.getBoolean("protected-entities.traits.require-custom-name", true),
                config.getStringList("protected-entities.locations"));

        denied.clear();
        for (String name : config.getStringList("denied-types")) {
            try {
                denied.add(EntityType.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("denied-types に知らない種類があります: " + name);
            }
        }
    }

    public Material triggerItem() {
        return triggerItem;
    }

    public boolean requireSneak() {
        return requireSneak;
    }

    public boolean consumeTrigger() {
        return consumeTrigger;
    }

    public boolean requireOwner() {
        return requireOwner;
    }

    public boolean townCheck() {
        return townCheck;
    }

    public boolean showLore() {
        return showLore;
    }

    public boolean skipHorses() {
        return skipHorses;
    }

    public Set<EntityType> denied() {
        return denied;
    }

    /** 機能 NPC を弾くための印。reload で作り直される。 */
    public MarkGuard markGuard() {
        return markGuard;
    }

    public String protectedMessage() {
        return protectedMessage;
    }

    public boolean logProtected() {
        return logProtected;
    }

    /** 捕獲が成立したときもログに残す（CoreProtect に残らないため、唯一の追跡手段になる）。 */
    public boolean logCaptures() {
        return logCaptures;
    }
}
