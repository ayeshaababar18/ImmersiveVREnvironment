using System.IO;
using System.Text.RegularExpressions;
using UnityEngine;
using UnityEditor.Android;

public sealed class AndroidGradlePackagingFix : IPostGenerateGradleAndroidProject
{
    public int callbackOrder
    {
        get { return 1000; }
    }

    public void OnPostGenerateGradleAndroidProject(string path)
    {
        var gradleRoot = Directory.GetParent(path).FullName;
        PatchLauncherGradle(Path.Combine(gradleRoot, "launcher", "build.gradle"));
        PatchLauncherGradle(Path.Combine(path, "..", "launcher", "build.gradle"));
    }

    private static void PatchLauncherGradle(string launcherGradlePath)
    {
        launcherGradlePath = Path.GetFullPath(launcherGradlePath);
        if (!File.Exists(launcherGradlePath))
        {
            return;
        }

        var text = File.ReadAllText(launcherGradlePath);

        if (!text.Contains("useLegacyPackaging"))
        {
            text = Regex.Replace(
                text,
                @"(?m)^(\s*)packagingOptions\s*\{\s*$",
                "$0\r\n$1    jniLibs {\r\n$1        useLegacyPackaging = true\r\n$1    }",
                RegexOptions.None,
                System.TimeSpan.FromSeconds(2));
        }

        text = Regex.Replace(text, @"enableSplit\s*=\s*true", "enableSplit = false");

        File.WriteAllText(launcherGradlePath, text);
        Debug.Log("Patched Android launcher Gradle packaging options: " + launcherGradlePath);
    }
}
