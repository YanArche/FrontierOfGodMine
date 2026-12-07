
param(
    [ValidateRange(45,180)][int]$Seconds=60,
    [switch]$RotateCamera,
    [Parameter(Mandatory)][string]$Adb,
    [string]$Label='unlabeled'
)
$ErrorActionPreference='Stop'
$pkg='win.noboredgames.woidwatch.debug'
function A([Parameter(ValueFromRemainingArguments)]$a) { & $Adb -d @a }
function InGame {
    $activity = (A shell dumpsys activity activities | Select-String 'topResumedActivity.*win\.noboredgames\.woidwatch\.debug.*MainActivity')
    $locked = (A shell dumpsys window policy | Select-String 'inputRestricted=true')
    return (($null -ne $activity) -and ($null -eq $locked))
}
function OrientationSize {
    $line = (A shell dumpsys input | Select-String 'Viewport INTERNAL: displayId=0,.*logicalFrame=.*isActive=\[1\]' | Select-Object -First 1).Line
    if ($line -notmatch 'logicalFrame=\[0,\s*0,\s*(\d+),\s*(\d+)\]') { throw 'Cannot determine actual touch viewport' }
    $w=[int]$Matches[1];$h=[int]$Matches[2]
    if($w -lt $h){throw 'Expected landscape for matched camera trace'}
    return @($w,$h)
}
function Thermal {
    $v=(A shell dumpsys thermalservice | Select-String 'Thermal Status:\s*(\d+)' | Select-Object -First 1).Line
    if($v -match 'Thermal Status:\s*(\d+)'){return [int]$Matches[1]}
    return $null
}
if(!(InGame)){throw 'Minecraft is not the active screen'}
$ly=((A shell dumpsys SurfaceFlinger --list)|ForEach-Object{
    if($_ -match '(SurfaceView\[win\.noboredgames\.woidwatch\.debug[^\]]+\]\(BLAST\)#\d+)'){ $Matches[1] }
}|Select-Object -First 1)
if(!$ly){throw 'Minecraft BLAST layer unavailable'}
if($RotateCamera){
    $w,$h=OrientationSize
    $x1=[int]($w*1210/2400);$x2=[int]($w*1280/2400);$y=[int]($h*610/1080)
}
$points=[Collections.Generic.HashSet[Int64]]::new()
$start=[DateTime]::UtcNow; $end=$start.AddSeconds($Seconds); $i=0
$floor=$null; $minMem=[int]::MaxValue; $abort=$null
$thermalStart=Thermal
do {
    if(!(InGame)){ $abort='Minecraft no longer active'; break }
    $mem=(A shell cat /proc/meminfo | Select-String '^MemAvailable:\s*(\d+)').Line
    if($mem -match '^MemAvailable:\s*(\d+)'){
        $free=[int]$Matches[1]; $minMem=[Math]::Min($free,$minMem)
        if($free -lt 490000){$abort='Low available RAM'; break}
    }
    if(A shell dumpsys audio | Select-String 'state:started.+USAGE_MEDIA.+mutedState:none'){$abort='Other media resumed'; break}
    if($RotateCamera -and $i%4 -eq 1){ A shell input swipe $x1 $y $x2 $y 450 | Out-Null }
    if($RotateCamera -and $i%4 -eq 3){ A shell input swipe $x2 $y $x1 $y 450 | Out-Null }
    $r=A shell "dumpsys SurfaceFlinger --latency '$ly'"
    $frames=@($r|ForEach-Object {
        if($_ -match '^\s*[0-9]+\s+([0-9]+)\s+[0-9]+\s*$'){
            $t=[int64]$Matches[1]; if($t -gt 0 -and $t -lt [int64]::MaxValue){ $t }
        }
    })
    if($null -eq $floor -and $frames.Count){ $floor=[int64]($frames|Measure-Object -Maximum).Maximum }
    foreach($t in $frames){if($null -ne $floor -and $t -gt $floor){[void]$points.Add($t)}}
    $i++; Start-Sleep -Milliseconds 750
}while([DateTime]::UtcNow -lt $end)
if($abort){throw $abort}
$samples=@($points|Sort-Object)
if($samples.Count -le 3){throw 'Insufficient frame samples'}
$duration=($samples[-1]-$samples[0])/1e9
if($duration -lt $Seconds*.85){throw 'Sampled presentation times do not span the intended interval'}
$intervals=@(for($j=1;$j -lt $samples.Count;$j++){($samples[$j]-$samples[$j-1])/1e6})
$distribution=@($intervals | Sort-Object)
$windows=@{}
foreach($t in $samples){
    $bucket=[int][Math]::Floor(($t-$samples[0])/5e9)
    $windows[$bucket]=1+$windows[$bucket]
}
$fullWindows=@(for($j=0; $j -lt [int][Math]::Floor($duration/5);$j++){ [Math]::Round($windows[$j]/5,1) })
[ordered]@{
    label=$Label; mode=if($RotateCamera){'camera only'}else{'stationary'};
    samples=$samples.Count; duration_s=[Math]::Round($duration,2);
    avg_fps=[Math]::Round(($samples.Count-1)/$duration,2);
    p95_ms=[Math]::Round($distribution[[int][Math]::Floor(.95*($distribution.Count-1))],1);
    p99_ms=[Math]::Round($distribution[[int][Math]::Floor(.99*($distribution.Count-1))],1);
    longest_ms=[Math]::Round($distribution[-1],1);
    fps_per_5s=$fullWindows; min_available_kib=$minMem;
    thermal_start=$thermalStart; thermal_end=Thermal
}|ConvertTo-Json -Compress
