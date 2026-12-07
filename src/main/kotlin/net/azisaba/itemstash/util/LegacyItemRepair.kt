package net.azisaba.itemstash.util

import org.bukkit.Bukkit
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import java.lang.reflect.Method
import java.util.logging.Level

/**
 * Repairs items that were stored on 1.15.2 (MythicMobs 4) before they are handed to a player.
 *
 * Paper's DataFixer upgrades the vanilla data of those items, but the MythicMobs 4 `MYTHIC_TYPE` tag only ends up in
 * `minecraft:custom_data`, so MythicMobs 5 no longer recognizes them. MythicItemFixer (formerly MythicItemIdCompat)
 * converts such items in inventories through events, which do not fire when ItemStash puts items into an inventory
 * directly; it exposes `preserveMythicId(ItemStack)` for that case, which is called here through reflection (no
 * compile-time dependency). The same call also turns items whose current MythicMobs definition is a plain vanilla item
 * back into that vanilla item, so they go into a StorageBox of the vanilla item and stack with it right away.
 *
 * Must be called on the main thread.
 */
object LegacyItemRepair {
    /** The plugin is looked up by these names, in this order (MythicItemFixer is the current name). */
    private val PLUGIN_NAMES = listOf("MythicItemFixer", "MythicItemIdCompat")

    private var cachedPlugin: Plugin? = null
    private var cachedMethod: Method? = null
    private var errors = 0

    private fun preserveMethod(): Pair<Plugin, Method>? {
        val plugin = PLUGIN_NAMES.asSequence()
            .mapNotNull { Bukkit.getPluginManager().getPlugin(it) }
            .firstOrNull { it.isEnabled } ?: return null
        if (plugin !== cachedPlugin) {
            cachedPlugin = plugin
            cachedMethod = try {
                plugin.javaClass.getMethod("preserveMythicId", ItemStack::class.java)
            } catch (e: ReflectiveOperationException) {
                Bukkit.getLogger().log(Level.WARNING, "[ItemStash] ${plugin.name} does not provide preserveMythicId", e)
                null
            }
        }
        return cachedMethod?.let { plugin to it }
    }

    /** Repairs the item in place. */
    fun repair(item: ItemStack) {
        if (item.type.isAir) return
        val (plugin, method) = preserveMethod() ?: return
        try {
            method.invoke(plugin, item)
        } catch (e: ReflectiveOperationException) {
            if (++errors <= 10) Bukkit.getLogger().log(Level.WARNING, "[ItemStash] Could not repair legacy item $item", e)
        } catch (e: RuntimeException) {
            if (++errors <= 10) Bukkit.getLogger().log(Level.WARNING, "[ItemStash] Could not repair legacy item $item", e)
        }
    }
}
