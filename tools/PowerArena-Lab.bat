@echo off
setlocal
set "POWERA_TEST_FILE=%~f0"
set "POWERA_TEST_CFG=%~1"
powershell.exe -NoLogo -NoProfile -STA -Command "$s=[IO.File]::ReadAllText($env:POWERA_TEST_FILE); & ([ScriptBlock]::Create($s.Substring($s.LastIndexOf('# POWERA_PS_START'))))"
set "POWERA_RC=%ERRORLEVEL%"
if not "%POWERA_RC%"=="0" if not "%POWERA_SELFTEST%"=="1" pause
exit /b %POWERA_RC%
# POWERA_PS_START
$ErrorActionPreference = 'Stop'
$fileName = 'gamestate_integration_powerarena.cfg'
function Find-Config {
    param([switch]$Quiet)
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
    if ($Quiet) { return $null }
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
        Add-Type -AssemblyName System.Windows.Forms
        Add-Type -AssemblyName System.Drawing
        $probe=New-Object System.Windows.Forms.Form; $probe.Dispose()
        Write-Host 'PowerArena lab parser, JSON and WinForms self-test passed.'
    } finally {Remove-Item -LiteralPath $dir -Recurse -Force}
}
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.Net.Http
[Windows.Forms.Application]::EnableVisualStyles()
$script:connection=$null
$script:pending=$null
$script:sent=0
$script:failures=0
$script:mode=''
$script:autoIndex=0
$script:nextSend=[datetime]::UtcNow
$script:closing=$false
$handler=New-Object Net.Http.HttpClientHandler
$handler.AllowAutoRedirect=$false;$handler.UseProxy=$false
$client=New-Object Net.Http.HttpClient($handler)
$client.Timeout=[TimeSpan]::FromSeconds(3)
$form=New-Object Windows.Forms.Form
$form.Text='PowerArena | Animation Laboratory'
$form.StartPosition='CenterScreen'
$form.Size=New-Object Drawing.Size(970,750)
$form.MinimumSize=New-Object Drawing.Size(970,750)
$form.BackColor=[Drawing.Color]::FromArgb(15,23,36)
$form.ForeColor=[Drawing.Color]::White
$form.Font=New-Object Drawing.Font('Segoe UI',10)
function Add-Control($parent,$control,[int]$x,[int]$y,[int]$w,[int]$h){
    $control.Location=New-Object Drawing.Point($x,$y);$control.Size=New-Object Drawing.Size($w,$h)
    $parent.Controls.Add($control)
}
function Label($parent,[string]$text,[int]$x,[int]$y,[int]$w,[int]$h){
    $c=New-Object Windows.Forms.Label;$c.Text=$text;Add-Control $parent $c $x $y $w $h;return $c
}
function Button($parent,[string]$text,[int]$x,[int]$y,[int]$w,[int]$h,[scriptblock]$action){
    $c=New-Object Windows.Forms.Button;$c.Text=$text;$c.FlatStyle='Flat';$c.BackColor=[Drawing.Color]::FromArgb(35,49,69)
    $c.ForeColor=[Drawing.Color]::White;$c.Add_Click($action);Add-Control $parent $c $x $y $w $h;return $c
}
function Num($parent,[int]$x,[int]$y,[int]$max,[int]$value){
    $c=New-Object Windows.Forms.NumericUpDown;$c.Maximum=$max;$c.Value=$value;Add-Control $parent $c $x $y 85 30;return $c
}
function Combo($parent,[int]$x,[int]$y,[int]$w,[string[]]$items){
    $c=New-Object Windows.Forms.ComboBox;$c.DropDownStyle='DropDownList';$c.Items.AddRange($items);$c.SelectedIndex=0;Add-Control $parent $c $x $y $w 32;return $c
}
$heading=Label $form 'POWERARENA  /  ANIMATION LAB' 24 17 850 42
$heading.Font=New-Object Drawing.Font('Segoe UI',20,[Drawing.FontStyle]::Bold)
$null=Label $form 'On the TV, open Settings > PC animation test. CS2 does not need to run.' 26 63 890 27
$status=Label $form 'No configuration loaded.' 26 96 820 31
$status.ForeColor=[Drawing.Color]::LightSkyBlue
$null=Button $form 'Find / select config' 742 91 175 34 {
    if($script:pending){return}
    $dlg=New-Object Windows.Forms.OpenFileDialog
    $dlg.Filter='PowerArena GSI|gamestate_integration_powerarena.cfg'
    $dlg.FileName=$fileName
    if($dlg.ShowDialog() -eq 'OK'){try{$script:connection=Read-Config $dlg.FileName;$status.Text="Ready: $($script:connection.hostIp) / $($script:connection.slot)"}catch{$status.Text=$_.Exception.Message}}
    $dlg.Dispose()
}
$null=Label $form 'CT score' 26 141 85 23; $ct=Num $form 26 164 250 8
$null=Label $form 'T score' 126 141 85 23; $ts=Num $form 126 164 250 7
$null=Label $form 'Round' 226 141 85 23; $round=Num $form 226 164 250 16
$null=Label $form 'Your side' 326 141 100 23;$side=Combo $form 326 164 100 @('CT','T')
$null=Label $form 'Map' 445 141 145 23;$map=Combo $form 445 164 200 @('de_mirage','de_dust2','de_ancient','de_inferno','de_nuke','de_anubis','de_vertigo','de_overpass','de_train','de_cache','unknown')
$null=Label $form 'MVP' 665 141 100 23;$mvp=Combo $form 665 164 165 @('None','Player 1','Player 2')
$scene=Combo $form 26 224 250 $scenes
$null=Label $form 'Current scene' 26 200 250 23
$null=Label $form 'KILLS       DEATHS      ASSISTS      MVP' 26 368 550 23
$stats=@()
$null=Label $form 'PRIMARY WEAPON          SECONDARY WEAPON' 515 368 400 23
$primaries=@('weapon_ak47','weapon_m4a1','weapon_m4a1_silencer','weapon_awp','weapon_ssg08','weapon_famas','weapon_galilar','weapon_mp9','weapon_mac10','none')
$secondaries=@('weapon_glock','weapon_usp_silencer','weapon_hkp2000','weapon_deagle','weapon_p250','weapon_tec9','weapon_fiveseven','none')
$kits=@()
for($i=0;$i -lt 2;$i++){
    $y=400+$i*43
    $null=Label $form "P$($i+1)" 26 $y 35 25
    $row=@()
    for($j=0;$j -lt 4;$j++){$row+=Num $form (64+$j*100) $y 9999 $(if($j -eq 0){18-$i*4}elseif($j -eq 1){9+$i*2}elseif($j -eq 2){5+$i}else{2-$i})}
    $stats+=, $row
    $a=Combo $form 515 $y 180 $primaries;$b=Combo $form 705 $y 210 $secondaries
    if($i -eq 1){$a.SelectedIndex=3;$b.SelectedIndex=3}
    $kits+=,@($a,$b)
}
$log=New-Object Windows.Forms.TextBox;$log.Multiline=$true;$log.ReadOnly=$true;$log.ScrollBars='Vertical';$log.BackColor=[Drawing.Color]::FromArgb(9,15,25);$log.ForeColor=[Drawing.Color]::Gainsboro
Add-Control $form $log 26 536 891 150
function Log([string]$message){
    if($log.TextLength -gt 12000){$log.Clear()}
    $log.AppendText("[$([datetime]::Now.ToString('HH:mm:ss'))] $message`r`n")
}
function Send-Lab {
    if($script:pending){return}
    if(!$script:connection){$status.Text='Select a PowerArena GSI config first.';return}
    $v=@();foreach($r in $stats){$a=@();foreach($n in $r){$a+=[int]$n.Value};$v+=,$a}
    $kitValues=@();foreach($k in $kits){$kitValues+=,@([string]$k[0].SelectedItem,[string]$k[1].SelectedItem)}
    $body=@{loadouts=$kitValues;scene=[string]$scene.SelectedItem;ct=[int]$ct.Value;t=[int]$ts.Value;round=[int]$round.Value;
        team=[string]$side.SelectedItem;map=[string]$map.SelectedItem;mvp=$mvp.SelectedIndex;stats=$v;token=$script:connection.token}
    $content=New-Object Net.Http.StringContent(($body|ConvertTo-Json -Depth 6 -Compress),[Text.Encoding]::UTF8,'application/json')
    try{$script:pending=@{task=$client.PostAsync($script:connection.uri,$content);content=$content;watch=[Diagnostics.Stopwatch]::StartNew();scene=$body.scene}}
    catch{$content.Dispose();$status.Text='Unable to send request.'}
}
$null=Button $form 'Send / replay' 294 222 155 35 {Send-Lab}
$null=Button $form 'CT +1' 469 222 95 35 {if($ct.Value -lt 250){$ct.Value++};Send-Lab}
$null=Button $form 'T +1' 574 222 95 35 {if($ts.Value -lt 250){$ts.Value++};Send-Lab}
$null=Button $form 'Next round' 679 222 130 35 {if($round.Value -lt 250){$round.Value++};$scene.SelectedItem='freeze';Send-Lab}
for($i=0;$i -lt [Math]::Min(14,$scenes.Count);$i++){
    $name=$scenes[$i];$x=26+($i%7)*127;$y=271+[Math]::Floor($i/7)*42
    $b=Button $form ($name.Replace('_',' ')) $x $y 120 36 {$scene.SelectedItem=$this.Tag;Send-Lab};$b.Tag=$name
}
$null=Button $form 'Auto showcase' 26 486 150 35 {$script:mode='auto';$script:autoIndex=0;$script:nextSend=[datetime]::UtcNow;Log 'Auto showcase started.'}
$null=Button $form 'Stress test (30s)' 188 486 170 35 {$script:mode='stress';$script:autoIndex=0;$script:stressEnd=[datetime]::UtcNow.AddSeconds(30);$script:nextSend=[datetime]::UtcNow;Log 'Stress testing receiver at up to 4 requests/sec.'}
$null=Button $form 'Stop sequence' 370 486 150 35 {$script:mode='';Log 'Sequence stopped.'}
$null=Button $form 'Reset to idle' 532 486 150 35 {$script:mode='';$ct.Value=0;$ts.Value=0;$round.Value=1;$mvp.SelectedIndex=0;$scene.SelectedItem='idle';Send-Lab}
$null=Button $form 'Full match' 694 486 160 35 {
    $script:mode='match';$script:autoIndex=0;$script:nextSend=[datetime]::UtcNow;Log 'Full synthetic match started.'
}
$timer=New-Object Windows.Forms.Timer;$timer.Interval=75
$timer.Add_Tick({
    if($script:pending -and $script:pending.task.IsCompleted){
        $p=$script:pending;$script:pending=$null
        try{
            $resp=$p.task.GetAwaiter().GetResult();try{
                if([int]$resp.StatusCode -eq 200){$script:sent++;$status.Text="Accepted $($script:sent) | Failed $($script:failures) | HTTP $($p.watch.ElapsedMilliseconds) ms | $($p.scene)"}
                else{$script:failures++;$status.Text="HTTP $([int]$resp.StatusCode) - enable TV test mode / check pairing";Log $status.Text;$script:mode=''}
            }finally{$resp.Dispose()}
        }catch{$script:failures++;$status.Text='Connection failed or timed out.';Log $status.Text;$script:mode=''}
        finally{$p.content.Dispose()}
    }
    if($script:pending -or !$script:mode -or [datetime]::UtcNow -lt $script:nextSend){return}
    if($script:mode -eq 'stress' -and [datetime]::UtcNow -ge $script:stressEnd){$script:mode='';Log "Stress complete: $script:sent accepted / $script:failures failed (session totals).";return}
    if($script:mode -eq 'auto' -and $script:autoIndex -ge $scenes.Count){$script:mode='';Log 'Showcase complete.';return}
    if($script:mode -eq 'match'){
        # Twenty-one rounds, 13 CT wins and 8 T wins. Step through freeze / live / result.
        $winners='CCTCTCCTCTCCTCTCCTTCC'
        $i=$script:autoIndex
        if($i -eq 0){$ct.Value=0;$ts.Value=0;$round.Value=1;$side.SelectedIndex=0;$scene.SelectedItem='idle'}
        elseif($i -le $winners.Length*3){
            $r=[int][Math]::Floor(($i-1)/3);$phase=($i-1)%3;$round.Value=$r+1
            if($phase -eq 0){$scene.SelectedItem='freeze'}
            elseif($phase -eq 1){$scene.SelectedItem='live'}
            elseif($winners[$r] -eq 'C'){$ct.Value++;$scene.SelectedItem='round_win'}
            else{$ts.Value++;$scene.SelectedItem='round_loss'}
        }elseif($i -eq ($winners.Length*3+1)){$scene.SelectedItem='match_win'}
        else{$script:mode='';Log 'Full match complete.';return}
        $mvp.SelectedIndex=0;$script:autoIndex++;Send-Lab;$script:nextSend=[datetime]::UtcNow.AddMilliseconds(900);return
    }
    $i=$script:autoIndex%$scenes.Count;$scene.SelectedIndex=$i;$mvp.SelectedIndex=0
    if($script:mode -eq 'auto'){
        $ct.Value=8;$ts.Value=7;$round.Value=16;$side.SelectedIndex=0
        if($scene.SelectedItem -eq 'round_win'){$ct.Value=9;$mvp.SelectedIndex=1}
        if($scene.SelectedItem -eq 'round_loss'){$ts.Value=8}
        if($scene.SelectedItem -eq 'intermission'){$side.SelectedIndex=1}
        if($scene.SelectedItem -eq 'match_win'){$ct.Value=13}
        if($scene.SelectedItem -eq 'match_loss'){$ts.Value=13}
        if($scene.SelectedItem -eq 'match_draw'){$ct.Value=12;$ts.Value=12}
    }
    $script:autoIndex++;Send-Lab
    $script:nextSend=[datetime]::UtcNow.AddMilliseconds($(if($script:mode -eq 'stress'){250}else{2800}))
})
$form.Add_FormClosed({$timer.Stop();$timer.Dispose();$client.CancelPendingRequests();$client.Dispose()})
if($env:POWERA_SELFTEST -eq '1'){
    if($form.Controls.Count -lt 30 -or $stats.Count -ne 2 -or $stats[0].Count -ne 4 -or $kits.Count -ne 2){throw 'GUI construction failed'}
    $timer.Dispose();$client.Dispose();$form.Dispose();Write-Host 'Full GUI construction passed.';return
}
# Keep GUI accessible even if config missing.
try{
    $path=$env:POWERA_TEST_CFG
    if(!$path){$path=Find-Config -Quiet}
    if($path){$script:connection=Read-Config $path;$status.Text="Ready: $($script:connection.hostIp) / $($script:connection.slot)"}
}catch{$status.Text='Use Find / select config to load your PowerArena cfg.'}
Log 'Real game updates are ignored only while TV PC animation test mode is armed.'
$timer.Start();[void]$form.ShowDialog()
