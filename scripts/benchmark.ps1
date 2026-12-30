#requires -Version 7.0
[CmdletBinding()]
param(
    [string]$BuildDirectory,
    [string]$DeviceSerial,
    [switch]$ColdStart
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
if ($ColdStart -and -not $DeviceSerial) { throw '冷启动需要明确指定真机序列号。' }

function Show-Percentiles {
    param([string]$Name, [long[]]$Samples)
    $sorted = @($Samples | Sort-Object)
    $p50 = $sorted[[int][Math]::Ceiling($sorted.Count * 0.50) - 1]
    $p95 = $sorted[[int][Math]::Ceiling($sorted.Count * 0.95) - 1]
    Write-Output "$Name rounds=$($sorted.Count) p50_ms=$p50 p95_ms=$p95"
}

if ($DeviceSerial) {
    if ($DeviceSerial -notmatch '^[A-Za-z0-9._:-]+$' -or $DeviceSerial -match '^emulator-') {
        throw '仅允许明确指定真机序列号。'
    }
    $adb = (Get-Command adb -ErrorAction Stop).Source
    function Invoke-Device {
        param([string[]]$Arguments)
        $output = & $adb -s $DeviceSerial @Arguments
        if ($LASTEXITCODE -ne 0) { throw "adb 执行失败，退出码 $LASTEXITCODE" }
        return $output
    }
    if ((Invoke-Device @('get-state') | Out-String).Trim() -ne 'device') { throw '设备未连接。' }
    foreach ($property in @('ro.kernel.qemu', 'ro.boot.qemu')) {
        if ((Invoke-Device @('shell', 'getprop', $property) | Out-String).Trim() -eq '1') {
            throw '不支持模拟器。'
        }
    }
    $component = 'com.crow.cutmangax/com.crow.cutmangax.ui.activity.MainActivity'
    $launch = @('shell', 'am', 'start', '-W', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.LAUNCHER', '-n', $component)
    function Start-MeasuredActivity {
        $result = Invoke-Device $launch | Out-String
        if ($result -notmatch '(?m)^Status:\s*ok\s*$') { throw '启动状态无效。' }
        if ($result -notmatch '(?m)^TotalTime:\s*(\d+)\s*$') { throw '缺少 TotalTime。' }
        $time = [long]$Matches[1]
        if ($time -le 0) { throw '启动耗时无效，请检查设备状态后重试。' }
        return $time
    }
    # 预热仅在显式设备模式执行。
    Invoke-Device $launch | Out-Null
    $samples = [System.Collections.Generic.List[long]]::new()
    for ($i = 0; $i -lt 5; $i++) {
        if ($ColdStart) {
            Invoke-Device @('shell', 'am', 'force-stop', 'com.crow.cutmangax') | Out-Null
        } else {
            Invoke-Device @('shell', 'input', 'keyevent', 'KEYCODE_HOME') | Out-Null
        }
        Start-Sleep -Milliseconds 500
        $samples.Add((Start-MeasuredActivity))
    }
    $mode = if ($ColdStart) { 'cold-force-stop' } else { 'existing-process-allowed' }
    Show-Percentiles "device-start-$mode" $samples.ToArray()
    return
}

if (-not $BuildDirectory) { $BuildDirectory = Join-Path $repo 'w/build-user-src' }
$BuildDirectory = (Resolve-Path -LiteralPath $BuildDirectory).Path
if (-not (Test-Path -LiteralPath (Join-Path $BuildDirectory 'gradlew.bat'))) {
    throw '请提供已同步源码的构建镜像目录。'
}
$sources = @(
    'lib_mangax/src/test/kotlin/com/crow/mangax/font/StartupPerformanceBenchmarkTest.kt'
    'module_book/src/test/kotlin/com/crow/module_book/benchmark/BookPerformanceBenchmarkTest.kt'
)
foreach ($source in $sources) {
    $original = Join-Path $repo $source
    $mirror = Join-Path $BuildDirectory $source
    if (-not (Test-Path -LiteralPath $original) -or -not (Test-Path -LiteralPath $mirror)) {
        throw "缺少基准文件：$source"
    }
    if ((Get-FileHash -LiteralPath $original -Algorithm SHA256).Hash -ne
        (Get-FileHash -LiteralPath $mirror -Algorithm SHA256).Hash) {
        throw "镜像基准文件与仓库不一致：$source"
    }
}
$names = @('JAVA_HOME', 'GRADLE_USER_HOME', 'ANDROID_HOME', 'ANDROID_SDK_ROOT', 'PATH', 'TMP', 'TEMP', 'CMX_BENCHMARK')
$previous = @{}
foreach ($name in $names) { $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }
try {
    $toolchain = Join-Path $repo '.toolchain'
    $env:JAVA_HOME = Join-Path $toolchain 'jdk'
    $env:GRADLE_USER_HOME = Join-Path $toolchain 'gradle-home'
    $env:ANDROID_HOME = Join-Path $toolchain 'sdk'
    $env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
    $env:PATH = "$(Join-Path $env:JAVA_HOME 'bin');$env:PATH"
    $env:TMP = Join-Path $toolchain 'tmp'
    $env:TEMP = $env:TMP
    if (-not (Test-Path -LiteralPath $env:TMP)) { New-Item -ItemType Directory -Path $env:TMP | Out-Null }
    $env:CMX_BENCHMARK = '1'
    $targets = @(
        @{ Module = 'lib_mangax'; Class = 'com.crow.mangax.font.StartupPerformanceBenchmarkTest' }
        @{ Module = 'module_book'; Class = 'com.crow.module_book.benchmark.BookPerformanceBenchmarkTest' }
    )
    Push-Location -LiteralPath $BuildDirectory
    try {
        foreach ($target in $targets) {
            $task = ":$($target.Module):testDebugUnitTest"
            & .\gradlew.bat $task --offline --max-workers=2 --console=plain --tests $target.Class --rerun
            if ($LASTEXITCODE -ne 0) { throw "基准测试失败，退出码 $LASTEXITCODE" }
            $report = Join-Path $BuildDirectory "$($target.Module)/build/test-results/testDebugUnitTest/TEST-$($target.Class).xml"
            if (-not (Test-Path -LiteralPath $report)) { throw '未找到基准测试报告。' }
            [xml]$xml = Get-Content -LiteralPath $report -Raw
            $output = ($xml.SelectNodes('//system-out') | ForEach-Object { $_.InnerText }) -join "`n"
            $expected = if ($target.Module -eq 'lib_mangax') {
                @('startup-font-cache-parse')
            } else {
                @('reading-pagination', 'download-filter-sort')
            }
            foreach ($name in $expected) {
                $pattern = "(?m)^CMXBench benchmark=$name rounds=(\d+) p50_ns=(\d+) p95_ns=(\d+)\s*$"
                $matchesFound = [regex]::Matches($output, $pattern)
                if ($matchesFound.Count -ne 1) { throw "缺少或重复基准结果：$name" }
                $match = $matchesFound[0]
                $rounds = [long]$match.Groups[1].Value
                $p50 = [long]$match.Groups[2].Value
                $p95 = [long]$match.Groups[3].Value
                if ($rounds -ne 30 -or $p50 -le 0 -or $p95 -lt $p50) { throw "基准数据无效：$name" }
                Write-Output $match.Value.Trim()
            }
        }
    } finally {
        Pop-Location
    }
} finally {
    foreach ($name in $names) { [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process') }
}
