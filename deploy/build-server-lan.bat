@echo off
chcp 65001 >nul
setlocal

set "PROJECT_ROOT=%~dp0.."
set "OUT_DIR=%PROJECT_ROOT%\bin\stack-server"
set "JAR_SRC=%PROJECT_ROOT%\java-stack-server\target\java-stack-server-1.0.0-SNAPSHOT.jar"
set "WINSW_SRC=%PROJECT_ROOT%\deploy\WinSW-x64.exe"
set "SERVICE_XML_SRC=%PROJECT_ROOT%\deploy\winsw\stack-server.xml"
set "START_SCRIPT_SRC=%PROJECT_ROOT%\deploy\winsw\startServer.bat"
set "STOP_SCRIPT_SRC=%PROJECT_ROOT%\deploy\winsw\stopServer.bat"

if not exist "%PROJECT_ROOT%\java-stack-server\pom.xml" (
    echo 未找到 java-stack-server\pom.xml。
    exit /b 1
)

pushd "%PROJECT_ROOT%\java-stack-server"
call mvn package -DskipTests
if errorlevel 1 (
    echo 后端构建失败。
    popd
    exit /b 1
)
popd

if not exist "%JAR_SRC%" (
    echo 未找到后端构建产物 %JAR_SRC%。
    exit /b 1
)
if not exist "%WINSW_SRC%" (
    echo 未找到 WinSW 可执行文件 %WINSW_SRC%。
    exit /b 1
)
if not exist "%SERVICE_XML_SRC%" (
    echo 未找到 WinSW 服务定义 %SERVICE_XML_SRC%。
    exit /b 1
)

if not exist "%OUT_DIR%" mkdir "%OUT_DIR%"
copy /y "%JAR_SRC%" "%OUT_DIR%\stack-server.jar" >nul
copy /y "%WINSW_SRC%" "%OUT_DIR%\StackServer.exe" >nul
copy /y "%SERVICE_XML_SRC%" "%OUT_DIR%\StackServer.xml" >nul
copy /y "%START_SCRIPT_SRC%" "%OUT_DIR%\startServer.bat" >nul
copy /y "%STOP_SCRIPT_SRC%" "%OUT_DIR%\stopServer.bat" >nul
if errorlevel 1 (
    echo 后端产物复制失败。
    exit /b 1
)

echo 后端已输出到 %OUT_DIR%。
echo 生产环境请通过 DB_USER 和 DB_PASSWORD 环境变量覆盖本地 YAML 默认凭据。
dir /b "%OUT_DIR%"
exit /b 0
