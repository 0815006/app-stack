@echo off
chcp 65001 >nul
setlocal

if not defined STACK_SERVER_IP exit /b 1
if not defined STACK_SERVER_DIR exit /b 1
if not defined STACK_REMOTE_ENV_FILE exit /b 1

set "PROJECT_ROOT=%~dp0.."
set "JAR_PATH=%PROJECT_ROOT%\java-stack-server\target\java-stack-server-1.0.0-SNAPSHOT.jar"

pushd "%PROJECT_ROOT%\java-stack-server"
call mvn package -DskipTests
if errorlevel 1 (
    popd
    exit /b 1
)
popd

ssh root@%STACK_SERVER_IP% "mkdir -p %STACK_SERVER_DIR%"
scp "%JAR_PATH%" root@%STACK_SERVER_IP%:%STACK_SERVER_DIR%/app.jar
scp "%~dp0cloud-dockerfile" root@%STACK_SERVER_IP%:%STACK_SERVER_DIR%/Dockerfile

ssh root@%STACK_SERVER_IP% "cd %STACK_SERVER_DIR% && docker build -t stack-server . && docker stop stack-server 2>/dev/null || true && docker rm stack-server 2>/dev/null || true && docker run -d --name stack-server -p 8099:8099 --restart always --env-file %STACK_REMOTE_ENV_FILE% stack-server"
if errorlevel 1 exit /b 1

echo 后端容器已部署。
