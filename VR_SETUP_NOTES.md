# WebXR Scene Notes

## Will this approach work?

Yes, replacing a 360 projection sphere with a real GLB model is the right approach for a scanned 3D environment. A-Frame will load the model into a WebXR scene, and the browser/device handles the stereo camera setup when VR mode starts.

The main limitation is device support: the VR button enters stereoscopic WebXR only on browsers and headsets that support immersive VR. Desktop browsers with a connected headset and Android browsers with WebXR support are the best targets. iOS Safari does not reliably support this workflow.

## Current asset profile

- Source: `Scaniverse.glb`
- Runtime copy: `model.glb`
- Size: 21.9 MB
- Meshes: 1
- Materials: 1
- Textures: 1 embedded JPEG
- Vertices: 253,454
- Triangles: 334,032

## Performance choices already applied

- The scene uses the local `model.glb` path requested by the implementation.
- The model is automatically centered, scaled, and placed on the floor after loading.
- Antialiasing is disabled to reduce mobile GPU pressure.
- Camera far clipping is limited to avoid wasting depth precision.
- Shadow map size is capped at 1024 for a better mobile VR balance.
- The model's meshes are marked for shadow casting and receiving.

## Optional deeper asset optimization

For best mobile VR performance, make an optimized copy of the GLB with a trusted local tool such as glTF-Transform or Blender:

```bash
npx @gltf-transform/cli optimize Scaniverse.glb model.glb --texture-compress webp --texture-size 2048 --simplify
```

Only run that command if you are comfortable downloading and executing the optimizer package from npm. A safer option is to install glTF-Transform or Blender yourself first, then run the equivalent optimization locally.
