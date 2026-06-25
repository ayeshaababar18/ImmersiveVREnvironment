@echo off
set "UNITY_EXE=C:\Program Files\Unity\Hub\Editor\2021.3.37f1\Editor\Unity.exe"
set "PROJECT_DIR=C:\Users\Ismail's Notebook\ImmersiveVREnvironment\VR-Classroom-Unity-App"
set "LOG_FILE=C:\Users\Ismail's Notebook\ImmersiveVREnvironment\VR-Classroom-Unity-App\Logs\scaniverse-optimize-gui.log"

"%UNITY_EXE%" -quit -projectPath "%PROJECT_DIR%" -executeMethod ScaniverseOptimizedSceneBuilder.CreateOrReplaceScene -logFile "%LOG_FILE%"
echo Unity exit code: %ERRORLEVEL%
