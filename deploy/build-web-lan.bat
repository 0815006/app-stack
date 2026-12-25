@echo off
chcp 65001 >nul
setlocal

set "PROJECT_ROOT=%~dp0.."
set "WEB_DIR=%PROJECT_ROOT%\web-stack-vue"
set "OUT_DIR=%PROJECT_ROOT%\bin\stack-web"

if not exist "%WEB_DIR%\package.json" (
    echo 未找到 web-stack-vue\package.json。
    exit /b 1
)

pushd "%WEB_DIR%"
if not exist "node_modules" (
    call npm install
    if errorlevel 1 (
        echo 前端依赖安装失败。
        popd
        exit /b 1
    )
)
call npm run build
if errorlevel 1 (
    echo 前端构建失败。
    popd
    exit /b 1
)
popd

if not exist "%OUT_DIR%" mkdir "%OUT_DIR%"
xcopy /e /i /y "%WEB_DIR%\dist\*" "%OUT_DIR%\" >nul
if errorlevel 1 (
    echo 前端产物复制失败。
    exit /b 1
)

echo 前端已输出到 %OUT_DIR%。
dir /b "%OUT_DIR%"
exit /b 0
