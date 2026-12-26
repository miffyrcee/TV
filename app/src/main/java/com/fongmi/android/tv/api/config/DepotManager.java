package com.fongmi.android.tv.api.config;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Depot;
import com.github.catvod.utils.Prefers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class DepotManager {

    private static final String KEY_URL = "depot_url_";
    private static final String KEY_ITEMS = "depot_items_";
    private static final String KEY_LAST = "depot_last_";

    public static String getDepotUrl(int type) {
        return Prefers.getString(KEY_URL + type);
    }

    public static String getLastUrl(int type) {
        return Prefers.getString(KEY_LAST + type);
    }

    public static List<Depot> getItems(int type) {
        String raw = Prefers.getString(KEY_ITEMS + type);
        List<Depot> items = new ArrayList<>();
        if (!TextUtils.isEmpty(raw)) {
            try {
                items.addAll(Depot.arrayFrom(raw));
            } catch (Exception ignored) {
            }
        }
        items.removeIf(item -> item == null || TextUtils.isEmpty(item.getUrl()));
        if (!items.isEmpty()) return items;
        Config current = currentConfig(type);
        if (current != null && !current.isEmpty()) {
            return Collections.singletonList(new Depot(current.getDesc(), current.getUrl()));
        }
        return Collections.emptyList();
    }

    public static boolean isActive(int type, Depot item) {
        if (item == null || TextUtils.isEmpty(item.getUrl())) return false;
        String last = getLastUrl(type);
        if (!TextUtils.isEmpty(last)) return last.equals(item.getUrl());
        Config current = currentConfig(type);
        return current != null && item.getUrl().equals(current.getUrl());
    }

    public static boolean isInActiveDepot(int type, String url) {
        if (TextUtils.isEmpty(url)) return false;
        String depotUrl = getDepotUrl(type);
        if (TextUtils.isEmpty(depotUrl)) return false;
        for (Depot item : getItems(type)) {
            if (url.equals(item.getUrl())) return true;
        }
        return false;
    }

    public static Depot onDepotLoaded(int type, Config root, List<Depot> items) {
        List<Depot> valid = new ArrayList<>();
        if (items != null) {
            for (Depot item : items) {
                if (item != null && !TextUtils.isEmpty(item.getUrl())) valid.add(item);
            }
        }
        if (valid.isEmpty()) return null;
        if (root != null && !root.isEmpty()) {
            Prefers.put(KEY_URL + type, root.getUrl());
        }
        Prefers.put(KEY_ITEMS + type, App.gson().toJson(valid));
        Depot chosen = selectTarget(type, valid);
        if (chosen != null) Prefers.put(KEY_LAST + type, chosen.getUrl());
        return chosen;
    }

    public static void onSingleLoaded(int type, Config config) {
        if (config == null || config.isEmpty()) return;
        String url = config.getUrl();
        String name = TextUtils.isEmpty(config.getName()) ? url : config.getName();
        String depotUrl = getDepotUrl(type);
        if (!TextUtils.isEmpty(depotUrl) && !url.equals(depotUrl) && isInActiveDepot(type, url)) {
            Prefers.put(KEY_LAST + type, url);
            return;
        }
        Prefers.put(KEY_URL + type, url);
        Prefers.put(KEY_LAST + type, url);
        Prefers.put(KEY_ITEMS + type, App.gson().toJson(Collections.singletonList(new Depot(name, url))));
    }

    public static Config getStartupConfig(int type, Config fallback) {
        String depotUrl = getDepotUrl(type);
        if (!TextUtils.isEmpty(depotUrl)) {
            return Config.find(depotUrl, type);
        }
        return fallback;
    }

    public static void clear(int type) {
        Prefers.put(KEY_URL + type, "");
        Prefers.put(KEY_ITEMS + type, "");
        Prefers.put(KEY_LAST + type, "");
    }

    public static void clearIfMatches(int type, String url) {
        if (TextUtils.isEmpty(url)) return;
        if (url.equals(getDepotUrl(type))) clear(type);
    }

    private static Depot selectTarget(int type, List<Depot> items) {
        if (items.isEmpty()) return null;
        String lastUrl = getLastUrl(type);
        if (!TextUtils.isEmpty(lastUrl)) {
            for (Depot item : items) {
                if (lastUrl.equals(item.getUrl())) return item;
            }
        }
        return items.get(0);
    }

    private static Config currentConfig(int type) {
        return switch (type) {
            case BaseConfig.VOD -> VodConfig.get().getConfig();
            case BaseConfig.LIVE -> LiveConfig.get().getConfig();
            default -> null;
        };
    }
}
