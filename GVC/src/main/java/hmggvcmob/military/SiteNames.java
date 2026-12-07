package hmggvcmob.military;

import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.StatCollector;

public final class SiteNames {
    private SiteNames() {}

    public static String key(String id) { return "gvc.military.gui.site." + id; }

    public static String fallback(String id) {
        MilitarySites.Definition definition = MilitarySites.definition(id);
        if (definition != null && definition.displayName != null && !definition.displayName.trim().isEmpty()) {
            return definition.displayName.trim();
        }
        StringBuilder name = new StringBuilder();
        for (String word : id.split("[_.-]+")) {
            if (word.isEmpty()) continue;
            if (name.length() > 0) name.append(' ');
            name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return name.length() == 0 ? "Settlement" : name.toString();
    }

    static IChatComponent chat(String id) {
        return StatCollector.canTranslate(key(id)) ? new ChatComponentTranslation(key(id)) : new ChatComponentText(fallback(id));
    }
}
