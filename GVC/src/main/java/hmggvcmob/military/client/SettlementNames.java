package hmggvcmob.military.client;

import hmggvcmob.military.SiteNames;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.NBTTagCompound;

final class SettlementNames {
    private SettlementNames() {}

    static String name(String id, String fallback) {
        String key = SiteNames.key(id);
        String name = I18n.format(key);
        return key.equals(name) ? (fallback.isEmpty() ? SiteNames.fallback(id) : fallback) : name;
    }

    static String name(NBTTagCompound site) {
        return name(site.getString("Type"), site.getString("SiteName"));
    }

    static String controller(NBTTagCompound site) {
        String controller = site.getString("Controller");
        return controller.isEmpty() ? I18n.format("gvc.military.gui.faction_unclaimed") : controller;
    }
}
