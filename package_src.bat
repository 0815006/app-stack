@echo off
chcp 65001 >nul
setlocal

set "ZIP_NAME=stack-source.zip"
set "PROJECT_ROOT=%~dp0"

pushd "%PROJECT_ROOT%"
tar -acf "%ZIP_NAME%" --exclude="*/target" --exclude="*/node_modules" --exclude="*/dist" --exclude="bin" java-stack-server web-stack-vue deploy README.md AGENTS.md .gitignore
if errorlevel 1 (
    echo 源码打包失败。
    popd
    exit /b 1
)

echo 源码已打包为 %ZIP_NAME%。
popd
