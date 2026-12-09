@echo off
setlocal
if exist "C:\Program Files\Java\jdk-17\bin\java.exe" (
    set "JAVA_PATH=C:\Program Files\Java\jdk-17\bin\java.exe"
) else (
    set "JAVA_PATH=java"
)

echo =======================================================
echo              IUW BANKING SYSTEM
echo =======================================================
echo   1. Launch Web Application (Browser Dashboard & Reports) [RECOMMENDED]
echo   2. Launch Desktop Swing GUI Window
echo   3. Launch Interactive Console Terminal (CLI)
echo   4. Run Automated Test Suite
echo =======================================================
set /p choice="Select an option [1-4] (Default: 1): "

if "%choice%"=="2" (
    start "" "%JAVA_PATH%" -jar BankingSystem.jar --gui
) else if "%choice%"=="3" (
    "%JAVA_PATH%" -jar BankingSystem.jar --cli
) else if "%choice%"=="4" (
    "%JAVA_PATH%" -cp bin com.bank.TestRunner
    pause
) else (
    start "" "http://localhost:8080"
    "%JAVA_PATH%" -jar BankingSystem.jar --web
)
