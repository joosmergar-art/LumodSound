package com.lumodsound.app.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Nombre y foto de perfil de una cuenta de Discord. */
data class DiscordProfile(val id: String?, val name: String, val avatarUrl: String?)

/** Llamadas mínimas a la API de Discord. Todas son bloqueantes: usarlas desde Dispatchers.IO. */
object DiscordApi {
    private const val BASE = "https://discord.com/api/v10"
    private val client = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Nombre y foto del usuario. `authorization` es el encabezado completo, por ejemplo "Bearer abc...".
     * Primero se prueba /users/@me y, si el token no tiene ese permiso, el userinfo de OpenID (scope `openid`).
     */
    fun fetchProfile(authorization: String): DiscordProfile? =
        runCatching { fromUsersMe(authorization) }.getOrNull()
            ?: runCatching { fromUserInfo(authorization) }.getOrNull()

    private fun get(url: String, authorization: String): JSONObject? {
        val req = Request.Builder().url(url).header("Authorization", authorization).build()
        return client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) null else JSONObject(res.body?.string().orEmpty())
        }
    }

    private fun clean(s: String?): String? = s?.takeIf { it.isNotBlank() && it != "null" }

    private fun fromUsersMe(authorization: String): DiscordProfile? {
        val json = get("$BASE/users/@me", authorization) ?: return null
        val id = clean(json.optString("id"))
        val name = clean(json.optString("global_name")) ?: clean(json.optString("username")) ?: return null
        val hash = clean(json.optString("avatar"))
        val avatar = when {
            id != null && hash != null -> "https://cdn.discordapp.com/avatars/$id/$hash.png?size=128"
            // Sin foto propia, Discord muestra una de sus 6 imágenes por defecto, elegida por el ID
            id != null -> "https://cdn.discordapp.com/embed/avatars/${((id.toLongOrNull() ?: 0L) shr 22) % 6}.png"
            else -> null
        }
        return DiscordProfile(id, name, avatar)
    }

    private fun fromUserInfo(authorization: String): DiscordProfile? {
        val json = get("$BASE/oauth2/userinfo", authorization) ?: return null
        val name = clean(json.optString("global_name")) ?: clean(json.optString("nickname"))
            ?: clean(json.optString("preferred_username")) ?: clean(json.optString("name")) ?: return null
        return DiscordProfile(clean(json.optString("sub")), name, clean(json.optString("picture")))
    }

    /**
     * Discord solo muestra imágenes de su propio CDN: este endpoint recibe una URL externa
     * (la portada de la canción) y devuelve la ruta "mp:..." que se puede usar como imagen.
     */
    fun externalAsset(authorization: String, appId: String, imageUrl: String): String? = try {
        val body = JSONObject().put("urls", JSONArray().put(imageUrl)).toString()
            .toRequestBody("application/json".toMediaType())
        val req = Request.Builder()
            .url("https://discord.com/api/v9/applications/$appId/external-assets")
            .header("Authorization", authorization)
            .post(body)
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val path = JSONArray(res.body?.string().orEmpty()).optJSONObject(0)?.optString("external_asset_path")
            path?.takeIf { it.isNotBlank() }?.let { "mp:$it" }
        }
    } catch (e: Exception) {
        null
    }
}
