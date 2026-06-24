import os

ndk_dir = "/home/mujtaba/Unity/Hub/Editor/6000.4.9f1/Editor/Data/PlaybackEngines/AndroidPlayer/NDK/"
wrong_prefix = "/home/mujtaba/Unity/Hub/Editor/6000.4.9f1/Editor/Data/PlaybackEngines/AndroidPlayer/NDK/android-ndk-r27c/"
correct_prefix = "/home/mujtaba/Unity/Hub/Editor/6000.4.9f1/Editor/Data/PlaybackEngines/AndroidPlayer/NDK/"

fixed_count = 0
for root, dirs, files in os.walk(ndk_dir):
    for name in files + dirs:
        path = os.path.join(root, name)
        if os.path.islink(path):
            target = os.readlink(path)
            # Sometimes absolute paths
            if target.startswith(wrong_prefix):
                new_target = target.replace(wrong_prefix, correct_prefix, 1)
                os.remove(path)
                os.symlink(new_target, path)
                fixed_count += 1
                print(f"Fixed {path} -> {new_target}")
            # Or if it's a relative path that's somehow messed up, but let's check absolute first
            elif not os.path.exists(os.path.join(root, target)):
                # If target starts with android-ndk-r27c/ relatively
                if target.startswith("android-ndk-r27c/"):
                    new_target = target.replace("android-ndk-r27c/", "", 1)
                    os.remove(path)
                    os.symlink(new_target, path)
                    fixed_count += 1
                    print(f"Fixed {path} -> {new_target}")

print(f"Total fixed: {fixed_count}")
