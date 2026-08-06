# 🏫 Unity Center Board Setup Guide

To ensure that **both the PDF slides and the Interactive Whiteboard** show up on the center board of your classroom 3D model, you need to set up two slightly overlapping layers on the board.

Since a single `Renderer` in Unity can only display one main texture easily, the best way to layer the projector slides *underneath* the whiteboard drawings is to use two separate Quad planes on the wall.

### Step-by-Step Setup in the Unity Editor:

1. **Locate the Center Board:**
   Find the mesh/object in your 3D classroom scene that represents the main whiteboard/projector screen.

2. **Create the Projector Layer (Background):**
   - Right-click the center board object in the Hierarchy → `3D Object` → `Quad`.
   - Name it `ProjectorScreen`.
   - Scale it to fit the dimensions of the board perfectly.
   - Set its Z-position so it rests exactly on the surface of the board.
   - Attach the `ProjectorManager.cs` script to this `ProjectorScreen` object.
   - Drag the `ProjectorScreen`'s MeshRenderer into the *Projector Screen* slot on the script.

3. **Create the Whiteboard Layer (Foreground):**
   - Right-click the center board object again → `3D Object` → `Quad`.
   - Name it `WhiteboardCanvas`.
   - Scale it to be exactly the same size as the `ProjectorScreen`.
   - Move its Z-position *very slightly* forward (e.g., `-0.001` relative to the board) so it sits just in front of the projector screen without clipping (Z-fighting).
   - Create a new Material in your Assets folder named `TransparentWhiteboardMat`. Change its Shader to `Unlit/Transparent` (or a similar transparent shader).
   - Apply this material to the `WhiteboardCanvas`.
   - Attach the `Whiteboard.cs` script to this `WhiteboardCanvas` object.
   - Also ensure `FirebaseWhiteboardSync.cs` is active and referencing this whiteboard.

### Why this works:
- When a PDF slide is loaded, it appears on the back layer (`ProjectorScreen`).
- When the teacher draws, it draws on the front layer (`WhiteboardCanvas`). Because the whiteboard's material is transparent, the slides remain fully visible underneath the drawn lines!
