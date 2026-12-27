package com.livetv.app.model;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

public class Channel implements Serializable {
    private static final long serialVersionUID = 1L;

    public final String name;
    public final String url;
    public final String logo;
    public final String group;
    public final String tvgId;
    public final String userAgent;
    public final String referer;
    public final Map<String, String> headers;
    public final String manifestType;
    public final String drmType;
    public final String drmLicenseKey;
    public final String drmLicenseData;
    public final Map<String, String> drmHeaders;
    public final String sourceId;
    public final String sourceName;

    public Channel(String name, String url, String logo, String group, String tvgId) {
        this(name, url, logo, group, tvgId, "", "", null, "", "", "", "", null);
    }

    public Channel(String name, String url, String logo, String group, String tvgId,
                   String userAgent, String referer) {
        this(name, url, logo, group, tvgId, userAgent, referer, null, "", "", "", "", null);
    }

    public Channel(String name, String url, String logo, String group, String tvgId,
                   String userAgent, String referer, Map<String, String> headers,
                   String manifestType) {
        this(name, url, logo, group, tvgId, userAgent, referer, headers, manifestType,
                "", "", "", null);
    }

    public Channel(String name, String url, String logo, String group, String tvgId,
                   String userAgent, String referer, Map<String, String> headers,
                   String manifestType, String drmType, String drmLicenseKey,
                   String drmLicenseData, Map<String, String> drmHeaders) {
        this(name, url, logo, group, tvgId, userAgent, referer, headers, manifestType,
                drmType, drmLicenseKey, drmLicenseData, drmHeaders, "", "");
    }

    public Channel(String name, String url, String logo, String group, String tvgId,
                   String userAgent, String referer, Map<String, String> headers,
                   String manifestType, String drmType, String drmLicenseKey,
                   String drmLicenseData, Map<String, String> drmHeaders,
                   String sourceId, String sourceName) {
        this.name = name == null ? "" : name;
        this.url = url == null ? "" : url;
        this.logo = logo == null ? "" : logo;
        this.group = group == null ? "" : group;
        this.tvgId = tvgId == null ? "" : tvgId;
        this.userAgent = userAgent == null ? "" : userAgent;
        this.referer = referer == null ? "" : referer;
        this.headers = headers == null ? new LinkedHashMap<String, String>()
                : new LinkedHashMap<>(headers);
        this.manifestType = manifestType == null ? "" : manifestType;
        this.drmType = drmType == null ? "" : drmType;
        this.drmLicenseKey = drmLicenseKey == null ? "" : drmLicenseKey;
        this.drmLicenseData = drmLicenseData == null ? "" : drmLicenseData;
        this.drmHeaders = drmHeaders == null ? new LinkedHashMap<String, String>()
                : new LinkedHashMap<>(drmHeaders);
        this.sourceId = sourceId == null ? "" : sourceId;
        this.sourceName = sourceName == null ? "" : sourceName;
    }

    public Channel withSource(String id, String name) {
        return new Channel(this.name, url, logo, group, tvgId, userAgent, referer, headers,
                manifestType, drmType, drmLicenseKey, drmLicenseData, drmHeaders, id, name);
    }

    public String getName() { return name; }
    public String getUrl() { return url; }
    public String getLogo() { return logo; }
    public String getGroup() { return group; }
    public String getTvgId() { return tvgId; }
    public String getUserAgent() { return userAgent; }
    public String getReferer() { return referer; }
    public Map<String, String> getHeaders() { return headers; }
    public String getManifestType() { return manifestType; }
    public String getDrmType() { return drmType; }
    public String getDrmLicenseKey() { return drmLicenseKey; }
    public String getDrmLicenseData() { return drmLicenseData; }
    public Map<String, String> getDrmHeaders() { return drmHeaders; }
}
