package ru.winlaunch.visuals.gui;

import net.minecraft.client.resources.language.I18n;

/** Texts of the Christmas page (lang keys winvisuals.xmas.*). */
final class XmasText {
    private XmasText() {}

    static String t(String key) {
        return I18n.get("winvisuals.xmas." + key);
    }
}
