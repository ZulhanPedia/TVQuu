package com.zulhanpedia.tvquu;

import org.json.JSONException;
import org.json.JSONObject;

public class StreamSource {
    public String url;
    public String label;
    public String userAgent;
    public String referer;
    public boolean failed;

    public StreamSource(String url, String label, String userAgent, String referer) {
        this.url = url;
        this.label = label;
        this.userAgent = userAgent != null ? userAgent : "";
        this.referer = referer != null ? referer : "";
        this.failed = false;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("url", url);
        obj.put("label", label);
        obj.put("userAgent", userAgent);
        obj.put("referer", referer);
        return obj;
    }

    public static StreamSource fromJson(JSONObject obj) {
        return new StreamSource(
                obj.optString("url", ""),
                obj.optString("label", "Server"),
                obj.optString("userAgent", ""),
                obj.optString("referer", "")
        );
    }
}
