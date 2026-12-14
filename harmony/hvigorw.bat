@echo off
rem -----------------------------------------------------------------------------
rem  hvigorw.bat for starting the Hvigor daemon on Windows（DevEco Studio 5.x 风格）
rem -----------------------------------------------------------------------------

setlocal

set DIR_NAME=%~dp0
set "HVIGOR_APP_HOME=%DIR_NAME%"

rem 优先使用 DevEco Studio 自带的 node（Windows）
set "NODE_BIN=node"
if defined NODE_HOME if exist "%NODE_HOME%\node.exe" set "NODE_BIN=%NODE_HOME%\node.exe"
if exist "C:\Program Files\Huawei\DevEco Studio\tools\node\node.exe" set "NODE_BIN=C:\Program Files\Huawei\DevEco Studio\tools\node\node.exe"

"%NODE_BIN%" "%HVIGOR_APP_HOME%hvigor\hvigor.js" %*

endlocal
