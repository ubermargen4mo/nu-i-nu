package dev.myfiles

import android.content.Context

/** Настройки просмотрщиков. */
object ViewerPrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("viewer_prefs", Context.MODE_PRIVATE)

    fun useInternal(ctx: Context, kind: Kind): Boolean = p(ctx).getBoolean("internal_${kind.name}", true)
    fun setUseInternal(ctx: Context, kind: Kind, v: Boolean) {
        p(ctx).edit().putBoolean("internal_${kind.name}", v).apply()
    }

    val seekOptions = listOf(5, 10, 15, 20, 30)
    fun seekSeconds(ctx: Context): Int = p(ctx).getInt("seek_sec", 10)
    fun setSeekSeconds(ctx: Context, v: Int) = p(ctx).edit().putInt("seek_sec", v).apply()

    val subtitleSizeLabels = listOf("Мелкий", "Средний", "Крупный", "Очень крупный")
    val subtitleSizeFractions = listOf(0.04f, 0.0533f, 0.07f, 0.09f)
    fun subtitleSize(ctx: Context): Int = p(ctx).getInt("sub_size", 1).coerceIn(0, 3)
    fun setSubtitleSize(ctx: Context, v: Int) = p(ctx).edit().putInt("sub_size", v).apply()

    fun showThumbs(ctx: Context): Boolean = p(ctx).getBoolean("thumbs", true)
    fun setShowThumbs(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("thumbs", v).apply()

    fun cropToFit(ctx: Context): Boolean = p(ctx).getBoolean("crop", false)
    fun setCropToFit(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("crop", v).apply()

    val slideshowOptions = listOf(2, 4, 6, 10)
    fun slideshowSeconds(ctx: Context): Int = p(ctx).getInt("slideshow_sec", 4)
    fun setSlideshowSeconds(ctx: Context, v: Int) = p(ctx).edit().putInt("slideshow_sec", v).apply()

    // Музыкальный плеер
    fun wavySeek(ctx: Context): Boolean = p(ctx).getBoolean("wavy", true)
    fun setWavySeek(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("wavy", v).apply()
    fun seekDot(ctx: Context): Boolean = p(ctx).getBoolean("seek_dot", true)
    fun setSeekDot(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("seek_dot", v).apply()
    fun coverColors(ctx: Context): Boolean = p(ctx).getBoolean("cover_colors", true)
    fun setCoverColors(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("cover_colors", v).apply()
    fun onlineLyrics(ctx: Context): Boolean = p(ctx).getBoolean("online_lyrics", true)
    fun setOnlineLyrics(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("online_lyrics", v).apply()
}
