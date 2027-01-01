package app.spicetify.extension.spotify.glass;

import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

/**
 * Keeps lightweight runtime diagnostics for the Liquid Glass navigation bar so issues on live
 * Spotify builds can be inspected and copied right from Spicetify settings.
 */
public final class SpotifyGlassDiagnostics {
    private static volatile String state = "Not started";
    private static volatile String activityName = "none";
    private static volatile String mainContentInfo = "not checked";
    private static volatile String navBarInfo = "not checked";
    private static volatile String tabsInfo = "none";
    private static volatile String chromeInfo = "not scanned";
    private static volatile String miniTree = "";
    private static volatile String viewTree = "";
    private static volatile String lastError = "";
    private static volatile String lastCrash = "";
    private static volatile boolean crashHandlerInstalled;

    private SpotifyGlassDiagnostics() {}

    static void installCrashRecorder(android.content.Context context) {
        if (context == null) return;
        android.content.Context app = context.getApplicationContext();
        android.content.SharedPreferences prefs = app.getSharedPreferences(HexaGunGlassConfig.PREFS_NAME, android.content.Context.MODE_PRIVATE);
        lastCrash = prefs.getString("last_glass_crash", "");
        if (crashHandlerInstalled) return;
        crashHandlerInstalled = true;
        Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                StringWriter sw = new StringWriter();
                throwable.printStackTrace(new PrintWriter(sw));
                String text = sw.toString();
                if (text.length() > 1400) text = text.substring(0, 1400) + "...";
                prefs.edit().putString("last_glass_crash", text).commit();
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(thread, throwable);
        });
    }

    static void setState(String value) {
        state = value == null ? "" : value;
    }

    static void setChromeInfo(String value) {
        chromeInfo = value == null ? "none" : value;
    }

    static void setMiniTree(String value) {
        miniTree = value == null ? "" : value;
    }

    static void setActivity(String value) {
        activityName = value == null ? "none" : value;
    }

    static void setMainContent(View view, String idName) {
        mainContentInfo = describeRoot(view, idName);
    }

    static void setNavBar(View view, String idName) {
        navBarInfo = describeRoot(view, idName);
        viewTree = view == null ? "" : dumpTree(view, 0, 3, new StringBuilder(), 0);
    }

    static void setTabs(List<SpotifyTabDiscovery.DiscoveredTab> tabs) {
        if (tabs == null || tabs.isEmpty()) {
            tabsInfo = "0 tabs discovered";
            return;
        }
        StringBuilder out = new StringBuilder();
        out.append(tabs.size()).append(" tabs: ");
        for (int i = 0; i < tabs.size(); i++) {
            if (i > 0) out.append(", ");
            SpotifyTabDiscovery.DiscoveredTab tab = tabs.get(i);
            out.append(tab.id);
            if (tab.label != null && tab.label.length() > 0) out.append("(\"").append(tab.label).append("\")");
            if (tab.selected) out.append("*");
            if (!tab.opens) out.append("[btn]");
            if (tab.iconView == null) out.append("[no-icon]");
        }
        tabsInfo = out.toString();
    }

    static void recordError(String where, Throwable error) {
        if (error == null) return;
        StringWriter sw = new StringWriter();
        sw.append(where).append(": ");
        error.printStackTrace(new PrintWriter(sw));
        String full = sw.toString();
        lastError = full.length() > 1200 ? full.substring(0, 1200) + "..." : full;
    }

    static void clearError() {
        lastError = "";
    }

    public static String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append("State: ").append(state).append('\n');
        sb.append("Activity: ").append(activityName).append('\n');
        sb.append("main_content: ").append(mainContentInfo).append('\n');
        sb.append("nav_bar: ").append(navBarInfo).append('\n');
        sb.append("Tabs: ").append(tabsInfo).append('\n');
        sb.append("Chrome: ").append(chromeInfo);
        if (!lastCrash.isEmpty()) {
            sb.append("\nLast crash:\n").append(lastCrash);
        }
        if (!lastError.isEmpty()) {
            sb.append("\nLast error:\n").append(lastError);
        }
        if (!miniTree.isEmpty()) {
            sb.append("\nMini tree:\n").append(miniTree);
        }
        if (!viewTree.isEmpty()) {
            sb.append("\nNav tree:\n").append(viewTree);
        }
        return sb.toString();
    }

    private static String describeRoot(View view, String idName) {
        if (view == null) return "missing";
        return idName + " " + view.getClass().getSimpleName()
                + " " + view.getWidth() + "x" + view.getHeight()
                + " vis=" + vis(view.getVisibility())
                + " shown=" + view.isShown()
                + " alpha=" + view.getAlpha();
    }

    private static String vis(int visibility) {
        if (visibility == View.VISIBLE) return "V";
        if (visibility == View.INVISIBLE) return "I";
        return "G";
    }

    private static String dumpTree(View view, int depth, int maxDepth, StringBuilder out, int lines) {
        if (lines >= 24 || depth > maxDepth) return out.toString();
        for (int i = 0; i < depth; i++) out.append("  ");
        out.append(view.getClass().getSimpleName());
        Class<?> sup = view.getClass().getSuperclass();
        if (sup != null && sup != Object.class && sup != View.class && sup != ViewGroup.class) {
            out.append("(:").append(sup.getSimpleName()).append(")");
        }
        if (view.getId() != View.NO_ID) {
            try {
                out.append("#").append(view.getResources().getResourceEntryName(view.getId()));
            } catch (Exception ignored) {}
        }
        out.append(" ").append(view.getWidth()).append("x").append(view.getHeight())
                .append(" ").append(vis(view.getVisibility()));
        if (view.isClickable()) out.append(" clk");
        if (view.hasOnClickListeners()) out.append(" ocl");
        if (view.isSelected()) out.append(" sel");
        if (view.isActivated()) out.append(" act");
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && text.length() > 0) out.append(" \"").append(text).append("\"");
        } else if (view instanceof ImageView) {
            out.append(((ImageView) view).getDrawable() != null ? " [img]" : " [no-img]");
        }
        CharSequence cd = view.getContentDescription();
        if (cd != null && cd.length() > 0) out.append(" cd=\"").append(cd).append("\"");
        out.append('\n');
        lines++;
        if (view instanceof ViewGroup && depth < maxDepth) {
            ViewGroup group = (ViewGroup) view;
            int count = Math.min(group.getChildCount(), 8);
            for (int i = 0; i < count && out.length() < 1600; i++) {
                dumpTree(group.getChildAt(i), depth + 1, maxDepth, out, lines);
            }
            if (group.getChildCount() > count) {
                for (int i = 0; i <= depth; i++) out.append("  ");
                out.append("... +").append(group.getChildCount() - count).append(" more\n");
            }
        }
        return out.toString();
    }
}
