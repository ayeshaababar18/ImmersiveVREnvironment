using Fusion;
using UnityEngine;

namespace ImmersiveVREnvironment.Classroom
{
    public class Whiteboard : NetworkBehaviour
    {
        [Header("Whiteboard Settings")]
        public int textureSize = 1024;
        public int brushSize = 5;
        public Color brushColor = Color.black;

        private Texture2D _texture;
        private Renderer _renderer;
        private Vector2 _lastTouchPos;
        private bool _touchingLastFrame;

        private void Awake()
        {
            _renderer = GetComponent<Renderer>();
            
            // Create a blank white texture
            _texture = new Texture2D(textureSize, textureSize, TextureFormat.RGBA32, false);
            Color[] pixels = new Color[textureSize * textureSize];
            for (int i = 0; i < pixels.Length; i++)
                pixels[i] = Color.white;
                
            _texture.SetPixels(pixels);
            _texture.Apply();
            
            _renderer.material.mainTexture = _texture;
        }

        // Called locally by a player's raycast (e.g., VR controller pointing at board)
        public void DrawAtPosition(Vector2 textureCoord, bool isDrawing)
        {
            if (!isDrawing)
            {
                _touchingLastFrame = false;
                return;
            }

            int x = (int)(textureCoord.x * textureSize);
            int y = (int)(textureCoord.y * textureSize);
            Vector2 currentPos = new Vector2(x, y);

            if (_touchingLastFrame)
            {
                // To avoid gaps if moving fast, we can draw a line, 
                // but for simplicity in RPCs, we just send the point and let the RPC interpolate or draw a stamp.
                // Sending RPC for the stroke
                Rpc_DrawPoint(currentPos, brushSize, brushColor);
            }
            else
            {
                Rpc_DrawPoint(currentPos, brushSize, brushColor);
            }

            _lastTouchPos = currentPos;
            _touchingLastFrame = true;
        }

        [Rpc(RpcSources.All, RpcTargets.All)]
        public void Rpc_DrawPoint(Vector2 pos, int size, Color color)
        {
            int startX = Mathf.Max(0, (int)pos.x - size);
            int startY = Mathf.Max(0, (int)pos.y - size);
            int endX = Mathf.Min(textureSize - 1, (int)pos.x + size);
            int endY = Mathf.Min(textureSize - 1, (int)pos.y + size);

            // Draw a circle stamp
            for (int x = startX; x <= endX; x++)
            {
                for (int y = startY; y <= endY; y++)
                {
                    float dist = Vector2.Distance(new Vector2(x, y), pos);
                    if (dist <= size)
                    {
                        _texture.SetPixel(x, y, color);
                    }
                }
            }
            
            _texture.Apply();
        }

        [Rpc(RpcSources.StateAuthority, RpcTargets.All)]
        public void Rpc_ClearBoard()
        {
            ClearLocal();
        }

        /// <summary>Clears this device's board for Firebase-driven teacher updates.</summary>
        public void ClearLocal()
        {
            Color[] pixels = new Color[textureSize * textureSize];
            for (int i = 0; i < pixels.Length; i++)
                pixels[i] = Color.white;
                
            _texture.SetPixels(pixels);
            _texture.Apply();
        }

        public void DrawStroke(System.Collections.Generic.List<Vector2> normalizedPoints, Color color, float size)
        {
            if (normalizedPoints == null || normalizedPoints.Count == 0) return;

            int intSize = (int)size;
            
            if (normalizedPoints.Count == 1)
            {
                Vector2 pos = new Vector2(normalizedPoints[0].x * textureSize, normalizedPoints[0].y * textureSize);
                DrawPointLocal(pos, intSize, color);
                _texture.Apply();
                return;
            }

            for (int i = 0; i < normalizedPoints.Count - 1; i++)
            {
                Vector2 start = new Vector2(normalizedPoints[i].x * textureSize, normalizedPoints[i].y * textureSize);
                Vector2 end = new Vector2(normalizedPoints[i+1].x * textureSize, normalizedPoints[i+1].y * textureSize);
                
                float dist = Vector2.Distance(start, end);
                int steps = Mathf.Max(1, (int)(dist / (intSize * 0.5f)));

                for (int j = 0; j <= steps; j++)
                {
                    float t = (float)j / steps;
                    Vector2 pos = Vector2.Lerp(start, end, t);
                    DrawPointLocal(pos, intSize, color);
                }
            }
            _texture.Apply();
        }

        private void DrawPointLocal(Vector2 pos, int size, Color color)
        {
            int startX = Mathf.Max(0, (int)pos.x - size);
            int startY = Mathf.Max(0, (int)pos.y - size);
            int endX = Mathf.Min(textureSize - 1, (int)pos.x + size);
            int endY = Mathf.Min(textureSize - 1, (int)pos.y + size);

            for (int x = startX; x <= endX; x++)
            {
                for (int y = startY; y <= endY; y++)
                {
                    float dist = Vector2.Distance(new Vector2(x, y), pos);
                    if (dist <= size)
                    {
                        _texture.SetPixel(x, y, color);
                    }
                }
            }
        }
    }
}
