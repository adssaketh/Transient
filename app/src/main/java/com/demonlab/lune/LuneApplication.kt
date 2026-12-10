package com.demonlab.lune

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.demonlab.lune.tools.AudioThumbnailFetcher
import com.demonlab.lune.tools.DiagnosticLogger
import com.demonlab.lune.tools.NativeCrashGuard

class LuneApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        DiagnosticLogger.install(this)
        // If the last run died natively while loading a song, remember which one so it is not reopened the same way.
        NativeCrashGuard.resolvePrevious(this)
        startMemoryWatch()
    }

    /** Diagnostics: notes Java heap, native heap and the process's resident memory whenever one of them moves by 100 MB or more. */
    private fun startMemoryWatch() {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var last = -1L
        handler.post(object : Runnable {
            override fun run() {
                try {
                    if (DiagnosticLogger.isEnabled(this@LuneApplication)) {
                        val rt = Runtime.getRuntime()
                        val javaMb = (rt.totalMemory() - rt.freeMemory()) shr 20
                        val nativeMb = android.os.Debug.getNativeHeapAllocatedSize() shr 20
                        val rssMb = java.io.File("/proc/self/status").useLines { l ->
                            l.firstOrNull { it.startsWith("VmRSS:") }?.filter { it.isDigit() }?.toLongOrNull()?.div(1024) ?: -1L
                        }
                        if (last < 0 || kotlin.math.abs(rssMb - last) >= 100) {
                            last = rssMb
                            DiagnosticLogger.note("MEM java=$javaMb MB native=$nativeMb MB total process=$rssMb MB")
                        }
                    }
                } catch (_: Throwable) {}
                handler.postDelayed(this, 2000L)
            }
        })
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL || level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE) DiagnosticLogger.onLowMemory(level)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(AudioThumbnailFetcher.Factory(this@LuneApplication))
            }
            .memoryCache {
                coil.memory.MemoryCache.Builder(this)
                    // A fixed cap: a percentage of the (now larger) heap let the cover cache grow to ~128 MB.
                    .maxSizeBytes(64 * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_cache"))
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .build()
    }
}
