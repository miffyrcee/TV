package com.fongmi.android.tv.api.config;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Depot;
import com.github.catvod.utils.Prefers;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DepotManager {

    private static final String KEY_ROOTS = "depot_roots_";
    private static final String KEY_ACTIVE = "depot_active_";

    // Legacy v1 keys kept for seamless one-time migration
    private static final String LEGACY_URL = "depot_url_";
    private static final String LEGACY_ITEMS = "depot_items_";
    private static final String LEGACY_LAST = "depot_last_";

    private static final Object LOCK = new Object();
    private static final Map<Integer, PendingSelection> PENDING = new ConcurrentHashMap<>();

    private record PendingSelection(String rootUrl, String targetUrl) {
    }

    public static class RootEntry {
        @SerializedName("url")
        private String url;
        @SerializedName("name")
        private String name;
        @SerializedName("depot")
        private boolean depot;
        @SerializedName("lastUrl")
        private String lastUrl;
        @SerializedName("items")
        private List<Depot> items;

        public RootEntry() {
        }

        public RootEntry(String url, String name, boolean depot) {
            this.url = url;
            this.name = name;
            this.depot = depot;
            this.items = new ArrayList<>();
        }

        public String getUrl() {
            return TextUtils.isEmpty(url) ? "" : url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getName() {
            return TextUtils.isEmpty(name) ? getUrl() : name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public boolean isDepot() {
            return depot;
        }

        public void setDepot(boolean depot) {
            this.depot = depot;
        }

        public String getLastUrl() {
            return TextUtils.isEmpty(lastUrl) ? "" : lastUrl;
        }

        public void setLastUrl(String lastUrl) {
            this.lastUrl = lastUrl;
        }

        public List<Depot> getItems() {
            return items == null ? Collections.emptyList() : items;
        }

        public void setItems(List<Depot> items) {
            this.items = items == null ? new ArrayList<>() : new ArrayList<>(items);
        }

        public String getDisplayName() {
            if (isDepot()) return getName() + " · 多仓(" + getItems().size() + ")";
            return getName();
        }
    }

    public static void selectRoot(int type, String rootUrl) {
        if (!TextUtils.isEmpty(rootUrl)) {
            PENDING.put(type, new PendingSelection(null, rootUrl));
        }
    }

    public static void selectChild(int type, String rootUrl, String childUrl) {
        if (!TextUtils.isEmpty(rootUrl) && !TextUtils.isEmpty(childUrl)) {
            PENDING.put(type, new PendingSelection(rootUrl, childUrl));
        }
    }

    public static String getActiveUrl(int type) {
        synchronized (LOCK) {
            migrateIfNeeded(type);
            return Prefers.getString(KEY_ACTIVE + type);
        }
    }

    public static String getDepotUrl(int type) {
        return getActiveUrl(type);
    }

    public static String getLastUrl(int type) {
        synchronized (LOCK) {
            RootEntry active = getActiveRoot(type);
            return active == null ? "" : active.getLastUrl();
        }
    }

    public static List<RootEntry> getRoots(int type) {
        synchronized (LOCK) {
            migrateIfNeeded(type);
            return loadRootsLocked(type);
        }
    }

    public static RootEntry getActiveRoot(int type) {
        synchronized (LOCK) {
            String activeUrl = getActiveUrl(type);
            if (TextUtils.isEmpty(activeUrl)) return null;
            return findRoot(loadRootsLocked(type), activeUrl);
        }
    }

    public static RootEntry getRoot(int type, String rootUrl) {
        if (TextUtils.isEmpty(rootUrl)) return null;
        synchronized (LOCK) {
            return findRoot(loadRootsLocked(type), rootUrl);
        }
    }

    public static List<Depot> getItems(int type) {
        synchronized (LOCK) {
            RootEntry active = getActiveRoot(type);
            if (active != null && active.isDepot()) return active.getItems();
            Config current = currentConfig(type);
            if (current != null && !current.isEmpty()) {
                return Collections.singletonList(new Depot(current.getDesc(), current.getUrl()));
            }
            return Collections.emptyList();
        }
    }

    public static List<Depot> getItemsForRoot(int type, String rootUrl) {
        RootEntry entry = getRoot(type, rootUrl);
        if (entry == null) return Collections.emptyList();
        return entry.getItems();
    }

    public static boolean isRootActive(int type, RootEntry entry) {
        if (entry == null || TextUtils.isEmpty(entry.getUrl())) return false;
        return entry.getUrl().equals(getActiveUrl(type));
    }

    public static boolean isChildActive(int type, String rootUrl, Depot item) {
        if (item == null || TextUtils.isEmpty(item.getUrl())) return false;
        RootEntry entry = getRoot(type, rootUrl);
        if (entry == null) return false;
        String last = entry.getLastUrl();
        if (!TextUtils.isEmpty(last)) return last.equals(item.getUrl());
        Config current = currentConfig(type);
        return isRootActive(type, entry) && current != null && item.getUrl().equals(current.getUrl());
    }

    public static Depot onDepotLoaded(int type, Config root, List<Depot> items) {
        List<Depot> valid = new ArrayList<>();
        if (items != null) {
            for (Depot item : items) {
                if (item != null && !TextUtils.isEmpty(item.getUrl())) valid.add(item);
            }
        }
        if (valid.isEmpty() || root == null || root.isEmpty()) return null;
        synchronized (LOCK) {
            PENDING.remove(type);
            migrateIfNeeded(type);
            List<RootEntry> roots = loadRootsLocked(type);
            RootEntry entry = findRoot(roots, root.getUrl());
            if (entry == null) {
                entry = new RootEntry(root.getUrl(), displayRootName(root), true);
                roots.add(0, entry);
            } else if (!TextUtils.isEmpty(root.getName())) {
                entry.setName(root.getName());
            }
            entry.setDepot(true);
            // Fully replace child list so removed entries disappear immediately
            entry.setItems(valid);
            Depot chosen = selectTarget(entry.getLastUrl(), valid);
            if (chosen != null) entry.setLastUrl(chosen.getUrl());
            saveRoots(type, roots);
            Prefers.put(KEY_ACTIVE + type, entry.getUrl());
            return chosen;
        }
    }

    public static void onSingleLoaded(int type, Config config) {
        if (config == null || config.isEmpty()) return;
        String url = config.getUrl();
        synchronized (LOCK) {
            migrateIfNeeded(type);
            List<RootEntry> roots = loadRootsLocked(type);
            PendingSelection pending = PENDING.get(type);
            if (pending != null && url.equals(pending.targetUrl())) {
                PENDING.remove(type);
                if (!TextUtils.isEmpty(pending.rootUrl())) {
                    RootEntry targetRoot = findRoot(roots, pending.rootUrl());
                    if (targetRoot != null && targetRoot.isDepot() && containsUrl(targetRoot.getItems(), url)) {
                        targetRoot.setLastUrl(url);
                        saveRoots(type, roots);
                        Prefers.put(KEY_ACTIVE + type, targetRoot.getUrl());
                        return;
                    }
                } else {
                    // Explicit standalone root selection from Level-1
                    saveStandaloneRootLocked(type, roots, config);
                    return;
                }
            }
            String activeUrl = Prefers.getString(KEY_ACTIVE + type);
            RootEntry active = TextUtils.isEmpty(activeUrl) ? null : findRoot(roots, activeUrl);
            if (active != null && active.isDepot() && !url.equals(active.getUrl()) && containsUrl(active.getItems(), url)) {
                active.setLastUrl(url);
                saveRoots(type, roots);
                return;
            }
            saveStandaloneRootLocked(type, roots, config);
        }
    }

    private static void saveStandaloneRootLocked(int type, List<RootEntry> roots, Config config) {
        String url = config.getUrl();
        RootEntry entry = findRoot(roots, url);
        if (entry == null) {
            entry = new RootEntry(url, displayRootName(config), false);
            roots.add(0, entry);
        } else if (!TextUtils.isEmpty(config.getName())) {
            entry.setName(config.getName());
        }
        entry.setDepot(false);
        entry.setItems(Collections.emptyList());
        entry.setLastUrl(url);
        saveRoots(type, roots);
        Prefers.put(KEY_ACTIVE + type, url);
    }

    public static Config getStartupConfig(int type, Config fallback) {
        String activeUrl = getActiveUrl(type);
        if (!TextUtils.isEmpty(activeUrl)) {
            return Config.find(activeUrl, type);
        }
        return fallback;
    }

    public static void removeRoot(int type, String url) {
        if (TextUtils.isEmpty(url)) return;
        synchronized (LOCK) {
            List<RootEntry> roots = loadRootsLocked(type);
            roots.removeIf(r -> url.equals(r.getUrl()));
            saveRoots(type, roots);
            if (url.equals(Prefers.getString(KEY_ACTIVE + type))) {
                Prefers.put("config_" + type, "");
                if (!roots.isEmpty()) {
                    Prefers.put(KEY_ACTIVE + type, roots.get(0).getUrl());
                } else {
                    Prefers.put(KEY_ACTIVE + type, "");
                }
            }
        }
    }

    public static void clear(int type) {
        synchronized (LOCK) {
            PENDING.remove(type);
            Prefers.put(KEY_ROOTS + type, "");
            Prefers.put(KEY_ACTIVE + type, "");
            clearLegacy(type);
        }
    }

    public static void clearIfMatches(int type, String url) {
        if (TextUtils.isEmpty(url)) return;
        removeRoot(type, url);
    }

    private static List<RootEntry> loadRootsLocked(int type) {
        String raw = Prefers.getString(KEY_ROOTS + type);
        List<RootEntry> roots = new ArrayList<>();
        if (!TextUtils.isEmpty(raw)) {
            try {
                Type listType = TypeToken.getParameterized(List.class, RootEntry.class).getType();
                List<RootEntry> parsed = App.gson().fromJson(raw, listType);
                if (parsed != null) roots.addAll(parsed);
            } catch (Exception ignored) {
            }
        }
        roots.removeIf(r -> r == null || TextUtils.isEmpty(r.getUrl()));
        return roots;
    }

    private static void saveRoots(int type, List<RootEntry> roots) {
        Prefers.put(KEY_ROOTS + type, App.gson().toJson(roots));
    }

    private static void migrateIfNeeded(int type) {
        String legacyUrl = Prefers.getString(LEGACY_URL + type);
        if (TextUtils.isEmpty(legacyUrl)) return;
        if (TextUtils.isEmpty(Prefers.getString(KEY_ROOTS + type))) {
            String legacyItemsRaw = Prefers.getString(LEGACY_ITEMS + type);
            String legacyLast = Prefers.getString(LEGACY_LAST + type);
            List<Depot> items = new ArrayList<>();
            if (!TextUtils.isEmpty(legacyItemsRaw)) {
                try {
                    items.addAll(Depot.arrayFrom(legacyItemsRaw));
                } catch (Exception ignored) {
                }
            }
            items.removeIf(item -> item == null || TextUtils.isEmpty(item.getUrl()));
            boolean isDepot = items.size() > 1 || (items.size() == 1 && !legacyUrl.equals(items.get(0).getUrl()));
            Config rootConfig = Config.find(legacyUrl, type);
            RootEntry entry = new RootEntry(legacyUrl, displayRootName(rootConfig), isDepot);
            entry.setItems(isDepot ? items : Collections.emptyList());
            entry.setLastUrl(TextUtils.isEmpty(legacyLast) ? legacyUrl : legacyLast);
            saveRoots(type, Collections.singletonList(entry));
            Prefers.put(KEY_ACTIVE + type, legacyUrl);
        }
        clearLegacy(type);
    }

    private static void clearLegacy(int type) {
        Prefers.put(LEGACY_URL + type, "");
        Prefers.put(LEGACY_ITEMS + type, "");
        Prefers.put(LEGACY_LAST + type, "");
    }

    private static RootEntry findRoot(List<RootEntry> roots, String url) {
        for (RootEntry r : roots) {
            if (url.equals(r.getUrl())) return r;
        }
        return null;
    }

    private static boolean containsUrl(List<Depot> items, String url) {
        for (Depot item : items) {
            if (item != null && url.equals(item.getUrl())) return true;
        }
        return false;
    }

    private static Depot selectTarget(String lastUrl, List<Depot> items) {
        if (items.isEmpty()) return null;
        if (!TextUtils.isEmpty(lastUrl)) {
            for (Depot item : items) {
                if (lastUrl.equals(item.getUrl())) return item;
            }
        }
        return items.get(0);
    }

    private static String displayRootName(Config config) {
        if (config == null) return "";
        return TextUtils.isEmpty(config.getName()) ? config.getUrl() : config.getName();
    }

    private static Config currentConfig(int type) {
        return switch (type) {
            case BaseConfig.VOD -> VodConfig.get().getConfig();
            case BaseConfig.LIVE -> LiveConfig.get().getConfig();
            default -> null;
        };
    }
}
