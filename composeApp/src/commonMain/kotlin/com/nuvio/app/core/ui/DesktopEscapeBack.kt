package com.nuvio.app.core.ui

/**
 * Escape-to-go-back on desktop. The desktop window forwards an Escape key press that
 * nothing in the UI consumed (a dialog, a popup, the player's own controls) to [handler];
 * the app content registers the handler and runs the same back action as the back button.
 * Returns true when the key press was used.
 */
object DesktopEscapeBack {
    // Set and read on the UI thread only.
    var handler: (() -> Boolean)? = null

    fun dispatch(): Boolean = handler?.invoke() ?: false
}
