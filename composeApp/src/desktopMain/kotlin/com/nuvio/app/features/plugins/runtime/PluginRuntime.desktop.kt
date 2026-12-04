package com.nuvio.app.features.plugins.runtime

import com.dokar.quickjs.QuickJs
import com.nuvio.app.features.plugins.MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors

// Scraper execution may block in native JS/network bindings. Keep it off the
// Default pool used by metadata, catalog work and the rest of the app.
internal val pluginDispatcher: CoroutineDispatcher =
    Executors.newFixedThreadPool(MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS.coerceAtLeast(24)) { runnable ->
        Thread(runnable, "morrow-plugin-worker").apply {
            isDaemon = true
            // Below the UI thread: dozens of providers starting right after launch used to make
            // scrolling and animations stutter for the first seconds. Idle CPU still goes to them.
            priority = Thread.NORM_PRIORITY - 1
        }
    }.asCoroutineDispatcher()

internal fun QuickJs.configurePluginRuntime() = Unit
