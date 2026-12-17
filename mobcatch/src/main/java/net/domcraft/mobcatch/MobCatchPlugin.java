package net.domcraft.mobcatch;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * モブをスポーンエッグにして持ち運べるようにする。
 *
 * <p>HorseMaster の「リードでスニーク右クリック → スポーンエッグ」を、**馬以外のモブへ広げたもの**。
 * 状態の保存は {@code Entity#createSnapshot()} に任せているので、名前・体力・持ち物・効果などが
 * そのまま戻る。
 *
 * <p>馬系は HorseMaster が担当するので、こちらでは触らない（`skip-horses: true`）。
 */
public final class MobCatchPlugin extends JavaPlugin {

    private CatchConfig config;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        config = new CatchConfig(this);

        TownGuard townGuard = null;
        if (config.townCheck()) {
            if (hasPlugin("Towny")) {
                townGuard = new TownGuard();
                getLogger().info("Towny を見て、よその町の中では捕まえられないようにします");
            } else {
                getLogger().info("Towny が無いので、町による制限はかかりません");
            }
        }

        CatchPolicy policy = new CatchPolicy(config.denied(), config.skipHorses());
        CatchService service = new CatchService(this, config, policy, townGuard);
        getServer().getPluginManager().registerEvents(new CatchListener(config, service), this);

        // 起動時に自己検査を走らせる（設定した印が本当に効くか・普通のモブを巻き込まないか）
        int ng = SelfTest.runQuiet(config.markGuard());
        if (ng > 0) {
            getLogger().warning("自己検査に失敗しました（NG " + ng + " 件）。"
                    + "protected-entities の書き方を確認してください");
        }

        getLogger().info("モブの捕獲を開始しました（" + config.triggerItem()
                + " を持ってスニーク右クリック / 除外 " + config.denied().size() + " 種 / "
                + "機能 NPC の印 " + config.markGuard().ruleCount() + " 件）");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("mobcatch.admin")) {
            sender.sendMessage("権限がありません");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("check")) {
            return check(sender, args);
        }
        config.load();
        sender.sendMessage("mobcatch の設定を読み直しました（除外 " + config.denied().size()
                + " 種 / 機能 NPC の印 " + config.markGuard().ruleCount() + " 件）");
        return true;
    }

    /**
     * 周りの実体に印が付いているかを調べる。「なぜ捕まえられないのか」を確かめる用。
     *
     * <pre>
     *   /mobcatch check [半径]                      （プレイヤー: 自分の周り）
     *   /mobcatch check &lt;world&gt; &lt;x&gt; &lt;y&gt; &lt;z&gt; [半径]  （コンソールでも使える）
     * </pre>
     */
    private boolean check(CommandSender sender, String[] args) {
        Location center;
        double radius;
        try {
            if (args.length >= 5) {
                World world = getServer().getWorld(args[1]);
                if (world == null) {
                    sender.sendMessage("そのワールドはありません: " + args[1]);
                    return true;
                }
                center = new Location(world, Double.parseDouble(args[2]),
                        Double.parseDouble(args[3]), Double.parseDouble(args[4]));
                radius = args.length >= 6 ? Double.parseDouble(args[5]) : 8;
            } else if (sender instanceof Player player) {
                center = player.getLocation();
                radius = args.length >= 2 ? Double.parseDouble(args[1]) : 8;
            } else {
                sender.sendMessage("使い方: /mobcatch check <world> <x> <y> <z> [半径]");
                return true;
            }
        } catch (NumberFormatException e) {
            sender.sendMessage("数値が読めません: " + String.join(" ", args));
            return true;
        }

        MarkGuard guard = config.markGuard();
        int found = 0;
        for (Entity entity : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            String mark = guard.problem(entity);
            found++;
            sender.sendMessage("- " + entity.getType() + " "
                    + entity.getLocation().getBlockX() + "," + entity.getLocation().getBlockY()
                    + "," + entity.getLocation().getBlockZ()
                    + (mark == null ? " → 捕獲できる" : " → 保護（" + mark + "）"));
        }
        sender.sendMessage("半径 " + radius + " に " + found + " 体（印 "
                + guard.ruleCount() + " 件で判定）");
        return true;
    }

    private boolean hasPlugin(String name) {
        var plugin = getServer().getPluginManager().getPlugin(name);
        return plugin != null && plugin.isEnabled();
    }
}
