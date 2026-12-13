package app.worldtv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/** Keep the release text and its matching installer together. */
final class UpdateRelease {
    final String version, apk, notes;

    private UpdateRelease(String version, String apk, String notes) {
        this.version = version;
        this.apk = apk;
        this.notes = notes;
    }

    static boolean isAllowedUpdateUrl(String url) {
        if (url == null) return false;
        try {
            java.net.URL u = new java.net.URL(url);
            if (!"https".equalsIgnoreCase(u.getProtocol())) return false;
            String host = u.getHost().toLowerCase(Locale.ROOT);
            return host.equals("github.com")
                    || host.equals("objects.githubusercontent.com")
                    || host.equals("release-assets.githubusercontent.com")
                    || host.endsWith(".githubusercontent.com");
        } catch (Exception e) {
            return false;
        }
    }

    /** The same details from the address of a release's page (…/releases/tag/v1.2.3), without its notes. */
    static JSONObject fromPage(String url) throws JSONException {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(https://github\\.com/[^/]+/[^/]+/releases)/tag/([\\w.-]+)").matcher(url);
        if (!m.matches()) throw new JSONException("Not a release");
        return new JSONObject().put("tag_name", m.group(2)).put("assets", new JSONArray().put(new JSONObject()
                .put("name", "WorldTV.apk").put("browser_download_url", m.group(1) + "/download/" + m.group(2) + "/WorldTV.apk")));
    }

    static UpdateRelease parse(JSONObject release) {
        String version = release.optString("tag_name", "").trim().replaceFirst("^v", "");
        if (version.isEmpty()) return null;
        String apk = null;
        JSONArray assets = release.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.optJSONObject(i);
                if (asset == null || !"WorldTV.apk".equals(asset.optString("name"))) continue;
                String candidate = asset.optString("browser_download_url");
                if (isAllowedUpdateUrl(candidate)) {
                    apk = candidate;
                    break;
                }
            }
        }
        Object body = release.opt("body");
        String notes = body instanceof String ? ((String) body).replace("\r\n", "\n").trim() : "";
        return new UpdateRelease(version, apk, notes);
    }
}
