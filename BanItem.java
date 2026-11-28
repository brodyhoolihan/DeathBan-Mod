package dev.deathbandynamic;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

/** The "ban property" you can put on any item. Stored in the item's custom data, so it works on any item. */
public final class BanItem {
    private static final String KEY = "dynamicdeathban_duration";

    private BanItem() {}

    /** The ban time of the item that killed the victim, or null if it wasn't a ban item. */
    public static String durationFor(ServerPlayer victim, DamageSource src) {
        if (!(src.getEntity() instanceof Player attacker) || attacker == victim) return null;
        ItemStack weapon = src.getWeaponItem();
        if ((weapon == null || weapon.isEmpty()) && src.getDirectEntity() == attacker) {
            weapon = attacker.getMainHandItem();
        }
        return read(weapon);
    }

    public static String read(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        String d = data.copyTag().getStringOr(KEY, "");
        return d.isEmpty() ? null : d;
    }

    public static void apply(ItemStack stack, String duration) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(KEY, duration));
        DynamicDeathBanConfig.BanItemConfig cfg = DynamicDeathBan.config.banItem;
        if (cfg.glint) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
        if (cfg.lore != null && !cfg.lore.isEmpty()) {
            stack.set(DataComponents.LORE,
                    new ItemLore(List.of(DynamicDeathBan.text(cfg.lore.replace("%duration%", duration)))));
        }
    }

    public static void clear(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(KEY));
        stack.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        stack.remove(DataComponents.LORE);
    }
}
