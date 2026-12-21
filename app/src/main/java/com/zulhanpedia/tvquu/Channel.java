package com.zulhanpedia.tvquu;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Channel {
    public String id;
    public int number;
    public String name;
    public String category;
    public String groupTitle;
    public String region;
    public String logoUrl;
    public boolean isFeatured;
    public boolean isCustom;
    public List<StreamSource> sources = new ArrayList<>();

    public Channel(String id, String name, String category, String groupTitle, String region) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.groupTitle = groupTitle;
        this.region = region;
        this.logoUrl = "";
    }

    public String getInitials() {
        String clean = name.replaceAll("(?i)\\b(tv|hd|fhd|sd|channel|id)\\b", "").trim();
        if (clean.isEmpty()) clean = name;
        String[] parts = clean.split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(3, parts[0].length())).toUpperCase();
        }
        return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("number", number);
        obj.put("name", name);
        obj.put("category", category);
        obj.put("groupTitle", groupTitle);
        obj.put("region", region);
        obj.put("logoUrl", logoUrl != null ? logoUrl : "");
        obj.put("isFeatured", isFeatured);
        obj.put("isCustom", isCustom);
        JSONArray arr = new JSONArray();
        for (StreamSource s : sources) {
            arr.put(s.toJson());
        }
        obj.put("sources", arr);
        return obj;
    }

    public static Channel fromJson(JSONObject obj) {
        Channel ch = new Channel(
                obj.optString("id", ""),
                obj.optString("name", "Channel"),
                obj.optString("category", "Nasional"),
                obj.optString("groupTitle", ""),
                obj.optString("region", "Indonesia")
        );
        ch.number = obj.optInt("number", 1);
        ch.logoUrl = obj.optString("logoUrl", "");
        ch.isFeatured = obj.optBoolean("isFeatured", false);
        ch.isCustom = obj.optBoolean("isCustom", false);
        JSONArray arr = obj.optJSONArray("sources");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject sObj = arr.optJSONObject(i);
                if (sObj != null) {
                    StreamSource src = StreamSource.fromJson(sObj);
                    if (!src.url.isEmpty()) ch.sources.add(src);
                }
            }
        }
        return ch;
    }
}
