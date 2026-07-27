$env:JAVA_HOME="D:\tool\env\jdk\jdk-17_windows-x64_bin"
$env:Path="$env:JAVA_HOME\bin;" + $env:Path
Write-Host "当前终端已切换至 Java 17!" -ForegroundColor Green