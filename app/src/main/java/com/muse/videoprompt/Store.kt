package com.muse.videoprompt

import android.content.Context

/**
 * Store — penyimpanan lokal aplikasi (SharedPreferences privat).
 *
 * Yang disimpan di HP saja, TIDAK PERNAH dikirim ke mana pun kecuali ke
 * Gemini API saat user menekan tombol analisis:
 * - nama akun Google yang dipilih (pemilih akun, bukan token/SSO penuh)
 * - API key Gemini (dibuat user sendiri di Google AI Studio)
 * - nama model Gemini (bisa diubah user)
 * - hasil terakhir tiap tool toolkit (supaya tidak hilang saat app ditutup)
 *
 * API key TIDAK PERNAH ditulis di kode, repo, atau log.
 */
object Store {
    private const val PREFS = "video_prompt_maker_v2"

    const val KEY_ACCOUNT = "google_account"
    const val KEY_API_KEY = "gemini_api_key"
    const val KEY_MODEL = "gemini_model"
    const val KEY_RES_CHECK = "res_cek_referensi"
    const val KEY_RES_FRAME = "res_samakan_framing"
    const val KEY_RES_ENHANCE = "res_enhance_prompt"
    const val KEY_RES_MISS = "res_cek_miss"
    const val KEY_LAST_PROMPT = "last_enhanced_prompt"
    const val KEY_AUTO_SUMMARY = "res_auto_summary"
    const val KEY_AUTO_FLOW = "auto_open_flow"

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(ctx: Context, key: String, def: String = ""): String =
        prefs(ctx).getString(key, def) ?: def

    fun put(ctx: Context, key: String, value: String) {
        prefs(ctx).edit().putString(key, value).apply()
    }

    fun getBool(ctx: Context, key: String, def: Boolean): Boolean =
        prefs(ctx).getBoolean(key, def)

    fun putBool(ctx: Context, key: String, value: Boolean) {
        prefs(ctx).edit().putBoolean(key, value).apply()
    }
}
