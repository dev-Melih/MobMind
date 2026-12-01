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
