param([int]$Port=18081,[int]$DbPort=13387)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
foreach($bin in 'java','mysqld','mysqladmin'){Get-Command $bin -ErrorAction Stop|Out-Null}
if(!(Test-Path platform.jar)){throw 'Build first with build.ps1 or use the release folder.'}
foreach($n in $Port,$DbPort){
 $check=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,$n)
 try{$check.Start()}finally{$check.Stop()}
}
$homeDir=(New-Item -Type Directory -Force ".local/session-$([guid]::NewGuid())").FullName
$data="$homeDir/data"
$env:DB_PASSWORD=[guid]::NewGuid().ToString('N')+'Aa1!'
$env:DB_USER='root'
$env:DB_HOST='127.0.0.1'
$env:DB_NAME='car_class_demo'
$env:DB_PORT="$DbPort"
$env:SERVER_PORT="$Port"
$env:SERVER_ADDRESS='127.0.0.1'
$env:REDIS_PORT='16387'
$env:MINIO_ENDPOINT='http://127.0.0.1:19090'
$env:VERIFY_URL="http://127.0.0.1:$Port/verify"
$env:JWT_SECRET=[guid]::NewGuid().ToString('N')+[guid]::NewGuid().ToString('N')
$init="$homeDir/init.sql"
Write-Host "Initializing isolated MySQL on loopback port $DbPort ..."
mysqld --no-defaults --initialize-insecure "--datadir=$data" --console
if($LASTEXITCODE){throw 'MySQL initialization failed'}
"ALTER USER 'root'@'localhost' IDENTIFIED BY '$env:DB_PASSWORD';" | Set-Content -Encoding ascii $init
try {
 $db=Start-Process mysqld -ArgumentList "--no-defaults --datadir=`"$data`" --init-file=`"$init`" --mysqlx=OFF --bind-address=127.0.0.1 --port=$DbPort --console" -WindowStyle Hidden -RedirectStandardError "$homeDir/mysql.log" -PassThru
 $env:MYSQL_PWD=$env:DB_PASSWORD
 $ready=$false
 for($i=0;$i -lt 15;$i++){
  Start-Sleep -Milliseconds 1000
  if($db.HasExited){throw "See $homeDir/mysql.log"}
  mysqladmin --no-defaults --host=127.0.0.1 "--port=$DbPort" --user=root --connect-timeout=2 status 2>&1 | Out-Null
  if(!$LASTEXITCODE){$ready=$true;break}
 }
 if(!$ready){throw 'Database not ready'}
 Remove-Item -LiteralPath $init
 Write-Host "After 'Started CarVerifyApplication' open http://127.0.0.1:$Port/login  inspector / 123456"
 Write-Host 'Use Ctrl+C to end this disposable session. Attachments require the full deployment.'
 java -jar platform.jar
} finally {
 if($db -and !$db.HasExited -and $ready){mysqladmin --no-defaults --host=127.0.0.1 "--port=$DbPort" --user=root --connect-timeout=2 shutdown}
 if($db -and !$db.HasExited -and !$db.WaitForExit(5000)){$db.Kill()}
 if(Test-Path $init){Remove-Item -LiteralPath $init}
}

