package com.vud.standalone;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.DisplayCutout;

/**
 * 透明状态栏 + 沉浸式导航栏（小白条）：
 * 内容延伸到系统栏下方，再由根布局按系统栏 inset 加内边距；
 * 图标深浅随当前主题（浅色主题深色图标 / 深色主题浅色图标）。
 */
public final class EdgeToEdge {
    private EdgeToEdge() {
    }

    public static boolean isNight(Activity a) {
        return (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    @SuppressWarnings("deprecation")
    public static void apply(Activity a) {
        Window w = a.getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        // Android 8.0/8.1 的浅色导航栏图标只在导航栏不透明时生效，这俩版本保留纯色导航栏
        final boolean edgeNav = Build.VERSION.SDK_INT >= 28;
        w.setNavigationBarColor(edgeNav ? Color.TRANSPARENT : a.getColor(R.color.surface));
        if (Build.VERSION.SDK_INT >= 29) {
            w.setStatusBarContrastEnforced(false);
            w.setNavigationBarContrastEnforced(false);
        }
        // 刘海/挖孔区域：默认策略下横屏时窗口会被挤到挖孔之外，屏幕一侧留出黑边。
        // 这里允许内容延伸到挖孔区域（Android 11+ 用 ALWAYS，9/10 用 SHORT_EDGES），
        // 再由 applyInsets 按挖孔安全区加内边距，背景色铺满整个屏幕。
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        boolean dark = isNight(a);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            EdgeToEdge30.setAppearance(w, dark);
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
            if (edgeNav) flags |= View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    /** 给根布局加系统栏内边距，保留原有 padding。 */
    @SuppressWarnings("deprecation")
    public static void applyInsets(final View root) {
        if (root == null) return;
        final int baseL = root.getPaddingLeft();
        final int baseT = root.getPaddingTop();
        final int baseR = root.getPaddingRight();
        final int baseB = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int l = insets.getSystemWindowInsetLeft();
                int t = insets.getSystemWindowInsetTop();
                int r = insets.getSystemWindowInsetRight();
                int b = insets.getSystemWindowInsetBottom();
                // 挖孔安全区（Android 9/10 的系统栏 inset 不含挖孔，需要单独取）
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout dc = insets.getDisplayCutout();
                    if (dc != null) {
                        l = Math.max(l, dc.getSafeInsetLeft());
                        t = Math.max(t, dc.getSafeInsetTop());
                        r = Math.max(r, dc.getSafeInsetRight());
                        b = Math.max(b, dc.getSafeInsetBottom());
                    }
                }
                v.setPadding(baseL + l, baseT + t, baseR + r, baseB + b);
                return insets;
            }
        });
        root.requestApplyInsets();
    }
}
