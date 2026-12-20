# Run after the first Android build to reuse the local Kotlin compiler. No device required.
[CmdletBinding()]
param(
    [string]$ProjectRoot = (Join-Path $PSScriptRoot '../..'),
    [string]$GradleUserHome = $env:GRADLE_USER_HOME
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

if (-not $GradleUserHome) { $GradleUserHome = Join-Path $HOME '.gradle' }
$modules = Join-Path $GradleUserHome 'caches/modules-2/files-2.1'
$root = (Resolve-Path -LiteralPath $ProjectRoot).Path
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { 'java' }
$separator = [IO.Path]::PathSeparator

function Get-CachedJar([string]$Group, [string]$Name, [string]$Version) {
    $directory = Join-Path $modules "$Group/$Name/$Version"
    $jar = Get-ChildItem -LiteralPath $directory -File -Recurse -Filter "$Name-$Version.jar" -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if (-not $jar) { throw "Missing $Name-$Version.jar in $modules. Check -GradleUserHome or run the Android build first." }
    $jar.FullName
}

$kotlin = '2.0.21'
$stdlib = Get-CachedJar org.jetbrains.kotlin kotlin-stdlib $kotlin
$compiler = @(
    $stdlib
    Get-CachedJar org.jetbrains.kotlin kotlin-compiler-embeddable $kotlin
    Get-CachedJar org.jetbrains.kotlin kotlin-script-runtime $kotlin
    Get-CachedJar org.jetbrains.kotlin kotlin-reflect 1.6.10
    Get-CachedJar org.jetbrains.kotlinx kotlinx-coroutines-core-jvm 1.6.4
    Get-CachedJar org.jetbrains.intellij.deps trove4j 1.0.20200330
    Get-CachedJar org.jetbrains annotations 13.0
) -join $separator

$sources = Join-Path $root 'app/src/main/java/app/letsgogogo'
$checks = Join-Path $root 'tools/checks'
$out = [IO.Directory]::CreateDirectory((Join-Path $root 'build/checks-plan-time')).FullName
$jar = Join-Path $out 'plan-time.jar'
& $java "-Djava.io.tmpdir=$out" -cp $compiler org.jetbrains.kotlin.cli.jvm.K2JVMCompiler `
    -no-stdlib -no-reflect -classpath $stdlib -d $jar `
    "$sources/PlanClockGesture.kt" "$sources/ShiftMinutes.kt" `
    "$sources/SignatureData.kt" "$checks/CheckSignature.kt" `
    "$sources/RhythmPoints.kt" "$checks/CheckRhythmPoints.kt" `
    "$sources/JournalValidation.kt" "$checks/CheckJournalValidation.kt" `
    "$sources/MoodWords.kt" "$checks/CheckMoodWords.kt" `
    "$sources/WorkoutMetrics.kt" "$checks/CheckWorkoutMetrics.kt" `
    "$sources/LiveGpsStatus.kt" "$checks/CheckLiveGpsStatus.kt" `
    "$sources/RecordActions.kt" "$checks/CheckRecordActions.kt" `
    "$sources/MotionFilter.kt" "$checks/CheckMotionFilter.kt" `
    "$checks/CheckPlanClock.kt" "$checks/CheckShiftMinutes.kt"
if ($LASTEXITCODE -ne 0) { throw 'Kotlin compilation failed.' }

$checkClasses = @(
    'CheckPlanClockKt', 'CheckShiftMinutesKt', 'CheckSignatureKt', 'CheckRhythmPointsKt',
    'CheckJournalValidationKt', 'CheckMoodWordsKt', 'CheckWorkoutMetricsKt', 'CheckLiveGpsStatusKt',
    'CheckRecordActionsKt', 'CheckMotionFilterKt'
)
foreach ($check in $checkClasses) {
    & $java "-Djava.io.tmpdir=$out" -cp "$jar$separator$stdlib" "app.letsgogogo.$check"
    if ($LASTEXITCODE -ne 0) { throw "$check failed." }
}
