package com.vud.standalone;

import android.view.Window;
import android.view.WindowInsetsController;

/** Android 11+ 的系统栏外观设置（单独成类，避免低版本加载）。 */
final class EdgeToEdge30 {
    private EdgeToEdge30() {
    }

    static void setAppearance(Window w, boolean dark) {
        WindowInsetsController c;
        try {
            c = w.getInsetsController();
        } catch (RuntimeException e) {
            // Android 11-14 的 PhoneWindow.getInsetsController() 在 decor 未创建时会 NPE
            return;
        }
        if (c == null) return;
        int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        c.setSystemBarsAppearance(dark ? 0 : mask, mask);
    }
}
