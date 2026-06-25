@echo off
set "UNITY_EXE=C:\Program Files\Unity\Hub\Editor\2021.3.37f1\Editor\Unity.exe"
set "PROJECT_DIR=C:\Users\Ismail's Notebook\ImmersiveVREnvironment\ScaniversePhoneVR"
set "LOG_FILE=C:\Users\Ismail's Notebook\ImmersiveVREnvironment\ScaniversePhoneVR-create.log"

"%UNITY_EXE%" -batchmode -quit -createProject "%PROJECT_DIR%" -logFile "%LOG_FILE%"
echo Unity exit code: %ERRORLEVEL%
