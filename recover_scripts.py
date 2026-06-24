import json
import os

log_path = "/home/mujtaba/.gemini/antigravity/brain/e665e100-3822-4637-ac9c-b0fdca511f35/.system_generated/logs/overview.txt"
output_dir = "/home/mujtaba/Projects/ImmersiveVREnvironment/scratch_recovery"

os.makedirs(output_dir, exist_ok=True)

with open(log_path, 'r', encoding='utf-8') as f:
    for line in f:
        try:
            data = json.loads(line)
            tool_calls = data.get("tool_calls", [])
            for call in tool_calls:
                name = call.get("name")
                args = call.get("args", {})
                if name == "write_to_file":
                    target_file = args.get("TargetFile")
                    code_content = args.get("CodeContent")
                    if target_file and code_content:
                        # Extract basename
                        base = os.path.basename(target_file.strip('"'))
                        out_path = os.path.join(output_dir, base)
                        with open(out_path, 'w', encoding='utf-8') as out_f:
                            out_f.write(code_content)
                        print(f"Recovered {base} -> {out_path}")
                elif name == "replace_file_content":
                    target_file = args.get("TargetFile")
                    replacement_content = args.get("ReplacementContent")
                    if target_file and replacement_content:
                        base = os.path.basename(target_file.strip('"'))
                        out_path = os.path.join(output_dir, "replaced_" + base)
                        with open(out_path, 'w', encoding='utf-8') as out_f:
                            out_f.write(replacement_content)
                        print(f"Recovered replacement for {base} -> {out_path}")
        except Exception as e:
            pass
