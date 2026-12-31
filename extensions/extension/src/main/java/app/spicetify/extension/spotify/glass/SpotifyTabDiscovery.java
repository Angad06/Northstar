package app.spicetify.extension.spotify.glass;

import android.content.res.Resources;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Discovers Spotify's stock bottom navigation tabs dynamically from the {@code navigation_bar}
 * view subtree without relying on obfuscated class names.
 */
public final class SpotifyTabDiscovery {
    public static final int MIN_TABS = 2;
    public static final int MAX_TABS = 6;

    /** Snapshot of one discovered Spotify navigation tab view. */
    public static final class DiscoveredTab {
        public final String id;
        public final CharSequence label;
        public final View clickTarget;
        public final ImageView iconView;
        public final boolean selected;
        public final boolean hasBadge;
        public final boolean opens;

        public DiscoveredTab(String id, CharSequence label, View clickTarget, ImageView iconView,
                boolean selected, boolean hasBadge, boolean opens) {
            this.id = id;
            this.label = label;
            this.clickTarget = clickTarget;
            this.iconView = iconView;
            this.selected = selected;
            this.hasBadge = hasBadge;
            this.opens = opens;
        }
    }

    private SpotifyTabDiscovery() {}

    /**
     * Walks {@code navBar} to find the horizontal row of tab views and extracts metadata.
     * Returns an empty list if the layout does not look like a bottom tab bar (for example,
     * a ComposeView whose tabs are not Android child Views).
     */
    public static List<DiscoveredTab> discover(View navBar) {
        if (!(navBar instanceof ViewGroup)) return Collections.emptyList();
        ViewGroup row = findTabRow((ViewGroup) navBar);
        if (row == null) return Collections.emptyList();

        List<View> candidates = collectTabCandidates(row);
        if (candidates.size() < MIN_TABS || candidates.size() > MAX_TABS) return Collections.emptyList();

        // Keep visual left-to-right order in case children are reordered in layout.
        candidates.sort(Comparator.comparingInt(View::getLeft));

        List<DiscoveredTab> tabs = new ArrayList<>(candidates.size());
        Resources resources = navBar.getResources();
        for (int i = 0; i < candidates.size(); i++) {
            View root = candidates.get(i);
            View clickTarget = findClickTarget(root);
            CharSequence label = findLabel(root);
            String id = tabId(resources, root, clickTarget, label, i);
            ImageView icon = findPrimaryIcon(root);
            boolean selected = isSelectedRecursive(root);
            boolean badge = hasBadge(root, icon);
            boolean opens = !isActionButton(id, label);
            tabs.add(new DiscoveredTab(id, label, clickTarget, icon, selected, badge, opens));
        }
        return tabs;
    }

    private static List<View> collectTabCandidates(ViewGroup row) {
        List<View> candidates = new ArrayList<>();
        int rowWidth = Math.max(1, row.getWidth());
        for (int i = 0; i < row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            int w = child.getWidth();
            int h = child.getHeight();
            if (w <= 0 || h <= 0) continue;
            // Skip hairline dividers and full-width background scrims/gradients.
            if (h <= 8 || w > rowWidth * 0.85f) continue;
            if (looksLikeTab(child)) {
                candidates.add(child);
            }
        }
        return candidates;
    }

    private static boolean looksLikeTab(View view) {
        if (hasClickableOrSelectable(view)) return true;
        return hasImageOrText(view);
    }

    private static boolean hasImageOrText(View view) {
        if (view.getVisibility() != View.VISIBLE) return false;
        if (view instanceof ImageView) return true;
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (!TextUtils.isEmpty(text)) return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasImageOrText(group.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static ViewGroup findTabRow(ViewGroup root) {
        ViewGroup best = null;
        int bestScore = 0;
        ArrayList<ViewGroup> queue = new ArrayList<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            ViewGroup current = queue.remove(0);
            for (int i = 0; i < current.getChildCount(); i++) {
                View child = current.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE && child instanceof ViewGroup) {
                    queue.add((ViewGroup) child);
                }
            }
            List<View> tabLike = collectTabCandidates(current);
            if (tabLike.size() < MIN_TABS || tabLike.size() > MAX_TABS) continue;

            int clickable = 0;
            int withIcon = 0;
            int minLeft = Integer.MAX_VALUE;
            int maxRight = Integer.MIN_VALUE;
            int firstCenterY = -1;
            int maxCenterDiff = 0;
            for (View child : tabLike) {
                if (hasClickableOrSelectable(child)) clickable++;
                if (findPrimaryIcon(child) != null) withIcon++;
                minLeft = Math.min(minLeft, child.getLeft());
                maxRight = Math.max(maxRight, child.getRight());
                int cy = (child.getTop() + child.getBottom()) / 2;
                if (firstCenterY < 0) firstCenterY = cy;
                else maxCenterDiff = Math.max(maxCenterDiff, Math.abs(cy - firstCenterY));
            }
            int rowHeight = Math.max(1, current.getHeight());
            int span = maxRight - minLeft;
            int width = Math.max(1, current.getWidth());
            if (span < width * 0.45f || maxCenterDiff > rowHeight * 0.45f) continue;

            int score = clickable * 100 + withIcon * 60 + tabLike.size() * 25 + Math.min(100, span * 100 / width);
            // Slight bonus for standard Android/Material tab row container names.
            if (current.getClass().getSimpleName().toLowerCase(Locale.ROOT).contains("navigation")) {
                score += 40;
            }
            if (score > bestScore) {
                bestScore = score;
                best = current;
            }
        }
        return best;
    }

    private static boolean hasClickableOrSelectable(View view) {
        if (view.isClickable() || view.hasOnClickListeners() || view.isSelected() || view.isActivated()) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasClickableOrSelectable(group.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static View findClickTarget(View root) {
        if (root.isClickable()) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findClickTarget(group.getChildAt(i));
                if (found != null && found.isClickable()) return found;
            }
        }
        return root;
    }

    private static CharSequence findLabel(View root) {
        CharSequence text = findFirstText(root);
        if (!TextUtils.isEmpty(text)) return text;
        return findContentDescription(root);
    }

    private static CharSequence findFirstText(View view) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView) {
            CharSequence value = ((TextView) view).getText();
            if (!TextUtils.isEmpty(value)) return value.toString().trim();
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                CharSequence found = findFirstText(group.getChildAt(i));
                if (!TextUtils.isEmpty(found)) return found;
            }
        }
        return null;
    }

    private static CharSequence findContentDescription(View view) {
        if (view.getVisibility() != View.VISIBLE) return null;
        CharSequence description = view.getContentDescription();
        if (!TextUtils.isEmpty(description)) return description.toString().trim();
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                CharSequence found = findContentDescription(group.getChildAt(i));
                if (!TextUtils.isEmpty(found)) return found;
            }
        }
        return null;
    }

    private static ImageView findPrimaryIcon(View root) {
        ImageView best = null;
        int bestArea = 0;
        ArrayList<View> stack = new ArrayList<>();
        stack.add(root);
        while (!stack.isEmpty()) {
            View current = stack.remove(stack.size() - 1);
            if (current.getVisibility() != View.VISIBLE) continue;
            if (current instanceof ImageView) {
                ImageView iv = (ImageView) current;
                if (iv.getDrawable() != null) {
                    int area = Math.max(1, iv.getWidth()) * Math.max(1, iv.getHeight());
                    if (area > bestArea) {
                        bestArea = area;
                        best = iv;
                    }
                }
            } else if (current instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) current;
                for (int i = 0; i < group.getChildCount(); i++) {
                    stack.add(group.getChildAt(i));
                }
            }
        }
        return best;
    }

    private static boolean isSelectedRecursive(View view) {
        if (view.isSelected() || view.isActivated()) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (isSelectedRecursive(group.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static boolean hasBadge(View root, ImageView icon) {
        ArrayList<View> stack = new ArrayList<>();
        stack.add(root);
        while (!stack.isEmpty()) {
            View current = stack.remove(stack.size() - 1);
            if (current == root || current == icon || current.getVisibility() != View.VISIBLE) continue;
            if (current instanceof TextView) continue;
            int id = current.getId();
            if (id != View.NO_ID) {
                try {
                    String name = root.getResources().getResourceEntryName(id).toLowerCase(Locale.ROOT);
                    if (name.contains("badge") || name.contains("dot") || name.contains("indicator")) {
                        if (current.getWidth() > 0 && current.getHeight() > 0) return true;
                    }
                } catch (Resources.NotFoundException ignored) {
                    // Runtime-generated id; ignore.
                }
            }
            if (current instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) current;
                for (int i = 0; i < group.getChildCount(); i++) {
                    stack.add(group.getChildAt(i));
                }
            }
        }
        return false;
    }

    static String tabId(Resources resources, View root, View clickTarget, CharSequence label, int index) {
        String fromId = entryName(resources, root.getId());
        if (fromId == null && clickTarget != root) fromId = entryName(resources, clickTarget.getId());
        if (fromId != null && !fromId.isEmpty()) return fromId;
        if (!TextUtils.isEmpty(label)) {
            String normalized = label.toString().trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
            if (!normalized.isEmpty() && !"_".equals(normalized)) return normalized;
        }
        return "tab_" + index;
    }

    private static String entryName(Resources resources, int id) {
        if (resources == null || id == View.NO_ID) return null;
        try {
            return resources.getResourceEntryName(id);
        } catch (Resources.NotFoundException ignored) {
            return null;
        }
    }

    static boolean isActionButton(String id, CharSequence label) {
        String checkId = id == null ? "" : id.toLowerCase(Locale.ROOT);
        String checkLabel = label == null ? "" : label.toString().toLowerCase(Locale.ROOT);
        return checkId.contains("create") || checkLabel.equals("create");
    }
}
