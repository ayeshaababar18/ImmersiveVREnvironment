import zipfile
import xml.etree.ElementTree as ET
import os

def extract_docx_text(docx_path):
    if not os.path.exists(docx_path):
        return f"File not found: {docx_path}"
    
    try:
        with zipfile.ZipFile(docx_path) as docx:
            xml_content = docx.read('word/document.xml')
            root = ET.fromstring(xml_content)
            
            # Namespace map for XML parsing
            ns = {'w': 'http://schemas.openxmlformats.org/wordprocessingml/2006/main'}
            
            paragraphs = []
            for para in root.iter('{http://schemas.openxmlformats.org/wordprocessingml/2006/main}p'):
                texts = []
                for node in para.iter('{http://schemas.openxmlformats.org/wordprocessingml/2006/main}t'):
                    if node.text:
                        texts.append(node.text)
                if texts:
                    paragraphs.append("".join(texts))
                else:
                    paragraphs.append("")
            return "\n".join(paragraphs)
    except Exception as e:
        return f"Error reading {docx_path}: {e}"

workspace_dir = "/home/mujtaba/Projects/ImmersiveVREnvironment"
scratch_dir = "/home/mujtaba/Projects/ImmersiveVREnvironment/brain/4f7935fb-8cd3-4dbd-961a-a280c2ef2174/scratch"
os.makedirs(scratch_dir, exist_ok=True)

files_to_extract = [
    "SE FYP Template - Game Development.docx",
    "Final Documentation Report.docx",
    "featuresforfinal1.docx",
    "fyp roadmap changes.docx"
]

for filename in files_to_extract:
    full_path = os.path.join(workspace_dir, filename)
    print(f"Extracting {filename}...")
    text = extract_docx_text(full_path)
    
    output_filename = filename.replace(".docx", "_extracted.txt")
    output_path = os.path.join(scratch_dir, output_filename)
    with open(output_path, "w", encoding="utf-8") as f:
        f.write(text)
    print(f"Saved to {output_path}")
