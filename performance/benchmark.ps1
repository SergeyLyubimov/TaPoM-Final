$ErrorActionPreference = 'Stop'
Set-Location "$PSScriptRoot/.."
mvn -Pjmh test-compile dependency:build-classpath "-Dmdep.outputFile=target/jmh-cp.txt" "-DincludeScope=test"
if ($LASTEXITCODE) { throw 'Maven failed' }
$cp = Get-Content target/jmh-cp.txt -Raw
java -cp "target/test-classes;target/classes;$cp" org.openjdk.jmh.Main ParsingBenchmark -foe true -prof gc -rf csv -rff target/jmh.csv -jvmArgs "-Xms256m -Xmx512m -XX:ActiveProcessorCount=4"
if ($LASTEXITCODE) { throw 'JMH failed' }

