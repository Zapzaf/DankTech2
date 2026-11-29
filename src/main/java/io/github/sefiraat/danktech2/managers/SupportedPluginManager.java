package io.github.sefiraat.danktech2.managers;

import com.bgsoftware.wildstacker.api.WildStackerAPI;
import com.gmail.nossr50.mcMMO;
import com.gmail.nossr50.util.skills.CombatUtils;
import io.github.sefiraat.danktech2.DankTech2;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.logging.Level;

@Getter
public class SupportedPluginManager {

    private final boolean isMcMMO;
    private final boolean wildStacker;
    private boolean roseStacker;

    /*
     * RoseStacker is called by reflection: its Maven repository (repo.rosewooddev.io) is often down, which
     * stopped this addon from building at all. The calls are the same as before:
     * RoseStackerAPI.getInstance().getStackedItem(item), StackedItem#getStackSize() and #setStackSize(int).
     */
    private Object roseStackerAPI;
    private Method roseGetStackedItem;
    private Method roseGetStackSize;
    private Method roseSetStackSize;

    public SupportedPluginManager() {
        isMcMMO = Bukkit.getPluginManager().isPluginEnabled("mcMMO");
        wildStacker = Bukkit.getPluginManager().isPluginEnabled("WildStacker");
        roseStacker = Bukkit.getPluginManager().isPluginEnabled("RoseStacker");

        if (roseStacker) {
            try {
                Class<?> api = Class.forName("dev.rosewood.rosestacker.api.RoseStackerAPI");
                Class<?> stackedItem = Class.forName("dev.rosewood.rosestacker.stack.StackedItem");
                this.roseStackerAPI = api.getMethod("getInstance").invoke(null);
                this.roseGetStackedItem = api.getMethod("getStackedItem", Item.class);
                this.roseGetStackSize = stackedItem.getMethod("getStackSize");
                this.roseSetStackSize = stackedItem.getMethod("setStackSize", int.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                DankTech2.getInstance().getLogger().log(Level.WARNING, "Could not hook into RoseStacker, ignoring it", e);
                roseStacker = false;
            }
        }
    }

    /**
     * Damaging an entity and attributing to a player will make mcMMO give exp based
     * on the held item. If mcMMO is installed, we need to flag the entity to be ignored
     * briefly.
     *
     * @param livingEntity The {@link LivingEntity} to be damaged
     * @param player       The {@link Player} to attribute the damage/drops to
     * @param damage       The damage to apply
     */
    public void playerDamageWithoutMcMMO(LivingEntity livingEntity, Player player, double damage) {
        markEntityMcMMOIgnoreDamage(livingEntity);
        livingEntity.damage(damage, player);
        clearEntityMcMMOIgnoreDamage(livingEntity);
    }

    public void markBlockPlaced(Block block) {
        if (isMcMMO) {
            mcMMO.getPlaceStore().setTrue(block);
        }
    }

    public void markEntityMcMMOIgnoreDamage(LivingEntity livingEntity) {
        if (isMcMMO) CombatUtils.applyIgnoreDamageMetadata(livingEntity);
    }

    public void clearEntityMcMMOIgnoreDamage(LivingEntity livingEntity) {
        if (isMcMMO) CombatUtils.removeIgnoreDamageMetadata(livingEntity);
    }

    public int getStackAmount(Item item) {
        if (wildStacker) {
            return WildStackerAPI.getItemAmount(item);
        } else if (roseStacker) {
            Object stackedItem = roseStackedItem(item);
            return stackedItem == null ? item.getItemStack().getAmount() : (int) roseInvoke(roseGetStackSize, stackedItem);
        } else {
            return item.getItemStack().getAmount();
        }
    }

    public void setStackAmount(Item item, int amount) {
        if (wildStacker) {
            WildStackerAPI.getStackedItem(item).setStackAmount(amount, true);
        } else if (roseStacker) {
            Object stackedItem = roseStackedItem(item);
            if (stackedItem == null) {
                item.getItemStack().setAmount(amount);
            } else {
                roseInvoke(roseSetStackSize, stackedItem, amount);
            }
        } else {
            item.getItemStack().setAmount(amount);
        }
    }

    private Object roseStackedItem(Item item) {
        return roseInvoke(roseGetStackedItem, roseStackerAPI, item);
    }

    private static Object roseInvoke(Method method, Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("RoseStacker call failed: " + method.getName(), e);
        }
    }
}
