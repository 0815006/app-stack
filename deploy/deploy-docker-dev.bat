@echo off
chcp 65001 >nul
setlocal

if not defined MYSQL_ROOT_PASSWORD (
    echo 请先设置 MYSQL_ROOT_PASSWORD。
    exit /b 1
)
if not defined MYSQL_PASSWORD (
    echo 请先设置 MYSQL_PASSWORD。
    exit /b 1
)

docker compose -f "%~dp0docker-compose.yml" up --build -d
if errorlevel 1 exit /b 1

echo 前端：http://127.0.0.1:8089
echo 后端：http://127.0.0.1:8099/api/health
