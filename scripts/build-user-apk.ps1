<#
.SYNOPSIS
  构建给用户安装的 release APK，并按时间戳命名复制到交付目录（默认 D:\1）。

.DESCRIPTION
  命名规则沿用交付目录里已有的约定：

    cutmangax-<versionName>-user-<abi>-<yyyyMMddHHmmss>.apk   每次构建留档一份
    cutmangax-<versionName>-user-<abi>.apk                    最新一份的固定别名，方便直接安装

  为什么在 w/ 里构建，而不是直接在仓库根目录构建：

    这台机器上 DSH 沙箱给 java 进程的令牌不含 Authenticated Users，而主源码目录
    （app/、lib_base/、buildSrc/ 等）的 ACL 里没有沙箱 SID 的写权限，Gradle 会在
    配置阶段就失败：

        Could not open Build Output Cleanup Cache (...\buildSrc\.gradle\buildOutputCleanup)
        Cannot create directory '...'

    w/ 与 .toolchain/ 带沙箱 SID 的写权限，所以这里先把源码镜像到 w/，在 w/ 里构建。
    如果以后换机器、或主目录的 ACL 修好了，加 -InPlace 直接在仓库根目录构建即可。

.PARAMETER Version
  覆盖版本号。默认从 buildSrc/src/main/kotlin/AppConfigs.kt 的 version_name_release 读。

.PARAMETER OutDir
  交付目录，默认 D:\1。

.PARAMETER Abi
  APK 的 ABI 目录名，默认 arm64-v8a，也支持 x86_64 和 universal。

.PARAMETER InPlace
  在仓库根目录直接构建（不做 w/ 镜像）。

.PARAMETER SkipSync
  跳过 仓库根 -> w/ 的源码同步。只在确认 w/ 已是最新时使用。

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File scripts\build-user-apk.ps1

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File scripts\build-user-apk.ps1 -Version 1.0.2 -OutDir D:\1
#>
[CmdletBinding()]
param(
    [string]$Version,
    [string]$OutDir = 'D:\1',
    [string]$Abi = 'arm64-v8a',
    [switch]$InPlace,
    [switch]$SkipSync
)

$ErrorActionPreference = 'Stop'

$repo = Split-Path -Parent $PSScriptRoot
$toolchain = Join-Path $repo '.toolchain'
$work = Join-Path $repo 'w\build-user-src'

# ---- 构建环境：仓库自带的 JDK / SDK / Gradle 缓存，避免依赖系统安装 ----
$env:JAVA_HOME = Join-Path $toolchain 'jdk'
$env:GRADLE_USER_HOME = Join-Path $toolchain 'gradle-home'
$env:ANDROID_HOME = Join-Path $toolchain 'sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
# Kotlin 编译器会在 %TEMP% 写 *.alive 标记文件；沙箱下系统 Temp 不可写会报
# AccessDeniedException，所以把 TMP/TEMP 指到工作区里可写的 .toolchain\tmp
$env:TMP = Join-Path $toolchain 'tmp'
$env:TEMP = $env:TMP
if (-not (Test-Path $env:TMP)) { New-Item -ItemType Directory -Path $env:TMP | Out-Null }

if (-not (Test-Path $env:JAVA_HOME)) { throw "缺少 JDK：$env:JAVA_HOME" }
if (-not (Test-Path $env:ANDROID_HOME)) { throw "缺少 Android SDK：$env:ANDROID_HOME" }

# ---- 版本号 ----
if (-not $Version) {
    $appConfigs = Join-Path $repo 'buildSrc\src\main\kotlin\AppConfigs.kt'
    $match = Select-String -Path $appConfigs -Pattern 'version_name_release\s*=\s*"([^"]+)"'
    if (-not $match) { throw "无法从 $appConfigs 读取 version_name_release，请用 -Version 指定" }
    $Version = $match.Matches[0].Groups[1].Value
}
Write-Host "[1/4] 版本号：$Version，ABI：$Abi"

# ---- 选择构建目录，并把源码同步过去 ----
if ($InPlace) {
    $buildDir = $repo
    Write-Host "[2/4] 在仓库根目录构建：$buildDir"
} else {
    $buildDir = $work
    if (-not (Test-Path $buildDir)) { New-Item -ItemType Directory -Path $buildDir | Out-Null }
    if (-not $SkipSync) {
        Write-Host "[2/4] 同步源码 $repo -> $buildDir"
        # 只镜像到专用构建目录，清理已删除的源文件，跳过 Git、工具链和构建产物。
        foreach ($dir in @((Split-Path -Parent $buildDir), $buildDir)) {
            if ((Get-Item -LiteralPath $dir -Force).Attributes -band [IO.FileAttributes]::ReparsePoint) {
                throw "拒绝镜像到链接目录 $dir"
            }
        }
        robocopy $repo $buildDir /MIR /XJ /XD .git w .toolchain .gradle .idea build /XF *.apk /NFL /NDL /NJH /NJS /R:1 /W:1 | Out-Null
        # robocopy：0-7 表示成功（含"有文件被复制"），>=8 才是失败
        if ($LASTEXITCODE -ge 8) { throw "源码同步失败（robocopy exit $LASTEXITCODE）" }
    } else {
        Write-Host "[2/4] 跳过源码同步，直接使用 $buildDir"
    }
}

# ---- 构建 ----
$log = Join-Path $toolchain ("build-user-" + (Get-Date -Format 'yyyyMMdd-HHmmss') + ".log")
Write-Host "[3/4] 构建 :app:assembleRelease，日志：$log"
Push-Location $buildDir
try {
    # PowerShell 5.1 会把原生命令写到 stderr 的提示（如 javac 的过时 API 说明）当成终止错误；
    # 这里只按 Gradle 的退出码判断成败，stderr 与 stdout 一起写入日志。
    $previousErrorAction = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & (Join-Path $buildDir 'gradlew.bat') --offline --console=plain "-Pkotlin.compiler.execution.strategy=in-process" :app:assembleRelease *> $log
        $gradleExit = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorAction
    }
} finally {
    Pop-Location
}
if ($gradleExit -ne 0) {
    Write-Host "----- 构建失败，日志末尾 -----"
    Get-Content $log -Tail 40
    throw "Gradle 构建失败（exit $gradleExit），完整日志：$log"
}

# ---- 复制交付 ----
$apk = Join-Path $buildDir ("app\build\outputs\apk\release\app-" + $Abi + "-release.apk")
if (-not (Test-Path $apk)) { throw "构建成功但找不到 APK：$apk" }
if (-not (Test-Path $OutDir)) { New-Item -ItemType Directory -Path $OutDir | Out-Null }

$stamp = Get-Date -Format 'yyyyMMddHHmmss'
$baseName = "cutmangax-$Version-user-$Abi"
$archived = Join-Path $OutDir ("$baseName-$stamp.apk")
$latest = Join-Path $OutDir ("$baseName.apk")
Copy-Item $apk $archived -Force
Copy-Item $apk $latest -Force

Write-Host "[4/4] 完成"
Write-Host ("      留档：{0}（{1:N1} MB）" -f $archived, ((Get-Item $archived).Length / 1MB))
Write-Host ("      最新：{0}" -f $latest)
