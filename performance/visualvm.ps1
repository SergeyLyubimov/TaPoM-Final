param(
    [string]$VisualVM = 'visualvm.exe',
    [string]$Jdk = $env:JAVA_HOME
)
$ErrorActionPreference = 'Stop'
Set-Location "$PSScriptRoot/.."
if (!$Jdk) { throw 'Specify -Jdk with a JDK 21 directory' }
$exe = (Get-Command $VisualVM).Source
$jar = 'target/review-parser-1.0.0.jar'
if (!(Test-Path $jar)) { throw 'Run mvn verify first' }
$run = "target/profile-$(Get-Date -Format yyyyMMdd-HHmmss)"
New-Item -ItemType Directory -Path $run | Out-Null
$options = @('-Xms128m','-Xmx256m','-XX:+UseG1GC','-XX:ActiveProcessorCount=4',
    "-Xlog:gc:file=$run/gc.txt:timemillis",
    "-XX:StartFlightRecording=filename=$run/parser.jfr,settings=profile,dumponexit=true",
    '-jar',$jar,'--management.tracing.sampling.probability=1','--server.address=127.0.0.1','--server.port=18672',
    '--app.seed.enabled=false','--spring.h2.console.enabled=false','--management.server.port=18674')
$app = Start-Process -FilePath "$Jdk/bin/java.exe" -ArgumentList $options -PassThru -WindowStyle Hidden -RedirectStandardOutput "$run/app.log" -RedirectStandardError "$run/error.log"
Write-Output "JVM PID $($app.Id) / $run"
Start-Sleep 3
if ($app.HasExited) { throw "See $run/error.log" }
& $exe --jdkhome $Jdk --openpid $app.Id
