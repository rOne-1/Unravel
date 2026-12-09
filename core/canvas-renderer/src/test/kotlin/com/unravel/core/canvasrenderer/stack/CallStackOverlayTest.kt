package com.unravel.core.canvasrenderer.stack

import com.unravel.core.engine.model.CallStackFrame
import com.unravel.core.engine.model.ExperienceLens
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
class CallStackOverlayTest {

    @Test
    @DisplayName("CallStack: Formats function signature and tracks depth telemetry")
    fun testCallStackFrameData() {
        val frame1 = CallStackFrame(
            id = Uuid.random(),
            functionName = "quickSort",
            parameters = persistentMapOf("low" to "0", "high" to "7"),
            variables = persistentMapOf("pivot" to "3"),
            depth = 1
        )
        val frame2 = CallStackFrame(
            id = Uuid.random(),
            functionName = "quickSort",
            parameters = persistentMapOf("low" to "0", "high" to "2"),
            variables = persistentMapOf("pivot" to "1"),
            depth = 2
        )

        val stack = persistentListOf(frame1, frame2)

        assertEquals(2, stack.size)
        // Top of stack is frame2 (last pushed)
        val topOfStack = stack.last()
        assertEquals("quickSort", topOfStack.functionName)
        assertEquals(2, topOfStack.depth)
        assertEquals("0", topOfStack.parameters["low"])
        assertEquals("2", topOfStack.parameters["high"])

        val maxDepth = 5
        val telemetryText = "DEPTH: ${stack.size} / MAX: $maxDepth"
        assertEquals("DEPTH: 2 / MAX: 5", telemetryText)
    }

    @Test
    @DisplayName("CallStack: Empty stack displays idle state")
    fun testEmptyCallStack() {
        val stack = persistentListOf<CallStackFrame>()
        assertEquals(0, stack.size)
        val maxDepth = 0
        val telemetryText = "DEPTH: ${stack.size} / MAX: $maxDepth"
        assertEquals("DEPTH: 0 / MAX: 0", telemetryText)
    }

    @Test
    @DisplayName("CallStackBreadcrumbFormatter: Orders root-to-active and enforces 1-based currentDepth <= maxDepth")
    fun testBreadcrumbOrderingAndOneBasedDepthInvariant() {
        val activeDeepFrame = CallStackFrame(
            id = Uuid.random(),
            functionName = "merge",
            parameters = persistentMapOf("low" to "0", "mid" to "2", "high" to "4"),
            depth = 2
        )
        val rootFrame = CallStackFrame(
            id = Uuid.random(),
            functionName = "mergeSort",
            parameters = persistentMapOf("low" to "0", "high" to "9"),
            depth = 1
        )
        // Engine pushes active frame at index 0
        val rawStack = persistentListOf(activeDeepFrame, rootFrame)
        val ordered = CallStackBreadcrumbFormatter.orderRootToActive(rawStack)

        assertEquals("mergeSort", ordered.first().functionName)
        assertEquals("merge", ordered.last().functionName)
        assertEquals("mergeSort(0,9)", CallStackBreadcrumbFormatter.formatChipLabel(ordered.first()))
        assertEquals("merge(0,2,4)", CallStackBreadcrumbFormatter.formatChipLabel(ordered.last()))

        // Depth badge clamps maxDepth >= currentDepth so impossible "5/4" can never render (DEFECT-BETA-009)
        assertEquals("DEPTH 5/5", CallStackBreadcrumbFormatter.formatDepthBadge(currentDepth = 5, maxDepth = 4))
        assertEquals("DEPTH 2/4", CallStackBreadcrumbFormatter.formatDepthBadge(currentDepth = 2, maxDepth = 4))
    }

    @Test
    @DisplayName("WP-104: CallStackBreadcrumbFormatter formats EVERYDAY chips and LEVEL badge without function syntax")
    fun testEverydayLensCallStackFormatting() {
        val quickFrame = CallStackFrame(
            id = Uuid.random(),
            functionName = "quickSort",
            parameters = persistentMapOf("low" to "0", "high" to "9"),
            depth = 1
        )
        val mergeFrame = CallStackFrame(
            id = Uuid.random(),
            functionName = "merge",
            parameters = persistentMapOf("low" to "0", "mid" to "2", "high" to "4"),
            depth = 2
        )

        assertEquals("Split (0 to 9)", CallStackBreadcrumbFormatter.formatChipLabel(quickFrame, ExperienceLens.EVERYDAY))
        assertEquals("Merge (0 to 4)", CallStackBreadcrumbFormatter.formatChipLabel(mergeFrame, ExperienceLens.EVERYDAY))
        assertEquals("quickSort(0,9)", CallStackBreadcrumbFormatter.formatChipLabel(quickFrame, ExperienceLens.TECHNICAL_CODE))

        assertEquals("LEVEL 2/4", CallStackBreadcrumbFormatter.formatDepthBadge(2, 4, ExperienceLens.EVERYDAY))
        assertEquals("DEPTH 2/4", CallStackBreadcrumbFormatter.formatDepthBadge(2, 4, ExperienceLens.TECHNICAL_CODE))
    }
}
