param([string]$LogName, [string]$NodePath, [Parameter(ValueFromRemainingArguments=$true)][string[]]$NodeArguments)
$ErrorActionPreference = 'Stop'
if ($LogName -notmatch '^[a-z0-9-]+$' -or $NodeArguments.Count -eq 0) { throw 'Invalid background launch arguments.' }
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
New-Item -ItemType Directory -Force (Join-Path $projectRoot '.local/logs') | Out-Null
$process = Start-Process -FilePath $NodePath -ArgumentList $NodeArguments -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $projectRoot ".local/logs/$LogName.log") -RedirectStandardError (Join-Path $projectRoot ".local/logs/$LogName-error.log")
$process.Id | Set-Content -Encoding Ascii -NoNewline (Join-Path $projectRoot ".local/logs/$LogName.pid")
Write-Output "$LogName`: PID $($process.Id)"
