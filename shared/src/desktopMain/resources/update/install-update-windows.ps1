# Installs a downloaded NoctuList MSI over the running app, then reopens it.
# Started by NoctuList just before it quits. The MSI shares the app's upgrade code, so it
# replaces the installed version in place. Windows asks once for administrator approval.
param(
    [Parameter(Mandatory = $true)][int]$AppPid,
    [Parameter(Mandatory = $true)][string]$Msi,
    [Parameter(Mandatory = $true)][string]$Exe,
    [Parameter(Mandatory = $true)][string]$MsiLog,
    [Parameter(Mandatory = $true)][string]$LogFile
)

function Log($message) {
    Add-Content -LiteralPath $LogFile -Value "[$(Get-Date -Format o)] $message" -ErrorAction SilentlyContinue
}

Log "update: pid=$AppPid msi=$Msi exe=$Exe"

# Wait for NoctuList to quit (at most 60 s), launcher included.
$deadline = (Get-Date).AddSeconds(60)
while ((Get-Date) -lt $deadline) {
    $running = Get-Process -ErrorAction SilentlyContinue | Where-Object {
        $_.Id -eq $AppPid -or ($_.Path -and $_.Path -ieq $Exe)
    }
    if (-not $running) { break }
    Start-Sleep -Milliseconds 500
}
if ($running) {
    Log "update failed: NoctuList did not quit"
    Start-Process -FilePath $Msi
    exit 1
}

$process = Start-Process -FilePath "msiexec.exe" `
    -ArgumentList @("/i", "`"$Msi`"", "/passive", "/norestart", "/l*v", "`"$MsiLog`"") `
    -Wait -PassThru
$code = $process.ExitCode
Log "msiexec exit code $code"

if ($code -eq 0 -or $code -eq 3010) {
    Remove-Item -LiteralPath $Msi -ErrorAction SilentlyContinue
} elseif ($code -ne 1602) {
    # Anything but a refused administrator prompt (1602): open the installer so it can be done by hand.
    Start-Process -FilePath $Msi
    exit 1
}

if (Test-Path -LiteralPath $Exe) {
    Start-Process -FilePath $Exe
}
