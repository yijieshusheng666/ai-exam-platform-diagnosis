$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$frontend = Join-Path $root 'frontend'
$backend = Join-Path $root 'backend'
$static = Join-Path $backend 'src\main\resources\static'

Push-Location $frontend
try {
    npm.cmd ci --no-audit --no-fund
    if ($LASTEXITCODE) { throw 'npm ci failed' }
    npm.cmd run build
    if ($LASTEXITCODE) { throw 'Vite build failed' }
    $assets = Join-Path $static 'assets'
    if (Test-Path -LiteralPath $assets) {
        if ((Resolve-Path -LiteralPath $assets).Path -ne $assets) { throw 'Unexpected static path' }
        Get-ChildItem -LiteralPath $assets -File |
            Where-Object { $_.Extension -in '.css','.js' -and !(Test-Path -LiteralPath (Join-Path 'dist\assets' $_.Name)) } |
            Remove-Item
    }
    Copy-Item -Path 'dist\*' -Destination $static -Recurse -Force
} finally {
    Pop-Location
}
Push-Location $backend
try {
    mvn.cmd -B clean verify
    if ($LASTEXITCODE) { throw 'Maven verification failed' }
} finally {
    Pop-Location
}
