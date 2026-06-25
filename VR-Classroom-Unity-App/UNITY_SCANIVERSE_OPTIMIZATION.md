# Optimized Scaniverse Unity Setup

## What has been prepared

- `Assets/OptimizedScaniverse/ScaniverseEnvironment.obj`
  - Converted from `Scaniverse.glb` so Unity can import it without adding a GLB importer package.
- `Assets/OptimizedScaniverse/ScaniverseTexture.jpg`
  - Extracted from the GLB.
- `Assets/Editor/ScaniverseAssetPostprocessor.cs`
  - Applies Unity import optimizations to the scan mesh and texture.
- `Assets/Editor/ScaniverseOptimizedSceneBuilder.cs`
  - Creates `Assets/Scenes/ScaniverseOptimizedVR.unity`.
- `Assets/Scripts/MobileVRRuntimeOptimizer.cs`
  - Applies runtime mobile VR performance settings.
- `Assets/Editor/CommandLineBuild.cs`
  - Adds `CommandLineBuild.BuildOptimizedScaniverseScene`.

## Optimizations applied

- Converts the scan into Unity-importable OBJ + texture assets.
- Disables animation, cameras, lights, visibility import, and blend shapes for the model.
- Enables mesh compression, vertex welding, mesh polygon optimization, and mesh vertex optimization.
- Compresses the scan texture for Android with mipmaps and texture streaming.
- Caps texture import size at `2048`.
- Uses ASTC 6x6 for Android texture compression.
- Uses an unlit material for the scan to reduce lighting cost.
- Disables realtime shadows on the scan and ground plane.
- Disables reflection probes, light probes, HDR, MSAA, soft particles, and expensive quality settings.
- Sets Android build target, landscape orientation, IL2CPP, and ARM64.
- Creates a simple Cardboard-ready stereo camera scene.

## How to finish inside Unity

Open this project with Unity `2021.3.37f1`, then run:

`ImmersiveVR > Create Optimized Scaniverse VR Scene`

Unity will import the OBJ and texture, create the material, generate the optimized scene, and set that scene as the enabled build scene.

For command line builds, use:

```bat
"C:\Program Files\Unity\Hub\Editor\2021.3.37f1\Editor\Unity.exe" -batchmode -nographics -quit -projectPath "C:\Users\Ismail's Notebook\ImmersiveVREnvironment\VR-Classroom-Unity-App" -executeMethod CommandLineBuild.BuildOptimizedScaniverseScene -logFile "C:\Users\Ismail's Notebook\ImmersiveVREnvironment\VR-Classroom-Unity-App\Logs\scaniverse-build.log"
```

## Known issue right now

Unity automation could not complete because Unity is not activated on this machine. The editor log reports:

`No valid Unity Editor license found. Please activate your license.`

Activate Unity Hub/Unity Editor first, then run the menu action or command above.

Do not force-close Unity if you have unsaved scene or prefab changes.
