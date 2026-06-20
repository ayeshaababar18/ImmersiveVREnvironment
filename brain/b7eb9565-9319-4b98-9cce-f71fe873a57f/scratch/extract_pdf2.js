const fs = require('fs');
const path = require('path');

async function main() {
    const pdfParse = require('pdf-parse/lib/pdf-parse.js');
    const pdfPath = path.join('C:', 'Users', "Ismail's Notebook", 'ImmersiveVREnvironment', 'FYP - Mids.pdf');
    const dataBuffer = fs.readFileSync(pdfPath);
    const data = await pdfParse(dataBuffer);
    
    const outputPath = path.join('C:', 'Users', "Ismail's Notebook", 'ImmersiveVREnvironment', 'brain', 'b7eb9565-9319-4b98-9cce-f71fe873a57f', 'scratch', 'pdf_extracted.txt');
    fs.writeFileSync(outputPath, data.text, 'utf8');
    console.log(`Pages: ${data.numpages}`);
    console.log(`Text length: ${data.text.length}`);
    console.log('First 1000 chars:');
    console.log(data.text.substring(0, 1000));
}

main().catch(console.error);
