package com.example.filedrop

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options

import com.example.filedrop.ui.AppIconData

class EliteDropApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
                add(AppIconFetcher.Factory(this@EliteDropApp))
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}

class AppIconFetcher(
    private val data: AppIconData,
    private val context: android.content.Context
) : Fetcher {

    override suspend fun fetch(): coil.fetch.FetchResult? {
        val pm = context.packageManager
        return try {
            val icon = pm.getApplicationIcon(data.packageName)
            coil.fetch.DrawableResult(
                drawable = icon,
                isSampled = false,
                dataSource = coil.decode.DataSource.DISK
            )
        } catch (e: Exception) {
            null
        }
    }

    class Factory(private val context: android.content.Context) : Fetcher.Factory<AppIconData> {
        override fun create(data: AppIconData, options: Options, imageLoader: ImageLoader): Fetcher {
            return AppIconFetcher(data, context)
        }
    }
}
