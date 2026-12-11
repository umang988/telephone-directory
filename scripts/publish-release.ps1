<#
.SYNOPSIS
Puts the built release APK on GitHub as a Release, where the app's Settings > App updates finds it.

.DESCRIPTION
Run it after the version bump is built (gradlew assembleRelease), committed, tagged v<versionName> and pushed
(git push --follow-tags). It reads versionName from app/build.gradle.kts, checks that the APK in
app/build/outputs/apk/release is that version, creates the Release for tag v<versionName>, and attaches the APK
as telephone-directory-<versionName>.apk. The notes default to the tagged commit's message body, and the app shows
them under "What's new", so write that body for the people using the app.

It signs in with the GitHub credential git already uses for pushing. Running it again for the same version
replaces the APK on the existing Release.

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts/publish-release.ps1
#>
param(
    # Release notes; defaults to the tagged commit's message body without trailer lines.
    [string]$Notes
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
# Talk to git in UTF-8 without a byte-order mark: notes with "→" or "…" arrive intact, and git credential
# rejects input that starts with a BOM ("refusing to work with credential missing protocol field").
$utf8 = New-Object System.Text.UTF8Encoding $false
[Console]::OutputEncoding = $utf8
[Console]::InputEncoding = $utf8
$OutputEncoding = $utf8

$repo = 'umang988/telephone-directory'
$root = Split-Path -Parent $PSScriptRoot

$gradle = Get-Content (Join-Path $root 'app/build.gradle.kts') -Raw
$version = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
$build = [regex]::Match($gradle, 'versionCode\s*=\s*(\d+)').Groups[1].Value
if (-not $version) { throw 'No versionName in app/build.gradle.kts.' }
$tag = "v$version"

$outputs = Join-Path $root 'app/build/outputs/apk/release'
$apk = Join-Path $outputs 'app-release.apk'
if (-not (Test-Path $apk)) { throw "No APK at $apk. Run gradlew assembleRelease first." }
$built = (Get-Content (Join-Path $outputs 'output-metadata.json') -Raw | ConvertFrom-Json).elements[0]
if ($built.versionName -ne $version -or "$($built.versionCode)" -ne $build) {
    throw "The APK is $($built.versionName) (build $($built.versionCode)), not $version (build $build). Run gradlew assembleRelease again."
}

git -C $root ls-remote --exit-code --tags origin "refs/tags/$tag" | Out-Null
if ($LASTEXITCODE -ne 0) { throw "Tag $tag is not on GitHub. Commit, tag it and run git push --follow-tags first." }

if (-not $Notes) {
    $lines = git -C $root log -1 --format=%b $tag
    $Notes = (($lines | Where-Object { $_ -notmatch '^[A-Za-z-]+-By: ' }) -join "`n").Trim()
}

$credential = "protocol=https`nhost=github.com`n`n" | git credential fill
$token = ($credential | Where-Object { $_ -like 'password=*' } | Select-Object -First 1) -replace '^password=', ''
if (-not $token) { throw 'git has no GitHub sign-in to use. Push once from this computer, then try again.' }
$headers = @{
    Authorization = "Bearer $token"
    Accept = 'application/vnd.github+json'
    'User-Agent' = 'telephone-directory-release'
}
$api = "https://api.github.com/repos/$repo"

try {
    $release = Invoke-RestMethod -Uri "$api/releases/tags/$tag" -Headers $headers
    Write-Output "Release $tag already exists; replacing its APK."
} catch {
    if ($_.Exception.Response.StatusCode.value__ -ne 404) { throw }
    $fields = @{ tag_name = $tag; name = "Telephone & Address Directory $version (build $build)"; body = $Notes }
    $json = [Text.Encoding]::UTF8.GetBytes(($fields | ConvertTo-Json))
    $release = Invoke-RestMethod -Method Post -Uri "$api/releases" -Headers $headers -Body $json -ContentType 'application/json; charset=utf-8'
}

$name = "telephone-directory-$version.apk"
foreach ($old in @($release.assets | Where-Object { $_.name -eq $name })) {
    Invoke-RestMethod -Method Delete -Uri "$api/releases/assets/$($old.id)" -Headers $headers | Out-Null
}
$asset = Invoke-RestMethod -Method Post -Headers $headers -InFile $apk -ContentType 'application/vnd.android.package-archive' `
    -Uri "https://uploads.github.com/repos/$repo/releases/$($release.id)/assets?name=$name"

Write-Output "Published $($release.html_url)"
Write-Output "APK: $($asset.browser_download_url) ($($asset.size) bytes)"
