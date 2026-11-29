$pg = "C:\Program Files\PostgreSQL\18\bin"
$destino = Join-Path $PSScriptRoot "..\backups"

New-Item -ItemType Directory -Force $destino | Out-Null

$fecha = Get-Date -Format "yyyyMMdd_HHmmss"
$archivo = Join-Path $destino "cafegest_$fecha.dump"

& "$pg\pg_dump.exe" -h localhost -p 5432 -U postgres -w -Fc -f $archivo cafegest

if ($LASTEXITCODE -ne 0) {
    Remove-Item $archivo -ErrorAction SilentlyContinue
    exit 1
}

Write-Output "Respaldo generado correctamente"