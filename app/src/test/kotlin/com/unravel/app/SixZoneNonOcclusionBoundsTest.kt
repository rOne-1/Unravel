package com.unravel.app

import androidx.compose.ui.geometry.Rect
import com.unravel.core.canvasrenderer.array.ArrayCanvasLayoutCalculator
import com.unravel.core.canvasrenderer.graph.SpatialGridLayoutCalculator
import com.unravel.core.canvasrenderer.linked.LinkedNodeLayoutCalculator
import com.unravel.core.canvasrenderer.tree.TreeViewportLayoutCalculator
import com.unravel.core.engine.generator.BstOperationsGenerator
import com.unravel.core.engine.generator.InputPresetGenerator
import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

/**
 * WP-80 / JC-40 Automated Non-Occlusion Layout Bounds Verification Suite.
 * Asserts 0px intersection between Zone 3 rendered data geometry and Zones 1-2 / Zones 4-6
 * across all 4 canvas types (Array, Linked, Tree, Grid) at both collapsed and expanded
 * LiveCodeTraceSheet heights.
 */
class SixZoneNonOcclusionBoundsTest {

    private data class SixZoneFlexPartition(
        val zone12Rect: Rect,
        val zone3Rect: Rect,
        val zone456Rect: Rect
    )

    private fun partitionPortraitViewport(
        screenWidth: Float = 1080f,
        screenHeight: Float = 2400f,
        zone12Height: Float = 260f,
        codeSheetExpanded: Boolean
    ): SixZoneFlexPartition {
        val zone456Height = if (codeSheetExpanded) 960f else 580f
        val zone12 = Rect(0f, 0f, screenWidth, zone12Height)
        val zone3 = Rect(0f, zone12Height, screenWidth, screenHeight - zone456Height)
        val zone456 = Rect(0f, screenHeight - zone456Height, screenWidth, screenHeight)
        return SixZoneFlexPartition(zone12, zone3, zone456)
    }

    private fun assertZeroIntersection(geometryRect: Rect, partition: SixZoneFlexPartition, label: String) {
        val interTop = geometryRect.intersect(partition.zone12Rect)
        val topOverlapArea = (interTop.right - interTop.left).coerceAtLeast(0f) *
            (interTop.bottom - interTop.top).coerceAtLeast(0f)
        assertEquals(0f, topOverlapArea, 1e-3f, "$label overlapped Zone 1-2 HUD: $geometryRect vs ${partition.zone12Rect}")

        val interBottom = geometryRect.intersect(partition.zone456Rect)
        val bottomOverlapArea = (interBottom.right - interBottom.left).coerceAtLeast(0f) *
            (interBottom.bottom - interBottom.top).coerceAtLeast(0f)
        assertEquals(0f, bottomOverlapArea, 1e-3f, "$label overlapped Zone 4-6 Controls: $geometryRect vs ${partition.zone456Rect}")
    }

    @Test
    @DisplayName("WP-80: All 4 canvas renderers maintain 0px intersection with Zones 1-2 and Zones 4-6 (collapsed & expanded code sheet)")
    fun testZeroOcclusionAcrossAllFourCanvases() {
        val bstLastFrame = BstOperationsGenerator()
            .generateFrames(VisualStructureState.HierarchyTreeState(nodes = persistentListOf()))
            .last()
        val treeState = bstLastFrame.structureState as VisualStructureState.HierarchyTreeState

        for (fontScale in listOf(1.0f, 1.5f)) {
        for (codeExpanded in listOf(false, true)) {
            val scaledZone12 = 260f * (1f + (fontScale - 1f) * 0.5f)
            val baseZone456 = if (codeExpanded) 960f else 580f
            val scaledZone456 = baseZone456 * (1f + (fontScale - 1f) * 0.35f)
            val partition = SixZoneFlexPartition(
                zone12Rect = Rect(0f, 0f, 1080f, scaledZone12),
                zone3Rect = Rect(0f, scaledZone12, 1080f, 2400f - scaledZone456),
                zone456Rect = Rect(0f, 2400f - scaledZone456, 1080f, 2400f)
            )
            val z3Top = partition.zone3Rect.top
            val z3W = partition.zone3Rect.width
            val z3H = partition.zone3Rect.height
            assertTrue(z3H > 300f, "Zone 3 viewport must retain positive height at fontScale=$fontScale")

            // 1. ArrayPointerCanvas (primary + auxiliary merge staging row)
            val regions = ArrayCanvasLayoutCalculator.calculateVerticalRegions(
                canvasHeight = z3H,
                topMargin = 24f,
                bottomMargin = 24f,
                hasAuxiliaryRow = true
            )
            val arrayGeo = Rect(
                12f,
                z3Top + regions.primaryTop,
                z3W - 12f,
                z3Top + (regions.auxiliaryBottom ?: regions.primaryBottom)
            )
            assertZeroIntersection(arrayGeo, partition, "ArrayPointerCanvas(expanded=$codeExpanded)")

            // 2. LinkedNodeCanvas (linear + Floyd cycle)
            val linkedState = InputPresetGenerator.generateLinkedListState(listOf(10, 20, 30, 40, 50), cycleEntryIndex = 1)
            val linkedLayout = LinkedNodeLayoutCalculator.calculateLayout(
                state = linkedState,
                width = z3W,
                height = z3H,
                padLeft = 24f,
                padTop = 24f,
                padRight = 24f,
                padBottom = 24f
            )
            assertTrue(linkedLayout.nodePositions.isNotEmpty())
            for ((nodeId, pos) in linkedLayout.nodePositions) {
                val r = linkedLayout.nodeRadius
                val nodeRect = Rect(pos.x - r, z3Top + pos.y - r, pos.x + r, z3Top + pos.y + r)
                assertZeroIntersection(nodeRect, partition, "LinkedNodeCanvas[$nodeId](expanded=$codeExpanded)")
            }

            // 3. HierarchyTreeCanvas
            val treeLayout = TreeViewportLayoutCalculator.calculateLayout(
                state = treeState,
                width = z3W,
                height = z3H,
                padLeft = 24f,
                padTop = 24f,
                padRight = 24f,
                padBottom = 24f
            )
            assertTrue(treeLayout.nodeCenters.isNotEmpty())
            for ((nodeId, center) in treeLayout.nodeCenters) {
                val r = treeLayout.nodeRadius
                val nodeRect = Rect(center.x - r, z3Top + center.y - r, center.x + r, z3Top + center.y + r)
                assertZeroIntersection(nodeRect, partition, "HierarchyTreeCanvas[$nodeId](expanded=$codeExpanded)")
            }

            // 4. SpatialGridGraphCanvas
            val gridState = GraphLayoutEngine.layoutGrid(rows = 5, cols = 5, obstacles = setOf(1 to 1))
            val gridMetrics = SpatialGridLayoutCalculator.calculateGridMetrics(
                state = gridState,
                width = z3W,
                height = z3H,
                padLeft = 24f,
                padTop = 24f,
                padRight = 24f,
                padBottom = 24f
            )
            val gridRect = Rect(
                gridMetrics.originX,
                z3Top + gridMetrics.originY,
                gridMetrics.originX + gridMetrics.cellSize * gridMetrics.cols,
                z3Top + gridMetrics.originY + gridMetrics.cellSize * gridMetrics.rows
            )
            assertZeroIntersection(gridRect, partition, "SpatialGridGraphCanvas(expanded=$codeExpanded, fontScale=$fontScale)")
        }
        }
    }
}
