package ru.winlaunch.invwalk;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/** The keys that keep working while a container screen is open. */
public final class InvWalk {
    private InvWalk() {}

    public static KeyMapping[] keys(Minecraft mc) {
        var o = mc.options;
        return new KeyMapping[] {o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint};
    }

    /** True when a text field of the screen has the keyboard, so letters must stay in the field. */
    public static boolean typing(Screen screen) {
        return screen.getFocused() instanceof EditBox box && box.isFocused() && box.canConsumeInput();
    }

    /** Hands a movement key to the game while a container screen is open. */
    public static void press(Minecraft mc, Screen screen, KeyEvent event) {
        if (typing(screen)) return;
        for (KeyMapping k : keys(mc)) {
            if (k.matches(event)) k.setDown(true);
        }
    }
}
