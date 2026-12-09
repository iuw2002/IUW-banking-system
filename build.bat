@echo off
setlocal
echo ============================================================
echo   Building IUW Banking System (Java 17)
echo ============================================================

REM Find Java compiler
where javac >nul 2>nul
if %errorlevel% neq 0 (
    set "JAVAC_PATH=C:\Program Files\Java\jdk-17\bin\javac.exe"
    set "JAR_PATH=C:\Program Files\Java\jdk-17\bin\jar.exe"
) else (
    set "JAVAC_PATH=javac"
    set "JAR_PATH=jar"
)

if not exist "%JAVAC_PATH%" (
    echo [ERROR] JDK javac not found. Please install JDK 17 or check PATH.
    pause
    exit /b 1
)

if not exist bin mkdir bin
if not exist data mkdir data

echo Compiling Java source files...
dir /s /b src\*.java > sources.txt
"%JAVAC_PATH%" -encoding UTF-8 -d bin @sources.txt
if %errorlevel% neq 0 (
    echo [ERROR] Compilation failed.
    del sources.txt 2>nul
    pause
    exit /b 1
)
del sources.txt 2>nul

echo Packaging into executable JAR...
"%JAR_PATH%" --create --file BankingSystem.jar --main-class com.bank.Main -C bin .
if %errorlevel% equ 0 (
    echo [SUCCESS] Build completed! BankingSystem.jar is ready.
) else (
    echo [ERROR] JAR packaging failed.
)

pause
