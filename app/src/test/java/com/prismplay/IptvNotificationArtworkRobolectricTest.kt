package com.prismplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import androidx.test.core.app.ApplicationProvider
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.request.ErrorResult
import coil.request.SuccessResult
import com.prismplay.data.local.IptvDao
import com.prismplay.data.model.IptvCategoryCount
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.iptv.IptvController
import com.prismplay.iptv.IptvRepository
import com.prismplay.player.ApexPlayerManager
import com.prismplay.player.MediaThumbnailProvider
import com.prismplay.player.PrismMediaSessionBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IptvNotificationArtworkRobolectricTest {

    private fun <T> runWithMainLooperPumped(
        timeoutMs: Long = 10_000L,
        block: suspend () -> T
    ): T {
        val deferred = kotlinx.coroutines.CompletableDeferred<T>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                deferred.complete(block())
            } catch (t: Throwable) {
                deferred.completeExceptionally(t)
            }
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        val mainLooperShadow = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        try {
            while (!deferred.isCompleted && System.currentTimeMillis() < deadline) {
                mainLooperShadow.idle()
                Thread.sleep(10L)
            }
            if (!deferred.isCompleted) {
                throw AssertionError("Timed out waiting for async Coil operation after ${timeoutMs}ms")
            }
            return kotlinx.coroutines.runBlocking { deferred.await() }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `fetchArtwork loads IPTV channel thumbnail URL and preserves wide transparent logos on studio backdrop`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Wide 240x80 transparent logo with a bright coral-red center emblem
        val logoBitmap = Bitmap.createBitmap(240, 80, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            val c = Canvas(this)
            val p = android.graphics.Paint().apply { color = Color.rgb(255, 64, 64) }
            c.drawRect(80f, 16f, 160f, 64f, p)
        }

        val fakeLoader = ImageLoader.Builder(context)
            .components {
                add(
                    Interceptor { chain ->
                        val url = chain.request.data.toString()
                        if (url == "https://cdn.example.com/logos/espn.png") {
                            SuccessResult(
                                drawable = BitmapDrawable(context.resources, logoBitmap),
                                request = chain.request,
                                dataSource = DataSource.NETWORK
                            )
                        } else {
                            ErrorResult(
                                drawable = null,
                                request = chain.request,
                                throwable = IllegalStateException("Not found")
                            )
                        }
                    }
                )
            }
            .build()

        val provider = MediaThumbnailProvider(context, fakeLoader)
        val fallbackBytes = provider.getImmediateArtworkBytes(
            uriString = "https://stream.example.com/espn/live.m3u8",
            title = "ESPN HD",
            isStream = true,
            isAudio = false,
            artworkUrl = null
        )
        assertNotNull(fallbackBytes)

        val channelBytes = runWithMainLooperPumped {
            provider.fetchArtwork(
                uriString = "https://stream.example.com/espn/live.m3u8",
                title = "ESPN HD",
                isStream = true,
                isAudio = false,
                artworkUrl = "https://cdn.example.com/logos/espn.png"
            )
        }
        assertNotNull(channelBytes)
        assertFalse(
            "Channel artwork must override the default procedural stream artwork",
            channelBytes!!.contentEquals(fallbackBytes!!)
        )

        val decoded = BitmapFactory.decodeByteArray(channelBytes, 0, channelBytes.size)
        assertNotNull(decoded)
        assertEquals(320, decoded.width)
        assertEquals(320, decoded.height)
        // Center pixel must contain the coral emblem, while corner pixel uses the dark slate backdrop (not pure black)
        val centerPixel = decoded.getPixel(160, 160)
        val cornerPixel = decoded.getPixel(4, 4)
        assertTrue(Color.red(centerPixel) > 180)
        assertTrue(Color.blue(cornerPixel) > Color.red(cornerPixel))

        // Cached bytes must now also be returned synchronously on subsequent calls
        val cachedImmediate = provider.getImmediateArtworkBytes(
            uriString = "https://stream.example.com/espn/live.m3u8",
            title = "ESPN HD",
            isStream = true,
            isAudio = false,
            artworkUrl = "https://cdn.example.com/logos/espn.png"
        )
        assertTrue(channelBytes.contentEquals(cachedImmediate))
    }

    @Test
    fun `getImmediateArtworkBytes reuses Coil memory cache and falls back cleanly when logo fails or is absent`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cachedSquare = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(34, 197, 94))
        }
        val fakeLoader = ImageLoader.Builder(context)
            .components {
                add(
                    Interceptor { chain ->
                        ErrorResult(
                            drawable = null,
                            request = chain.request,
                            throwable = RuntimeException("Network unavailable")
                        )
                    }
                )
            }
            .build()
        val cachedUrl = "https://cdn.example.com/logos/discovery.png"
        fakeLoader.memoryCache?.set(MemoryCache.Key(cachedUrl), MemoryCache.Value(cachedSquare))

        val provider = MediaThumbnailProvider(context, fakeLoader)
        val fallbackBytes = provider.getImmediateArtworkBytes(
            uriString = "https://stream.example.com/discovery/live.m3u8",
            title = "Discovery Channel",
            isStream = true,
            isAudio = false,
            artworkUrl = null
        )

        val immediateFromMemory = provider.getImmediateArtworkBytes(
            uriString = "https://stream.example.com/discovery/live.m3u8",
            title = "Discovery Channel",
            isStream = true,
            isAudio = false,
            artworkUrl = cachedUrl
        )
        assertNotNull(immediateFromMemory)
        assertFalse(immediateFromMemory!!.contentEquals(fallbackBytes!!))

        // Failing remote logo falls back cleanly to the procedural stream poster
        val failedFetchBytes = runWithMainLooperPumped {
            provider.fetchArtwork(
                uriString = "https://stream.example.com/discovery/live.m3u8",
                title = "Discovery Channel",
                isStream = true,
                isAudio = false,
                artworkUrl = "https://cdn.example.com/logos/missing_404.png"
            )
        }
        assertNotNull(failedFetchBytes)
        assertTrue(failedFetchBytes!!.contentEquals(fallbackBytes))
    }

    @Test
    fun `IptvController forwards channel logoUrl into playback launch and bounded queue transitions`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ch1 = IptvChannelEntity(
            id = 1L,
            playlistId = 10L,
            channelKey = "ch1",
            name = "BBC News",
            streamUrl = "https://stream.example.com/bbc.m3u8",
            logoUrl = "  https://cdn.example.com/bbc.png  ",
            groupTitle = "News",
            orderIndex = 0
        )
        val ch2 = IptvChannelEntity(
            id = 2L,
            playlistId = 10L,
            channelKey = "ch2",
            name = "Local Public TV",
            streamUrl = "https://stream.example.com/public.m3u8",
            logoUrl = "   ",
            groupTitle = "News",
            orderIndex = 1
        )
        val fakeDao = InMemoryIptvDao(
            playlists = listOf(IptvPlaylistEntity(id = 10L, name = "Global", sourceUri = "https://example.com/pl.m3u")),
            channels = listOf(ch1, ch2)
        )

        val launchedArtwork = mutableListOf<String?>()
        val launchedQueues = mutableListOf<Pair<List<MediaItemModel>, Int>>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = IptvController(
                repository = IptvRepository(context, fakeDao),
                scope = scope,
                onLaunchPlayback = { _, _, _, _, _, queue, queueIndex, artworkUrl ->
                    launchedArtwork.add(artworkUrl)
                    launchedQueues.add(queue to queueIndex)
                }
            )
            delay(50L)

            controller.playChannel(ch1, listOf(ch1, ch2))
            delay(50L)

            assertEquals(1, launchedArtwork.size)
            assertEquals("https://cdn.example.com/bbc.png", launchedArtwork[0])
            val (queue1, idx1) = launchedQueues[0]
            assertEquals(0, idx1)
            assertEquals("https://cdn.example.com/bbc.png", queue1[0].artworkUrl)
            assertNull(queue1[1].artworkUrl)

            controller.switchChannelUp(triggerSource = "notification_next")
            delay(50L)

            assertEquals(2, launchedArtwork.size)
            assertNull(launchedArtwork[1])
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `ApexPlayerManager updates media session artwork metadata with cached IPTV channel thumbnail`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            val streamUri = "https://stream.example.com/iptv/natgeo.m3u8"
            val logoUrl = "https://cdn.example.com/logos/natgeo.png"
            val cachedBmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(250, 204, 21))
            }

            // Pre-populate Coil default loader cache via MediaThumbnailProvider's shared Coil instance
            coil.Coil.imageLoader(context).memoryCache?.set(
                MemoryCache.Key(logoUrl),
                MemoryCache.Value(cachedBmp)
            )
            val defaultStreamArt = manager.thumbnailProvider.getImmediateArtworkBytes(
                uriString = streamUri,
                title = "Nat Geo HD",
                isStream = true,
                isAudio = false,
                artworkUrl = null
            )!!

            manager.playMedia(
                uriString = streamUri,
                title = "Nat Geo HD",
                artworkUrl = logoUrl
            )
            val sessionMeta = PrismMediaSessionBridge.currentMediaMetadata()
            assertNotNull(sessionMeta)
            assertEquals("Nat Geo HD", sessionMeta?.title?.toString())
            val sessionArt = sessionMeta?.artworkData
            assertNotNull(sessionArt)
            assertFalse(
                "Session artwork should use channel logo rather than procedural stream art",
                sessionArt!!.contentEquals(defaultStreamArt)
            )
        } finally {
            manager.release()
        }
    }

    private class InMemoryIptvDao(
        playlists: List<IptvPlaylistEntity>,
        channels: List<IptvChannelEntity>
    ) : IptvDao {
        private val playlistsFlow = MutableStateFlow(playlists)
        private val channelsFlow = MutableStateFlow(channels)
        private val favoritesFlow = MutableStateFlow<List<IptvFavoriteEntity>>(emptyList())
        private val recentFlow = MutableStateFlow<List<IptvRecentChannelEntity>>(emptyList())
        private val epgFlow = MutableStateFlow<List<IptvEpgProgramEntity>>(emptyList())

        override fun getAllPlaylists(): Flow<List<IptvPlaylistEntity>> = playlistsFlow
        override suspend fun getAllPlaylistsOnce(): List<IptvPlaylistEntity> = playlistsFlow.value
        override suspend fun getPlaylistById(playlistId: Long): IptvPlaylistEntity? = playlistsFlow.value.find { it.id == playlistId }
        override suspend fun insertPlaylist(playlist: IptvPlaylistEntity): Long = playlist.id
        override fun getFavoritePlaylists(): Flow<List<IptvPlaylistEntity>> = emptyFlow()
        override suspend fun setPlaylistFavorite(playlistId: Long, isFavorite: Boolean) {}
        override suspend fun renamePlaylist(playlistId: Long, newName: String) {}
        override suspend fun updatePlaylistSourceUri(playlistId: Long, newSourceUri: String, sourceType: String) {}
        override suspend fun updatePlaylistConfig(
            playlistId: Long,
            userAgent: String?,
            referer: String?,
            authHeader: String?,
            customHeadersRaw: String?,
            epgUrl: String?
        ) {}
        override suspend fun updatePlaylistEpgUrl(playlistId: Long, epgUrl: String?) {}
        override suspend fun markPlaylistRefreshed(playlistId: Long, channelCount: Int, refreshedAt: Long) {}
        override suspend fun markPlaylistError(playlistId: Long, errorMessage: String?) {}
        override suspend fun markEpgRefreshed(playlistId: Long, refreshedAt: Long) {}
        override suspend fun markEpgError(playlistId: Long, errorMessage: String?) {}
        override suspend fun deletePlaylist(playlistId: Long) {}
        override fun getChannelsForPlaylist(playlistId: Long): Flow<List<IptvChannelEntity>> = channelsFlow
        override fun getAllChannels(): Flow<List<IptvChannelEntity>> = channelsFlow
        override fun observeChannelsVersion(): Flow<String> = emptyFlow()
        override suspend fun getChannelsChunkAfterId(afterId: Long, limit: Int): List<IptvChannelEntity> = emptyList()
        override suspend fun getChannelsForPlaylistChunkAfterId(
            playlistId: Long,
            afterId: Long,
            limit: Int
        ): List<IptvChannelEntity> = emptyList()
        override fun observeAllChannelsSafely(): Flow<List<IptvChannelEntity>> = channelsFlow
        override fun observeChannelsForPlaylistSafely(playlistId: Long): Flow<List<IptvChannelEntity>> = channelsFlow
        override suspend fun getChannelsForPlaylistOnce(playlistId: Long): List<IptvChannelEntity> =
            channelsFlow.value.filter { it.playlistId == playlistId }
        override suspend fun findChannelByStreamUrl(streamUrl: String): IptvChannelEntity? =
            channelsFlow.value.find { it.streamUrl == streamUrl }
        override fun getCategoriesForPlaylist(playlistId: Long): Flow<List<IptvCategoryCount>> = emptyFlow()
        override suspend fun deleteChannelsForPlaylist(playlistId: Long) {}
        override suspend fun insertChannels(channels: List<IptvChannelEntity>) {}
        override suspend fun deleteChannelsByIds(channelIds: List<Long>) {}
        override suspend fun syncPlaylistChannelCount(playlistId: Long) {}
        override fun getAllFavorites(): Flow<List<IptvFavoriteEntity>> = favoritesFlow
        override suspend fun getAllFavoritesOnce(): List<IptvFavoriteEntity> = favoritesFlow.value
        override suspend fun isFavorite(streamUrl: String): Boolean = false
        override suspend fun upsertFavorite(favorite: IptvFavoriteEntity) {}
        override suspend fun deleteFavoriteByUrl(streamUrl: String) {}
        override fun getRecentChannels(): Flow<List<IptvRecentChannelEntity>> = recentFlow
        override suspend fun getAllRecentChannelsOnce(): List<IptvRecentChannelEntity> = recentFlow.value
        override suspend fun upsertRecentChannel(recent: IptvRecentChannelEntity) {}
        override suspend fun deleteRecentByUrl(streamUrl: String) {}
        override suspend fun clearRecentChannels() {}
        override fun getUpcomingEpgPrograms(fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>> = epgFlow
        override fun observeEpgVersion(): Flow<String> = emptyFlow()
        override suspend fun getUpcomingEpgChunkAfterId(
            fromTimeMs: Long,
            afterId: Long,
            limit: Int
        ): List<IptvEpgProgramEntity> = emptyList()
        override fun observeUpcomingEpgSafely(fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>> = epgFlow
        override fun getUpcomingEpgForPlaylist(playlistId: Long, fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>> = epgFlow
        override suspend fun deleteEpgForPlaylist(playlistId: Long) {}
        override suspend fun insertEpgPrograms(programs: List<IptvEpgProgramEntity>) {}
    }
}
