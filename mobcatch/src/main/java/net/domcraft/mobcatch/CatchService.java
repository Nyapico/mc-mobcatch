package net.domcraft.mobcatch;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntitySnapshot;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SpawnEggMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

/**
 * モブをスポーンエッグにする。
 *
 * <p>状態の引き継ぎは {@link Entity#createSnapshot()} が作る NBT をそのまま
 * スポーンエッグへ入れて行う（HorseMaster と同じやり方）。
 * 名前・体力・年齢・なつき度・持ち物・効果など、そのモブが持っているものが丸ごと乗り、
 * 使ったときにバニラが復元する。**こちらで項目を選んで写す処理は要らない。**
 */
public final class CatchService {

    public static final String PERM_USE = "mobcatch.use";
    public static final String PERM_BYPASS = "mobcatch.bypass";

    private final JavaPlugin plugin;
    private final CatchConfig config;
    private final CatchPolicy policy;
    private final TownGuard townGuard;

    public CatchService(JavaPlugin plugin, CatchConfig config, CatchPolicy policy, TownGuard townGuard) {
        this.plugin = plugin;
        this.config = config;
        this.policy = policy;
        this.townGuard = townGuard;
    }

    /**
     * 捕まえる。断るときは理由を本人へ伝える。
     *
     * @return 捕まえたら true（呼び出し側はイベントをキャンセルする）
     */
    public boolean capture(Player player, Entity entity) {
        if (!player.hasPermission(PERM_USE)) {
            deny(player, CatchPolicy.Reason.NO_PERMISSION);
            return false;
        }
        // 同じ tick に2回届くと、消したはずのモブからもう1個エッグが出て複製になる
        if (!entity.isValid() || entity.isDead()) {
            return false;
        }
        // 他のプラグインの機能 NPC（釣りの交換村人など）。**種類では弾けないので印で見る。**
        // 種類の判定より先に置く。Citizens のようにプレイヤー型の NPC もあり、
        // そちらだと「スポーンエッグがありません」という的外れな案内になってしまうため。
        String mark = config.markGuard().problem(entity);
        if (mark != null) {
            player.sendMessage(Component.text(config.protectedMessage(), NamedTextColor.RED));
            if (config.logProtected()) {
                plugin.getLogger().info("機能 NPC の捕獲を止めました: " + player.getName()
                        + " → " + entity.getType() + " (" + mark + ")");
            }
            // 捕まえていないが、リード繋ぎまで走ると NPC がリードで引っ張られる。イベントは止める
            return true;
        }
        CatchPolicy.Reason typeProblem = policy.typeProblem(entity.getType());
        if (typeProblem != null) {
            // 馬は HorseMaster に任せるので、黙って通す
            if (typeProblem != CatchPolicy.Reason.HORSE) {
                deny(player, typeProblem);
            }
            return false;
        }
        if (!entity.getPassengers().isEmpty()) {
            deny(player, CatchPolicy.Reason.HAS_PASSENGER);
            return false;
        }
        if (entity instanceof LivingEntity living && living.isLeashed()) {
            deny(player, CatchPolicy.Reason.LEASHED);
            return false;
        }

        boolean bypass = player.hasPermission(PERM_BYPASS);
        boolean tamed = config.requireOwner() && entity instanceof Tameable tameable && tameable.isTamed();
        boolean owner = !tamed || (entity instanceof Tameable tameable
                && tameable.getOwner() != null
                && tameable.getOwner().getUniqueId().equals(player.getUniqueId()));
        boolean insideTown = false;
        boolean townMember = true;
        if (config.townCheck() && townGuard != null) {
            insideTown = townGuard.insideTown(entity.getLocation());
            townMember = townGuard.memberOfTownAt(player, entity.getLocation());
        }
        CatchPolicy.Reason access = policy.accessProblem(tamed, owner, insideTown, townMember, bypass);
        if (access != null) {
            deny(player, access);
            return false;
        }

        Material eggType = CatchPolicy.eggOf(entity.getType());
        EntitySnapshot snapshot = entity.createSnapshot();
        if (eggType == null || snapshot == null) {
            plugin.getLogger().warning("スナップショットを作れませんでした: " + entity.getType());
            deny(player, CatchPolicy.Reason.NO_EGG);
            return false;
        }

        ItemStack egg = new ItemStack(eggType);
        if (!(egg.getItemMeta() instanceof SpawnEggMeta meta)) {
            deny(player, CatchPolicy.Reason.NO_EGG);
            return false;
        }
        meta.setSpawnedEntity(snapshot);
        if (config.showLore()) {
            meta.lore(loreOf(entity));
        }
        egg.setItemMeta(meta);

        if (config.consumeTrigger() && player.getGameMode() != GameMode.CREATIVE) {
            player.getInventory().getItemInMainHand().setAmount(
                    player.getInventory().getItemInMainHand().getAmount() - 1);
        }
        // 先に消してから渡す（渡してから消すと、消し損ねたときに増える）
        entity.remove();
        player.getInventory().addItem(egg).values()
                .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
        if (config.logCaptures()) {
            // **捕獲は entity.remove() なので CoreProtect には残らない。** ここだけが痕跡になる
            var at = player.getLocation();
            plugin.getLogger().info("捕獲: " + player.getName() + " → " + entity.getType()
                    + "「" + nameOf(entity) + "」 " + at.getWorld().getName() + " "
                    + at.getBlockX() + "," + at.getBlockY() + "," + at.getBlockZ());
        }
        player.playSound(player.getLocation(), Sound.ENTITY_CHICKEN_EGG, 1f, 1.4f);
        player.sendMessage(Component.text("捕まえました: " + nameOf(entity), NamedTextColor.GREEN));
        return true;
    }

    /** 中身が分かるように説明文を付ける。 */
    private List<Component> loreOf(Entity entity) {
        List<Component> lore = new ArrayList<>();
        lore.add(line("§7中身: §f" + nameOf(entity)));
        if (entity instanceof LivingEntity living) {
            lore.add(line("§7体力: §f" + Math.round(living.getHealth())
                    + " / " + Math.round(living.getAttribute(
                            org.bukkit.attribute.Attribute.MAX_HEALTH).getValue())));
        }
        if (entity instanceof Tameable tameable && tameable.isTamed() && tameable.getOwner() != null) {
            lore.add(line("§7飼い主: §f" + tameable.getOwner().getName()));
        }
        lore.add(line("§7置くと、捕まえたときの状態で戻ります"));
        return lore;
    }

    private static String nameOf(Entity entity) {
        if (entity.customName() != null) {
            return PlainTextComponentSerializer.plainText().serialize(entity.customName());
        }
        return PlainTextComponentSerializer.plainText().serialize(entity.name());
    }

    private static Component line(String text) {
        return net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                .deserialize(text).decoration(TextDecoration.ITALIC, false);
    }

    private static void deny(Player player, CatchPolicy.Reason reason) {
        player.sendMessage(Component.text(reason.message(), NamedTextColor.RED));
    }
}
