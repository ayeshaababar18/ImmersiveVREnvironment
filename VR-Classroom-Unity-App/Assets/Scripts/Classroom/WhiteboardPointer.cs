using UnityEngine;
using Fusion;

namespace ImmersiveVREnvironment.Classroom
{
    public class WhiteboardPointer : NetworkBehaviour
    {
        [Header("Pointer Settings")]
        public Transform raycastOrigin;
        public float reachDistance = 5f;
        public LayerMask whiteboardLayer;

        [Header("Input (Optional)")]
        // If true, it draws whenever the pointer hits the board. 
        // If false, you'd trigger Draw() manually (e.g. via controller trigger).
        public bool autoDrawOnHit = true; 

        private bool _isDrawing;

        public override void FixedUpdateNetwork()
        {
            if (!HasStateAuthority) return;

            // Simple raycast to find the whiteboard
            if (Physics.Raycast(raycastOrigin.position, raycastOrigin.forward, out RaycastHit hit, reachDistance, whiteboardLayer))
            {
                Whiteboard whiteboard = hit.collider.GetComponent<Whiteboard>();
                if (whiteboard != null)
                {
                    // Check input here if not autoDrawOnHit (e.g. Input.GetButton("Fire1"))
                    bool shouldDraw = autoDrawOnHit || Input.GetMouseButton(0) || Input.GetButton("Fire1");
                    
                    whiteboard.DrawAtPosition(hit.textureCoord, shouldDraw);
                    _isDrawing = shouldDraw;
                    return;
                }
            }

            // If we didn't hit or aren't drawing, but we were previously drawing
            if (_isDrawing)
            {
                _isDrawing = false;
                // Just send a false to stop drawing cleanly
                // Note: requires tracking last touched whiteboard if multiple exist.
            }
        }
    }
}
