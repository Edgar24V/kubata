<#
.SYNOPSIS
    Gera instaladores MSI Windows para as aplicações standalone do Kubata,
    usando o logótipo oficial da marca no instalador e nos atalhos.

.DESCRIPTION
    Compila os módulos seleccionados com Maven, prepara um staging isolado
    contendo apenas o JAR executável de cada aplicação, cria um ícone ICO
    multi-resolução a partir do logótipo oficial e executa jpackage --type msi.

    Aplicações suportadas:
      admin      admin            kubata-admin
      faturacao  faturacao        kubata-faturacao (classifier exec)
      rh         rh               kubata-rh
      pdv        kubata-pdv-ui    kubata-pdv-ui
      licenca    kubata-licenca   kubata-licenca (ferramenta interna)

    NOTA: Kubata Licenças é uma ferramenta interna do fornecedor. O seu MSI
    é gerado apenas por pedido explícito (-Edicoes licenca); não o distribua
    a clientes como parte da instalação normal do Kubata.

.PARAMETER Edicoes
    Uma ou mais chaves: admin, faturacao, rh, pdv, licenca ou all.
    Por omissão gera todas as aplicações, incluindo a ferramenta interna
    de licenças (com aviso explícito).

.PARAMETER Versao
    Versão MSI no formato Major.Minor.Build. Por omissão lê a versão do pom.xml
    raiz e remove o sufixo -SNAPSHOT.

.PARAMETER PularBuild
    Não executa Maven. Requer que os JARs executáveis já existam em cada target/.

.PARAMETER PularIcone
    Não cria o ICO. Requer packaging/assets/kubata.ico.

.PARAMETER SaidaDir
    Pasta dos MSI finais. Por omissão packaging/dist.

.PARAMETER Vendor
    Fabricante apresentado pelo Windows Installer. Por omissão Allon.

.PARAMETER UsarWix4
    Usa o suporte WiX 4/5 do jpackage. Requer JDK 24+ e o comando wix.exe.
    O jpackage do JDK 24+ escolhe automaticamente a versão WiX instalada;
    não existe a opção --win-wix4 no jpackage do JDK 21.

.EXEMPLOS
    .\packaging\build-installers.ps1

    .\packaging\build-installers.ps1 -Edicoes faturacao,pdv -PularBuild

    .\packaging\build-installers.ps1 -Edicoes admin -Versao 1.2.0

    .\packaging\build-installers.ps1 -Edicoes licenca

    .\packaging\build-installers.ps1 -UsarWix4

.PRÉ-REQUISITOS
    - Windows 10/11 x64.
    - JDK 21 ou superior, com jpackage.exe no PATH.
    - Maven no PATH, excepto com -PularBuild.
    - WiX Toolset v3 (candle.exe e light.exe) com JDK 21; ou JDK 24+
      com WiX 4/5 (wix.exe) e -UsarWix4.
#>

[CmdletBinding()]
param(
    [ValidateSet('all', 'admin', 'faturacao', 'rh', 'pdv', 'licenca')]
    [string[]]$Edicoes = @('all'),

    [string]$Versao,

    [switch]$PularBuild,

    [switch]$PularIcone,

    [string]$SaidaDir,

    [string]$Vendor = 'Allon',

    [switch]$UsarWix4
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Write-Info {
    param([string]$Message)
    Write-Host "[KUBATA] $Message" -ForegroundColor Cyan
}

function Stop-Build {
    param([string]$Message)
    throw "[KUBATA] $Message"
}

function New-KubataIco {
    param(
        [Parameter(Mandatory = $true)][string]$PngPath,
        [Parameter(Mandatory = $true)][string]$IcoPath
    )

    if (-not (Test-Path -LiteralPath $PngPath -PathType Leaf)) {
        Stop-Build "Logótipo oficial não encontrado: $PngPath"
    }

    try {
        Add-Type -AssemblyName System.Drawing -ErrorAction Stop
    }
    catch {
        try {
            Add-Type -AssemblyName System.Drawing.Common -ErrorAction Stop
        }
        catch {
            Stop-Build "Não foi possível carregar System.Drawing para gerar o ícone: $($_.Exception.Message)"
        }
    }

    $sizes = @(16, 32, 48, 256)
    $pngImages = @()
    $sourceImage = $null

    try {
        $sourceImage = [System.Drawing.Image]::FromFile($PngPath)

        foreach ($size in $sizes) {
            $bitmap = [System.Drawing.Bitmap]::new($size, $size)
            $graphics = $null
            $memory = $null

            try {
                $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
                $graphics.Clear([System.Drawing.Color]::Transparent)
                $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
                $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
                $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
                $graphics.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality

                # O logótipo oficial é quadrado (512x512); a imagem é redimensionada
                # sem substituir cores nem desenhar uma marca alternativa.
                $graphics.DrawImage($sourceImage, 0, 0, $size, $size)

                $memory = [System.IO.MemoryStream]::new()
                $bitmap.Save($memory, [System.Drawing.Imaging.ImageFormat]::Png)
                $pngImages += ,$memory.ToArray()
            }
            finally {
                if ($memory) { $memory.Dispose() }
                if ($graphics) { $graphics.Dispose() }
                $bitmap.Dispose()
            }
        }
    }
    finally {
        if ($sourceImage) { $sourceImage.Dispose() }
    }

    $directory = Split-Path -Parent $IcoPath
    if (-not (Test-Path -LiteralPath $directory)) {
        New-Item -ItemType Directory -Path $directory -Force | Out-Null
    }

    $fileStream = [System.IO.File]::Create($IcoPath)
    $writer = [System.IO.BinaryWriter]::new($fileStream)

    try {
        # Cabeçalho ICONDIR.
        $writer.Write([UInt16]0)
        $writer.Write([UInt16]1)
        $writer.Write([UInt16]$sizes.Count)

        $imageOffset = 6 + (16 * $sizes.Count)

        # Entradas ICONDIRENTRY. PNG embutido é suportado por ícones Vista+.
        for ($i = 0; $i -lt $sizes.Count; $i++) {
            $size = $sizes[$i]
            $bytes = [byte[]]$pngImages[$i]
            $dimension = if ($size -eq 256) { [byte]0 } else { [byte]$size }

            $writer.Write($dimension)                 # largura
            $writer.Write($dimension)                 # altura
            $writer.Write([byte]0)                    # paleta
            $writer.Write([byte]0)                    # reservado
            $writer.Write([UInt16]1)                  # planos
            $writer.Write([UInt16]32)                 # bits por pixel
            $writer.Write([UInt32]$bytes.Length)      # tamanho da imagem
            $writer.Write([UInt32]$imageOffset)       # posição da imagem

            $imageOffset += $bytes.Length
        }

        foreach ($bytes in $pngImages) {
            $writer.Write([byte[]]$bytes)
        }
    }
    finally {
        $writer.Dispose()
        $fileStream.Dispose()
    }

    Write-Info "Ícone Kubata criado: $IcoPath"
}

# A raiz é sempre a pasta acima de packaging/, independentemente do directório actual.
$repoRoot = Split-Path -Parent $PSScriptRoot
$rootPomPath = Join-Path $repoRoot 'pom.xml'

if ($env:OS -ne 'Windows_NT') {
    Stop-Build 'A criação de MSI exige Windows. Execute este script num Windows 10/11.'
}
if (-not (Test-Path -LiteralPath $rootPomPath -PathType Leaf)) {
    Stop-Build "pom.xml raiz não encontrado. Directório esperado: $repoRoot"
}

[xml]$rootPom = Get-Content -LiteralPath $rootPomPath -Raw
$mavenVersion = [string]$rootPom.project.version
if ([string]::IsNullOrWhiteSpace($mavenVersion)) {
    Stop-Build 'Não foi possível ler project.version do pom.xml raiz.'
}

if ([string]::IsNullOrWhiteSpace($Versao)) {
    $Versao = $mavenVersion -replace '-SNAPSHOT$', ''
}
if ($Versao -notmatch '^\d+\.\d+\.\d+$') {
    Stop-Build "A versão MSI '$Versao' não é válida. Use Major.Minor.Build, por exemplo 1.2.0."
}

$versionParts = @($Versao.Split('.'))
if ([int]$versionParts[0] -gt 255 -or [int]$versionParts[1] -gt 255 -or [int]$versionParts[2] -gt 65535) {
    Stop-Build "A versão MSI '$Versao' excede os limites numéricos do Windows Installer."
}

$catalog = @(
    [pscustomobject]@{
        Key = 'admin'; Module = 'admin'; ArtifactId = 'kubata-admin'; Classifier = ''
        Name = 'Kubata Administrador'; Description = 'Administração central da plataforma Kubata.'
        MainJar = ''; UpgradeUuid = '3b96c5a1-21c4-48b0-8d55-70c19a5e0101'
    },
    [pscustomobject]@{
        Key = 'faturacao'; Module = 'faturacao'; ArtifactId = 'kubata-faturacao'; Classifier = 'exec'
        Name = 'Kubata Faturação'; Description = 'Gestão comercial, documentos e faturação Kubata.'
        MainJar = ''; UpgradeUuid = '3b96c5a1-21c4-48b0-8d55-70c19a5e0102'
    },
    [pscustomobject]@{
        Key = 'rh'; Module = 'rh'; ArtifactId = 'kubata-rh'; Classifier = ''
        Name = 'Kubata RH'; Description = 'Gestão de Recursos Humanos Kubata.'
        MainJar = ''; UpgradeUuid = '3b96c5a1-21c4-48b0-8d55-70c19a5e0103'
    },
    [pscustomobject]@{
        Key = 'pdv'; Module = 'kubata-pdv-ui'; ArtifactId = 'kubata-pdv-ui'; Classifier = ''
        Name = 'Kubata PDV'; Description = 'Terminal de ponto de venda Kubata.'
        MainJar = ''; UpgradeUuid = '3b96c5a1-21c4-48b0-8d55-70c19a5e0104'
    },
    [pscustomobject]@{
        Key = 'licenca'; Module = 'kubata-licenca'; ArtifactId = 'kubata-licenca'; Classifier = ''
        Name = 'Kubata Licenças - Interno'; Description = 'Ferramenta interna Allon para gestão de licenças Kubata.'
        MainJar = ''; UpgradeUuid = '3b96c5a1-21c4-48b0-8d55-70c19a5e0105'
    }
)

if ($Edicoes -contains 'all') {
    if ($Edicoes.Count -ne 1) {
        Stop-Build 'Não combine all com outras edições. Use -Edicoes all ou indique as chaves individualmente.'
    }
    $selected = @($catalog)
}
else {
    $selected = @($catalog | Where-Object { $Edicoes -contains $_.Key })
}

if ($selected.Count -eq 0) {
    Stop-Build 'Nenhuma edição válida foi seleccionada.'
}

if (($selected.Key -contains 'licenca') -and ($Edicoes -contains 'all')) {
    Write-Warning 'Kubata Licenças é uma ferramenta interna do fornecedor. Não distribua este MSI a clientes.'
}

$jpackageCommand = Get-Command 'jpackage' -ErrorAction SilentlyContinue
if (-not $jpackageCommand) {
    Stop-Build 'jpackage não foi encontrado no PATH. Instale/adicione ao PATH um JDK 21 ou superior.'
}

$jpackageVersionText = (& $jpackageCommand.Source --version 2>&1 | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $jpackageVersionText -notmatch '^\d+(\.\d+)*') {
    Stop-Build "Não foi possível identificar a versão do jpackage: $jpackageVersionText"
}
$jpackageVersion = [version]($jpackageVersionText -replace '[^0-9.].*$', '')
if ($jpackageVersion.Major -lt 21) {
    Stop-Build "O projecto requer Java 21; jpackage encontrado: $jpackageVersionText"
}

if ($UsarWix4) {
    if ($jpackageVersion.Major -lt 24) {
        Stop-Build "WiX 4/5 requer JDK 24 ou superior no jpackage. Encontrado: $jpackageVersionText. Use WiX 3 com JDK 21 ou actualize o JDK."
    }

    $wixCommand = Get-Command 'wix' -ErrorAction SilentlyContinue
    if (-not $wixCommand) {
        Stop-Build 'WiX 4/5 foi solicitado, mas wix.exe não foi encontrado no PATH.'
    }

    $wixVersionText = (& $wixCommand.Source --version 2>&1 | Out-String).Trim()
    if ($wixVersionText -notmatch '(^|\s)(4|5)\.\d+') {
        Stop-Build "É necessário WiX Toolset 4 ou 5. Versão detectada: $wixVersionText"
    }

    Write-Info "WiX $wixVersionText detectado; o jpackage $jpackageVersion seleccionará automaticamente o toolset."
}
else {
    $candleCommand = Get-Command 'candle.exe' -ErrorAction SilentlyContinue
    $lightCommand = Get-Command 'light.exe' -ErrorAction SilentlyContinue
    if (-not $candleCommand -or -not $lightCommand) {
        Stop-Build 'WiX Toolset v3 não encontrado. Adicione candle.exe e light.exe ao PATH ou use JDK 24+ com WiX 4/5 e -UsarWix4.'
    }
    Write-Info "WiX v3 detectado para jpackage $jpackageVersion."
}

if (-not $PularBuild) {
    $mavenCommand = Get-Command 'mvn' -ErrorAction SilentlyContinue
    if (-not $mavenCommand) {
        Stop-Build 'Maven não foi encontrado no PATH.'
    }

    $moduleSelector = ($selected | ForEach-Object { $_.Module }) -join ','
    Write-Info "A compilar módulos: $moduleSelector"
    Write-Info 'O Maven incluirá automaticamente as dependências do reactor (-am).'

    Push-Location $repoRoot
    try {
        & $mavenCommand.Source '-B' '-pl' $moduleSelector '-am' 'package'
        $mavenExitCode = $LASTEXITCODE
    }
    finally {
        Pop-Location
    }

    if ($mavenExitCode -ne 0) {
        Stop-Build "A compilação Maven terminou com código $mavenExitCode. Os MSI não foram gerados."
    }
}
else {
    Write-Warning 'PularBuild activo: os JARs executáveis existentes serão utilizados sem recompilação.'
}

$packagingDir = Join-Path $repoRoot 'packaging'
$assetsDir = Join-Path $packagingDir 'assets'
$workDir = Join-Path $packagingDir 'work'
$defaultOutputDir = Join-Path $packagingDir 'dist'

if ([string]::IsNullOrWhiteSpace($SaidaDir)) {
    $SaidaDir = $defaultOutputDir
}
if (-not [System.IO.Path]::IsPathRooted($SaidaDir)) {
    $SaidaDir = Join-Path $repoRoot $SaidaDir
}
$SaidaDir = [System.IO.Path]::GetFullPath($SaidaDir)

New-Item -ItemType Directory -Path $assetsDir -Force | Out-Null
New-Item -ItemType Directory -Path $workDir -Force | Out-Null
New-Item -ItemType Directory -Path $SaidaDir -Force | Out-Null

$icoPath = Join-Path $assetsDir 'kubata.ico'
if ($PularIcone) {
    if (-not (Test-Path -LiteralPath $icoPath -PathType Leaf)) {
        Stop-Build "PularIcone foi indicado, mas o ícone não existe: $icoPath"
    }
    Write-Info "A reutilizar ícone: $icoPath"
}
else {
    $logoPath = Join-Path $repoRoot 'core/src/main/resources/images/kubata-logo-512.png'
    New-KubataIco -PngPath $logoPath -IcoPath $icoPath
}

# Opções JVM comuns às aplicações JavaFX/Spring Boot do Kubata.
$javaOptions = @(
    '--add-opens=javafx.graphics/javafx.scene=ALL-UNNAMED',
    '--add-opens=javafx.base/javafx.collections=ALL-UNNAMED',
    '--add-opens=javafx.controls/javafx.scene.control=ALL-UNNAMED',
    '--add-opens=javafx.controls/javafx.scene.control.skin=ALL-UNNAMED',
    '--add-opens=javafx.graphics/com.sun.javafx.scene=ALL-UNNAMED',
    '--add-opens=javafx.graphics/com.sun.javafx.scene.layout=ALL-UNNAMED',
    '--add-opens=javafx.graphics/com.sun.javafx.css=ALL-UNNAMED',
    '--add-opens=javafx.base/com.sun.javafx.runtime=ALL-UNNAMED',
    '-Dfile.encoding=UTF-8'
)

Write-Info "Versão MSI: $Versao"
Write-Info "Destino: $SaidaDir"
Write-Info "Edições seleccionadas: $($selected.Key -join ', ')"

$generated = @()

foreach ($edition in $selected) {
    $targetDir = Join-Path (Join-Path $repoRoot $edition.Module) 'target'
    $jarFileName = if ([string]::IsNullOrWhiteSpace($edition.Classifier)) {
        "$($edition.ArtifactId)-$mavenVersion.jar"
    }
    else {
        "$($edition.ArtifactId)-$mavenVersion-$($edition.Classifier).jar"
    }
    $jarPath = Join-Path $targetDir $jarFileName

    if (-not (Test-Path -LiteralPath $jarPath -PathType Leaf)) {
        Stop-Build "JAR executável da edição '$($edition.Key)' não encontrado: $jarPath. Remova -PularBuild para compilar."
    }

    $editionWorkDir = Join-Path $workDir $edition.Key
    if (Test-Path -LiteralPath $editionWorkDir) {
        Remove-Item -LiteralPath $editionWorkDir -Recurse -Force
    }
    New-Item -ItemType Directory -Path $editionWorkDir -Force | Out-Null

    # O staging contém exclusivamente o fat-JAR executável desta edição.
    Copy-Item -LiteralPath $jarPath -Destination $editionWorkDir

    $jpackageArgs = @(
        '--type', 'msi',
        '--input', $editionWorkDir,
        '--dest', $SaidaDir,
        '--name', $edition.Name,
        '--app-version', $Versao,
        '--vendor', $Vendor,
        '--description', $edition.Description,
        '--copyright', "Copyright Allon $((Get-Date).Year)",
        '--main-jar', $jarFileName,
        '--icon', $icoPath,
        '--win-menu',
        '--win-menu-group', 'Kubata',
        '--win-shortcut',
        '--win-dir-chooser',
        '--win-upgrade-uuid', $edition.UpgradeUuid
    )

    foreach ($option in $javaOptions) {
        $jpackageArgs += @('--java-options', $option)
    }

    Write-Info "A gerar MSI: $($edition.Name)"
    Write-Info "JAR: $jarFileName"

    $expectedMsi = Join-Path $SaidaDir "$($edition.Name)-$Versao.msi"
    if (Test-Path -LiteralPath $expectedMsi -PathType Leaf) {
        Remove-Item -LiteralPath $expectedMsi -Force
    }
    $packageStartedUtc = [DateTime]::UtcNow.AddSeconds(-2)

    & $jpackageCommand.Source @jpackageArgs
    $jpackageExitCode = $LASTEXITCODE

    if ($jpackageExitCode -ne 0) {
        Stop-Build "jpackage falhou para '$($edition.Key)' com código $jpackageExitCode."
    }

    if (Test-Path -LiteralPath $expectedMsi -PathType Leaf) {
        $generated += Get-Item -LiteralPath $expectedMsi
    }
    else {
        # O nome final pode ser normalizado pelo jpackage/WiX. Só aceita MSI
        # criado/actualizado nesta execução; nunca reporta um artefacto antigo.
        $candidate = Get-ChildItem -LiteralPath $SaidaDir -Filter '*.msi' -File |
            Where-Object { $_.LastWriteTimeUtc -ge $packageStartedUtc } |
            Sort-Object LastWriteTimeUtc -Descending |
            Select-Object -First 1

        if (-not $candidate) {
            Stop-Build "jpackage terminou sem erro, mas não foi encontrado um MSI novo em $SaidaDir."
        }
        $generated += $candidate
    }
}

Write-Host ''
Write-Host '========== INSTALADORES KUBATA GERADOS ==========' -ForegroundColor Green
foreach ($file in $generated) {
    Write-Host ("{0}  ({1:N2} MB)" -f $file.FullName, ($file.Length / 1MB)) -ForegroundColor Green
}
Write-Host '=================================================' -ForegroundColor Green
Write-Info 'O logótipo oficial foi aplicado ao MSI, ao launcher e aos atalhos do Windows.'
