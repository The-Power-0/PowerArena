@echo off
setlocal
set "POWERA_TEST_FILE=%~f0"
set "POWERA_TEST_CFG=%~1"
powershell.exe -NoLogo -NoProfile -Command "$s=[IO.File]::ReadAllText($env:POWERA_TEST_FILE); & ([ScriptBlock]::Create($s.Substring($s.LastIndexOf('# POWERA_PS_START'))))"
set "POWERA_RC=%ERRORLEVEL%"
if not "%POWERA_RC%"=="0" if not "%POWERA_SELFTEST%"=="1" pause
exit /b %POWERA_RC%
# POWERA_PS_START
$ErrorActionPreference = 'Stop'
$fileName = 'gamestate_integration_powerarena.cfg'
function Find-Config {
    $roots = @()
    foreach ($key in @('HKCU:\Software\Valve\Steam','HKLM:\SOFTWARE\WOW6432Node\Valve\Steam','HKLM:\SOFTWARE\Valve\Steam')) {
        $r = Get-ItemProperty -LiteralPath $key -ErrorAction SilentlyContinue
        if ($r) { if ($r.SteamPath) {$roots += $r.SteamPath}; if ($r.InstallPath) {$roots += $r.InstallPath} }
    }
    if (${env:ProgramFiles(x86)}) { $roots += (Join-Path ${env:ProgramFiles(x86)} 'Steam') }
    $libs = @($roots)
    foreach ($root in ($roots | Select-Object -Unique)) {
        $vdf = Join-Path $root 'steamapps\libraryfolders.vdf'
        if (Test-Path -LiteralPath $vdf) {
            foreach ($m in [regex]::Matches([IO.File]::ReadAllText($vdf), '(?m)^\s*"path"\s*"([^"]+)"')) {
                $libs += $m.Groups[1].Value.Replace('\\','\')
            }
        }
    }
    $candidates = @()
    foreach ($lib in ($libs | Select-Object -Unique)) {
        $f = Join-Path $lib "steamapps\common\Counter-Strike Global Offensive\game\csgo\cfg\$fileName"
        if (Test-Path -LiteralPath $f -PathType Leaf) { $candidates += $f }
    }
    $candidates = @($candidates | Select-Object -Unique)
    if ($candidates.Count -eq 1) { return $candidates[0] }
    if ($candidates.Count -gt 1) {
        Write-Host 'Multiple PowerArena configs found:'
        for ($i=0; $i -lt $candidates.Count; $i++){Write-Host "$($i+1). $($candidates[$i])"}
        $choice = Read-Host 'Choose a number'
        if ($choice -match '^\d+$' -and [int]$choice -ge 1 -and [int]$choice -le $candidates.Count) {return $candidates[[int]$choice-1]}
    }
    return (Read-Host 'Enter the full path to gamestate_integration_powerarena.cfg').Trim('"')
}
function Read-Config([string]$path) {
    if ((Split-Path -Leaf $path) -ne $fileName -or !(Test-Path -LiteralPath $path -PathType Leaf)) {throw 'Select the PowerArena GSI file only.'}
    $cfg = [IO.File]::ReadAllText((Resolve-Path -LiteralPath $path).Path)
    $u = [regex]::Matches($cfg,'(?m)^\s*"uri"\s*"([^"]+)"')
    $t = [regex]::Matches($cfg,'(?m)^\s*"token"\s*"([a-f0-9]{64})"')
    if ($u.Count -ne 1 -or $t.Count -ne 1) {throw 'Invalid PowerArena 0.3+ GSI file.'}
    $url = $u[0].Groups[1].Value
    $match = [regex]::Match($url,'^http://((?:\d{1,3}\.){3}\d{1,3}):8787/gsi/(primary|secondary)$')
    if (!$match.Success) {throw 'Expected a direct Fire TV GSI address on port 8787.'}
    $hostIp = $match.Groups[1].Value; $slot = $match.Groups[2].Value
    $parts = @($hostIp.Split('.') | ForEach-Object {[int]$_})
    if (($parts -join '.') -ne $hostIp -or ($parts | Where-Object {$_ -gt 255}).Count -gt 0 -or !($parts[0] -eq 10 -or ($parts[0] -eq 192 -and $parts[1] -eq 168) -or ($parts[0] -eq 172 -and $parts[1] -ge 16 -and $parts[1] -le 31))) {throw 'Only private LAN IPv4 addresses are allowed.'}
    return @{uri="http://${hostIp}:8787/test/$slot";token=$t[0].Groups[1].Value;slot=$slot;hostIp=$hostIp}
}
$scenes = @('idle','warmup','freeze','live','bomb_planted','bomb_defused','bomb_exploded','round_win','round_loss','round_over','intermission','match_win','match_loss','match_draw','spectator','stale_score')
function Number-InRange([string]$s,[int]$max) {
    $n=0
    if (![int]::TryParse($s,[ref]$n) -or $n -lt 0 -or $n -gt $max){throw "Enter a whole number from 0 to $max."}
    return $n
}
function New-State {
    return @{scene='idle';ct=0;t=0;round=1;team='CT';map='de_mirage';mvp=0;stats=@((0,0,0,0),(0,0,0,0))}
}
function Send-State {
    $body = $state.Clone();$body.token=$connection.token
    $bytes = [Text.Encoding]::UTF8.GetBytes(($body | ConvertTo-Json -Depth 6 -Compress))
    $req = [Net.HttpWebRequest]::Create($connection.uri)
    $req.Method='POST';$req.ContentType='application/json';$req.ContentLength=$bytes.Length
    $req.Timeout=3000;$req.ReadWriteTimeout=3000;$req.AllowAutoRedirect=$false;$req.Proxy=$null
    $req.KeepAlive=$false
    try {
        $stream=$req.GetRequestStream();try{$stream.Write($bytes,0,$bytes.Length)}finally{$stream.Dispose()}
        $response=$req.GetResponse();try{if ([int]$response.StatusCode -ne 200){throw 'Unexpected HTTP status'}}finally{$response.Dispose()}
        Write-Host "  Sent: $($state.scene) | CT $($state.ct) : $($state.t) T | Round $($state.round) | $($state.team)" -ForegroundColor Green
    } catch {
        if ($_.Exception.Response) {$_.Exception.Response.Dispose()}
        Write-Host '  Not sent. Open PowerArena on TV and select PC animation test; check IP and pairing.' -ForegroundColor Yellow
    }
}
function Show-Help {
    Write-Host @'

  SCENES: idle, warmup, freeze, live, bomb_planted, bomb_defused,
          bomb_exploded, round_win, round_loss, round_over,
          intermission, match_win, match_loss, match_draw, spectator, stale_score
  Type a scene name to show it immediately.
  score 8 7        Set CT and T scores
  round 16         Set displayed round
  side T           Set your side (CT/T)
  map de_ancient   Set map name
  ct+ / t+         Increment a team's score
  mvp 1 / 2 / 0    Highlight player 1/2 on a result scene, or remove
  stats 1 18 9 5 2 Set player 1 kills/deaths/assists/MVPs
  replay           Replay the current scene transition
  auto             Walk all scenes with sample scores and stats
  reset            Return the simulation to idle, 0-0
  help / quit      Show help / reset and close

'@
}
# CI uses synthetic local files only; no networking.
if ($env:POWERA_SELFTEST -eq '1') {
    $dir=Join-Path ([IO.Path]::GetTempPath()) ('PowerArena-test-'+[guid]::NewGuid())
    New-Item -ItemType Directory -Path $dir | Out-Null
    try {
        $f=Join-Path $dir $fileName
        [IO.File]::WriteAllText($f,('"PowerArena"'+"`n"+'"uri" "http://10.0.0.9:8787/gsi/secondary"'+"`n"+'"token" "'+('a'*64)+'"'))
        $c=Read-Config $f
        if ($c.uri -ne 'http://10.0.0.9:8787/test/secondary' -or $c.token.Length -ne 64){throw 'Bad config parser'}
        $s=New-State
        $j=$s|ConvertTo-Json -Depth 6|ConvertFrom-Json
        if ($j.stats.Count -ne 2 -or $j.stats[1].Count -ne 4){throw 'Bad stats serialization'}
        [IO.File]::WriteAllText($f,('"uri" "http://8.8.8.8:8787/gsi/primary"'+"`n"+'"token" "'+('a'*64)+'"'))
        $rejected=$false;try{Read-Config $f|Out-Null}catch{$rejected=$true}
        if (!$rejected){throw 'Public address accepted'}
        Write-Host 'PowerArena simulator self-test passed.'
    } finally {Remove-Item -LiteralPath $dir -Recurse -Force}
    return
}
try {
    $path=$env:POWERA_TEST_CFG
    if (!$path) {$path=Find-Config}
    $connection=Read-Config $path
    $state=New-State
    Write-Host "`nPowerArena animation test | $($connection.hostIp) | $($connection.slot)" -ForegroundColor Cyan
    Write-Host 'Open TV settings > PC animation test. Real GSI is ignored in this mode.'
    Write-Host 'Read-only config; no CS2 or lighting files will be modified.'
    Show-Help
    while ($true) {
        $cmd=(Read-Host 'Arena').Trim()
        if (!$cmd){continue}
        $a=$cmd -split '\s+'
        $op=$a[0].ToLowerInvariant()
        try {
            if ($op -eq 'quit') {$state=New-State;Send-State;break}
            elseif ($op -eq 'help'){Show-Help;continue}
            elseif ($op -in $scenes){$state.scene=$op}
            elseif ($op -eq 'score' -and $a.Count -eq 3){$ct=Number-InRange $a[1] 250;$t=Number-InRange $a[2] 250;$state.ct=$ct;$state.t=$t}
            elseif ($op -eq 'round' -and $a.Count -eq 2){$state.round=Number-InRange $a[1] 250}
            elseif ($op -eq 'side' -and $a.Count -eq 2 -and $a[1] -in @('CT','T')){$state.team=$a[1].ToUpperInvariant()}
            elseif ($op -eq 'map' -and $a.Count -eq 2 -and $a[1] -match '^[a-zA-Z0-9_]{1,48}$'){$state.map=$a[1]}
            elseif ($op -eq 'ct+'){$state.ct=[Math]::Min(250,$state.ct+1)}
            elseif ($op -eq 't+'){$state.t=[Math]::Min(250,$state.t+1)}
            elseif ($op -eq 'mvp' -and $a.Count -eq 2){$state.mvp=Number-InRange $a[1] 2}
            elseif ($op -eq 'stats' -and $a.Count -eq 6 -and $a[1] -in @('1','2')){
                $v=@();for($i=2;$i -lt 6;$i++){$v+=Number-InRange $a[$i] 9999};$state.stats[[int]$a[1]-1]=$v
            }
            elseif ($op -eq 'reset'){$state=New-State}
            elseif ($op -eq 'replay'){}
            elseif ($op -eq 'auto'){
                $state=New-State;$state.ct=8;$state.t=7;$state.round=16;$state.stats=@((18,9,5,2),(14,11,7,1))
                foreach($s in $scenes){
                    $state.scene=$s;$state.mvp=0
                    if($s -eq 'round_win'){$state.ct=9;$state.mvp=1}
                    if($s -eq 'round_loss'){$state.t=8}
                    if($s -eq 'intermission'){$state.team='T'}
                    if($s -eq 'match_win'){$state.ct=10;$state.t=13}
                    if($s -eq 'match_loss'){$state.ct=13;$state.t=10}
                    if($s -eq 'match_draw'){$state.ct=12;$state.t=12}
                    Send-State;Start-Sleep -Seconds 3
                };continue
            } else {Write-Host 'Unknown or invalid command. Type help.' -ForegroundColor Yellow;continue}
            Send-State
        } catch {Write-Host $_.Exception.Message -ForegroundColor Yellow}
    }
} catch {Write-Host $_.Exception.Message -ForegroundColor Red;exit 1}
