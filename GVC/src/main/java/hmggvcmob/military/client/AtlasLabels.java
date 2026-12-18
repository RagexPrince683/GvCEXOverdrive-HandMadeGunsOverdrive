package hmggvcmob.military.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.nbt.NBTTagCompound;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Screen-space label placement shared by faction, region and site annotations. */
final class AtlasLabels {
    private static final int[] NUDGES = {0, -15, 15, -26, 26};
    private final List<Box> used = new ArrayList<>();
    private final List<Box> siteNames = new ArrayList<>();
    private Box view;
    private FontRenderer font;

    void begin(FontRenderer font, int left, int top, int right, int bottom) {
        this.font = font;
        view = new Box(left + 2, top + 2, right - 2, bottom - 2);
        used.clear();
        siteNames.clear();
        reserve(left, top, left + 22, top + 25);
        reserve(left, bottom - 18, right, bottom);
    }

    void reserve(int left, int top, int right, int bottom) {
        used.add(new Box(left, top, right, bottom));
    }

    boolean area(String name, int x, int y, int left, int top, int right, int bottom, int color, NBTTagCompound insignia) {
        if (name.isEmpty()) return false;
        int badge = insignia == null ? 0 : 12;
        int available = Math.min(160, Math.min(view.right - view.left, right - left) - 9) - badge;
        if (available < 24) return false;
        List<String> lines = wrap(name, available);
        if (lines.isEmpty()) return false;
        int width = width(lines) + badge + 8, height = lines.size() * 9 + 6;
        if (height > bottom - top || height > view.bottom - view.top) return false;
        int minX = Math.max(view.left, left), maxX = Math.min(view.right, right) - width;
        int minY = Math.max(view.top, top), maxY = Math.min(view.bottom, bottom) - height;
        if (minX > maxX || minY > maxY) return false;
        int sx = Math.max(minX, Math.min(x - width / 2, maxX));
        int sy = Math.max(minY, Math.min(y - height / 2, maxY));
        if (Math.abs(x - sx - width / 2) > 36 || Math.abs(y - sy - height / 2) > 36) return false;
        for (int offset : NUDGES) {
            int at = sy + offset;
            if (at < minY || at > maxY) continue;
            if (place(lines, sx, at, width, height, color, insignia)) return true;
        }
        return false;
    }

    void site(NBTTagCompound site, String name, int x, int y, int markerRadius, int color) {
        List<String> lines = wrap(name, 110);
        if (lines.isEmpty()) return;
        int width = width(lines) + 8, height = lines.size() * 9 + 6;
        int gap = markerRadius + 4;
        if (place(lines, x + gap, y - height / 2, width, height, color, null)
                || place(lines, x - gap - width, y - height / 2, width, height, color, null)
                || place(lines, x - width / 2, y + gap, width, height, color, null)) {
            Box box = used.get(used.size() - 1);
            box.site = site;
            siteNames.add(box);
        }
    }

    NBTTagCompound siteAt(int x, int y) {
        for (Box box : siteNames) {
            if (x >= box.left && x < box.right && y >= box.top && y < box.bottom) return box.site;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<String> wrap(String name, int maximum) {
        if (font.getStringWidth(name) <= maximum) return Collections.singletonList(name);
        List<String> lines = font.listFormattedStringToWidth(name, maximum);
        return lines.size() <= 2 ? lines : Collections.emptyList();
    }

    private int width(List<String> lines) {
        int width = 0;
        for (String line : lines) width = Math.max(width, font.getStringWidth(line));
        return width;
    }

    private boolean place(List<String> lines, int x, int y, int width, int height, int color, NBTTagCompound insignia) {
        Box label = new Box(x - 2, y - 2, x + width + 2, y + height + 2);
        if (!view.contains(label)) return false;
        for (Box other : used) if (label.overlaps(other)) return false;
        used.add(label);
        Gui.drawRect(x, y, x + width, y + height, 0xD629302E);
        int left = x + 4;
        if (insignia != null) {
            Gui.drawRect(x, y, x + 1, y + height, color | 0xFF000000);
            FactionInsignia.drawIdentity(insignia, left, y + (height - 10) / 2, 10, true);
            left += 12;
        }
        for (int index = 0; index < lines.size(); index++) font.drawStringWithShadow(lines.get(index), left, y + 3 + index * 9, color);
        return true;
    }

    private static final class Box {
        final int left, top, right, bottom;
        NBTTagCompound site;

        Box(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        boolean contains(Box other) {
            return other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom;
        }

        boolean overlaps(Box other) {
            return left < other.right && right > other.left && top < other.bottom && bottom > other.top;
        }
    }
}
