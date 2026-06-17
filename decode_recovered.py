import os
import json

recovery_dir = "/home/mujtaba/Projects/ImmersiveVREnvironment/scratch_recovery"

for filename in os.listdir(recovery_dir):
    filepath = os.path.join(recovery_dir, filename)
    if not os.path.isfile(filepath):
        continue
    
    with open(filepath, "r", encoding="utf-8") as f:
        content = f.read().strip()
    
    # We want to parse it as a JSON string. Since it has raw newlines, we use strict=False.
    try:
        # If it doesn't start with quote, let's wrap it in quotes.
        if not content.startswith('"'):
            # It might have been saved as raw but with escaped characters
            parsed = json.loads('"' + content + '"', strict=False)
        else:
            parsed = json.loads(content, strict=False)
        
        # Write the decoded content back
        with open(filepath, "w", encoding="utf-8") as f:
            f.write(parsed)
        print(f"Decoded {filename} successfully!")
    except Exception as e:
        print(f"Could not decode {filename}: {e}")
