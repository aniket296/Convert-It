@echo off
title Convert It v1.0.0 Launcher
cd /d "%~dp0"
start "" powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File "%~dp0run-convert-it.ps1"
