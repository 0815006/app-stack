@echo off
chcp 65001 >nul
setlocal

set "PROJECT_ROOT=%~dp0.."
set "OUT_DIR=%PROJECT_ROOT%\bin\backend-server"
set "JAR_SRC=%PROJECT_ROOT%\java-stack-server\target\java-stack-server-1.0.0-SNAPSHOT.jar"

pushd "%PROJECT_ROOT%\java-stack-server"
call mvn package -DskipTests
if errorlevel 1 (
    echo 后端构建失败。
    popd
    exit /b 1
)
popd

if not exist "%OUT_DIR%" mkdir "%OUT_DIR%"
copy /y "%JAR_SRC%" "%OUT_DIR%\stack-server.jar" >nul
copy /y "%PROJECT_ROOT%\deploy\winsw\stack-server.xml" "%OUT_DIR%\stack-server.xml" >nul

echo 后端已输出到 %OUT_DIR%。
echo 请通过系统环境变量提供 DB_PASSWORD，不要在服务定义文件中保存密码。
