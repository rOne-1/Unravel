# ==============================================================================
# Unravel (com.unravel.app) — Sprint 9 / WP-106 Live Polish & Bounds QA Audit
# Target Artifact: release-artifacts/unravel-v0.9.1-rc.1.apk
# Outputs: local-notes/audit/screenshots/wp106/ (6 artifacts)
# ==============================================================================

param(
    [string]$ApkPath = "release-artifacts/unravel-v0.9.1-rc.1.apk",
    [string]$OutDir = "local-notes/audit/screenshots/wp106"
)

$ErrorActionPreference = "Stop"

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

function Capture-Screen([string]$fileName) {
    $dest = Join-Path $OutDir $fileName
    adb shell screencap -p /sdcard/wp106_cap.png | Out-Null
    adb pull /sdcard/wp106_cap.png $dest | Out-Null
    Write-Host "[SHOT] Saved $dest"
}

function Dump-UiXml([string]$localPath) {
    adb shell uiautomator dump /sdcard/window_dump.xml | Out-Null
    adb pull /sdcard/window_dump.xml $localPath | Out-Null
}

function Find-NodeCenter([string]$xmlPath, [string]$matchPattern) {
    [xml]$doc = Get-Content $xmlPath
    $nodes = $doc.SelectNodes("//node")
    foreach ($n in $nodes) {
        $text = [string]$n.GetAttribute("text")
        $desc = [string]$n.GetAttribute("content-desc")
        if (($text -match $matchPattern) -or ($desc -match $matchPattern)) {
            $b = [string]$n.GetAttribute("bounds")
            if ($b -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
                $cx = [int](([int]$Matches[1] + [int]$Matches[3]) / 2)
                $cy = [int](([int]$Matches[2] + [int]$Matches[4]) / 2)
                return @($cx, $cy)
            }
        }
    }
    return $null
}

function Tap-NodeIfPresent([string]$matchPattern, [int]$waitMs = 900) {
    $tmp = Join-Path $env:TEMP "unravel_ui_tap.xml"
    Dump-UiXml $tmp
    $pt = Find-NodeCenter $tmp $matchPattern
    if ($pt -ne $null) {
        adb shell input tap $pt[0] $pt[1]
        Start-Sleep -Milliseconds $waitMs
        return $true
    }
    return $false
}

function Audit-UiXml([string]$xmlPath, [string]$screenName, [double]$densityScale) {
    [xml]$doc = Get-Content $xmlPath
    $nodes = $doc.SelectNodes("//node[@package='com.unravel.app' and @clickable='true']")
    $lines = New-Object System.Collections.Generic.List[string]
    $unlabeled = 0
    $sub48 = 0
    $total = 0

    foreach ($n in $nodes) {
        $total++
        $label = ""
        $selfDesc = [string]$n.GetAttribute("content-desc")
        $selfText = [string]$n.GetAttribute("text")
        if ($selfDesc.Trim().Length -gt 0) {
            $label = $selfDesc.Trim()
        } elseif ($selfText.Trim().Length -gt 0) {
            $label = $selfText.Trim()
        } else {
            foreach ($child in $n.SelectNodes(".//node")) {
                $cd = [string]$child.GetAttribute("content-desc")
                $ct = [string]$child.GetAttribute("text")
                if ($cd.Trim().Length -gt 0) { $label = $cd.Trim(); break }
                if ($ct.Trim().Length -gt 0) { $label = $ct.Trim(); break }
            }
        }
        $b = [string]$n.GetAttribute("bounds")
        $wDp = 0.0
        $hDp = 0.0
        if ($b -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
            $wPx = [int]$Matches[3] - [int]$Matches[1]
            $hPx = [int]$Matches[4] - [int]$Matches[2]
            $wDp = [math]::Round($wPx / $densityScale, 1)
            $hDp = [math]::Round($hPx / $densityScale, 1)
        }
        $isUnlabeled = ($label.Length -eq 0)
        $isSmall = ($wDp -lt 47.5 -or $hDp -lt 47.5)
        if ($isUnlabeled) { $unlabeled++ }
        if ($isSmall) { $sub48++ }
        $status = if ($isUnlabeled -or $isSmall) { "WARN" } else { "PASS" }
        $lines.Add("  [$status] '$label' | ${wDp}dp x ${hDp}dp | bounds=$b")
    }

    return [PSCustomObject]@{
        Screen = $screenName
        Total = $total
        Unlabeled = $unlabeled
        Sub48 = $sub48
        Lines = $lines
    }
}

Write-Host "[*] Checking device & density..."
$densityLine = (adb shell wm density) -join " "
$dpi = 420
if ($densityLine -match 'Override density:\s*(\d+)') {
    $dpi = [int]$Matches[1]
} elseif ($densityLine -match 'Physical density:\s*(\d+)') {
    $dpi = [int]$Matches[1]
}
$densityScale = $dpi / 160.0
Write-Host "    Density DPI=$dpi (scale=$([math]::Round($densityScale, 3)))"

Write-Host "[*] Clean installing $ApkPath..."
adb uninstall com.unravel.app 2>$null | Out-Null
adb install -r $ApkPath | Out-Null
adb logcat -c

# 1. Fresh Launch -> Onboarding Slide 1 -> Tap Next -> Slide 2 (Everyday Watch/Try/Decide)
Write-Host "[*] Launching fresh app for Welcome Tour Slide 2..."
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity | Out-Null
Start-Sleep -Milliseconds 2200
Tap-NodeIfPresent "Next" 1200 | Out-Null
Capture-Screen "04_welcome_tour_everyday_slide2_modes.png"

# 2. Skip Onboarding -> Skill Map Everyday Cards (No Truncation)
Tap-NodeIfPresent "Skip" 1200 | Out-Null
Start-Sleep -Milliseconds 800
Capture-Screen "01_skill_map_full_everyday_cards_no_truncation.png"
$xmlSkillMap = Join-Path $env:TEMP "wp106_skillmap.xml"
Dump-UiXml $xmlSkillMap

# 3. QuickSort Everyday (DIVIDER callout + clean prose + LEVEL badge)
Write-Host "[*] Navigating to QuickSort Sandbox..."
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es algorithmId QUICK_SORT | Out-Null
Start-Sleep -Milliseconds 2200
Tap-NodeIfPresent "Close guide and return to visual sandbox" 1200 | Out-Null
Start-Sleep -Milliseconds 600
Capture-Screen "02_quicksort_everyday_divider_callout_and_clean_prose.png"
$xmlSandbox = Join-Path $env:TEMP "wp106_sandbox.xml"
Dump-UiXml $xmlSandbox

# 4. AVL Rotations Everyday (Level / Tilt / tall badges)
Write-Host "[*] Navigating to AVL Rotations Sandbox..."
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es algorithmId AVL_ROTATIONS | Out-Null
Start-Sleep -Milliseconds 2200
Tap-NodeIfPresent "Close guide and return to visual sandbox" 1200 | Out-Null
# Step forward a few times so AVL shows unbalanced/tilted node
Tap-NodeIfPresent "Next step" 450 | Out-Null
Tap-NodeIfPresent "Next step" 450 | Out-Null
Tap-NodeIfPresent "Next step" 450 | Out-Null
Tap-NodeIfPresent "Next step" 450 | Out-Null
Start-Sleep -Milliseconds 600
Capture-Screen "03_avl_tree_everyday_tilt_and_tall_badges.png"

# 5. Race Mode Everyday (Plain-English speed subheader, zero Big-O)
Write-Host "[*] Navigating to Race Mode..."
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity | Out-Null
Start-Sleep -Milliseconds 1800
Tap-NodeIfPresent "Compare|RACE" 1600 | Out-Null
Start-Sleep -Milliseconds 600
Capture-Screen "05_race_mode_everyday_no_bigo_subheader.png"
$xmlRace = Join-Path $env:TEMP "wp106_racemode.xml"
Dump-UiXml $xmlRace

# 6. Audit uiautomator bounds & logcat
$r1 = Audit-UiXml $xmlSkillMap "SkillMapScreen" $densityScale
$r2 = Audit-UiXml $xmlSandbox "SandboxScreen[QuickSort]" $densityScale
$r3 = Audit-UiXml $xmlRace "RaceModeScreen" $densityScale

$fatalHits = @(adb logcat -d | Select-String -Pattern "FATAL EXCEPTION|ClassNotFoundException|NoSuchMethodError")
$reportPath = Join-Path $OutDir "06_uiautomator_clickable_bounds_report.txt"
$sb = New-Object System.Text.StringBuilder
[void]$sb.AppendLine("=== Unravel v0.9.1-rc.1 Live UIAutomator Clickable Bounds & Logcat Report ===")
[void]$sb.AppendLine("Device DPI: $dpi (scale=$([math]::Round($densityScale, 3)))")
[void]$sb.AppendLine("FATAL_LOGCAT_HITS=$($fatalHits.Count)")
[void]$sb.AppendLine("")

$totalUnlabeled = 0
$totalSub48 = 0
foreach ($r in @($r1, $r2, $r3)) {
    $totalUnlabeled += $r.Unlabeled
    $totalSub48 += $r.Sub48
    [void]$sb.AppendLine("Screen: $($r.Screen) | Clickables=$($r.Total) | Unlabeled=$($r.Unlabeled) | Sub48dp=$($r.Sub48)")
    foreach ($l in $r.Lines) {
        [void]$sb.AppendLine($l)
    }
    [void]$sb.AppendLine("")
}
[void]$sb.AppendLine("SUMMARY: TOTAL_UNLABELED=$totalUnlabeled | TOTAL_SUB48DP=$totalSub48 | FATAL_LOGCAT_HITS=$($fatalHits.Count)")
$sb.ToString() | Set-Content -Path $reportPath -Encoding UTF8
Write-Host "[REPORT] Saved $reportPath"
Write-Host "SUMMARY: TOTAL_UNLABELED=$totalUnlabeled | TOTAL_SUB48DP=$totalSub48 | FATAL_LOGCAT_HITS=$($fatalHits.Count)"
