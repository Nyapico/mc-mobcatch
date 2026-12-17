package net.domcraft.mobcatch;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Towny の町の判定をここだけに閉じる。
 *
 * <p>Towny が入っていないサーバーでは**このクラスに触らない**（触ると NoClassDefFoundError）。
 * 呼ぶ前に {@code MobCatchPlugin.hasTowny()} で確かめること。
 */
final class TownGuard {

    /** その場所が誰かの町の中か。 */
    boolean insideTown(Location location) {
        return TownyAPI.getInstance().getTown(location) != null;
    }

    /** その人がその場所の町に入っているか。 */
    boolean memberOfTownAt(Player player, Location location) {
        Town town = TownyAPI.getInstance().getTown(location);
        if (town == null) {
            return true;
        }
        Resident resident = TownyAPI.getInstance().getResident(player);
        if (resident == null) {
            return false;
        }
        Town own = resident.getTownOrNull();
        return own != null && own.getUUID().equals(town.getUUID());
    }
}
