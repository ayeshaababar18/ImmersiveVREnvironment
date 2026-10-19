# Design — Immersive VR Classroom (Production Refactor)

This document describes the architecture and the concrete fixes for the three
blocking issues (B1 sky, B2 controllers, B3 whiteboard) plus the supporting UI
and network-recovery work. The scene lives in
`app/src/main/assets/vr_classroom.html` and runs inside an Android WebView using
A-Frame + WebXR (with `webxr-polyfill.min.js` as fallback).

## 1. A-Frame Scene Graph

```
<a-scene webxr renderer="colorManagement:true; sortObjects:true">
  ├─ <a-assets>
  │     ├─ <canvas id="whiteboardCanvas">        off-screen draw target
  │     ├─ <canvas id="screenCanvas">            screen-share frame target
  │     └─ <img  id="skyTexture">                360 equirectangular image
  │
  ├─ <a-sky id="environment" src="#skyTexture">  360 environment (B1)
  │
  ├─ <a-entity id="screenShare"                  curved/flat display surface
  │       geometry … material="src: #screenCanvas; shader: flat">
  │
  ├─ <a-entity id="whiteboard"                   whiteboard surface (B3)
  │       material="src: #whiteboardCanvas; shader: flat">
  │
  ├─ <a-entity id="rig" position="0 1.6 0">      player rig (eye height)
  │     └─ <a-camera>
  │           ├─ <a-cursor fuse="true" fuseTimeout="1200">   gaze cursor
  │           └─ <a-entity id="hud">            head-locked HUD (B2)
  │                 ├─ button: Mic
  │                 ├─ button: Raise Hand
  │                 ├─ button: Reconnect/Status
  │                 └─ status label
  │
  └─ <a-entity id="statusToast">                 transient notifications
```

Design rules:
- The **HUD is parented to the camera** so controls stay reachable regardless of head rotation.
- Display surfaces (`screenShare`, `whiteboard`) use `shader: flat` so lighting
  never darkens the texture (a contributor to the "black" symptom).
- Canvas elements are declared in `<a-assets>` so A-Frame manages them as
  `THREE.CanvasTexture` sources.

## 2. WebXR / Cardboard Stereoscopic Setup

- Feature-detect `navigator.xr`; if absent, load `webxr-polyfill.min.js` and
  initialize the polyfill **before** `<a-scene>` boots.
- Request an `immersive-vr` session; A-Frame's VR button triggers the headset split.
- Enable magic-window / device-orientation controls as the mono fallback for
  phones not seated in a headset.
- Renderer configured for `antialias:true`, `foveation` where supported, and a
  capped `pixelRatio` (≤ 2) to protect the 60 FPS budget.

## 3. Sky Sphere 360 Rendering (fix B1)

Root causes to eliminate:
1. Sky texture not finished loading when VR mode starts → black.
2. Sky geometry culled, or radius inside the camera far plane edge.
3. Lit material darkening the sky to black in VR.

Design:
- Use `<a-sky>` with a preloaded `<img>` asset and wait on A-Frame's
  `loaded`/`materialtextureloaded` event before enabling VR entry.
- Set the sky material to **unlit flat** so it is never shaded to black.
- Force `material.side = THREE.BackSide`, `frustumCulled = false` on the sky
  mesh so it is drawn from inside and never culled.
- Keep the sky radius comfortably inside the camera `far` plane; set an explicit
  large `far` (e.g. 2000) so sphere + content both fit.
- No LOD swapping on the sky itself; if a lower-res placeholder is used, swap it
  for the full-res texture only after `child`/load completes (prevents the void
  during the swap).

## 4. HUD Controller Scaling (fix B2)

- Scale interactive HUD buttons to **0.7–1.0 world units** at their HUD distance
  (roughly 1 m from the camera), so the gaze cursor can comfortably hit them.
- Centralize button sizing in one component/config so all buttons share size,
  padding, and hit area; the collider must match the visible size.
- **Dual input:**
  - Gaze: `a-cursor` with `fuse="true"` and a visible dwell ring.
  - Bluetooth remote / gamepad: map `select` / primary button to emit the same
    `click` on the currently-gazed entity.
- Provide clear hover/focus states (color shift toward the blue palette) so the
  user knows what is targeted.

## 5. Whiteboard Canvas → Texture Pipeline (fix B3)

Root causes to eliminate:
1. `child_added` listener not firing / wrong Firebase ref → nothing drawn.
2. Canvas drawn but `texture.needsUpdate` never set → stale/black texture.
3. Whiteboard material lit, darkening to black.

Pipeline:
```
Firebase /whiteboard/{session}/strokes
        │  on('child_added')
        ▼
  applyStroke(canvasCtx, stroke)      draw incremental stroke to 2D canvas
        │
        ▼
  whiteboardTexture.needsUpdate = true   force GPU re-upload each stroke
        │
        ▼
  <a-entity material="src:#whiteboardCanvas; shader:flat">   visible surface
```

Design:
- Initialize the canvas with a **white (or light) background** so an empty board
  is never black.
- Use `child_added` for incremental strokes (append-only) and a one-time
  `value` read on join to rebuild existing strokes in order.
- Batch `needsUpdate` to once per animation frame (coalesce bursts) to stay
  within the latency/FPS budget while still flushing within < 500 ms.
- Material uses `shader: flat` and `transparent:false` so strokes render at full
  contrast.

## 6. Professional UI Color Scheme

Centralize as tokens (CSS vars + JS constants) and apply across HUD, 2D overlays,
and the teacher dashboard:

| Token | Hex | Usage |
|-------|-----|-------|
| `--brand-indigo` | `#6366f1` | primary buttons, active states |
| `--brand-blue` | `#3b82f6` | links, secondary accents, focus ring |
| `--surface-gray` | `#1e293b` | panels, HUD backgrounds, bars |
| `--text-white` | `#ffffff` | primary text on dark surfaces |
| `--alert-red` | `#ef4444` | errors, disconnect, destructive actions |

- Typography: single scalable type ramp sized for in-headset legibility;
  consistent weights for titles vs. body.
- Hand-raise notifications and connection status render as `statusToast` entities
  using these tokens (blue = info, red = error).

## 7. Network Recovery Strategy

- A single `ConnectionManager` owns audio, screen-share, and Firebase connection
  state and emits status events to the HUD.
- **Exponential backoff** reconnect: base 1 s, factor 2, cap 30 s, with ±20%
  jitter to avoid thundering-herd on classroom-wide drops.
- **Silent auto-reconnect:** retries happen in the background; the user only sees
  a non-blocking "Reconnecting…" toast and a status dot (blue→red→blue).
- On reconnect: resubscribe Firebase listeners, replay missed whiteboard strokes
  via a `value` resync, and resume media streams.
- Give up to a user-visible "Disconnected — retry" control only after the backoff
  cap is sustained (e.g. > ~2 min of continuous failure).
```
state: CONNECTED → (drop) → RECONNECTING(backoff) → CONNECTED
                                   │ cap exceeded
                                   ▼
                               DISCONNECTED (manual retry offered)
```
