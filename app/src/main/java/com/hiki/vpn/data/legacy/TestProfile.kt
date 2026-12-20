package com.hiki.vpn.data.legacy

import org.json.JSONObject

/**
 * Минимальное описание тестового VLESS-профиля этапа 0 (устаревший формат).
 * Сохранён для обратной совместимости и миграции filesDir/test_profile.json в Room.
 */
data class TestProfile(
    val name: String = "test",
    val server: String = "",
    val serverPort: Int = 443,
    val uuid: String = "",
    val flow: String? = null,
    val tlsEnabled: Boolean = true,
    val sni: String? = null,
    val allowInsecure: Boolean = false,
    val fingerprint: String? = "chrome",
    val transport: String? = null,
    val wsPath: String? = null,
    val wsHost: String? = null,
    val grpcServiceName: String? = null,
) {
    val isFilled: Boolean
        get() = server.isNotBlank() && uuid.isNotBlank() && serverPort in 1..65535

    fun toJson(): String = JSONObject().apply {
        put("name", name)
        put("server", server)
        put("server_port", serverPort)
        put("uuid", uuid)
        put("flow", flow ?: "")
        put("tls", tlsEnabled)
        put("sni", sni ?: "")
        put("allow_insecure", allowInsecure)
        put("fingerprint", fingerprint ?: "")
        put("transport", transport ?: "")
        put("ws_path", wsPath ?: "")
        put("ws_host", wsHost ?: "")
        put("grpc_service_name", grpcServiceName ?: "")
    }.toString(2)

    companion object {
        val TEMPLATE = TestProfile(
            name = "my-vless",
            server = "",
            serverPort = 443,
            uuid = "",
            flow = "xtls-rprx-vision",
            tlsEnabled = true,
            sni = "",
            fingerprint = "chrome",
            transport = "",
        )

        fun fromJson(text: String): TestProfile {
            val o = JSONObject(text)
            return TestProfile(
                name = o.optString("name", "test"),
                server = o.optString("server", "").trim(),
                serverPort = o.optInt("server_port", o.optInt("port", 443)),
                uuid = o.optString("uuid", "").trim(),
                flow = o.optString("flow", "").ifBlank { null },
                tlsEnabled = o.optBoolean("tls", true),
                sni = o.optString("sni", "").ifBlank { null },
                allowInsecure = o.optBoolean("allow_insecure", false),
                fingerprint = o.optString("fingerprint", "chrome").ifBlank { null },
                transport = o.optString("transport", "").ifBlank { null },
                wsPath = o.optString("ws_path", "").ifBlank { null },
                wsHost = o.optString("ws_host", "").ifBlank { null },
                grpcServiceName = o.optString("grpc_service_name", "").ifBlank { null },
            )
        }
    }
}
