@echo off
echo Starting local server for Teacher Web Dashboard...
echo Keep this window open. 
echo.
echo Please open Chrome and go to: http://localhost:8000
echo.
python -m http.server 8000
pause
