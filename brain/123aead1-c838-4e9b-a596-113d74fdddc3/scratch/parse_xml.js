const fs = require('fs');
const path = require('path');

const xmlPath = path.join(__dirname, 'docx_extract', 'extracted', 'word', 'document.xml');
if (!fs.existsSync(xmlPath)) {
    console.error('word/document.xml not found at', xmlPath);
    process.exit(1);
}

const xmlContent = fs.readFileSync(xmlPath, 'utf8');

// Simple XML parser to get text
let text = xmlContent
    .replace(/<\/w:p>/g, '\n')
    .replace(/<\/w:tr>/g, '\n')
    .replace(/<[^>]+>/g, '')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&amp;/g, '&');

console.log(text.trim());
