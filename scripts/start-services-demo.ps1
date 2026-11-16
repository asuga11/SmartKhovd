param(
    [string]$MySqlBin = 'C:\Program Files\MySQL\MySQL Server 8.0\bin',
    [string]$Java = 'C:\Program Files\Java\jdk-21\bin\java.exe'
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
$demoRoot = Join-Path $projectRoot 'backend\target\services-demo'
$dataRoot = Join-Path $demoRoot 'mysql'
$jar = Join-Path $projectRoot 'backend\target\backend-0.0.1-SNAPSHOT.jar'
if (!(Test-Path -LiteralPath $jar)) { throw 'Build the backend JAR before starting the demo.' }
foreach ($port in @(13317,18080,15173)) {
    if (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue) { throw "Port $port is already in use. Existing services were left running." }
}
New-Item -ItemType Directory -Path $demoRoot -Force | Out-Null
$mysqld = Join-Path $MySqlBin 'mysqld.exe'
$mysql = Join-Path $MySqlBin 'mysql.exe'
if (!(Test-Path -LiteralPath (Join-Path $dataRoot 'mysql'))) {
    & $mysqld --no-defaults --initialize-insecure "--datadir=$dataRoot" --console 2>&1 | Out-File (Join-Path $demoRoot 'mysql-init.log')
    if ($LASTEXITCODE -ne 0) { throw 'Could not initialize the isolated demo database.' }
}
$taskMysql = $null; $taskBackend = $null; $taskFrontend = $null
try {
    $taskMysql = Start-Process -FilePath $mysqld -ArgumentList '--no-defaults',"--datadir=$dataRoot",'--port=13317','--bind-address=127.0.0.1','--mysqlx=0','--console' -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $demoRoot 'mysql.out.log') -RedirectStandardError (Join-Path $demoRoot 'mysql.err.log')
    $ready = $false
    for ($attempt=0; $attempt -lt 60; $attempt++) {
        & $mysql --no-defaults --host=127.0.0.1 --port=13317 --user=root --execute='CREATE DATABASE IF NOT EXISTS erp_services_demo CHARACTER SET utf8mb4' 2>$null
        if ($LASTEXITCODE -eq 0) { $ready=$true; break }
        Start-Sleep -Milliseconds 500
    }
    if (!$ready) { throw 'The isolated MySQL instance did not become ready.' }
    $env:DB_URL='jdbc:mysql://127.0.0.1:13317/erp_services_demo?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
    $env:DB_USERNAME='root'; $env:DB_PASSWORD=''
    $env:JWT_ACCESS_SECRET=[Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
    $env:JWT_REFRESH_SECRET=[Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
    $env:ADMIN_USERNAME='services_demo_admin'
    $env:ADMIN_PASSWORD=[Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(24))
    $env:APP_ALLOWED_HOSTS='localhost,127.0.0.1'
    $env:CORS_ALLOWED_ORIGINS='http://localhost:15173,http://127.0.0.1:15173'
    $env:APP_REMINDERS_ENABLED='true'; $env:APP_REMINDERS_DELAY_MS='10000'
    $taskBackend = Start-Process -FilePath $Java -ArgumentList '-jar',$jar,'--spring.profiles.active=prod','--server.port=18080','--app.reminders.initial-delay-ms=1000',"--app.upload.dir=$demoRoot/uploads/jobs","--app.upload.workspace-dir=$demoRoot/uploads/workspaces" -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $demoRoot 'backend.out.log') -RedirectStandardError (Join-Path $demoRoot 'backend.err.log')
    $ready=$false
    for ($attempt=0; $attempt -lt 120; $attempt++) {
        try { if ((Invoke-RestMethod 'http://127.0.0.1:18080/actuator/health').status -eq 'UP') { $ready=$true; break } } catch {}
        if ($taskBackend.HasExited) { throw 'Demo backend exited; inspect backend logs.' }
        Start-Sleep -Milliseconds 500
    }
    if (!$ready) { throw 'Demo backend did not become ready.' }
    $base='http://127.0.0.1:18080/api/v1'
    foreach ($name in @('director','worker','supporter')) {
        $email="$name-services@example.test"
        try {
            $null=Invoke-RestMethod "$base/auth/register" -Method Post -ContentType 'application/json' -Body (@{fullName="Demo $name";email=$email;password='DemoServices123!'} | ConvertTo-Json)
        } catch { if ($_.Exception.Response.StatusCode.value__ -ne 409) { throw } }
    }
    $seed=@'
INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) SELECT '11111111-1111-4111-8111-111111111111','Сервисийн туршилт','services-demo','ORGANIZATION','' WHERE NOT EXISTS (SELECT 1 FROM ten_tenants WHERE slug='services-demo');
INSERT INTO iam_memberships(user_id,tenant_id,role,status,work_role) SELECT u.id,t.id,'ORG_MEMBER','ACTIVE',CASE WHEN u.email='director-services@example.test' THEN 'DIRECTOR' WHEN u.email='supporter-services@example.test' THEN 'SUPPORTER' ELSE 'WORKER' END FROM users u JOIN ten_tenants t ON t.slug='services-demo' WHERE u.email IN ('director-services@example.test','worker-services@example.test','supporter-services@example.test') AND NOT EXISTS (SELECT 1 FROM iam_memberships m WHERE m.user_id=u.id AND m.tenant_id=t.id);
'@
    $seed | & $mysql --no-defaults --host=127.0.0.1 --port=13317 --user=root --default-character-set=utf8mb4 erp_services_demo
    if ($LASTEXITCODE -ne 0) { throw 'Demo seed failed.' }
    $director=(Invoke-RestMethod "$base/auth/erp/login" -Method Post -ContentType 'application/json' -Body '{"username":"director-services@example.test","password":"DemoServices123!"}').data
    $worker=(Invoke-RestMethod "$base/auth/erp/login" -Method Post -ContentType 'application/json' -Body '{"username":"worker-services@example.test","password":"DemoServices123!"}').data
    $tenant=(Invoke-RestMethod "$base/auth/workspaces" -Headers @{Authorization="Bearer $($director.accessToken)"}).data | Where-Object slug -eq 'services-demo'
    $headers=@{Authorization="Bearer $($director.accessToken)";'X-Workspace-ID'=[string]$tenant.id}
    $existing=(Invoke-RestMethod "$base/jobs" -Headers $headers).data
    if (!$existing) {
        foreach ($offset in @(-1,1)) {
            $null=Invoke-RestMethod "$base/jobs" -Method Post -Headers $headers -ContentType 'application/json' -Body (@{title=($(if ($offset -lt 0) {'Хугацаа хэтэрсэн туршилтын ажил'} else {'Маргааш дуусгах туршилтын ажил'}));assignedTo=$worker.user.id;dueDate=(Get-Date).AddDays($offset).ToString('yyyy-MM-dd')} | ConvertTo-Json)
        }
    }
    $env:VITE_API_URL='http://127.0.0.1:18080/api/v1'
    $taskFrontend=Start-Process -FilePath (Get-Command node.exe).Source -ArgumentList 'node_modules/vite/bin/vite.js','--host','127.0.0.1','--port','15173','--strictPort' -WorkingDirectory (Join-Path $projectRoot 'ajil') -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $demoRoot 'frontend.out.log') -RedirectStandardError (Join-Path $demoRoot 'frontend.err.log')
    Write-Output 'Demo running: http://127.0.0.1:15173/#erp/login'
    Write-Output 'Demo accounts: worker-services@example.test / director-services@example.test; password: DemoServices123!'
    Write-Output 'Only the isolated erp_services_demo database is used. Stop this script to stop its three processes.'
    while (!$taskBackend.HasExited -and !$taskFrontend.HasExited -and !$taskMysql.HasExited) { Start-Sleep -Seconds 2 }
    throw 'A demo process exited; inspect the service-demo logs.'
} finally {
    foreach ($process in @($taskFrontend,$taskBackend)) { if ($process -and !$process.HasExited) { Stop-Process -Id $process.Id } }
    if ($taskMysql -and !$taskMysql.HasExited) { & (Join-Path $MySqlBin 'mysqladmin.exe') --no-defaults --host=127.0.0.1 --port=13317 --user=root shutdown }
}
