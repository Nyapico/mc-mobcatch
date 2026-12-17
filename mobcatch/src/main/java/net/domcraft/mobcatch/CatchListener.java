package net.domcraft.mobcatch;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * トリガーアイテム（既定はリード）を持って右クリックしたときに捕まえる。
 *
 * <p>オフハンドでも飛んでくるので、**メインハンドだけ**を見る。
 * リード繋ぎが先に走らないよう、捕まえたらイベントを止める。
 */
public final class CatchListener implements Listener {

    private final CatchConfig config;
    private final CatchService service;

    public CatchListener(CatchConfig config, CatchService service) {
        this.config = config;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getInventory().getItemInMainHand().getType() != config.triggerItem()) {
            return;
        }
        if (config.requireSneak() && !player.isSneaking()) {
            // スニークしていないときは、バニラのリード繋ぎに任せる
            return;
        }
        if (service.capture(player, event.getRightClicked())) {
            event.setCancelled(true);
        }
    }
}
