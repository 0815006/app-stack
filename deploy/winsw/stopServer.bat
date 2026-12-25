@echo off
chcp 65001 >nul 2>&1
echo ==========================================
echo   停止 Stack Server 服务
echo   工作目录: D:\app\stack-server
echo ==========================================
echo.

cd /d "D:\app\stack-server"

net session >nul 2>&1
if %errorlevel% neq 0 (
    echo 请以管理员身份运行此脚本。
    pause
    exit /b 1
)

echo 正在停止服务...
StackServer.exe stop
echo.
echo 正在卸载服务...
StackServer.exe uninstall
echo.
echo 斯塔克工具后端服务已停止并卸载。
pause
