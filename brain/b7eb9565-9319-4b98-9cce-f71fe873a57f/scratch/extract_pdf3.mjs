import pdfParse from 'pdf-parse';
import { readFileSync, writeFileSync } from 'fs';

const pdfPath = "C:\\Users\\Ismail's Notebook\\ImmersiveVREnvironment\\FYP - Mids.pdf";
const dataBuffer = readFileSync(pdfPath);
const data = await pdfParse(dataBuffer);

const outputPath = "C:\\Users\\Ismail's Notebook\\ImmersiveVREnvironment\\brain\\b7eb9565-9319-4b98-9cce-f71fe873a57f\\scratch\\pdf_extracted.txt";
writeFileSync(outputPath, data.text, 'utf8');
console.log(`Pages: ${data.numpages}`);
console.log(`Text length: ${data.text.length}`);
console.log('--- First 2000 chars ---');
console.log(data.text.substring(0, 2000));
