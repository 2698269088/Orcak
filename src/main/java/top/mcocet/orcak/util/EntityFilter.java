package top.mcocet.orcak.util;

import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.entity.AbstractVillager;

/**
 * 判断实体是否受保护，清理时跳过这些实体
 */
public final class EntityFilter {

    private EntityFilter() {
    }

    public static boolean isProtected(Entity entity) {
        if (entity == null) {
            return true;
        }
        if (entity instanceof Player) {
            return true;
        }
        if (entity instanceof ArmorStand) {
            return true;
        }
        if (entity instanceof Hanging) {
            // 画、物品展示框、拴绳结等
            return true;
        }
        if (entity instanceof AbstractVillager || entity instanceof Villager) {
            return true;
        }
        if (entity instanceof Tameable && ((Tameable) entity).isTamed()) {
            return true;
        }
        if (entity.getCustomName() != null) {
            return true;
        }
        return entity.hasMetadata("NPC");
    }
}
