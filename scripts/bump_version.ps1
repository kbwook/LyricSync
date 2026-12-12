param(
    [ValidateSet("patch", "minor", "major")]
    [string]$Part = "patch"
)

$propsPath = Join-Path $PSScriptRoot "..\version.properties"
$lines = Get-Content $propsPath
$map = @{}
foreach ($l in $lines) {
    if ($l -match "^([A-Z_]+)=(\d+)$") {
        $map[$Matches[1]] = [int]$Matches[2]
    }
}

switch ($Part) {
    "major" { $map["VERSION_MAJOR"]++; $map["VERSION_MINOR"] = 0; $map["VERSION_PATCH"] = 0 }
    "minor" { $map["VERSION_MINOR"]++; $map["VERSION_PATCH"] = 0 }
    "patch" { $map["VERSION_PATCH"]++ }
}
$map["VERSION_CODE"] = $map["VERSION_MAJOR"] * 10000 + $map["VERSION_MINOR"] * 100 + $map["VERSION_PATCH"]

@"
# LyricSync Semantic Versioning
VERSION_MAJOR=$($map["VERSION_MAJOR"])
VERSION_MINOR=$($map["VERSION_MINOR"])
VERSION_PATCH=$($map["VERSION_PATCH"])
VERSION_CODE=$($map["VERSION_CODE"])
"@ | Set-Content -Encoding UTF8 $propsPath

$newVer = "v$($map['VERSION_MAJOR']).$($map['VERSION_MINOR']).$($map['VERSION_PATCH'])"
Write-Host "Updated version.properties -> $newVer (versionCode=$($map['VERSION_CODE']))"
Write-Host "Next steps:"
Write-Host "  1. Update CHANGELOG.md"
Write-Host "  2. git add version.properties CHANGELOG.md && git commit -m `"chore(release): bump to $newVer`""
Write-Host "  3. git tag -a $newVer -m `"LyricSync $newVer`" && git push origin main --tags"
