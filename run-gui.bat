@echo off
setlocal
if exist "C:\Program Files\Java\jdk-17\bin\javaw.exe" (
    set "JAVA_PATH=C:\Program Files\Java\jdk-17\bin\javaw.exe"
) else (
    set "JAVA_PATH=javaw"
)

if not exist "%JAVA_PATH%" (
    set "JAVA_PATH=C:\Program Files\Java\jdk-17\bin\java.exe"
)

start "" "%JAVA_PATH%" -jar BankingSystem.jar --gui
