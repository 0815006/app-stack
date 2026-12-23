@echo off
chcp 65001 >nul
setlocal

if not defined STACK_SERVER_IP exit /b 1
if not defined STACK_WEB_DIR exit /b 1
if not defined STACK_NGINX_TARGET exit /b 1

set "PROJECT_ROOT=%~dp0.."

pushd "%PROJECT_ROOT%\web-stack-vue"
call npm run build
if errorlevel 1 (
    popd
    exit /b 1
)
popd

ssh root@%STACK_SERVER_IP% "mkdir -p %STACK_WEB_DIR%"
scp -r "%PROJECT_ROOT%\web-stack-vue\dist\*" root@%STACK_SERVER_IP%:%STACK_WEB_DIR%/
scp "%~dp0nginx-stack-cloud.conf" root@%STACK_SERVER_IP%:%STACK_NGINX_TARGET%
ssh root@%STACK_SERVER_IP% "nginx -t && nginx -s reload"
if errorlevel 1 exit /b 1

echo 前端静态资源与 Nginx 配置已部署。
