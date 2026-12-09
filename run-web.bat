@echo off
setlocal
echo ============================================================
echo   Starting IUW Banking Web Application
echo ============================================================

if exist "C:\Program Files\Java\jdk-17\bin\java.exe" (
    set "JAVA_PATH=C:\Program Files\Java\jdk-17\bin\java.exe"
) else (
    set "JAVA_PATH=java"
)

echo Starting server on http://localhost:8080...
start "" "http://localhost:8080"
"%JAVA_PATH%" -jar BankingSystem.jar --web
pause
