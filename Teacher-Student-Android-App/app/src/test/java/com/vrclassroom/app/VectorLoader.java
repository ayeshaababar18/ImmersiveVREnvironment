package com.vrclassroom.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Loads shared test vectors from the test resources folder
 * ({@code src/test/resources/vectors/<name>.json}).
 *
 * The same files exist in {@code Teacher-Web-Dashboard/tests/vectors/}; the JS tests
 * and the Java twins run against identical data.
 */
public final class VectorLoader {

    private VectorLoader() {}

    /** Returns the raw text of {@code vectors/<name>.json}. */
    public static String loadText(String name) {
        String path = "vectors/" + name + ".json";
        ClassLoader loader = VectorLoader.class.getClassLoader();
        try (InputStream in = loader.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Test vector not found on classpath: " + path);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read test vector: " + path, e);
        }
    }

    /** Parses {@code vectors/<name>.json} whose root is a JSON object. */
    public static JSONObject loadObject(String name) {
        try {
            return new JSONObject(loadText(name));
        } catch (JSONException e) {
            throw new IllegalStateException("Test vector is not a JSON object: " + name, e);
        }
    }

    /** Parses {@code vectors/<name>.json} whose root is a JSON array. */
    public static JSONArray loadArray(String name) {
        try {
            return new JSONArray(loadText(name));
        } catch (JSONException e) {
            throw new IllegalStateException("Test vector is not a JSON array: " + name, e);
        }
    }
}
