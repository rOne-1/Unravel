# ==============================================================================
# Unravel (com.unravel.app) — Dual-Posture Live Emulator QA Suite (WP-87 / JC-56)
# Target Release: v0.8.0-beta.2 | Folded Portrait (<600dp) + Unfolded (>=600dp)
# ==============================================================================

param(
    [string]$ApkPath = "release-artifacts/unravel-v0.8.0-beta.2.apk",
    [string]$OutDir = "local-notes/audit/screenshots/wp87"
)

$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

function Capture-Shot([string]$FileName) {
    Start-Sleep -Milliseconds 1400
    adb shell screencap -p /sdcard/wp87.png | Out-Null
    adb pull /sdcard/wp87.png "$OutDir/$FileName" | Out-Null
    Write-Host "  [SHOT] $OutDir/$FileName"
}

function Tap-Text([string]$Pattern) {
    adb shell uiautomator dump /sdcard/ui.xml | Out-Null
    adb pull /sdcard/ui.xml "$OutDir/tmp_ui.xml" | Out-Null
    [xml]$x = Get-Content "$OutDir/tmp_ui.xml"
    $node = $x.SelectNodes("//node") | Where-Object { $_.text -match $Pattern -or $_.'content-desc' -match $Pattern } | Select-Object -First 1
    if ($node -and $node.bounds -match "\[(\d+),(\d+)\]\[(\d+),(\d+)\]") {
        $cx = [int](([int]$Matches[1] + [int]$Matches[3]) / 2)
        $cy = [int](([int]$Matches[2] + [int]$Matches[4]) / 2)
        adb shell input tap $cx $cy
        Write-Host "  [TAP] '$($node.text)$($node.'content-desc')' at ($cx,$cy)"
        return $true
    }
    Write-Host "  [WARN] Pattern not found: $Pattern"
    return $false
}

Write-Host "[*] Waiting for ADB device boot..."
adb wait-for-device
$elapsed = 0
while ($elapsed -lt 120) {
    $b = (adb shell getprop sys.boot_completed 2>$null).Trim()
    if ($b -eq "1") { Write-Host "  [OK] Boot completed in ${elapsed}s"; break }
    Start-Sleep -Seconds 2
    $elapsed += 2
}

Write-Host "[*] Clean installing $ApkPath..."
adb uninstall com.unravel.app 2>$null | Out-Null
adb install -r $ApkPath
adb logcat -c
adb shell input keyevent 82

# ==============================================================================
# PART A: FOLDED COMPACT PORTRAIT (< 600dp — 6-Zone Vertical Column)
# ==============================================================================
Write-Host "`n[*] Switching to Folded Compact Portrait (state 0 / 1080x2424)..."
adb shell cmd device_state state 0 2>$null | Out-Null
Start-Sleep -Seconds 2
$foldedSize = (adb shell wm size).Trim()
Write-Host "  Folded $foldedSize"

# 1. QuickSort Portrait — Collapsed LiveCodeTraceSheet (dismiss Concept Blueprint first)
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es algorithmId QUICK_SORT | Out-Null
Start-Sleep -Seconds 2
Tap-Text "Start Guided" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "01_portrait_quicksort_collapsed.png"

# 2. QuickSort Portrait — Expanded LiveCodeTraceSheet
Tap-Text "▲|L2:" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "02_portrait_quicksort_expanded.png"

# 3. BST Operations Portrait — Expanded LiveCodeTraceSheet (stepped forward so nodes render)
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es algorithmId BST_OPERATIONS | Out-Null
Start-Sleep -Seconds 2
Tap-Text "Start Guided" | Out-Null
Start-Sleep -Milliseconds 600
# Tap play briefly then pause so tree nodes populate
adb shell input tap 590 2270
Start-Sleep -Seconds 2
adb shell input tap 590 2270
Start-Sleep -Milliseconds 500
Tap-Text "▲|L[1-9]:" | Out-Null
Start-Sleep -Milliseconds 800
Capture-Shot "03_portrait_bst_expanded.png"

# 4 & 5. Dijkstra / A* Portrait — BUILD & PREDICT modes
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es algorithmId DIJKSTRA_ASTAR | Out-Null
Start-Sleep -Seconds 2
Tap-Text "Start Guided" | Out-Null
Start-Sleep -Milliseconds 800
Tap-Text "^BUILD$" | Out-Null
Capture-Shot "04_portrait_dijkstra_build.png"

Tap-Text "^PREDICT$" | Out-Null
Start-Sleep -Seconds 2
Capture-Shot "05_portrait_dijkstra_predict.png"

# ==============================================================================
# PART B: UNFOLDED TABLET POSTURE (>= 600dp — 2-Pane 58%/42% Split)
# ==============================================================================
Write-Host "`n[*] Switching to Unfolded Posture (state 2 / 2076x2152)..."
adb shell cmd device_state state 2 2>$null | Out-Null
Start-Sleep -Seconds 2
$unfoldedSize = (adb shell wm size).Trim()
Write-Host "  Unfolded $unfoldedSize"

# 6. Bubble Sort PREDICT (verify 91 > 37 · SWAP canvas spoiler pill is GONE!)
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es algorithmId BUBBLE_SORT | Out-Null
Start-Sleep -Seconds 2
Tap-Text "Start Guided" | Out-Null
Start-Sleep -Milliseconds 800
Tap-Text "^PREDICT$" | Out-Null
Start-Sleep -Seconds 2
Capture-Shot "06_unfolded_bubble_sort_predict.png"

# 7. AVL Rotations (verify BF=-2 · ROT L clears BF:-2 with 0px overlap)
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es algorithmId AVL_ROTATIONS | Out-Null
Start-Sleep -Seconds 2
Tap-Text "Start Guided" | Out-Null
Start-Sleep -Milliseconds 800
# Step forward to the rotation frame
adb shell input tap 1700 1200
Start-Sleep -Seconds 3
adb shell input tap 1700 1200
Capture-Shot "07_unfolded_avl_rotations.png"

# 8. Race Mode (verify high,pivot right-edge clamping)
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es route race_mode | Out-Null
Start-Sleep -Seconds 2
Capture-Shot "08_unfolded_race_mode.png"

# 9. Binary Search PREDICT completion -> Skill Map "1/14 NODES MASTERED"
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es algorithmId BINARY_SEARCH | Out-Null
Start-Sleep -Seconds 2
Tap-Text "Start Guided" | Out-Null
Start-Sleep -Milliseconds 800
Tap-Text "^PREDICT$" | Out-Null
Start-Sleep -Seconds 2
# Binary Search on default preset has ~3 decision checkpoints; solve via semantic pills
for ($step = 0; $step -lt 6; $step++) {
    $matched = Tap-Text "Target Matched"
    if ($matched) { Start-Sleep -Seconds 1; continue }
    $moved = Tap-Text "Move low|Move high"
    if ($moved) { Start-Sleep -Seconds 1 } else { break }
}
Start-Sleep -Seconds 1
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity | Out-Null
Start-Sleep -Seconds 2
Tap-Text "^SKIP$" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "09_unfolded_skillmap_mastered.png"

# App-scoped Logcat Audit
$crashes = adb logcat -d | Select-String -Pattern "com\.unravel\.app" | Select-String -Pattern "FATAL EXCEPTION|ClassNotFoundException|NoSuchMethodError|NullPointerException|SocketException|UnknownHostException"
Remove-Item -Force "$OutDir/tmp_ui.xml" -ErrorAction SilentlyContinue
if ($crashes) {
    Write-Error "APP LOGCAT ERRORS DETECTED:`n$crashes"
    exit 1
} else {
    Write-Host "`n[OK] WP-87 Dual-Posture Audit Complete: 0 crashes, 0 exceptions, 0 network errors!"
}
