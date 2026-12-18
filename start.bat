@echo off
setlocal
cd /d "%~dp0"
set "JAR="
if exist "mshd2.jar" set "JAR=mshd2.jar"
if not defined JAR if exist "target\mshd2.jar" set "JAR=target\mshd2.jar"
if not defined JAR (
  echo [ERROR] mshd2.jar not found. Build first with: mvn clean package
  exit /b 1
)
if not exist "data" mkdir "data"
echo Starting MSHD 2.0 on http://localhost:8080 ...
echo Data directory: %CD%\data
java -jar "%JAR%"
