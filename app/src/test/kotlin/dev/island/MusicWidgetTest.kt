package dev.island

import dev.island.model.ActivityType
import dev.island.model.IslandActivity
import dev.island.model.PriorityClass
import dev.island.widgets.WidgetUpdater
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class MusicWidgetTest {
    private fun activity(id: String, type: ActivityType, pkg: String? = null) = IslandActivity(
        id = id,
        type = type,
        priority = if (type == ActivityType.MEDIA) PriorityClass.MUSIC else PriorityClass.BACKGROUND,
        persistent = true,
        title = id,
        packageName = pkg,
    )

    private val isMusic: (String?) -> Boolean = { it == "com.metrolist.music" }

    @Test fun `stack media activity takes precedence over paused fallback`() {
        val timer = activity("timer:1", ActivityType.TIMER)
        val playing = activity("media:playing", ActivityType.MEDIA, "com.metrolist.music")
        val fallback = activity("media:paused", ActivityType.MEDIA, "com.metrolist.music")
        assertSame(playing, WidgetUpdater.selectMusicActivity(listOf(timer, playing), fallback, isMusic))
    }

    @Test fun `live paused fallback is used when media expired from the island stack`() {
        val timer = activity("timer:1", ActivityType.TIMER)
        val fallback = activity("media:metrolist", ActivityType.MEDIA, "com.metrolist.music")
        assertSame(fallback, WidgetUpdater.selectMusicActivity(listOf(timer), fallback, isMusic))
    }

    @Test fun `non-music apps in stack are skipped in favor of music fallback`() {
        val mx = activity("media:mx", ActivityType.MEDIA, "com.mxtech.videoplayer.ad")
        val chrome = activity("media:web", ActivityType.MEDIA, "com.android.chrome")
        val music = activity("media:metrolist", ActivityType.MEDIA, "com.metrolist.music")
        assertSame(music, WidgetUpdater.selectMusicActivity(listOf(mx, chrome), music, isMusic))
        assertNull(WidgetUpdater.selectMusicActivity(listOf(mx, chrome), chrome, isMusic))
    }

    @Test fun `returns null when neither stack nor media provider has a session`() {
        assertNull(WidgetUpdater.selectMusicActivity(emptyList(), null, isMusic))
    }
}
