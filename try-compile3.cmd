@echo off
cd C:\Users\91918\taskforge
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.2.13-hotspot
call .\mvnw.bat compile -DskipTests > compile-out3.txt 2>&1
echo EXIT_CODE=%errorlevel%
type compile-out3.txt