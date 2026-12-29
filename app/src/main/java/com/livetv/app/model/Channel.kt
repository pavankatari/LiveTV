package com.livetv.app.model

import java.io.Serializable

data class Channel(
    val name: String = "",
    val url: String = "",
    val logo: String = "",
    val group: String = "",
    val tvgId: String = "",
    val userAgent: String = "",
    val referer: String = "",
    val headers: Map<String, String> = LinkedHashMap(),
    val manifestType: String = "",
    val drmType: String = "",
    val drmLicenseKey: String = "",
    val drmLicenseData: String = "",
    val drmHeaders: Map<String, String> = LinkedHashMap(),
    val sourceId: String = "",
    val sourceName: String = "",
    val failoverUrls: List<String> = ArrayList()
) : Serializable {
    fun withSource(id: String, name: String): Channel =
        copy(sourceId = id, sourceName = name)

    fun withFailover(urls: List<String>): Channel =
        copy(failoverUrls = urls)
}
