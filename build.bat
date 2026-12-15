@echo off
setlocal ENABLEDELAYEDEXPANSION
ECHO. =========================================================
ECHO  "Building project..."
ECHO. =========================================================
mvn clean install -Dmaven.test.skip=true
ECHO.
ECHO "Process completed."