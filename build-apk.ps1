# 志芳发艺 Android 平板版 + 手机版一键编译脚本（Windows PowerShell）
# 每次编译成功后自动清理 releases 目录中的旧版 APK，仅保留最新版双端安装包
$ErrorActionPreference = "Stop"

$gradleFile = "D:\理发店会员管理系统\zhifang-salon-android\app\build.gradle.kts"
$gradleText = Get-Content -Path $gradleFile -Raw -Encoding UTF8
$versionMatch = [regex]::Match($gradleText, 'versionName\s*=\s*"([^"]+)"')
if (-not $versionMatch.Success) {
    throw "无法从 $gradleFile 中解析 versionName"
}
$versionName = $versionMatch.Groups[1].Value

subst Z: /D *> $null
subst Z: "D:\理发店会员管理系统"

try {
    Set-Content -Path "Z:\zhifang-salon-android\local.properties" -Value "sdk.dir=Z\:\\tools\\android-sdk" -Encoding ASCII
    $env:JAVA_HOME = "Z:\tools\jdk17"
    $env:ANDROID_HOME = "Z:\tools\android-sdk"
    $env:ANDROID_SDK_ROOT = "Z:\tools\android-sdk"
    $env:PATH = "$env:JAVA_HOME\bin;Z:\tools\gradle-8.11.1\bin;$env:PATH"

    Push-Location "Z:\zhifang-salon-android"
    gradle testTabletDebugUnitTest testPhoneDebugUnitTest assembleTabletRelease assemblePhoneRelease --no-daemon
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle 编译或单测失败（退出码：$LASTEXITCODE）"
    }
    Pop-Location

    $releasesDir = "D:\理发店会员管理系统\releases"
    New-Item -ItemType Directory -Force -Path $releasesDir | Out-Null

    # 删除所有旧版 APK，确保只保留最新版的平板版 + 手机版
    Get-ChildItem -Path $releasesDir -Filter "*.apk" -ErrorAction SilentlyContinue | Remove-Item -Force

    $tabletOut = Join-Path $releasesDir "志芳发艺-平板版-v$versionName-arm64.apk"
    $phoneOut  = Join-Path $releasesDir "志芳发艺-手机版-v$versionName-arm64.apk"

    Copy-Item "D:\理发店会员管理系统\zhifang-salon-android\app\build\outputs\apk\tablet\release\app-tablet-release.apk" `
              $tabletOut -Force
    Copy-Item "D:\理发店会员管理系统\zhifang-salon-android\app\build\outputs\apk\phone\release\app-phone-release.apk" `
              $phoneOut -Force

    Write-Host "编译成功！已自动清理旧版 APK：" -ForegroundColor Green
    Write-Host "  平板完整版：$tabletOut" -ForegroundColor Green
    Write-Host "  手机轻量版：$phoneOut" -ForegroundColor Green
} finally {
    Pop-Location -ErrorAction SilentlyContinue
    subst Z: /D *> $null
}
