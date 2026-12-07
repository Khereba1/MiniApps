package com.miniapps.app;

import org.json.JSONException;
import org.json.JSONObject;

public class Item {
    public String id;
    public String type; // "file" or "site"
    public String name;
    public String label;   // instance label, e.g. "حساب الشغل"
    public String url;     // for sites
    public long sizeBytes; // for files
    public long addedAt;
    public long lastOpenedAt;

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id); o.put("type", type); o.put("name", name);
        o.put("label", label == null ? "" : label);
        o.put("url", url == null ? "" : url);
        o.put("sizeBytes", sizeBytes); o.put("addedAt", addedAt); o.put("lastOpenedAt", lastOpenedAt);
        return o;
    }

    public static Item fromJson(JSONObject o) {
        Item it = new Item();
        it.id = o.optString("id"); it.type = o.optString("type", "file");
        it.name = o.optString("name"); it.label = o.optString("label");
        it.url = o.optString("url");
        it.sizeBytes = o.optLong("sizeBytes"); it.addedAt = o.optLong("addedAt");
        it.lastOpenedAt = o.optLong("lastOpenedAt");
        return it;
    }
}
