const fs = require('fs');
const path = require('path');

// Simple PDF text extractor without external dependencies
// Reads PDF and extracts text streams

const pdfPath = path.join(__dirname, '..', '..', '..', 'FYP - Mids.pdf');
const buffer = fs.readFileSync(pdfPath);
const content = buffer.toString('latin1');

// Extract text between BT and ET markers (text objects in PDF)
const textObjects = [];
let idx = 0;

// Method 1: Look for text in parentheses within BT/ET blocks
const btRegex = /BT([\s\S]*?)ET/g;
let match;
while ((match = btRegex.exec(content)) !== null) {
    const block = match[1];
    // Extract text from Tj and TJ operators
    const tjRegex = /\(([^)]*)\)\s*Tj/g;
    let tjMatch;
    while ((tjMatch = tjRegex.exec(block)) !== null) {
        textObjects.push(tjMatch[1]);
    }
    // Extract from TJ arrays
    const tjArrayRegex = /\[([^\]]*)\]\s*TJ/g;
    let tjArrMatch;
    while ((tjArrMatch = tjArrayRegex.exec(block)) !== null) {
        const arr = tjArrMatch[1];
        const strRegex = /\(([^)]*)\)/g;
        let strMatch;
        while ((strMatch = strRegex.exec(arr)) !== null) {
            textObjects.push(strMatch[1]);
        }
    }
}

// Method 2: Look for stream content that might contain readable text
const streamRegex = /stream\r?\n([\s\S]*?)\r?\nendstream/g;
const streams = [];
while ((match = streamRegex.exec(content)) !== null) {
    const streamContent = match[1];
    // Check if it contains readable text
    const readable = streamContent.replace(/[^\x20-\x7E\n\r]/g, '');
    if (readable.length > 50 && readable.length / streamContent.length > 0.5) {
        streams.push(readable.substring(0, 2000));
    }
}

const outputPath = path.join(__dirname, 'pdf_extracted.txt');

let output = '=== TEXT OBJECTS ===\n';
output += textObjects.join('\n');
output += '\n\n=== READABLE STREAMS ===\n';
output += streams.join('\n---\n');

fs.writeFileSync(outputPath, output, 'utf8');
console.log(`Extracted ${textObjects.length} text objects and ${streams.length} streams`);
console.log(`Output saved to: ${outputPath}`);
