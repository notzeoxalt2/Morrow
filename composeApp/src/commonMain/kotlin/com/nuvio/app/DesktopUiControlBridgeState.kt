package com.nuvio.app

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** A single-consumer queue so review commands survive Compose collector startup/recreation. */
internal class DesktopUiControlCommandQueue {
    private val channel = Channel<DesktopUiControlCommand>(Channel.BUFFERED)
    val commands = channel.receiveAsFlow()

    fun request(command: DesktopUiControlCommand): Boolean = channel.trySend(command).isSuccess
}

/** State shared by the opt-in desktop UI MCP bridge and the Compose navigation shell. */
internal object DesktopUiControlBridgeState {
    private val mutableEnabled = MutableStateFlow(false)
    val enabled = mutableEnabled.asStateFlow()

    private val mutableCommandCollectorAttached = MutableStateFlow(false)
    val commandCollectorAttached = mutableCommandCollectorAttached.asStateFlow()

    private val mutableLastConsumedCommand = MutableStateFlow<String?>(null)
    val lastConsumedCommand = mutableLastConsumedCommand.asStateFlow()

    private val mutableConsumedCommandCount = MutableStateFlow(0)
    val consumedCommandCount = mutableConsumedCommandCount.asStateFlow()

    private val mutableLastDispatchState = MutableStateFlow<String?>(null)
    val lastDispatchState = mutableLastDispatchState.asStateFlow()

    private val commandQueue = DesktopUiControlCommandQueue()
    val commands = commandQueue.commands

    private val mutableSnapshot = MutableStateFlow(DesktopUiControlSnapshot())
    val snapshot = mutableSnapshot.asStateFlow()

    fun enable() {
        mutableEnabled.value = true
    }

    fun request(command: DesktopUiControlCommand): Boolean = commandQueue.request(command)

    fun setCommandCollectorAttached(attached: Boolean) {
        mutableCommandCollectorAttached.value = attached
    }

    fun markCommandConsumed(command: DesktopUiControlCommand) {
        mutableLastConsumedCommand.value = command.toString()
        mutableConsumedCommandCount.update { it + 1 }
    }

    fun markCommandDispatched(state: String) {
        mutableLastDispatchState.value = state
    }

    fun publish(snapshot: DesktopUiControlSnapshot) {
        mutableSnapshot.update {
            it.copy(route = snapshot.route, tab = snapshot.tab, title = snapshot.title)
        }
    }

    fun publishGate(gate: String, profileSelectionLoading: Boolean) {
        mutableSnapshot.update {
            it.copy(gate = gate, profileSelectionLoading = profileSelectionLoading)
        }
    }

    fun publishReadiness(
        homeReady: Boolean,
        contentReady: Boolean,
        profileSwitchLoading: Boolean,
        activeProfileIndex: Int?,
    ) {
        mutableSnapshot.update {
            it.copy(
                homeReady = homeReady,
                contentReady = contentReady,
                profileSwitchLoading = profileSwitchLoading,
                activeProfileIndex = activeProfileIndex,
            )
        }
    }
}

internal sealed interface DesktopUiControlCommand {
    data class NavigateToTab(val tab: AppScreenTab) : DesktopUiControlCommand
    data class NavigateToSettingsPage(val pageName: String) : DesktopUiControlCommand
    data class NavigateToDetail(val type: String, val id: String, val title: String?) : DesktopUiControlCommand
    data object NavigateToDownloads : DesktopUiControlCommand
    data class NavigateToPlayerDemo(val sourceUrl: String) : DesktopUiControlCommand
    data object RemovePlayerDemoProgress : DesktopUiControlCommand
    data object ShowProfileSelection : DesktopUiControlCommand
    data class SelectProfile(val profileIndex: Int) : DesktopUiControlCommand
    data object Back : DesktopUiControlCommand
}

internal data class DesktopUiControlSnapshot(
    val route: String = "starting",
    val tab: String = AppScreenTab.Home.name,
    val title: String? = null,
    val gate: String = "starting",
    val profileSelectionLoading: Boolean = false,
    val homeReady: Boolean = false,
    val contentReady: Boolean = false,
    val profileSwitchLoading: Boolean = false,
    val activeProfileIndex: Int? = null,
)
