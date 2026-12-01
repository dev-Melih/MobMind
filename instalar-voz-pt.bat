@echo off
setlocal
rem ==========================================================================
rem  MobMind (fork pt-BR) - instala os modelos de voz em portugues
rem  Baixa e extrai em %USERPROFILE%\MobMind-voz. O mod encontra sozinho.
rem  Requer Windows 10 (1803+) ou 11, que ja trazem curl e tar.
rem ==========================================================================

set "DEST=%USERPROFILE%\MobMind-voz"
set "BASE_ASR=https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models"
set "BASE_TTS=https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"

echo.
echo  MobMind - instalador de voz em portugues
echo  Pasta de destino: %DEST%
echo.

where curl >nul 2>nul
if errorlevel 1 (
    echo  ERRO: curl nao encontrado. Atualize o Windows 10 ou use o Windows 11.
    goto :falhou
)
where tar >nul 2>nul
if errorlevel 1 (
    echo  ERRO: tar nao encontrado. Atualize o Windows 10 ou use o Windows 11.
    goto :falhou
)

if not exist "%DEST%" mkdir "%DEST%"
if errorlevel 1 (
    echo  ERRO: nao consegui criar a pasta %DEST%
    goto :falhou
)
cd /d "%DEST%"

rem  Reconhecimento de voz: Whisper base (multilingue, entende portugues)
call :instalar "sherpa-onnx-whisper-base" "%BASE_ASR%/sherpa-onnx-whisper-base.tar.bz2" "base-tokens.txt"
if errorlevel 1 goto :falhou

rem  Voz dos mobs: Piper pt-BR
call :instalar "vits-piper-pt_BR-faber-medium" "%BASE_TTS%/vits-piper-pt_BR-faber-medium.tar.bz2" "tokens.txt"
if errorlevel 1 goto :falhou

echo.
echo  ============================================================
echo   Pronto! Os modelos estao em %DEST%
echo   Abra o Minecraft: o MobMind configura a voz sozinho.
echo  ============================================================
echo.
pause
exit /b 0

rem --------------------------------------------------------------------------
rem  :instalar  pasta  url  arquivo-de-conferencia
rem --------------------------------------------------------------------------
:instalar
set "NOME=%~1"
set "URL=%~2"
set "MARCA=%~3"
if exist "%NOME%\%MARCA%" (
    echo  [ok] %NOME% ja instalado, pulando.
    exit /b 0
)
if exist "%NOME%" (
    echo  [..] %NOME% incompleto, removendo para extrair de novo.
    rmdir /s /q "%NOME%"
)
if exist "%NOME%.tar.bz2" (
    echo  [ok] %NOME%.tar.bz2 ja baixado, pulando o download.
    goto :extrair
)
echo  [..] Baixando %NOME% ...
if exist "%NOME%.part" del /q "%NOME%.part"
curl -L --fail --retry 3 --retry-delay 2 --progress-bar -o "%NOME%.part" "%URL%"
if errorlevel 1 (
    echo  ERRO: falha ao baixar %NOME%. Verifique a internet e rode de novo.
    if exist "%NOME%.part" del /q "%NOME%.part"
    exit /b 1
)
rem  So renomeia quando o download terminou inteiro
ren "%NOME%.part" "%NOME%.tar.bz2"

:extrair
echo  [..] Extraindo %NOME% ...
rem  1) tar do Windows (nem toda versao do Windows 10 entende .bz2)
tar -xf "%NOME%.tar.bz2" 2>nul
if exist "%NOME%\%MARCA%" goto :extraiu
if exist "%NOME%" rmdir /s /q "%NOME%"
rem  2) WinRAR
set "WINRAR="
if exist "%ProgramFiles%\WinRAR\WinRAR.exe" set "WINRAR=%ProgramFiles%\WinRAR\WinRAR.exe"
if not defined WINRAR if exist "%ProgramFiles(x86)%\WinRAR\WinRAR.exe" set "WINRAR=%ProgramFiles(x86)%\WinRAR\WinRAR.exe"
if defined WINRAR (
    echo  [..] tar nao conseguiu; tentando com o WinRAR ...
    "%WINRAR%" x -ibck -y -o+ "%NOME%.tar.bz2" "%DEST%\"
    if exist "%NOME%.tar" (
        tar -xf "%NOME%.tar"
        del /q "%NOME%.tar"
    )
)
if exist "%NOME%\%MARCA%" goto :extraiu
if exist "%NOME%" rmdir /s /q "%NOME%"
rem  3) 7-Zip (descompacta o .bz2 e depois o tar do Windows abre o .tar)
set "SEVENZIP="
if exist "%ProgramFiles%\7-Zip\7z.exe" set "SEVENZIP=%ProgramFiles%\7-Zip\7z.exe"
if not defined SEVENZIP if exist "%ProgramFiles(x86)%\7-Zip\7z.exe" set "SEVENZIP=%ProgramFiles(x86)%\7-Zip\7z.exe"
if defined SEVENZIP (
    echo  [..] tentando com o 7-Zip ...
    "%SEVENZIP%" x -y "%NOME%.tar.bz2" >nul
    if exist "%NOME%.tar" (
        tar -xf "%NOME%.tar"
        del /q "%NOME%.tar"
    )
)
if exist "%NOME%\%MARCA%" goto :extraiu
echo  ERRO: nao consegui extrair %NOME%.tar.bz2.
echo  O seu Windows nao abre arquivos .bz2. Instale o 7-Zip ou o WinRAR e rode este arquivo de novo
echo  (o download ja feito e aproveitado).
exit /b 1

:extraiu
del /q "%NOME%.tar.bz2"
echo  [ok] %NOME% instalado.
exit /b 0

:falhou
)
where tar >nul 2>nul
if errorlevel 1 (
    echo  ERRO: tar nao encontrado. Atualize o Windows 10 ou use o Windows 11.
    goto :falhou
)

if not exist "%DEST%" mkdir "%DEST%"
if errorlevel 1 (
    echo  ERRO: nao consegui criar a pasta %DEST%
    goto :falhou
)
cd /d "%DEST%"

rem  Reconhecimento de voz: Whisper base (multilingue, entende portugues)
call :instalar "sherpa-onnx-whisper-base" "%BASE_ASR%/sherpa-onnx-whisper-base.tar.bz2" "base-tokens.txt"
if errorlevel 1 goto :falhou

rem  Voz dos mobs: Piper pt-BR
call :instalar "vits-piper-pt_BR-faber-medium" "%BASE_TTS%/vits-piper-pt_BR-faber-medium.tar.bz2" "tokens.txt"
if errorlevel 1 goto :falhou

echo.
echo  ============================================================
echo   Pronto! Os modelos estao em %DEST%
echo   Abra o Minecraft: o MobMind configura a voz sozinho.
echo  ============================================================
echo.
pause
exit /b 0

rem --------------------------------------------------------------------------
rem  :instalar  pasta  url  arquivo-de-conferencia
rem --------------------------------------------------------------------------
:instalar
set "NOME=%~1"
set "URL=%~2"
set "MARCA=%~3"
if exist "%NOME%\%MARCA%" (
    echo  [ok] %NOME% ja instalado, pulando.
    exit /b 0
)
if exist "%NOME%" (
    echo  [..] %NOME% incompleto, removendo para baixar de novo.
    rmdir /s /q "%NOME%"
)
echo  [..] Baixando %NOME% ...
curl -L --fail --retry 3 --retry-delay 2 --progress-bar -o "%NOME%.tar.bz2" "%URL%"
if errorlevel 1 (
    echo  ERRO: falha ao baixar %NOME%. Verifique a internet e rode de novo.
    if exist "%NOME%.tar.bz2" del /q "%NOME%.tar.bz2"
    exit /b 1
)
echo  [..] Extraindo %NOME% ...
tar -xf "%NOME%.tar.bz2"
if errorlevel 1 (
    echo  ERRO: falha ao extrair %NOME%.
    if exist "%NOME%" rmdir /s /q "%NOME%"
    del /q "%NOME%.tar.bz2"
    exit /b 1
)
del /q "%NOME%.tar.bz2"
if not exist "%NOME%\%MARCA%" (
    echo  ERRO: %NOME% extraido, mas %MARCA% nao foi encontrado.
    exit /b 1
)
echo  [ok] %NOME% instalado.
exit /b 0

:falhou
echo.
echo  A instalacao nao terminou. Corrija o problema acima e rode este arquivo de novo.
echo.
pause
exit /b 1
