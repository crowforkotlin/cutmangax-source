<#
    生成 MangaXFontFile 需要的 size 与 sha256。

    为什么要有这个脚本：字体文件不随包发布，清单里的字节数与哈希只能等字体传到镜像
    之后才能算出来；手抄一遍十几个 MB 文件的 SHA-256 一定会抄错，而抄错的后果是
    下载校验失败、用户界面永远停在"下载失败"。

    用法：
        pwsh -File scripts/font-manifest.ps1 -Dir D:\fonts\hanchan-half-round -PathPrefix font/hanchan-half-round

    把输出粘进 MangaXFontCatalog 对应 MangaXFont 的 files = listOf( ... ) 里。
#>
param(
    [Parameter(Mandatory = $true)][string]$Dir,
    [string]$PathPrefix = ""
)

if (-not (Test-Path -LiteralPath $Dir)) { throw "目录不存在：$Dir" }

$files = Get-ChildItem -LiteralPath $Dir -File |
    Where-Object { $_.Extension -in ".ttf", ".otf", ".ttc" } |
    Sort-Object Name

if (-not $files) { throw "目录里没有 ttf/otf/ttc：$Dir" }

foreach ($file in $files) {
    $hash = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash.ToLower()
    $rel = if ($PathPrefix) { "$PathPrefix/$($file.Name)" } else { $file.Name }
    @"
                MangaXFontFile(
                    fileName = "$($file.Name)",
                    path = "$rel",
                    size = $($file.Length)L,
                    sha256 = "$hash",
                ),
"@
}
