package com.livetv.app.data;

import com.livetv.app.model.Channel;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PlaylistParser {
    private static final Pattern ATTR =
            Pattern.compile("([\\w\\-]+)\\s*=\\s*(?:\"([^\"]*)\"|(\\S+))");

    private PlaylistParser() {}

    public static List<Channel> parse(InputStream in) throws IOException {
        List<Channel> out = new ArrayList<>();
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8));
        String pendingName = null;
        String pendingLogo = "";
        String pendingGroup = "";
        String pendingId = "";
        String pendingUserAgent = "";
        String pendingReferer = "";
        String pendingManifestType = "";
        String pendingDrmType = "";
        String pendingDrmKey = "";
        String pendingDrmData = "";
        Map<String, String> pendingDrmHeaders = new LinkedHashMap<>();
        Map<String, String> pendingHeaders = new LinkedHashMap<>();
        String line;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.startsWith("\uFEFF")) {
                trimmed = trimmed.substring(1).trim();
            }
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.startsWith("#EXTINF")) {
                pendingId = "";
                pendingLogo = "";
                pendingGroup = "";
                pendingName = nameAfterComma(trimmed);
                Matcher m = ATTR.matcher(trimmed);
                while (m.find()) {
                    String key = m.group(1).toLowerCase(Locale.US);
                    String value = m.group(2) != null ? m.group(2) : m.group(3);
                    if (value == null) value = "";
                    // Trailing comma can stick to unquoted last attribute values.
                    if (value.endsWith(",")) {
                        value = value.substring(0, value.length() - 1);
                    }
                    if ("tvg-logo".equals(key)) {
                        pendingLogo = value;
                    } else if ("group-title".equals(key)) {
                        pendingGroup = value;
                    } else if ("tvg-id".equals(key)) {
                        pendingId = value;
                    } else if ("http-user-agent".equals(key) || "user-agent".equals(key)) {
                        pendingUserAgent = value;
                        putHeader(pendingHeaders, "User-Agent", value);
                    } else if ("http-referrer".equals(key) || "referrer".equals(key)) {
                        pendingReferer = value;
                        putHeader(pendingHeaders, "Referer", value);
                    }
                }
            } else if (trimmed.startsWith("#EXTVLCOPT")) {
                int colon = trimmed.indexOf(':');
                String content = colon >= 0 ? trimmed.substring(colon + 1) : trimmed;
                Matcher vlcMatcher = ATTR.matcher(content);
                while (vlcMatcher.find()) {
                    String key = vlcMatcher.group(1).toLowerCase(Locale.US);
                    String value = vlcMatcher.group(2) != null ? vlcMatcher.group(2) : vlcMatcher.group(3);
                    if (value == null) value = "";
                    if ("http-user-agent".equals(key) || "user-agent".equals(key)) {
                        pendingUserAgent = value;
                        putHeader(pendingHeaders, "User-Agent", value);
                    } else if ("http-referrer".equals(key) || "referrer".equals(key)) {
                        pendingReferer = value;
                        putHeader(pendingHeaders, "Referer", value);
                    } else if ("http-origin".equals(key) || "origin".equals(key)) {
                        putHeader(pendingHeaders, "Origin", value);
                    }
                }
            } else if (trimmed.startsWith("#EXTHTTP")) {
                int colon = trimmed.indexOf(':');
                String content = colon >= 0 ? trimmed.substring(colon + 1).trim() : "";
                parseExtHttp(content, pendingHeaders);
            } else if (trimmed.startsWith("#KODIPROP")) {
                int colon = trimmed.indexOf(':');
                String content = colon >= 0 ? trimmed.substring(colon + 1).trim() : "";
                int eq = content.indexOf('=');
                if (eq > 0) {
                    String prop = content.substring(0, eq).trim().toLowerCase(Locale.US);
                    String value = content.substring(eq + 1).trim();
                    if ("inputstream.adaptive.stream_headers".equals(prop)
                            || "inputstream.adaptive.manifest_headers".equals(prop)) {
                        parseHeaderPairs(value, pendingHeaders);
                    } else if ("inputstream.adaptive.manifest_type".equals(prop)) {
                        pendingManifestType = value.trim().toLowerCase(Locale.US);
                    } else if ("inputstream.adaptive.license_type".equals(prop)) {
                        pendingDrmType = value.trim();
                    } else if ("inputstream.adaptive.license_data".equals(prop)) {
                        pendingDrmData = value.trim();
                    } else if ("inputstream.adaptive.license_key".equals(prop)) {
                        pendingDrmKey = extractLicenseKey(value.trim(), pendingDrmHeaders);
                    } else if ("inputstream.adaptive.drm_legacy".equals(prop)) {
                        int pipe = value.indexOf('|');
                        if (pipe > 0) {
                            pendingDrmType = value.substring(0, pipe).trim();
                            pendingDrmKey = extractLicenseKey(
                                    value.substring(pipe + 1).trim(), pendingDrmHeaders);
                        }
                    }
                }
            } else if (trimmed.startsWith("#")) {
                continue;
            } else if (pendingName != null) {
                String streamUrl = trimmed;
                int pipe = trimmed.indexOf('|');
                if (pipe > 0) {
                    streamUrl = trimmed.substring(0, pipe).trim();
                    parseHeaderPairs(trimmed.substring(pipe + 1), pendingHeaders);
                }
                String ua = getHeaderIgnoreCase(pendingHeaders, "User-Agent");
                if (ua != null && !ua.isEmpty()) {
                    pendingUserAgent = ua;
                }
                String ref = getHeaderIgnoreCase(pendingHeaders, "Referer");
                if (ref == null) {
                    ref = getHeaderIgnoreCase(pendingHeaders, "Referrer");
                }
                if (ref != null && !ref.isEmpty()) {
                    pendingReferer = ref;
                }
                out.add(new Channel(pendingName, streamUrl, pendingLogo, pendingGroup, pendingId,
                        pendingUserAgent, pendingReferer, pendingHeaders, pendingManifestType,
                        pendingDrmType, pendingDrmKey, pendingDrmData, pendingDrmHeaders));
                pendingName = null;
                // Kodi properties and request headers may be placed before #EXTINF.
                // Consume them only after the channel URL has been associated with them.
                pendingUserAgent = "";
                pendingReferer = "";
                pendingManifestType = "";
                pendingDrmType = "";
                pendingDrmKey = "";
                pendingDrmData = "";
                pendingDrmHeaders.clear();
                pendingHeaders.clear();
            }
        }
        return out;
    }

    public static List<Channel> parseString(String text) throws IOException {
        if (text == null || text.isEmpty()) {
            return new ArrayList<>();
        }
        return parse(new java.io.ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static void putHeader(Map<String, String> headers, String name, String value) {
        if (name == null || value == null) {
            return;
        }
        String trimmedName = name.trim();
        Iterator<String> it = headers.keySet().iterator();
        while (it.hasNext()) {
            if (it.next().equalsIgnoreCase(trimmedName)) {
                it.remove();
            }
        }
        headers.put(trimmedName, value.trim());
    }

    private static String getHeaderIgnoreCase(Map<String, String> headers, String name) {
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static void parseHeaderPairs(String text, Map<String, String> headers) {
        if (text == null || text.isEmpty()) {
            return;
        }
        String[] pairs = text.split("&");
        for (String pair : pairs) {
            if (pair == null || pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String name = pair.substring(0, eq).trim();
            String rawValue = pair.substring(eq + 1).trim();
            String value;
            try {
                value = URLDecoder.decode(rawValue, "UTF-8");
            } catch (Exception e) {
                value = rawValue;
            }
            putHeader(headers, name, value);
        }
    }

    private static void parseExtHttp(String content, Map<String, String> headers) {
        if (content == null || content.isEmpty()) {
            return;
        }
        if (content.startsWith("{")) {
            try {
                JSONObject obj = new JSONObject(content);
                Iterator<String> keys = obj.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    putHeader(headers, key, obj.optString(key, ""));
                }
                return;
            } catch (Exception ignored) {
                // Fall through to pair parsing.
            }
        }
        parseHeaderPairs(content, headers);
    }

    private static String extractLicenseKey(String value, Map<String, String> drmHeaders) {
        if (value == null) {
            return "";
        }
        String lower = value.toLowerCase(Locale.US);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            int pipe = value.indexOf('|');
            if (pipe > 0) {
                String rest = value.substring(pipe + 1);
                int secondPipe = rest.indexOf('|');
                String headersPart = secondPipe >= 0 ? rest.substring(0, secondPipe) : rest;
                parseHeaderPairs(headersPart, drmHeaders);
                return value.substring(0, pipe).trim();
            }
        }
        return value.trim();
    }

    private static String nameAfterComma(String extinfLine) {
        boolean inQuotes = false;
        for (int i = 0; i < extinfLine.length(); i++) {
            char c = extinfLine.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                String name = extinfLine.substring(i + 1).trim();
                return name.isEmpty() ? "Channel" : name;
            }
        }
        return "Channel";
    }
}
