package com.minhatv.launcher.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

/** Imagens servidas ao app do celular: ícone do PWA e banners/ícones dos apps da TV (PNG, com cache). */
object AppIcons {
    private val cache = ConcurrentHashMap<String, ByteArray>()

    private fun Bitmap.png(): ByteArray = ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    /** Ícone do app do celular: a mesma TV com "play" do launcher, sobre o degradê azul da tela inicial. */
    fun pwaIcon(size: Int): ByteArray = cache.getOrPut("pwa$size") {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val s = size.toFloat()
        val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        bg.shader = LinearGradient(0f, 0f, 0f, s, Color.rgb(16, 20, 48), Color.rgb(5, 5, 8), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, bg)
        bg.shader = RadialGradient(s * 0.3f, s * 0.25f, s * 0.8f, Color.argb(150, 58, 63, 140), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, bg)
        // TV (cabe na "zona segura" de ícones adaptáveis: 60% do centro)
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val w = s * 0.46f; val h = w * 0.62f
        val left = (s - w) / 2; val top = s * 0.33f
        c.drawRoundRect(RectF(left, top, left + w, top + h), s * 0.045f, s * 0.045f, white)
        c.drawRoundRect(RectF(s * 0.42f, top + h + s * 0.05f, s * 0.58f, top + h + s * 0.075f), s * 0.012f, s * 0.012f, white)
        val play = Path().apply {
            val cx = s / 2 + s * 0.01f; val cy = top + h / 2; val r = h * 0.22f
            moveTo(cx - r * 0.8f, cy - r); lineTo(cx + r, cy); lineTo(cx - r * 0.8f, cy + r); close()
        }
        c.drawPath(play, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(16, 20, 48) })
        b.png().also { b.recycle() }
    }

    /** Banner do app (ou o ícone, se não tiver banner). Nulo se o app não existir. */
    fun appArt(ctx: Context, pkg: String): ByteArray? {
        cache[pkg]?.let { return it }
        val pm = ctx.packageManager
        val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return null
        val banner = runCatching { pm.getApplicationBanner(info) }.getOrNull()
            ?: runCatching { pm.getLeanbackLaunchIntentForPackage(pkg)?.let { pm.getActivityBanner(it) } }.getOrNull()
        val d = banner ?: pm.getApplicationIcon(info)
        val (w, h) = if (banner != null) 320 to 180 else 192 to 192
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, w, h); d.draw(Canvas(b))
        return b.png().also { b.recycle(); cache[pkg] = it }
    }
}
