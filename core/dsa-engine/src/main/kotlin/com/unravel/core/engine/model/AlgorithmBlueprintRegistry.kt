package com.unravel.core.engine.model

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Single Source of Truth (SP-3) for pedagogical concept blueprints, selectable sub-variants (JC-44),
 * and dual-language code specifications (`PLAIN_LOGIC` + `KOTLIN`, JC-42) across all 14 algorithms.
 *
 * Stored statically once per algorithm/variant (0 bytes per [AlgorithmFrame], JC-50).
 */
object AlgorithmBlueprintRegistry {

    private val blueprints: Map<AlgorithmId, AlgorithmConceptBlueprint> = mapOf(
        // =========================================================================
        // CLUSTER 1: LINEAR FOUNDATIONS
        // =========================================================================
        AlgorithmId.TWO_POINTERS to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.TWO_POINTERS,
            tagline = "Converge inward on a sorted array to find a target pair sum in O(n).",
            mentalModelAnalogy = "Place one finger on the smallest value (left) and one on the largest (right). Moving left inward always raises the sum; moving right inward always lowers it.",
            coreInvariantRule = "Sorted order guarantees monotonic sum adjustments: sum < target -> left++, sum > target -> right--.",
            tieBreakerSummary = "Stops on the outermost valid pair (left, right) and terminates when left == right because one element cannot form a pair with itself.",
            worstCaseTrigger = "Target Missing forces both pointers to converge until left == right across all n elements.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "two_pointers_converge",
                    label = "Target Present",
                    shortDescription = "Converge left and right pointers to lock a valid pair sum.",
                    codeSpec = twoPointersCodeSpec()
                ),
                AlgorithmVariantSpec(
                    variantId = "two_pointers_missing",
                    label = "Target Missing",
                    shortDescription = "Exhaust all candidates until left meets right with no match.",
                    codeSpec = twoPointersCodeSpec()
                )
            )
        ),

        AlgorithmId.SLIDING_WINDOW to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.SLIDING_WINDOW,
            tagline = "Slide a k-wide frame in O(1) per step instead of re-summing.",
            mentalModelAnalogy = "Imagine a glass frame covering k bars. Sliding 1 slot right adds the entering bar and subtracts the departing bar without recounting the overlap.",
            coreInvariantRule = "windowSum always equals the exact sum of elements inside [left..right].",
            tieBreakerSummary = "Uses strict '>' (windowSum > maxSum) so equal sums preserve the earlier leftmost maximum window.",
            worstCaseTrigger = "Always linear O(n): every element enters the window once and leaves at most once.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "sliding_window_fixed",
                    label = "Fixed Window (k=3)",
                    shortDescription = "Maintain a fixed k-element sum while tracking the maximum window.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Start empty window: sum = 0, maxSum = -infinity",
                            "2. Expand right edge across each bar in the array",
                            "3. Add entering bar arr[right] to window sum",
                            "4. Once window reaches size k, test sum > maxSum",
                            "5. Update best window if sum strictly beats maxSum",
                            "6. Subtract leaving bar arr[left] and slide left + 1",
                            "7. Finish: return best window and maxSum"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "var windowSum = 0; var maxSum = Int.MIN_VALUE; var left = 0",
                            "for (right in arr.indices) {",
                            "    windowSum += arr[right]",
                            "    if (right >= k - 1) {",
                            "        if (windowSum > maxSum) maxSum = windowSum",
                            "        windowSum -= arr[left]; left++",
                            "    } } // return maxSum"
                        )
                    )
                )
            )
        ),

        AlgorithmId.BINARY_SEARCH to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.BINARY_SEARCH,
            tagline = "Halve a sorted search space every comparison in O(log n).",
            mentalModelAnalogy = "Open a sorted dictionary to the middle page. If your word is later, discard the entire left half—including the middle page itself.",
            coreInvariantRule = "If target exists, it is guaranteed to reside inside active range [low..high].",
            tieBreakerSummary = "Even-length subarrays use integer floor midpoint low + (high - low) / 2, deterministically selecting the lower middle index.",
            worstCaseTrigger = "Target Missing shrinks [low..high] all the way until low > high in ceil(log2(n)) probes.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "binary_search_present",
                    label = "Target Present",
                    shortDescription = "Halve the sorted array until arr[mid] locks onto target.",
                    codeSpec = binarySearchCodeSpec()
                ),
                AlgorithmVariantSpec(
                    variantId = "binary_search_missing",
                    label = "Target Missing",
                    shortDescription = "Eliminate both halves cumulatively until low > high.",
                    codeSpec = binarySearchCodeSpec()
                )
            )
        ),

        // =========================================================================
        // CLUSTER 2: SORTING & RECURSION
        // =========================================================================
        AlgorithmId.BUBBLE_SORT to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.BUBBLE_SORT,
            tagline = "Compare adjacent pairs so the largest unsorted value bubbles right.",
            mentalModelAnalogy = "Sweep left to right comparing neighbors. Whenever the left bar is taller, swap them so the heaviest bar floats to the end of the unsorted region.",
            coreInvariantRule = "After pass i, the rightmost i + 1 elements are permanently locked in sorted order.",
            tieBreakerSummary = "Strict '>' comparison never swaps equal neighbors, making Bubble Sort a STABLE sort. Zero-swap passes trigger O(n) early exit.",
            worstCaseTrigger = "Reversed input forces swaps on every adjacent pair -> O(n^2) comparisons and swaps.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "bubble_sort_standard",
                    label = "Adjacent Bubble",
                    shortDescription = "Pairwise adjacent swaps with stability and early-exit detection.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Repeat passes i from 0 to n - 2 (unsorted prefix shrinks)",
                            "2. Reset swapped = false for this pass",
                            "3. Compare neighbors arr[j] and arr[j + 1]",
                            "4. If arr[j] > arr[j + 1], swap them and mark swapped = true",
                            "5. Lock rightmost element of pass in sorted tail",
                            "6. If 0 swaps occurred in pass, exit early (already sorted)",
                            "7. All elements locked in ascending order"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "for (i in 0 until n - 1) {",
                            "    var swapped = false",
                            "    for (j in 0 until n - 1 - i) {",
                            "        if (arr[j] > arr[j + 1]) { arr.swap(j, j + 1); swapped = true }",
                            "    } // index (n - 1 - i) is now locked",
                            "    if (!swapped) break",
                            "} // array sorted ascending"
                        )
                    )
                )
            )
        ),

        AlgorithmId.INSERTION_SORT to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.INSERTION_SORT,
            tagline = "Build a sorted prefix one card at a time by shifting taller bars right.",
            mentalModelAnalogy = "Like sorting playing cards in your hand: pick up the next unsorted card (key) and slide taller sorted cards right until its exact slot opens.",
            coreInvariantRule = "Subarray [0..i-1] is always sorted relative to itself before inserting arr[i].",
            tieBreakerSummary = "Strict arr[j] > key stops shifting on equal values, placing the new key to the right of existing equals (Stable Sort).",
            worstCaseTrigger = "Reversed input shifts every earlier card on every insertion -> O(n^2). Nearly sorted runs in near-O(n).",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "insertion_sort_standard",
                    label = "Card-Hand Shift",
                    shortDescription = "Lift key = arr[i] and shift taller prefix elements right.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Treat index 0 as a trivially sorted 1-element prefix",
                            "2. Lift key = arr[i] and start scanning left from j = i - 1",
                            "3. Compare arr[j] against key (strict '>' preserves stability)",
                            "4. Shift arr[j] one slot right into arr[j + 1] and step j - 1",
                            "5. Drop key into opened gap at index j + 1",
                            "6. Prefix [0..i] is now sorted; repeat until end of array"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "for (i in 1 until n) {",
                            "    val key = arr[i]; var j = i - 1",
                            "    while (j >= 0 && arr[j] > key) {",
                            "        arr[j + 1] = arr[j]; j--",
                            "    }; arr[j + 1] = key",
                            "} // entire array sorted ascending"
                        )
                    )
                )
            )
        ),

        AlgorithmId.MERGE_SORT to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.MERGE_SORT,
            tagline = "Recursively halve to 1-element lists, then zip sorted halves in O(n log n).",
            mentalModelAnalogy = "Split a messy deck in half repeatedly until each pile has 1 card, then zip two sorted piles together by always taking the smaller front card.",
            coreInvariantRule = "Every merge call combines two already-sorted subranges [low..mid] and [mid+1..high] into one sorted range.",
            tieBreakerSummary = "Odd splits use floor mid = low + (high - low) / 2 (extra bar on left). Equal front bars pick LEFT first (<=) for stability.",
            worstCaseTrigger = "Guaranteed O(n log n) time on all inputs, at the cost of O(n) auxiliary staging space.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "merge_sort_standard",
                    label = "Divide & Merge",
                    shortDescription = "Halve subranges recursively and merge via auxiliary staging row.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Enter mergeSort(low, high); if low >= high, base case is sorted",
                            "2. Split range at floor midpoint mid = low + (high - low) / 2",
                            "3. Recursively sort left half [low..mid] and right half [mid+1..high]",
                            "4. Compare front of left half and front of right half (<= for stability)",
                            "5. Stage smaller value into auxiliary buffer and advance its pointer",
                            "6. Copy remaining tail elements into auxiliary buffer",
                            "7. Write merged auxiliary values back into arr[low..high]"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "fun mergeSort(low: Int, high: Int) { if (low >= high) return",
                            "    val mid = low + (high - low) / 2",
                            "    mergeSort(low, mid); mergeSort(mid + 1, high)",
                            "    while (p <= mid && q <= high) {",
                            "        aux += if (arr[p] <= arr[q]) arr[p++] else arr[q++]",
                            "    }; aux.addAll(remainingLeft + remainingRight)",
                            "    for (k in aux.indices) arr[low + k] = aux[k] }"
                        )
                    )
                )
            )
        ),

        AlgorithmId.QUICK_SORT to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.QUICK_SORT,
            tagline = "Partition around a pivot so smaller bars land left and pivot locks forever.",
            mentalModelAnalogy = "Choose the rightmost bar as pivot. Sweep left to right, moving every bar smaller than pivot to the left zone, then snap pivot into its permanent final slot.",
            coreInvariantRule = "After partition, every element left of pivotIndex is < pivot and every element right is >= pivot.",
            tieBreakerSummary = "Lomuto partition picks arr[high] as pivot and tests strict '< pivot' so equal elements stay on the right side before pivot locks.",
            worstCaseTrigger = "Already sorted or reversed arrays make rightmost pivot extreme -> 0 vs (n-1) splits -> O(n^2).",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "quick_sort_lomuto",
                    label = "Lomuto Partition",
                    shortDescription = "Rightmost pivot partition with active subrange isolation.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Enter quickSort(low, high); base case if low >= high",
                            "2. Select rightmost element arr[high] as pivot; set boundary i = low - 1",
                            "3. Scan j from low to high - 1: compare arr[j] < pivot",
                            "4. If arr[j] < pivot, advance boundary i + 1 and swap arr[i] with arr[j]",
                            "5. Place pivot at final slot i + 1 by swapping arr[i + 1] with arr[high]",
                            "6. Lock pivot index permanently; recurse on left and right subranges",
                            "7. All partitions complete: array sorted ascending"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "fun quickSort(low: Int, high: Int) { if (low >= high) return",
                            "    val pivot = arr[high]; var i = low - 1",
                            "    for (j in low until high) {",
                            "        if (arr[j] < pivot) { i++; arr.swap(i, j) }",
                            "    }; arr.swap(i + 1, high); val p = i + 1",
                            "    quickSort(low, p - 1); quickSort(p + 1, high)",
                            "} // all pivots locked"
                        )
                    )
                )
            )
        ),

        // =========================================================================
        // CLUSTER 3: POINTER MECHANICS
        // =========================================================================
        AlgorithmId.LINKED_LIST_REVERSAL to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.LINKED_LIST_REVERSAL,
            tagline = "Reverse every next pointer in-place using 3 moving pointers in O(1) space.",
            mentalModelAnalogy = "To flip arrows without dropping the rest of the chain, use three hands: prev (already reversed), curr (flipping now), and next (holding the rest of the list).",
            coreInvariantRule = "All nodes reachable from prev are reversed; all nodes reachable from curr remain unreversed.",
            tieBreakerSummary = "Always save next = curr.next BEFORE overwriting curr.next = prev so the remaining chain is never orphaned.",
            worstCaseTrigger = "Always O(n) time and O(1) extra space regardless of node values.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "linked_list_iterative",
                    label = "3-Pointer Iterative",
                    shortDescription = "Save next, sever and flip curr.next to prev, then advance.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Initialize prev = null and curr = head",
                            "2. While curr is not null, save next = curr.next before rewiring",
                            "3. Sever old forward link and point curr.next = prev",
                            "4. Advance prev = curr and curr = next",
                            "5. Reversal complete: prev is the new head of the chain"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "var prev: Node? = null; var curr = head",
                            "while (curr != null) { val next = curr.next",
                            "    curr.next = prev // reverse pointer in-place",
                            "    prev = curr; curr = next",
                            "} // return prev as newHead"
                        )
                    )
                )
            )
        ),

        AlgorithmId.FLOYD_CYCLE to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.FLOYD_CYCLE,
            tagline = "Detect loops and pinpoint cycle entry with +1 Slow and +2 Fast pointers.",
            mentalModelAnalogy = "Two runners on a track: Slow moves 1 node/turn, Fast moves 2 nodes/turn. In a loop, Fast closes the gap by exactly 1 node per turn and must collide with Slow.",
            coreInvariantRule = "Inside a cycle, distance(fast, slow) decreases by 1 each step, guaranteeing collision without skipping over Slow.",
            tieBreakerSummary = "Phase 1 detects collision at 1x vs 2x speed. Phase 2 resets one pointer to head and moves both at 1x speed to meet at the exact cycle entry.",
            worstCaseTrigger = "Linear O(n) time and O(1) memory; terminates immediately if fast reaches null.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "floyd_cycle_detect",
                    label = "Tortoise & Hare",
                    shortDescription = "Phase 1 collision detection + Phase 2 cycle-entry discovery.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Place both slow and fast pointers at head",
                            "2. Advance slow by 1 step and fast by 2 steps each turn",
                            "3. If slow == fast, cycle confirmed! Enter Phase 2",
                            "4. If fast reaches null, no cycle exists (terminate)",
                            "5. Reset slow = head; keep fast at collision node",
                            "6. Advance both by 1 step until they meet at cycle entry"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "var slow = head; var fast = head",
                            "while (fast?.next != null) { slow = slow?.next; fast = fast.next?.next",
                            "    if (slow == fast) break // Phase 1 collision",
                            "    if (fast == null) return null // acyclic tail",
                            "}; slow = head // Phase 2: reset slow to head",
                            "while (slow != fast) { slow = slow?.next; fast = fast?.next }; return slow"
                        )
                    )
                )
            )
        ),

        AlgorithmId.STACK_QUEUE_LIFO_FIFO to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.STACK_QUEUE_LIFO_FIFO,
            tagline = "Compare Last-In-First-Out Stack pops against First-In-First-Out Queue dequeues.",
            mentalModelAnalogy = "A Stack is a vertical pile of plates (push and pop at top). A Queue is a checkout line (enqueue at tail, dequeue from head).",
            coreInvariantRule = "Stack mutates only at top (LIFO); Queue appends at tail and removes from head (FIFO).",
            tieBreakerSummary = "Identical push/enqueue order yields opposite removal order: Stack removes newest first; Queue removes oldest first.",
            worstCaseTrigger = "Every push, pop, enqueue, and dequeue executes in O(1) pointer time.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "stack_lifo",
                    label = "Stack (LIFO)",
                    shortDescription = "Push and pop strictly from the top pointer.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Initialize stack with top pointing to the most recent node",
                            "2. PUSH: create new node and link it above current top",
                            "3. Update top = newNode (O(1) LIFO insertion)",
                            "4. POP: inspect current top node for removal",
                            "5. Detach top and move top = top.next (newest removed first)",
                            "6. Stack sequence complete"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "var top: Node? = initialTop",
                            "fun push(v: Int) { val n = Node(v, next = top)",
                            "    top = n }",
                            "fun pop(): Int? { val target = top ?: return null",
                            "    top = target.next; return target.value }",
                            "// LIFO sequence complete"
                        )
                    )
                ),
                AlgorithmVariantSpec(
                    variantId = "queue_fifo",
                    label = "Queue (FIFO)",
                    shortDescription = "Enqueue at tail and dequeue strictly from head.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Initialize queue with head (front) and tail (back) pointers",
                            "2. ENQUEUE: create new node and attach it after tail",
                            "3. Update tail = newNode (O(1) FIFO arrival)",
                            "4. DEQUEUE: inspect oldest node at head for removal",
                            "5. Detach head and move head = head.next (oldest removed first)",
                            "6. Queue sequence complete"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "var head: Node? = initialHead; var tail: Node? = initialTail",
                            "fun enqueue(v: Int) { val n = Node(v); tail?.next = n",
                            "    tail = n; if (head == null) head = n }",
                            "fun dequeue(): Int? { val target = head ?: return null",
                            "    head = target.next; return target.value }",
                            "// FIFO sequence complete"
                        )
                    )
                )
            )
        ),

        // =========================================================================
        // CLUSTER 4: NON-LINEAR & SPATIAL
        // =========================================================================
        AlgorithmId.BST_OPERATIONS to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.BST_OPERATIONS,
            tagline = "Navigate ordered tree signposts: every left child is smaller, every right is larger.",
            mentalModelAnalogy = "Every node acts as a directional signpost splitting the tree: values strictly smaller go LEFT, values strictly larger go RIGHT.",
            coreInvariantRule = "Global BST Invariant: all keys in Left subtree < Node.value < all keys in Right subtree.",
            tieBreakerSummary = "For 2-child deletion, both Predecessor (max of left) and Successor (min of right) are valid; standard convention chooses In-Order Successor. Duplicate keys are ignored.",
            worstCaseTrigger = "Inserting pre-sorted values collapses the BST into a single-branch O(n) chain.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "bst_insert",
                    label = "Insert",
                    shortDescription = "Descend left/right by value until an open leaf slot is found.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Start insertion at the root node",
                            "2. Compare target value against current node",
                            "3. If value < node.value, branch LEFT",
                            "4. If value > node.value, branch RIGHT",
                            "5. If value == node.value, skip duplicate (strict BST set)",
                            "6. Attach new node at the empty child slot"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "fun insert(root: Node?, v: Int): Node {",
                            "    if (root == null) return Node(v)",
                            "    if (v < root.value) root.left = insert(root.left, v)",
                            "    else if (v > root.value) root.right = insert(root.right, v)",
                            "    // else duplicate key ignored",
                            "    return root }"
                        )
                    )
                ),
                AlgorithmVariantSpec(
                    variantId = "bst_search",
                    label = "Search",
                    shortDescription = "Eliminate half the tree at every branch until found or null.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Start search at the root node",
                            "2. Compare target against current node value",
                            "3. If target == node.value, target FOUND!",
                            "4. If target < node.value, eliminate right subtree and go LEFT",
                            "5. If target > node.value, eliminate left subtree and go RIGHT",
                            "6. Reached null branch: target is NOT in the tree"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "var curr = root",
                            "while (curr != null) {",
                            "    if (target == curr.value) return curr",
                            "    curr = if (target < curr.value) curr.left",
                            "           else curr.right",
                            "}; return null // target missing"
                        )
                    )
                ),
                AlgorithmVariantSpec(
                    variantId = "bst_delete",
                    label = "Delete (2-Child)",
                    shortDescription = "Resolve 0-child, 1-child, and 2-child Successor replacement.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Locate target node by descending left/right from root",
                            "2. Found target node: inspect its left and right children",
                            "3. Leaf / 1-child case: remove or splice single child directly",
                            "4. 2-child case: compare Predecessor (max left) vs Successor (min right)",
                            "5. Select In-Order Successor (min of right subtree) to preserve BST rule",
                            "6. Copy Successor value into target slot and remove Successor leaf"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "fun delete(node: Node?, key: Int): Node? { if (node == null) return null",
                            "    when { key < node.value -> node.left = delete(node.left, key)",
                            "           key > node.value -> node.right = delete(node.right, key)",
                            "           node.left == null || node.right == null -> return node.left ?: node.right",
                            "           else -> { val succ = minNode(node.right!!); node.value = succ.value",
                            "                     node.right = delete(node.right, succ.value) } }; return node }"
                        )
                    )
                ),
                AlgorithmVariantSpec(
                    variantId = "bst_inorder",
                    label = "In-Order Traverse",
                    shortDescription = "Visit Left -> Node -> Right to emit values in sorted order.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Enter inOrder(node); return immediately if node is null",
                            "2. Recurse down LEFT subtree first (all smaller values)",
                            "3. Visit and record current node.value into sorted output",
                            "4. Recurse down RIGHT subtree next (all larger values)",
                            "5. Traversal complete: output is guaranteed strictly ascending"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "fun inOrder(node: Node?, out: MutableList<Int>) { if (node == null) return",
                            "    inOrder(node.left, out)",
                            "    out.add(node.value)",
                            "    inOrder(node.right, out)",
                            "} // out is sorted ascending"
                        )
                    )
                )
            )
        ),

        AlgorithmId.AVL_ROTATIONS to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.AVL_ROTATIONS,
            tagline = "Self-balance heights with single (LL/RR) and double (LR/RL) rotations.",
            mentalModelAnalogy = "Every node tracks Balance Factor = height(Left) - height(Right). The instant |BF| hits 2, the 3-node spine rotates so the middle value rises to become the new parent.",
            coreInvariantRule = "AVL Height Invariant: |height(Left) - height(Right)| <= 1 for every node, guaranteeing O(log n) height.",
            tieBreakerSummary = "Straight-line spines (LL / RR) resolve in 1 rotation; inward zig-zag bends (LR / RL) require straightening the child first, then rotating the parent.",
            worstCaseTrigger = "Even strictly sorted input stays O(log n) because rotations prevent degenerate chains.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "avl_full",
                    label = "Full Sequence",
                    shortDescription = "Insert sequence triggering automatic AVL height rebalancing.",
                    codeSpec = avlCodeSpec()
                ),
                AlgorithmVariantSpec(
                    variantId = "avl_ll_right",
                    label = "LL (Right Rotate)",
                    shortDescription = "Left-Left straight spine (BF = +2, child BF >= 0) -> Single Right.",
                    codeSpec = avlCodeSpec()
                ),
                AlgorithmVariantSpec(
                    variantId = "avl_rr_left",
                    label = "RR (Left Rotate)",
                    shortDescription = "Right-Right straight spine (BF = -2, child BF <= 0) -> Single Left.",
                    codeSpec = avlCodeSpec()
                ),
                AlgorithmVariantSpec(
                    variantId = "avl_lr_double",
                    label = "LR (Double Rotate)",
                    shortDescription = "Left-Right zig-zag (BF = +2, child BF < 0) -> Left then Right.",
                    codeSpec = avlCodeSpec()
                ),
                AlgorithmVariantSpec(
                    variantId = "avl_rl_double",
                    label = "RL (Double Rotate)",
                    shortDescription = "Right-Left zig-zag (BF = -2, child BF > 0) -> Right then Left.",
                    codeSpec = avlCodeSpec()
                )
            )
        ),

        AlgorithmId.GRAPH_BFS_DFS to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.GRAPH_BFS_DFS,
            tagline = "Compare Breadth-First wavefront shortest paths against Depth-First backtracking.",
            mentalModelAnalogy = "BFS ripples outward layer-by-layer like a stone in water (Queue). DFS plunges down one corridor until a dead end, then backtracks (Stack).",
            coreInvariantRule = "BFS visits vertices in non-decreasing hop distance from Start; DFS expands the deepest unvisited frontier first.",
            tieBreakerSummary = "Clockwise cardinal tie-breaker (Up -> Right -> Down -> Left): BFS dequeues Up first (FIFO); DFS pops Left first (LIFO).",
            worstCaseTrigger = "Both visit every reachable vertex and edge at most once: O(V + E).",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "bfs_wavefront",
                    label = "BFS (Wavefront)",
                    shortDescription = "Queue-driven layer expansion guaranteeing fewest-hop shortest path.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Enqueue Start vertex S with distance 0 and mark visited",
                            "2. Dequeue oldest frontier cell u from the front of the Queue",
                            "3. If u == Goal G, reconstruct optimal shortest path and stop",
                            "4. Inspect cardinal neighbors clockwise: Up -> Right -> Down -> Left",
                            "5. Enqueue unvisited open neighbor v with distance d[u] + 1",
                            "6. Frontier exhausted: trace final path or report unreachable"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "val queue = ArrayDeque<Node>().apply { add(start) }; visited.add(start)",
                            "while (queue.isNotEmpty()) { val u = queue.removeFirst()",
                            "    if (u == goal) return reconstructPath(parent, goal)",
                            "    for (v in clockwiseNeighbors(u)) {",
                            "        if (v !in visited) { visited.add(v); parent[v] = u; queue.addLast(v) }",
                            "    } }; return emptyList()"
                        )
                    )
                ),
                AlgorithmVariantSpec(
                    variantId = "dfs_backtrack",
                    label = "DFS (Backtrack)",
                    shortDescription = "Stack-driven deep corridor exploration with backtracking.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Push Start vertex S onto the Stack and mark visited",
                            "2. Pop most recent frontier cell u from the top of the Stack",
                            "3. If u == Goal G, reconstruct discovered corridor path and stop",
                            "4. Inspect cardinal neighbors clockwise: Up -> Right -> Down -> Left",
                            "5. Push unvisited open neighbor v onto Stack (LIFO deepens first)",
                            "6. Dead end reached or Stack empty: backtrack / finalize result"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "val stack = ArrayDeque<Node>().apply { addLast(start) }; visited.add(start)",
                            "while (stack.isNotEmpty()) { val u = stack.removeLast()",
                            "    if (u == goal) return reconstructPath(parent, goal)",
                            "    for (v in clockwiseNeighbors(u)) {",
                            "        if (v !in visited) { visited.add(v); parent[v] = u; stack.addLast(v) }",
                            "    } }; return emptyList()"
                        )
                    )
                )
            )
        ),

        AlgorithmId.DIJKSTRA_ASTAR to AlgorithmConceptBlueprint(
            algorithmId = AlgorithmId.DIJKSTRA_ASTAR,
            tagline = "Find minimum-cost paths using exact travel cost g (Dijkstra) plus heuristic h (A*).",
            mentalModelAnalogy = "Dijkstra expands strictly by lowest known cost g from Start. A* adds a Manhattan compass estimate h to Goal (f = g + h) to steer toward the target.",
            coreInvariantRule = "With non-negative edge weights and admissible Manhattan heuristic h, the first time Goal G is popped its cost is globally optimal.",
            tieBreakerSummary = "Priority Queue breaks equal f-score ties deterministically by lowest h-score (closer to Goal), then gridRow ascending, then gridCol ascending.",
            worstCaseTrigger = "U-shaped wall traps force A* to detour around the pocket; weighted swamps make longer detour paths cheaper than direct crossings.",
            variants = persistentListOf(
                AlgorithmVariantSpec(
                    variantId = "astar_manhattan",
                    label = "A* (Guided: f=g+h)",
                    shortDescription = "Prioritize f = g + Manhattan(h) to beam toward Goal.",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Set g[S] = 0, h[S] = Manhattan(S, G), push S into Priority Queue",
                            "2. Pop frontier cell u with minimum f = g + h (tie-break: h, row, col)",
                            "3. If u == Goal G, optimal path locked — reconstruct path",
                            "4. Inspect open neighbor v: tentativeG = g[u] + cellWeight(v)",
                            "5. If tentativeG < g[v], relax edge: update g[v], f[v] = g[v] + h[v]",
                            "6. Finalize shortest weighted path from S to G"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "gScore[start] = 0; pq.add(Node(start, g = 0, h = manhattan(start, goal)))",
                            "while (pq.isNotEmpty()) { val u = pq.poll() // min f -> h -> row -> col",
                            "    if (u.id == goal) return reconstructPath(parent, goal)",
                            "    for (v in neighbors(u)) { val tentativeG = gScore[u]!! + v.weight",
                            "        if (tentativeG < gScore.getOrDefault(v, INF)) { gScore[v] = tentativeG; pq.add(v) }",
                            "    } }; return emptyList()"
                        )
                    )
                ),
                AlgorithmVariantSpec(
                    variantId = "dijkstra_uniform",
                    label = "Dijkstra (Uniform: g)",
                    shortDescription = "Expand strictly by known travel cost g (h = 0 everywhere).",
                    codeSpec = AlgorithmCodeSpec(
                        plainLogicLines = persistentListOf(
                            "1. Set g[S] = 0 (h = 0 everywhere) and push S into Priority Queue",
                            "2. Pop frontier cell u with minimum travel cost g (tie-break: row, col)",
                            "3. If u == Goal G, shortest weighted path locked — reconstruct path",
                            "4. Inspect open neighbor v: tentativeG = g[u] + cellWeight(v)",
                            "5. If tentativeG < g[v], relax edge: update g[v] and enqueue v",
                            "6. Finalize optimal weighted path from S to G"
                        ),
                        kotlinCodeLines = persistentListOf(
                            "gScore[start] = 0; pq.add(Node(start, g = 0, h = 0))",
                            "while (pq.isNotEmpty()) { val u = pq.poll() // min g -> row -> col",
                            "    if (u.id == goal) return reconstructPath(parent, goal)",
                            "    for (v in neighbors(u)) { val tentativeG = gScore[u]!! + v.weight",
                            "        if (tentativeG < gScore.getOrDefault(v, INF)) { gScore[v] = tentativeG; pq.add(v) }",
                            "    } }; return emptyList()"
                        )
                    )
                )
            )
        )
    )

    private val enrichedBlueprints: Map<AlgorithmId, AlgorithmConceptBlueprint> by lazy {
        blueprints.mapValues { (_, bp) -> EverydayBlueprintCatalog.enrich(bp) }
    }

    fun getBlueprint(algorithmId: AlgorithmId): AlgorithmConceptBlueprint =
        enrichedBlueprints.getValue(algorithmId)

    fun allBlueprints(): ImmutableList<AlgorithmConceptBlueprint> =
        AlgorithmId.entries.map { enrichedBlueprints.getValue(it) }.let { list ->
            kotlinx.collections.immutable.persistentListOf(*list.toTypedArray())
        }

    fun getCodeSpec(algorithmId: AlgorithmId, variantId: String? = null): AlgorithmCodeSpec =
        getBlueprint(algorithmId).variantOrDefault(variantId).codeSpec

    private fun twoPointersCodeSpec(): AlgorithmCodeSpec = AlgorithmCodeSpec(
        plainLogicLines = persistentListOf(
            "1. Sort array ascending and place left = 0, right = n - 1",
            "2. While left < right, compute sum = arr[left] + arr[right]",
            "3. If sum == target, pair FOUND! Lock both indices",
            "4. If sum < target, sum is too small -> advance left + 1",
            "5. If sum > target, sum is too large -> retreat right - 1",
            "6. Loop ended (left == right): no valid pair sums to target"
        ),
        kotlinCodeLines = persistentListOf(
            "arr.sort(); var left = 0; var right = arr.lastIndex",
            "while (left < right) { val sum = arr[left] + arr[right]",
            "    if (sum == target) return left to right",
            "    else if (sum < target) left++",
            "    else right--",
            "}; return null // target pair missing"
        )
    )

    private fun binarySearchCodeSpec(): AlgorithmCodeSpec = AlgorithmCodeSpec(
        plainLogicLines = persistentListOf(
            "1. Sort array and initialize active search range [low = 0 .. high = n - 1]",
            "2. While low <= high, pick floor midpoint mid = low + (high - low) / 2",
            "3. If arr[mid] == target, TARGET FOUND at index mid!",
            "4. If arr[mid] < target, discard left half [low..mid] -> set low = mid + 1",
            "5. If arr[mid] > target, discard right half [mid..high] -> set high = mid - 1",
            "6. Search range empty (low > high): target is NOT in the array"
        ),
        kotlinCodeLines = persistentListOf(
            "var low = 0; var high = arr.lastIndex",
            "while (low <= high) { val mid = low + (high - low) / 2",
            "    if (arr[mid] == target) return mid",
            "    else if (arr[mid] < target) low = mid + 1",
            "    else high = mid - 1",
            "}; return -1 // target missing"
        )
    )

    private fun avlCodeSpec(): AlgorithmCodeSpec = AlgorithmCodeSpec(
        plainLogicLines = persistentListOf(
            "1. Insert value using BST rule and unwind recursion back toward root",
            "2. Recompute height = 1 + max(hL, hR) and BF = hL - hR",
            "3. Check balance invariant: is |BF| > 1?",
            "4. LL case (BF > 1, left BF >= 0): perform Single Right Rotation",
            "5. RR case (BF < -1, right BF <= 0): perform Single Left Rotation",
            "6. LR / RL zig-zag case: straighten child first, then rotate parent",
            "7. Tree heights rebalanced: |BF| <= 1 holds at every node"
        ),
        kotlinCodeLines = persistentListOf(
            "fun insert(n: Node?, v: Int): Node { if (n == null) return Node(v) // BST recurse",
            "    n.height = 1 + maxOf(h(n.left), h(n.right)); val bf = h(n.left) - h(n.right)",
            "    if (bf in -1..1) return n",
            "    if (bf > 1 && bf(n.left) >= 0) return rotateRight(n) // LL",
            "    if (bf < -1 && bf(n.right) <= 0) return rotateLeft(n) // RR",
            "    return if (bf > 1) { n.left = rotateLeft(n.left); rotateRight(n) } else { n.right = rotateRight(n.right); rotateLeft(n) }",
            "} // AVL invariant restored"
        )
    )
}
