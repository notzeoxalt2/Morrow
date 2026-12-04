package com.nuvio.app.features.plugins.runtime

import android.os.Process
import com.nuvio.app.features.plugins.MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS
import com.dokar.quickjs.QuickJs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors

// One worker per lookup slot (visible + background pools). Normal priority: these runs are
// what the user is waiting on; BACKGROUND priority let Android throttle them so hard that a
// provider whose script needs ~1 s took 10-20 s to answer.
private val ANDROID_PLUGIN_WORKER_COUNT = MAX_CONCURRENT_PLUGIN_STREAM_LOOKUPS + 4

internal val pluginDispatcher: CoroutineDispatcher =
    Executors.newFixedThreadPool(ANDROID_PLUGIN_WORKER_COUNT) { runnable ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT)
            runnable.run()
        }, "plugin-worker").apply {
            isDaemon = true
        }
    }.asCoroutineDispatcher()

internal fun QuickJs.configurePluginRuntime() {
    evaluationTimeoutMillis = PLUGIN_TIMEOUT_MS
}
