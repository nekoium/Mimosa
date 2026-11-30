$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
New-Item -ItemType Directory -Force (Join-Path $projectRoot '.local/logs') | Out-Null
$process = Start-Process -FilePath 'node.exe' -ArgumentList @('tools/install-model.mjs') -WorkingDirectory $projectRoot -WindowStyle Hidden -Wait -PassThru -RedirectStandardOutput (Join-Path $projectRoot '.local/logs/install-model-ps.log') -RedirectStandardError (Join-Path $projectRoot '.local/logs/install-model-ps-error.log')
if ($process.ExitCode -ne 0) { throw 'Model installation failed; see .local/logs/install-model-ps-error.log.' }
