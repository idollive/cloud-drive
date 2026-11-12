@echo off
rem Build/test the backend with JDK 17 (same as Docker). See build-backend.ps1.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0build-backend.ps1" %*
