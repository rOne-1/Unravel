package com.unravel.core.engine.model

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Single Source of Truth (SP-3) for Stage 1 Everyday Human Intuition metadata and
 * Stage 2 Concept-to-CS [BridgeTerm] glossaries across all 14 algorithms (WP-89 / Blueprint §2.2).
 *
 * Stored statically once per algorithm (0 bytes per [AlgorithmFrame]).
 * Every everyday field strictly excludes programmer jargon per JC-58.
 */
internal object EverydayBlueprintCatalog {

    data class EverydayProfile(
        val everydaySubtitle: String,
        val everydayAnalogy: String,
        val goldenRulePlain: String,
        val tieRulePlain: String,
        val speedIntuitionPlain: String,
        val bridgeTerms: ImmutableList<BridgeTerm>
    )

    private val profiles: Map<AlgorithmId, EverydayProfile> = mapOf(
        AlgorithmId.TWO_POINTERS to EverydayProfile(
            everydaySubtitle = "Meeting in the Middle",
            everydayAnalogy = "Imagine looking for two price tags on a sorted shelf that add up to a target total. Put your left finger on the cheapest item and your right finger on the priciest. If the total is too low, move your left finger up; if too high, move your right finger down.",
            goldenRulePlain = "Because the line is sorted from smallest to largest, moving Left inward always raises the total and moving Right inward always lowers it.",
            tieRulePlain = "We stop on the first matching pair we meet, and stop if both fingers reach the same item because one item cannot pair with itself.",
            speedIntuitionPlain = "Checks 10 items in at most 9 steps instead of testing all 45 possible pairs.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Left & Right Fingers", "Converging Two Pointers", "Two markers walking inward from opposite ends of a sorted list.", "var left = 0; var right = n - 1"),
                BridgeTerm("One Single Walk", "Linear Time O(n)", "Each item is visited at most once, so doubling the list only doubles the steps.", "while (left < right) { ... }"),
                BridgeTerm("Sorted Shelf", "Monotonic Order", "Items arranged from smallest to largest so every move changes the sum predictably.", "arr.sort()")
            )
        ),
        AlgorithmId.SLIDING_WINDOW to EverydayProfile(
            everydaySubtitle = "The Moving Picture Frame",
            everydayAnalogy = "Suppose you want the busiest 3-hour stretch of a cafe's day. Instead of re-adding all 3 hours from scratch every time, slide a 3-hour frame forward by 1 hour: add the new hour entering on the right and subtract the old hour leaving on the left.",
            goldenRulePlain = "Keep the frame at the exact same width and update the running total in two quick moves: subtract what leaves on the left, add what enters on the right.",
            tieRulePlain = "If a later window ties the best total so far, we keep the earlier window so the record only updates when a strictly higher total appears.",
            speedIntuitionPlain = "Slides across 10 items in about 10 quick updates instead of re-summing the whole group every step.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Moving Picture Frame", "Fixed-Size Sliding Window", "A bounded range of consecutive items that shifts one step right at a time.", "for (right in k until n)"),
                BridgeTerm("Add Entering, Drop Leaving", "Constant-Time Update O(1)", "Reusing the previous total avoids re-adding overlapping items.", "sum += arr[right] - arr[right - k]"),
                BridgeTerm("Best Stretch So Far", "Running Maximum", "Remembering the highest total seen while scanning from left to right.", "if (sum > best) best = sum")
            )
        ),
        AlgorithmId.BINARY_SEARCH to EverydayProfile(
            everydaySubtitle = "The Dictionary Trick",
            everydayAnalogy = "Opening a dictionary to the middle to find a word. If your word comes later in the alphabet, you ignore the entire first half right away—cutting 1,000 pages down to 500, then 250, then 125 in seconds.",
            goldenRulePlain = "Always check the middle item of the remaining sorted range, then cross out the entire half where the target cannot possibly live.",
            tieRulePlain = "When an even-sized range has two middle spots, we always pick the earlier middle spot first so every step follows the same rule.",
            speedIntuitionPlain = "Searching 1,000 sorted items takes at most 10 halving steps instead of checking all 1,000 one by one.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Start, Middle, End", "low, mid, high Bounds", "Three markers tracking the remaining search zone and its center.", "val mid = low + (high - low) / 2"),
                BridgeTerm("Cutting the List in Half", "Logarithmic Time O(log n)", "Each check throws away half of what remains, making huge lists fast.", "if (arr[mid] < target) low = mid + 1"),
                BridgeTerm("Crossed-Out Halves", "Eliminated Search Space", "Regions proven too small or too large to ever hold the target.", "high = mid - 1")
            )
        ),
        AlgorithmId.BUBBLE_SORT to EverydayProfile(
            everydaySubtitle = "Floating the Tallest Bar to the End",
            everydayAnalogy = "Walk down a line comparing two neighbors at a time. Whenever the left neighbor is taller than the right neighbor, have them trade places—after one full walk, the tallest item is guaranteed to sit at the far right end.",
            goldenRulePlain = "Compare side-by-side neighbors and trade places whenever the left one is taller; each full sweep locks one more tallest item at the right end.",
            tieRulePlain = "If two neighbors have the exact same value, they never trade places—saving work and preserving their original order.",
            speedIntuitionPlain = "Easy to follow on small lists (~45 checks for 10 reversed items), and finishes in one single sweep if already sorted.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Side-by-Side Neighbors", "Adjacent Comparison", "Checking two items sitting directly next to each other.", "if (arr[j] > arr[j + 1])"),
                BridgeTerm("Keep Equal Ties in Place", "Stable Sorting", "Equal values stay in their original relative order after sorting.", "arr[j] > arr[j + 1] // strict >"),
                BridgeTerm("Stop Early When Clean", "Adaptive Early Exit", "If a full sweep makes zero swaps, the list is already completely sorted.", "if (!swapped) break")
            )
        ),
        AlgorithmId.INSERTION_SORT to EverydayProfile(
            everydaySubtitle = "Sorting Playing Cards in Your Hand",
            everydayAnalogy = "Pick up one new playing card at a time from the table. Slide taller cards in your sorted hand one spot to the right until an opening appears, then drop the new card neatly into its rightful place.",
            goldenRulePlain = "Everything to the left of the current card is already in order; slide taller cards right until the current card fits cleanly into place.",
            tieRulePlain = "We stop sliding as soon as we hit a card that is smaller or equal, keeping equal cards in the order they arrived.",
            speedIntuitionPlain = "Super quick on nearly-sorted lists (~10 checks for 10 items), slowing down only when items arrive completely backward.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Current Card", "Key Element", "The next unsorted value lifted out to be placed into the sorted left side.", "val key = arr[i]"),
                BridgeTerm("Sliding Taller Cards Right", "Shift Operation", "Moving larger elements one slot right to open a gap without full swaps.", "arr[j + 1] = arr[j]"),
                BridgeTerm("Fast on Nearly Sorted", "Adaptive O(n) Best Case", "When items are already close to order, very few shifts are needed.", "while (j >= 0 && arr[j] > key)")
            )
        ),
        AlgorithmId.MERGE_SORT to EverydayProfile(
            everydaySubtitle = "Split Into Singles, Then Zip Together",
            everydayAnalogy = "Split a messy stack of numbered papers in half again and again until every pile has just 1 page. Then pair up piles and zip them together in order by always picking whichever top page has the smaller number.",
            goldenRulePlain = "A single-item pile is already sorted; zipping two sorted piles by taking the smaller front item always produces a larger sorted pile.",
            tieRulePlain = "When both piles show the exact same front number, we always pick from the left pile first so original order is preserved.",
            speedIntuitionPlain = "Consistently fast on every starting layout—around 30 to 40 steps for 10 items whether random, sorted, or reversed.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Split in Half", "Divide and Conquer", "Breaking a problem into halves until each piece is trivial to solve.", "val mid = left + (right - left) / 2"),
                BridgeTerm("Zip Two Sorted Piles", "Two-Finger Merge", "Combining two ordered groups in one linear pass using a staging row.", "if (L[a] <= R[b]) take L[a]"),
                BridgeTerm("Consistent Speed", "Guaranteed O(n log n)", "Always splits evenly so worst-case speed matches average speed.", "mergeSort(left, mid); mergeSort(mid+1, right)")
            )
        ),
        AlgorithmId.QUICK_SORT to EverydayProfile(
            everydaySubtitle = "Pick a Divider: Shorter Left, Taller Right",
            everydayAnalogy = "Pick the last bar as a Divider. Sweep across the group moving every bar shorter than the Divider to the left side, leaving taller bars on the right, then drop the Divider right between them—locking it into its final home forever.",
            goldenRulePlain = "After one pass around the Divider, every bar on its left is shorter, every bar on its right is taller or equal, and the Divider never needs to move again.",
            tieRulePlain = "We always pick the rightmost bar as the Divider and only move strictly shorter bars to the left group.",
            speedIntuitionPlain = "Very fast on mixed lists (~30 steps for 10 items), but slows down if the list is already sorted or reversed because the Divider sits at an extreme.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Divider Bar", "Pivot Element", "The reference value used to split smaller items left and larger items right.", "val pivot = arr[high]"),
                BridgeTerm("Split Around Divider", "Partition Step", "Rearranging one group in-place so the pivot lands in its permanent slot.", "if (arr[j] < pivot) swap(++i, j)"),
                BridgeTerm("Repeat on Left & Right", "Recursive Sub-Problems", "Applying the exact same divider rule to each remaining side.", "quickSort(low, p - 1); quickSort(p + 1, high)")
            )
        ),
        AlgorithmId.LINKED_LIST_REVERSAL to EverydayProfile(
            everydaySubtitle = "Flipping a Scavenger-Hunt Chain",
            everydayAnalogy = "Imagine a treasure hunt where Clue 1 points only to Clue 2, and Clue 2 points only to Clue 3. To flip the trail backward without losing the rest of the clues, grab Clue 3 first before turning Clue 2's arrow back toward Clue 1.",
            goldenRulePlain = "Always save the link to the item Ahead before redirecting Here's arrow backward to Behind, then step all three hands forward together.",
            tieRulePlain = "Every link flips in exact front-to-back order until Here reaches the open end of the chain, making Behind the new starting head.",
            speedIntuitionPlain = "Reverses a chain of 6 clues in 6 smooth link flips using only three hand markers and zero extra copies.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Behind, Here, Ahead", "prev, curr, next Pointers", "Three references tracking the already-flipped part, current node, and saved tail.", "val next = curr.next"),
                BridgeTerm("Flip Arrow Backward", "In-Place Pointer Rewire", "Changing a node's next link directly without allocating a new list.", "curr.next = prev"),
                BridgeTerm("Three Hands Only", "Constant Extra Space O(1)", "Memory stays tiny no matter how long the chain grows.", "prev = curr; curr = next")
            )
        ),
        AlgorithmId.FLOYD_CYCLE to EverydayProfile(
            everydaySubtitle = "The Tortoise and Hare Track Test",
            everydayAnalogy = "How can you tell if a forest trail leads to an exit or loops in a circle without dropping breadcrumbs? Send two runners: one walks 1 marker per turn and the other runs 2 markers per turn. If there is a loop, the faster runner catches the slower runner from behind.",
            goldenRulePlain = "Because the 2-Step runner closes the gap by exactly 1 marker per turn inside a loop, it is guaranteed to land on the same marker as the 1-Step runner without jumping over it.",
            tieRulePlain = "If the 2-Step runner reaches the open end of the trail first, we know with certainty there is no loop.",
            speedIntuitionPlain = "Detects a loop or confirms an open exit in a single pass using just two moving markers and zero extra memory.",
            bridgeTerms = persistentListOf(
                BridgeTerm("1-Step & 2-Step Runners", "Slow & Fast Pointers", "Two references advancing at different speeds along a linked chain.", "slow = slow.next; fast = fast.next?.next"),
                BridgeTerm("Loop in the Trail", "Cycle Detection", "Discovering whether a chain loops back onto an earlier node.", "if (slow == fast) return true"),
                BridgeTerm("Zero Breadcrumbs", "O(1) Space Complexity", "No table of visited items is needed to prove a cycle exists.", "while (fast?.next != null)")
            )
        ),
        AlgorithmId.STACK_QUEUE_LIFO_FIFO to EverydayProfile(
            everydaySubtitle = "Stack of Plates vs. Checkout Line",
            everydayAnalogy = "A Stack works like cafeteria plates: the newest plate placed on top is always the first one picked up. A Queue works like a coffee-shop line: the first person to arrive at the front is always the first person served.",
            goldenRulePlain = "Stacks add and remove from the exact same Top end; Queues add at the Back and serve from the Front.",
            tieRulePlain = "Neither structure lets you skip the line—order is strictly decided by arrival time.",
            speedIntuitionPlain = "Adding or removing one item takes 1 instant step whether the stack or line has 5 items or 5 million.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Stack of Plates", "LIFO Stack", "Last-In, First-Out container where push and pop happen at the top.", "stack.push(v); stack.pop()"),
                BridgeTerm("Checkout Line", "FIFO Queue", "First-In, First-Out container where items enter at the back and leave from the front.", "queue.enqueue(v); queue.dequeue()"),
                BridgeTerm("One Instant Step", "Constant Time O(1)", "Each add or remove touches only the top, front, or back end.", "head = head.next")
            )
        ),
        AlgorithmId.BST_OPERATIONS to EverydayProfile(
            everydaySubtitle = "The Left-Smaller, Right-Bigger Signpost Tree",
            everydayAnalogy = "Picture a family of number signposts at forest forks. At every signpost, smaller numbers always take the left path and bigger numbers always take the right path—so you never need to check both sides.",
            goldenRulePlain = "Every number in the left branch of a signpost is smaller than it, and every number in the right branch is larger than it.",
            tieRulePlain = "When removing a signpost that has both a left and right branch, we promote the smallest number from its right branch so the Left-Smaller, Right-Bigger rule stays intact everywhere.",
            speedIntuitionPlain = "On a well-balanced tree of 1,000 numbers, finding or adding a value takes around 10 signpost turns instead of 1,000 checks.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Signpost Tree", "Binary Search Tree (BST)", "A branching hierarchy ordered so left descendants are smaller and right descendants are larger.", "if (v < node.value) goLeft()"),
                BridgeTerm("Smallest on the Right", "In-Order Successor", "The replacement value promoted during two-child deletion to preserve ordering.", "var succ = node.right; while (succ.left != null) succ = succ.left"),
                BridgeTerm("Reading Left to Right", "In-Order Traversal", "Visiting left branch, signpost, then right branch outputs every value in sorted order.", "inOrder(n.left); visit(n); inOrder(n.right)")
            )
        ),
        AlgorithmId.AVL_ROTATIONS to EverydayProfile(
            everydaySubtitle = "Keeping the Signpost Tree From Tipping Over",
            everydayAnalogy = "If you add numbers in order (10, 20, 30), a plain signpost tree leans into one long diagonal chain and loses its shortcut speed. Whenever one side grows 2 levels taller than the other, this tree pulls the middle signpost up like a pulley so both sides stay level.",
            goldenRulePlain = "At every signpost, the left side and right side may never differ in height by more than 1 level; if a side tilts by 2, a quick pulley turn restores balance.",
            tieRulePlain = "Straight leans fix in one single turn (Right or Left); zig-zag bends straighten the lower child first, then turn the top signpost.",
            speedIntuitionPlain = "Guarantees fast ~10-turn lookups on 1,000 items even when numbers arrive in worst-case sorted order.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Tilt / Height Difference", "Balance Factor (BF)", "Left branch height minus right branch height; must stay between -1 and +1.", "val bf = height(n.left) - height(n.right)"),
                BridgeTerm("Pulley Turn", "Tree Rotation (LL / RR / LR / RL)", "Rewiring three links to raise the middle node while keeping BST order intact.", "fun rotateLeft(n: Node): Node"),
                BridgeTerm("Never Tips Into a Chain", "Self-Balancing O(log n)", "Automatic height control prevents worst-case linear slowdown.", "if (bf < -1) return rotateLeft(n)")
            )
        ),
        AlgorithmId.GRAPH_BFS_DFS to EverydayProfile(
            everydaySubtitle = "Ripples in a Pond vs. Exploring One Corridor Deep",
            everydayAnalogy = "Ripple Search checks every square 1 step away, then every square 2 steps away—guaranteeing the fewest turns to reach the goal. Deep-Dive Search follows one hallway all the way to a dead end before backing up to try the next turn.",
            goldenRulePlain = "Ripple Search expands the oldest waiting square first for shortest-hop routes; Deep-Dive Search expands the newest square first to explore one path deeply.",
            tieRulePlain = "Neighbors are always checked clockwise: Up, then Right, then Down, then Left, so every run is completely predictable.",
            speedIntuitionPlain = "Visits each open square on the map at most once, never walking in circles.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Ripple Search", "Breadth-First Search (BFS)", "Queue-backed layer expansion that guarantees shortest path on unweighted grids.", "val u = queue.removeFirst()"),
                BridgeTerm("Deep-Dive Search", "Depth-First Search (DFS)", "Stack-backed exploration that plunges down corridors and backtracks at dead ends.", "val u = stack.removeLast()"),
                BridgeTerm("Waiting Edge", "Frontier Set", "Discovered open squares queued up to be explored next.", "frontier.add(neighbor)")
            )
        ),
        AlgorithmId.DIJKSTRA_ASTAR to EverydayProfile(
            everydaySubtitle = "Exploring Every Road vs. Using a Compass Toward the Goal",
            everydayAnalogy = "Uniform Search explores the cheapest roads outward in all directions—even away from your destination. Guided Compass Search adds a sense of direction, favoring squares with the lowest combined Walked So Far plus Remaining Blocks to Goal.",
            goldenRulePlain = "Always expand the waiting square with the lowest total score; when a cheaper route to a neighbor is found, update its recorded path.",
            tieRulePlain = "When two waiting squares tie on total score, Guided Search prefers the one closer to the goal, then higher row, then further left.",
            speedIntuitionPlain = "Guided Compass Search typically checks far fewer squares than Uniform Search while still guaranteeing the lowest-cost route around walls and slow muddy tiles.",
            bridgeTerms = persistentListOf(
                BridgeTerm("Walked So Far", "Path Cost g(n)", "Exact travel cost accumulated from Start S to the current square.", "val tentativeG = g[u] + weight(v)"),
                BridgeTerm("Remaining Blocks Estimate", "Manhattan Heuristic h(n)", "Grid block distance |row1 - row2| + |col1 - col2| steering A* toward Goal G.", "val h = abs(r - goalR) + abs(c - goalC)"),
                BridgeTerm("Cheapest Waiting Square", "Priority Queue Min-Heap", "Orders frontier squares by lowest f = g + h (or g alone for Dijkstra).", "val u = priorityQueue.poll()")
            )
        )
    )

    fun enrich(blueprint: AlgorithmConceptBlueprint): AlgorithmConceptBlueprint {
        val profile = profiles.getValue(blueprint.algorithmId)
        return blueprint.copy(
            everydaySubtitle = profile.everydaySubtitle,
            everydayAnalogy = profile.everydayAnalogy,
            goldenRulePlain = profile.goldenRulePlain,
            tieRulePlain = profile.tieRulePlain,
            speedIntuitionPlain = profile.speedIntuitionPlain,
            bridgeTerms = profile.bridgeTerms
        )
    }
}
