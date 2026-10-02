@echo off
set UNITY_EXE="C:\Program Files\Unity\Hub\Editor\2021.3.37f1\Editor\Unity.exe"
set PROJECT_DIR="C:\Users\Ismail's Notebook\ImmersiveVREnvironment\VR-Classroom-Unity-App"
set LOG_FILE="C:\Users\Ismail's Notebook\ImmersiveVREnvironment\build-unity-static-360.log"
%UNITY_EXE% -batchmode -quit -projectPath %PROJECT_DIR% -executeMethod CommandLineBuild.BuildScaniverseStaticScene -logFile %LOG_FILE%
echo exit code: %ERRORLEVEL%
