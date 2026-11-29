package com.minhatv.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

data class AppEntry(
    val packageName: String,
    val label: String,
    val banner: Drawable?,
    val icon: Drawable,
    val launchIntent: Intent,
)

object Apps {
    /** Todos os apps que podem ser abertos na TV (exceto o próprio launcher). */
    fun loadAll(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val seen = mutableSetOf<String>()
        val result = mutableListOf<AppEntry>()
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (ri in pm.queryIntentActivities(query, PackageManager.MATCH_ALL)) {
                val pkg = ri.activityInfo.packageName
                if (pkg == context.packageName || !seen.add(pkg)) continue
                val intent = (if (category == Intent.CATEGORY_LEANBACK_LAUNCHER)
                    pm.getLeanbackLaunchIntentForPackage(pkg) else pm.getLaunchIntentForPackage(pkg))
                    ?: continue
                result += AppEntry(
                    packageName = pkg,
                    label = ri.loadLabel(pm).toString(),
                    banner = runCatching { ri.activityInfo.loadBanner(pm) }.getOrNull()
                        ?: runCatching { pm.getApplicationBanner(pkg) }.getOrNull(),
                    icon = ri.loadIcon(pm),
                    launchIntent = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        return result.sortedBy { it.label.lowercase() }
    }

    /** Favoritos: os salvos pelo usuário ou, na primeira vez, os apps populares que estiverem instalados. */
    fun favorites(context: Context, all: List<AppEntry>): List<AppEntry> {
        val saved = Prefs.favorites(context)
        if (saved != null) return saved.mapNotNull { p -> all.find { it.packageName == p } }
        // Padrão: YouTube, Netflix, Prime Video, Disney+, Spotify — nessa ordem, até 4.
        val defaults = listOf(
            "com.google.android.youtube.tv", "com.netflix.ninja", "com.amazon.amazonvideo.livingroom",
            "com.disney.disneyplus", "com.spotify.tv.android",
        )
        val guess = defaults.mapNotNull { p -> all.find { it.packageName == p } }
        return guess.take(4)
    }
}

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("minhatv", Context.MODE_PRIVATE)

    fun favorites(c: Context): List<String>? =
        sp(c).getString("favorites", null)?.split(",")?.filter { it.isNotBlank() }

    fun setFavorites(c: Context, pkgs: List<String>) =
        sp(c).edit().putString("favorites", pkgs.joinToString(",")).apply()

    /** Botão que abre o painel (padrão: azul). */
    fun panelKey(c: Context): Int = sp(c).getInt("panelKey", android.view.KeyEvent.KEYCODE_PROG_BLUE)

    fun setPanelKey(c: Context, code: Int) = sp(c).edit().putInt("panelKey", code).apply()
}
