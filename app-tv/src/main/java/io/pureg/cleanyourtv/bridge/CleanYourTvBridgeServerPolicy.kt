package io.pureg.cleanyourtv.bridge

internal object CleanYourTvBridgeServerPolicy {
    const val INTERACTIVE_APPROVAL_WAIT_TIMEOUT_MS = 15_000
    const val SILENT_APPROVAL_WAIT_TIMEOUT_MS = 0
    const val WATCH_NEXT_QUERY_BUDGET_MS = 4_000L

    fun shouldReleaseAdbConnection(
        operationLocked: Boolean,
        refreshLocked: Boolean,
        repairLocked: Boolean,
        monitorSampling: Boolean,
        activeBridgeCalls: Int,
    ): Boolean = !operationLocked &&
        !refreshLocked &&
        !repairLocked &&
        !monitorSampling &&
        activeBridgeCalls == 0

    fun hasWatchNextBudget(startedAtNanos: Long, nowNanos: Long): Boolean {
        val elapsedNanos = (nowNanos - startedAtNanos).coerceAtLeast(0L)
        return elapsedNanos < WATCH_NEXT_QUERY_BUDGET_MS * 1_000_000L
    }
}
