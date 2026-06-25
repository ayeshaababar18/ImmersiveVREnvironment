package com.vrclassroom.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.os.Bundle;
import android.view.View;
import android.view.MotionEvent;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class VrScaniverseActivity extends Activity implements SensorEventListener {

    private static final boolean USE_CLASSROOM_360_DEMO = true;

    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private VrSurfaceView surfaceView;
    private final float[] viewAngles = new float[3];
    private final float[] recenterAngles = new float[3];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }

        surfaceView = new VrSurfaceView(this, viewAngles, recenterAngles);
        setContentView(surfaceView);
        enterImmersiveMode();
        Toast.makeText(this, "Loading VR classroom. Tap once to recenter.", Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enterImmersiveMode();
        surfaceView.onResume();
        if (sensorManager != null && rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override
    protected void onPause() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        surfaceView.onPause();
        super.onPause();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) {
            return;
        }

        float[] sensorMatrix = new float[16];
        float[] remappedMatrix = new float[16];
        float[] orientation = new float[3];
        SensorManager.getRotationMatrixFromVector(sensorMatrix, event.values);

        SensorManager.remapCoordinateSystem(
                sensorMatrix,
                SensorManager.AXIS_X,
                SensorManager.AXIS_Z,
                remappedMatrix
        );
        SensorManager.getOrientation(remappedMatrix, orientation);

        synchronized (viewAngles) {
            viewAngles[0] = orientation[0];
            viewAngles[1] = orientation[1];
            viewAngles[2] = orientation[2];
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    private void recenterView() {
        synchronized (viewAngles) {
            synchronized (recenterAngles) {
                recenterAngles[0] = viewAngles[0];
                recenterAngles[1] = viewAngles[1];
                recenterAngles[2] = viewAngles[2];
            }
        }
        Toast.makeText(this, "View recentered", Toast.LENGTH_SHORT).show();
    }

    private void enterImmersiveMode() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
    }

    private static final class VrSurfaceView extends GLSurfaceView {
        private final VrScaniverseActivity activity;

        VrSurfaceView(VrScaniverseActivity context, float[] viewAngles, float[] recenterAngles) {
            super(context);
            activity = context;
            setEGLContextClientVersion(2);
            setRenderer(new VrRenderer(context, viewAngles, recenterAngles));
            setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                performClick();
                activity.recenterView();
            }
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }
    }

    private static final class VrRenderer implements GLSurfaceView.Renderer {
        private static final String VERTEX_SHADER =
                "uniform mat4 uMvpMatrix;" +
                "attribute vec3 aPosition;" +
                "attribute vec2 aTexCoord;" +
                "varying vec2 vTexCoord;" +
                "void main() {" +
                "  vTexCoord = aTexCoord;" +
                "  gl_Position = uMvpMatrix * vec4(aPosition, 1.0);" +
                "}";

        private static final String FRAGMENT_SHADER =
                "precision mediump float;" +
                "uniform sampler2D uTexture;" +
                "uniform vec4 uViewport;" +
                "varying vec2 vTexCoord;" +
                "void main() {" +
                "  vec2 lensUv = (gl_FragCoord.xy - uViewport.xy) / uViewport.zw;" +
                "  vec2 lens = lensUv * 2.0 - 1.0;" +
                "  lens.x *= 0.92;" +
                "  float edge = dot(lens, lens);" +
                "  if (edge > 0.96) {" +
                "    gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);" +
                "    return;" +
                "  }" +
                "  float vignette = smoothstep(0.96, 0.62, edge);" +
                "  gl_FragColor = texture2D(uTexture, vTexCoord);" +
                "  gl_FragColor.rgb *= mix(0.55, 1.0, vignette);" +
                "}";

        private final Context context;
        private final float[] viewAngles;
        private final float[] recenterAngles;
        private final float[] projection = new float[16];
        private final float[] eyeView = new float[16];
        private final float[] view = new float[16];
        private final float[] mvp = new float[16];
        private final float[] model = new float[16];

        private ObjMesh mesh;
        private int program;
        private int textureId;
        private int width;
        private int height;
        private int aPosition;
        private int aTexCoord;
        private int uMvpMatrix;
        private int uTexture;
        private int uViewport;
        private float panoramaFrontOffsetDegrees = 180f;

        VrRenderer(Context context, float[] viewAngles, float[] recenterAngles) {
            this.context = context.getApplicationContext();
            this.viewAngles = viewAngles;
            this.recenterAngles = recenterAngles;
            Matrix.setIdentityM(model, 0);
        }

        @Override
        public void onSurfaceCreated(GL10 gl, EGLConfig config) {
            GLES20.glClearColor(0.78f, 0.82f, 0.85f, 1f);
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            GLES20.glDisable(GLES20.GL_CULL_FACE);
            GLES20.glLineWidth(2f);

            program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER);
            aPosition = GLES20.glGetAttribLocation(program, "aPosition");
            aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord");
            uMvpMatrix = GLES20.glGetUniformLocation(program, "uMvpMatrix");
            uTexture = GLES20.glGetUniformLocation(program, "uTexture");
            uViewport = GLES20.glGetUniformLocation(program, "uViewport");

            try {
                if (USE_CLASSROOM_360_DEMO) {
                    mesh = ObjMesh.createPanoramaSphere(64, 32);
                    textureId = loadTexture(context, "scaniverse/classroom360.jpg");
                } else {
                    mesh = ObjMesh.load(context, "scaniverse/environment.obj");
                    textureId = loadTexture(context, "scaniverse/texture.jpg");
                }
            } catch (IOException ex) {
                throw new RuntimeException("Could not load VR classroom assets", ex);
            }
        }

        @Override
        public void onSurfaceChanged(GL10 gl, int width, int height) {
            this.width = width;
            this.height = height;
        }

        @Override
        public void onDrawFrame(GL10 gl) {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
            if (mesh == null) {
                return;
            }

            int halfWidth = width / 2;
            int lensSize = Math.min(halfWidth, height);
            int lensY = (height - lensSize) / 2;
            int leftX = (halfWidth - lensSize) / 2;
            int rightX = halfWidth + (halfWidth - lensSize) / 2;

            renderEye(leftX, lensY, lensSize, lensSize, -0.032f);
            renderEye(rightX, lensY, lensSize, lensSize, 0.032f);
            drawCenterDivider();
        }

        private void renderEye(int x, int y, int eyeWidth, int eyeHeight, float eyeOffset) {
            GLES20.glViewport(x, y, eyeWidth, eyeHeight);
            GLES20.glEnable(GLES20.GL_SCISSOR_TEST);
            GLES20.glScissor(x, y, eyeWidth, eyeHeight);
            float aspect = eyeWidth / (float) Math.max(1, eyeHeight);
            Matrix.perspectiveM(projection, 0, 82f, aspect, 0.05f, 80f);

            float yaw;
            float pitch;
            float roll;
            synchronized (viewAngles) {
                synchronized (recenterAngles) {
                    yaw = viewAngles[0] - recenterAngles[0];
                    pitch = viewAngles[1] - recenterAngles[1];
                    roll = viewAngles[2] - recenterAngles[2];
                }
            }

            Matrix.setIdentityM(view, 0);
            if (USE_CLASSROOM_360_DEMO) {
                Matrix.rotateM(view, 0, (float) Math.toDegrees(roll) * 0.15f, 0f, 0f, 1f);
                Matrix.rotateM(view, 0, (float) Math.toDegrees(pitch), 1f, 0f, 0f);
                Matrix.rotateM(view, 0, panoramaFrontOffsetDegrees - (float) Math.toDegrees(yaw), 0f, 1f, 0f);
            } else {
                Matrix.translateM(view, 0, -eyeOffset, -1.55f, -0.25f);
                Matrix.rotateM(view, 0, (float) Math.toDegrees(roll) * 0.15f, 0f, 0f, 1f);
                Matrix.rotateM(view, 0, (float) Math.toDegrees(pitch), 1f, 0f, 0f);
                Matrix.rotateM(view, 0, -(float) Math.toDegrees(yaw), 0f, 1f, 0f);
            }
            System.arraycopy(view, 0, eyeView, 0, view.length);
            Matrix.multiplyMM(mvp, 0, projection, 0, eyeView, 0);
            Matrix.multiplyMM(mvp, 0, mvp, 0, model, 0);

            GLES20.glUseProgram(program);
            GLES20.glUniformMatrix4fv(uMvpMatrix, 1, false, mvp, 0);
            GLES20.glUniform4f(uViewport, x, y, eyeWidth, eyeHeight);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId);
            GLES20.glUniform1i(uTexture, 0);

            mesh.positions.position(0);
            GLES20.glEnableVertexAttribArray(aPosition);
            GLES20.glVertexAttribPointer(aPosition, 3, GLES20.GL_FLOAT, false, 0, mesh.positions);

            mesh.texCoords.position(0);
            GLES20.glEnableVertexAttribArray(aTexCoord);
            GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, mesh.texCoords);

            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount);

            GLES20.glDisableVertexAttribArray(aPosition);
            GLES20.glDisableVertexAttribArray(aTexCoord);
            GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
        }

        private void drawCenterDivider() {
            GLES20.glViewport(0, 0, width, height);
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            GLES20.glEnable(GLES20.GL_SCISSOR_TEST);
            GLES20.glScissor(Math.max(0, width / 2 - 2), 0, 4, height);
            GLES20.glClearColor(0.02f, 0.02f, 0.02f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            GLES20.glClearColor(0.78f, 0.82f, 0.85f, 1f);
        }

        private static int loadTexture(Context context, String assetPath) throws IOException {
            int[] texture = new int[1];
            GLES20.glGenTextures(1, texture, 0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture[0]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inScaled = false;
            try (InputStream stream = context.getAssets().open(assetPath)) {
                Bitmap bitmap = BitmapFactory.decodeStream(stream, null, options);
                if (bitmap == null) {
                    throw new IOException("Texture decode failed: " + assetPath);
                }
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0);
                GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
                bitmap.recycle();
            }
            return texture[0];
        }

        private static int createProgram(String vertexSource, String fragmentSource) {
            int vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource);
            int fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource);
            int program = GLES20.glCreateProgram();
            GLES20.glAttachShader(program, vertex);
            GLES20.glAttachShader(program, fragment);
            GLES20.glLinkProgram(program);
            int[] status = new int[1];
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
            if (status[0] == 0) {
                throw new RuntimeException(GLES20.glGetProgramInfoLog(program));
            }
            return program;
        }

        private static int compileShader(int type, String source) {
            int shader = GLES20.glCreateShader(type);
            GLES20.glShaderSource(shader, source);
            GLES20.glCompileShader(shader);
            int[] status = new int[1];
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
            if (status[0] == 0) {
                throw new RuntimeException(GLES20.glGetShaderInfoLog(shader));
            }
            return shader;
        }
    }

    private static final class ObjMesh {
        final FloatBuffer positions;
        final FloatBuffer texCoords;
        final int vertexCount;

        ObjMesh(FloatBuffer positions, FloatBuffer texCoords, int vertexCount) {
            this.positions = positions;
            this.texCoords = texCoords;
            this.vertexCount = vertexCount;
        }

        static ObjMesh load(Context context, String assetPath) throws IOException {
            FloatList sourcePositions = new FloatList(800_000);
            FloatList sourceTexCoords = new FloatList(600_000);
            FloatList outPositions = new FloatList(3_100_000);
            FloatList outTexCoords = new FloatList(2_100_000);

            float minX = Float.MAX_VALUE;
            float minY = Float.MAX_VALUE;
            float minZ = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE;
            float maxY = -Float.MAX_VALUE;
            float maxZ = -Float.MAX_VALUE;

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(context.getAssets().open(assetPath)))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("v ")) {
                        String[] parts = line.split("\\s+");
                        float x = Float.parseFloat(parts[1]);
                        float y = Float.parseFloat(parts[2]);
                        float z = Float.parseFloat(parts[3]);
                        sourcePositions.add(x);
                        sourcePositions.add(y);
                        sourcePositions.add(z);
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);
                        minZ = Math.min(minZ, z);
                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                        maxZ = Math.max(maxZ, z);
                    } else if (line.startsWith("vt ")) {
                        String[] parts = line.split("\\s+");
                        sourceTexCoords.add(Float.parseFloat(parts[1]));
                        sourceTexCoords.add(Float.parseFloat(parts[2]));
                    } else if (line.startsWith("f ")) {
                        String[] parts = line.split("\\s+");
                        for (int i = 1; i <= 3; i++) {
                            String[] refs = parts[i].split("/");
                            int positionIndex = Integer.parseInt(refs[0]) - 1;
                            int texIndex = refs.length > 1 && refs[1].length() > 0 ? Integer.parseInt(refs[1]) - 1 : 0;
                            int pOffset = positionIndex * 3;
                            int uvOffset = texIndex * 2;
                            outPositions.add(sourcePositions.get(pOffset));
                            outPositions.add(sourcePositions.get(pOffset + 1));
                            outPositions.add(sourcePositions.get(pOffset + 2));
                            outTexCoords.add(sourceTexCoords.size() == 0 ? 0f : sourceTexCoords.get(uvOffset));
                            outTexCoords.add(sourceTexCoords.size() == 0 ? 0f : sourceTexCoords.get(uvOffset + 1));
                        }
                    }
                }
            }

            float centerX = (minX + maxX) * 0.5f;
            float centerZ = (minZ + maxZ) * 0.5f;
            float largestAxis = Math.max(maxX - minX, Math.max(maxY - minY, maxZ - minZ));
            float scale = largestAxis > 0f ? 4.5f / largestAxis : 1f;

            float[] positionArray = outPositions.toArray();
            for (int i = 0; i < positionArray.length; i += 3) {
                positionArray[i] = (outPositions.get(i) - centerX) * scale;
                positionArray[i + 1] = (outPositions.get(i + 1) - minY) * scale;
                positionArray[i + 2] = (outPositions.get(i + 2) - centerZ) * scale;
            }

            float[] texArray = outTexCoords.toArray();

            return new ObjMesh(toBuffer(positionArray), toBuffer(texArray), positionArray.length / 3);
        }

        static ObjMesh createPanoramaSphere(int longitudeSegments, int latitudeSegments) {
            FloatList positions = new FloatList(longitudeSegments * latitudeSegments * 18);
            FloatList texCoords = new FloatList(longitudeSegments * latitudeSegments * 12);
            float radius = 12f;

            for (int y = 0; y < latitudeSegments; y++) {
                float v0 = y / (float) latitudeSegments;
                float v1 = (y + 1) / (float) latitudeSegments;
                float theta0 = (float) (v0 * Math.PI);
                float theta1 = (float) (v1 * Math.PI);

                for (int x = 0; x < longitudeSegments; x++) {
                    float u0 = x / (float) longitudeSegments;
                    float u1 = (x + 1) / (float) longitudeSegments;
                    float phi0 = (float) (u0 * Math.PI * 2.0);
                    float phi1 = (float) (u1 * Math.PI * 2.0);

                    addSphereVertex(positions, texCoords, radius, theta0, phi0, 1f - u0, v0);
                    addSphereVertex(positions, texCoords, radius, theta1, phi0, 1f - u0, v1);
                    addSphereVertex(positions, texCoords, radius, theta1, phi1, 1f - u1, v1);

                    addSphereVertex(positions, texCoords, radius, theta0, phi0, 1f - u0, v0);
                    addSphereVertex(positions, texCoords, radius, theta1, phi1, 1f - u1, v1);
                    addSphereVertex(positions, texCoords, radius, theta0, phi1, 1f - u1, v0);
                }
            }

            float[] positionArray = positions.toArray();
            float[] texArray = texCoords.toArray();
            return new ObjMesh(toBuffer(positionArray), toBuffer(texArray), positionArray.length / 3);
        }

        private static void addSphereVertex(FloatList positions, FloatList texCoords,
                                            float radius, float theta, float phi, float u, float v) {
            float sinTheta = (float) Math.sin(theta);
            float x = radius * sinTheta * (float) Math.sin(phi);
            float y = radius * (float) Math.cos(theta);
            float z = radius * sinTheta * (float) Math.cos(phi);
            positions.add(x);
            positions.add(y);
            positions.add(z);
            texCoords.add(u);
            texCoords.add(v);
        }

        private static FloatBuffer toBuffer(float[] values) {
            ByteBuffer byteBuffer = ByteBuffer.allocateDirect(values.length * 4);
            byteBuffer.order(ByteOrder.nativeOrder());
            FloatBuffer buffer = byteBuffer.asFloatBuffer();
            buffer.put(values);
            buffer.position(0);
            return buffer;
        }
    }

    private static final class FloatList {
        private float[] values;
        private int size;

        FloatList(int capacity) {
            values = new float[Math.max(16, capacity)];
        }

        int size() {
            return size;
        }

        void add(float value) {
            if (size == values.length) {
                float[] next = new float[values.length + (values.length / 2)];
                System.arraycopy(values, 0, next, 0, values.length);
                values = next;
            }
            values[size++] = value;
        }

        float get(int index) {
            return values[index];
        }

        float[] toArray() {
            float[] result = new float[size];
            System.arraycopy(values, 0, result, 0, size);
            return result;
        }
    }
}
