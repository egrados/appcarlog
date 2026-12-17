<#
.SYNOPSIS
  Prueba los scripts SQL de Supabase (supabase/migrations) contra un Postgres 17 local.

.DESCRIPTION
  1. Descarga (una sola vez) los binarios portables de PostgreSQL 17 y el driver JDBC en
     %TEMP%\carlog-pg. No instala nada en el sistema.
  2. Crea una base de datos temporal, simula lo que Supabase ya trae (roles y esquemas auth y
     storage), aplica las migraciones y ejecuta supabase/tests/*.sql.
  3. Detiene y borra la base temporal.

  Uso (desde la raíz del repositorio):   powershell -File tools\run_sql_tests.ps1
  Termina con código 0 si todo pasa.
#>
$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$work = Join-Path $env:TEMP 'carlog-pg'
$pgVersion = '17.11.0'
$jdbcVersion = '42.7.13'
$port = 54329
$java = 'C:\Program Files\Android\Android Studio\jbr\bin\java.exe'
if (-not (Test-Path $java)) { $java = (Get-Command java -ErrorAction Stop).Source }

New-Item -ItemType Directory -Force $work | Out-Null

# --- Binarios de PostgreSQL (io.zonky.test.postgres) y driver JDBC ------------------------
$pgBin = Join-Path $work 'bin\pg_ctl.exe'
if (-not (Test-Path $pgBin)) {
    Write-Host 'Descargando PostgreSQL portable (una sola vez)...'
    $jar = Join-Path $work 'pg.zip'
    $url = "https://repo.maven.apache.org/maven2/io/zonky/test/postgres/embedded-postgres-binaries-windows-amd64/$pgVersion/embedded-postgres-binaries-windows-amd64-$pgVersion.jar"
    Invoke-WebRequest -Uri $url -OutFile $jar
    Expand-Archive -Path $jar -DestinationPath $work -Force
    tar -xJf (Join-Path $work 'postgres-windows-x86_64.txz') -C $work
}
$jdbc = Join-Path $work 'postgresql.jar'
if (-not (Test-Path $jdbc)) {
    Write-Host 'Descargando el driver JDBC (una sola vez)...'
    Invoke-WebRequest -Uri "https://repo.maven.apache.org/maven2/org/postgresql/postgresql/$jdbcVersion/postgresql-$jdbcVersion.jar" -OutFile $jdbc
}

# --- Base de datos temporal ---------------------------------------------------------------
$data = Join-Path $work 'data'
$log = Join-Path $work 'pg.log'
if (Test-Path $data) {
    # Si quedó un servidor de una corrida anterior, se detiene antes de borrar sus datos.
    if (Test-Path (Join-Path $data 'postmaster.pid')) {
        & (Join-Path $work 'bin\pg_ctl.exe') -D $data stop -m immediate | Out-Null
    }
    Remove-Item -Recurse -Force $data
}
& (Join-Path $work 'bin\initdb.exe') -D $data -U postgres --auth=trust -E UTF8 --no-locale | Out-Null

# Se inicia sin -Wait (Start-Process -Wait esperaría también al servidor, que no termina) y con la
# salida en un archivo; luego se espera a que el servidor acepte conexiones.
Start-Process -FilePath $pgBin -ArgumentList @('-D', "`"$data`"", '-o', "`"-p $port`"", '-l', "`"$log`"", 'start') `
    -NoNewWindow -RedirectStandardOutput (Join-Path $work 'start.out')
$ready = $false
for ($i = 0; $i -lt 60 -and -not $ready; $i++) {
    Start-Sleep -Seconds 1
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $client.Connect('127.0.0.1', $port)
        $client.Close()
        $ready = $true
    } catch { }
}
if (-not $ready) { throw 'PostgreSQL no arrancó a tiempo. Revisa ' + $log }

$exit = 1
try {
    $runnerDir = Join-Path $PSScriptRoot 'sql-tests'
    $files = @((Join-Path $runnerDir 'reset.sql'))
    $files += (Join-Path $root 'supabase\tests\00_supabase_stubs.sql')
    $files += @((Get-ChildItem (Join-Path $root 'supabase\migrations') -Filter *.sql | Sort-Object Name).FullName)
    $files += (Get-ChildItem (Join-Path $root 'supabase\tests') -Filter '[1-9]*.sql' | Sort-Object Name).FullName

    & $java -cp $jdbc (Join-Path $runnerDir 'Runner.java') @files | Select-String -NotMatch '^AVISO'
    $exit = $LASTEXITCODE

    if ($exit -eq 0) {
        # Segunda pasada de las migraciones: deben poder ejecutarse de nuevo sin errores (idempotencia).
        Write-Host '== Idempotencia: se vuelven a aplicar las migraciones'
        $migrations = @((Get-ChildItem (Join-Path $root 'supabase\migrations') -Filter *.sql | Sort-Object Name).FullName)
        & $java -cp $jdbc (Join-Path $runnerDir 'Runner.java') @migrations | Select-String -NotMatch '^AVISO'
        $exit = $LASTEXITCODE
    }
}
finally {
    if (Test-Path (Join-Path $data 'postmaster.pid')) {
        & $pgBin -D $data stop -m immediate | Out-Null
    }
}

if ($exit -eq 0) { Write-Host 'OK: las pruebas de Supabase pasaron.' } else { Write-Host 'FALLARON las pruebas de Supabase.' }
exit $exit
