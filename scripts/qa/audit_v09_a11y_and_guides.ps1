# ==============================================================================
# Unravel (com.unravel.app) — V3 Human-First, Guides & A11y Live QA Suite (WP-99)
# Target Release: v0.9.0-beta.3 | Folded Portrait + Unfolded + 1.5x Large Font
# ==============================================================================

param(
    [string]$ApkPath = "release-artifacts/unravel-v0.9.0-beta.3.apk",
    [string]$OutDir = "local-notes/audit/screenshots/wp99"
)

$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

function Capture-Shot([string]$FileName) {
    Start-Sleep -Milliseconds 1400
    adb shell screencap -p /sdcard/wp99.png | Out-Null
    adb pull /sdcard/wp99.png "$OutDir/$FileName" | Out-Null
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
while ($elapsed -lt 180) {
    $b = (adb shell getprop sys.boot_completed 2>$null).Trim()
    if ($b -eq "1") { Write-Host "  [OK] Boot completed in ${elapsed}s"; break }
    Start-Sleep -Seconds 2
    $elapsed += 2
}

Write-Host "[*] Clean installing $ApkPath..."
adb shell settings put system font_scale 1.0 | Out-Null
adb uninstall com.unravel.app 2>$null | Out-Null
adb install -r $ApkPath
adb logcat -c
adb shell input keyevent 82

# ==============================================================================
# 1. SKILL MAP (Unfolded — Everyday Lens, LEARNING PATH, [? Guide] & [Aa])
# ==============================================================================
Write-Host "`n[*] Switching to Unfolded Posture (state 2)..."
adb shell cmd device_state state 2 2>$null | Out-Null
Start-Sleep -Seconds 2
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity | Out-Null
Start-Sleep -Seconds 2
Tap-Text "Skip" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "01_skill_map_everyday_lens_and_guide_button.png"

# ==============================================================================
# 2-8. SANDBOX IN FOLDED COMPACT PORTRAIT (< 600dp)
# ==============================================================================
Write-Host "`n[*] Switching to Folded Compact Portrait (state 0)..."
adb shell cmd device_state state 0 2>$null | Out-Null
Start-Sleep -Seconds 2

# 2. Theory-first Everyday Sandbox (no code visible; Next Step bar + Watch|Try|Decide)
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es algorithmId QUICK_SORT | Out-Null
Start-Sleep -Seconds 2
Tap-Text "Start Guided Steps" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "02_sandbox_everyday_theory_first_folded_portrait.png"

# 3. TopicGuideSheet Tab 1 — The Idea
Tap-Text "\? Guide|Open topic and controls guide" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "03_sandbox_topic_guide_tab1_the_idea.png"

# 4. TopicGuideSheet Tab 2 — How to Use
Tap-Text "How to Use" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "04_sandbox_topic_guide_tab2_how_to_use.png"

# 5. TopicGuideSheet Tab 3 — CS & Code Bridge
Tap-Text "CS & Code Bridge" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "05_sandbox_topic_guide_tab3_cs_bridge.png"

# 6. Progressive Code Drawer opened from Tab 3
Tap-Text "Open Step-by-Step Code Drawer" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "06_sandbox_progressive_code_drawer_opened.png"

# Hide code drawer back to visual focus, then open [Aa] Quick-Settings
Tap-Text "Hide|Hide code drawer" | Out-Null
Start-Sleep -Milliseconds 800
Tap-Text "^Aa$|Display, language, and accessibility settings" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "07_sandbox_aa_accessibility_quick_settings.png"
Tap-Text "^Done$|Done with display" | Out-Null
Start-Sleep -Milliseconds 800

# 8. Folded Portrait at 1.5x Large Font Scale
Write-Host "`n[*] Setting font_scale = 1.5 for Large-Font resilience capture..."
adb shell settings put system font_scale 1.5 | Out-Null
Start-Sleep -Seconds 2
Capture-Shot "08_sandbox_folded_portrait_large_font_1_5x.png"

# Reset font_scale back to 1.0 immediately
Write-Host "[*] Resetting font_scale back to 1.0..."
adb shell settings put system font_scale 1.0 | Out-Null
Start-Sleep -Seconds 1

# ==============================================================================
# 9. RACE MODE (Unfolded — Everyday Lens + RaceGuideSheet)
# ==============================================================================
Write-Host "`n[*] Switching to Unfolded Posture for Race Mode & RaceGuideSheet..."
adb shell cmd device_state state 2 2>$null | Out-Null
Start-Sleep -Seconds 2
adb shell am start -S -W -n com.unravel.app/com.unravel.app.MainActivity --es route race_mode | Out-Null
Start-Sleep -Seconds 2
Tap-Text "\? Guide|Open Side-by-Side Compare Guide" | Out-Null
Start-Sleep -Seconds 1
Capture-Shot "09_race_mode_everyday_and_race_guide_sheet.png"

# Cleanup temp UI dump file
Remove-Item "$OutDir/tmp_ui.xml" -ErrorAction SilentlyContinue

# ==============================================================================
# LOGCAT CRASH & EXCEPTION AUDIT
# ==============================================================================
Write-Host "`n[*] Auditing logcat for fatal crashes or R8 reflection errors..."
$logcat = adb logcat -d
$fatal = $logcat | Select-String -Pattern "FATAL EXCEPTION|AndroidRuntime.*com\.unravel|NoSuchMethodError|ClassNotFoundException|SerializationException"
Write-Host "FATAL_LOGCAT_HITS=$(@($fatal).Count)"
if (@($fatal).Count -gt 0) {
    $fatal | ForEach-Object { Write-Host $_ }
    exit 1
}
Write-Host "[OK] 0 fatal crashes and 0 R8 exceptions detected across all 9 live V3 verification captures!"
