# Tasks — Immersive VR Classroom (Production Refactor)

Implementation plan. Checkboxes track completion. **Dependencies** are noted per
task; tasks with no dependency can proceed in parallel. Primary file:
`app/src/main/assets/vr_classroom.html` (teacher side:
`app/src/main/assets/teacher_dashboard.html`).

Legend: `[ ]` todo · `[~]` in progress · `[x]` done · _Depends on:_ prerequisites.

---

## Task 1 — Fix 360° sky sphere rendering (B1)
_Depends on: none._

- [~] 1.1 Verify the 360 sky **texture actually loads** (log/await
  `materialtextureloaded`; confirm asset path resolves inside the WebView).
- [~] 1.2 Gate VR entry until the sky texture is loaded (no void during swap).
- [~] 1.3 **Enable the sky in VR mode:** set unlit `shader: flat`,
  `side = BackSide`, and `frustumCulled = false` on the sky mesh.
- [~] 1.4 **Check LOD / culling:** confirm sky radius sits inside the camera
  `far` plane; raise `far` if needed; ensure no LOD swap leaves a black frame.
- [~] 1.5 Verify on device: environment visible, no black void, both eyes.

**Acceptance:** 360° environment visible in mono and stereoscopic VR; no black void.

---

## Task 2 — Scale VR HUD buttons (B2)
_Depends on: none._

- [~] 2.1 **Increase button size to ~0.7–1.0 units** at HUD distance; match the
  collider/hit area to the visible size.
- [~] 2.2 Centralize button sizing/styling so all HUD controls are consistent.
- [~] 2.3 Add visible hover/focus state (blue palette) and gaze dwell ring.
- [~] 2.4 **Test gaze responsiveness:** fuse/dwell reliably triggers each button.
- [~] 2.5 **Test remote responsiveness:** Bluetooth remote/gamepad `select`
  activates the gazed button identically.

**Acceptance:** every HUD control is reliably activatable by gaze and by Bluetooth remote.

---

## Task 3 — Fix whiteboard texture pipeline (B3)
_Depends on: none (parallel with 1 and 2)._

- [~] 3.1 **Debug Firebase `child_added`:** confirm the correct ref/path and that
  the listener fires for each stroke; log received payloads.
- [~] 3.2 Initialize the whiteboard **canvas with a white/light background** (empty board is not black).
- [~] 3.3 **Render strokes to the canvas** incrementally via `applyStroke`.
- [~] 3.4 **Force `needsUpdate`** on the texture each frame a stroke is applied
  (coalesce bursts to once per rAF).
- [~] 3.5 Set whiteboard material to `shader: flat` so it is not shaded to black.
- [~] 3.6 Rebuild full board state on join/reconnect via one-time `value` read.

**Acceptance:** whiteboard shows live strokes clearly (not black); updates appear < 500 ms.

---

## Task 4 — Professional UI polish
_Depends on: Task 2 (HUD structure must exist to re-skin)._

- [~] 4.1 Define color tokens (CSS vars + JS constants): indigo `#6366f1`,
  blue `#3b82f6`, gray `#1e293b`, white, red `#ef4444`.
- [~] 4.2 **Apply blue/gray/white scheme** across HUD, overlays, and teacher dashboard.
- [~] 4.3 **Fix typography:** consistent, in-headset-legible type ramp and weights.
- [~] 4.4 **Add hand-raise notifications** (student request + teacher ack toast).
- [~] 4.5 Add a connection/status indicator styled with the tokens.

**Acceptance:** consistent professional theme; readable typography; hand-raise notifications work.

---

## Task 5 — Network recovery
_Depends on: Task 3 (whiteboard resync hooks into reconnect)._

- [~] 5.1 Introduce a `ConnectionManager` owning audio, screen-share, and Firebase state.
- [~] 5.2 **Implement exponential backoff** reconnect (base 1 s, ×2, cap 30 s, ±20% jitter).
- [~] 5.3 **Silent auto-reconnect:** background retries; non-blocking "Reconnecting…" toast.
- [~] 5.4 On reconnect, resubscribe listeners, replay missed whiteboard strokes, resume media.
- [~] 5.5 **Show status UI** (blue=connected/info, red=error) + manual retry after cap sustained.

**Acceptance:** audio/screen/whiteboard recover silently after a transient drop; status is visible.

---

## Task 6 — Testing & validation
_Depends on: Tasks 1–5._

- [~] 6.1 **60 FPS check** in stereoscopic mode on target hardware.
- [~] 6.2 **3 s load-time** check (scene interactive within 3 s, warm connection).
- [~] 6.3 **< 500 ms latency** check for whiteboard and screen-share updates.
- [~] 6.4 **Real Cardboard device** pass: validate B1/B2/B3 fixes end to end.
- [~] 6.5 Fault-injection: drop network and confirm silent auto-reconnect + resync.
- [~] 6.6 Walk the Success Criteria in `requirements.md` §5 and tick each item.

**Acceptance:** all success criteria in requirements.md §5 verified on a real device.

---

### Dependency summary

```
Task 1 (sky) ─┐
Task 2 (HUD) ─┼─ parallel ─► Task 4 (UI)  ─┐
Task 3 (wb)  ─┘               Task 5 (net) ─┼─► Task 6 (test & validate)
                                            ┘
Task 4 depends on Task 2 · Task 5 depends on Task 3 · Task 6 depends on 1–5
```
