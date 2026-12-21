@echo off
cd C:\Users\91918\taskforge
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.2.13-hotspot
echo Starting compile...
call .\mvnw.bat compile -DskipTests 2>&1 > compile-out2.txt
echo EXIT_CODE=%errorlevel%
type compile-out2.txt