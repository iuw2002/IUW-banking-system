@echo off
setlocal
if exist "C:\Program Files\Java\jdk-17\bin\java.exe" (
    set "JAVA_PATH=C:\Program Files\Java\jdk-17\bin\java.exe"
) else (
    set "JAVA_PATH=java"
)

"%JAVA_PATH%" -jar BankingSystem.jar --cli
pause
