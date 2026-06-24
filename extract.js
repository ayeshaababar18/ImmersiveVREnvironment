const fs = require('fs');
const xmlContent = fs.readFileSync('features_extracted/word/document.xml', 'utf8');
let text = xmlContent.replace(/<\/w:p>/g, '\n')
                     .replace(/<\/w:tr>/g, '\n')
                     .replace(/<[^>]+>/g, '')
                     .replace(/&lt;/g, '<')
                     .replace(/&gt;/g, '>')
                     .replace(/&amp;/g, '&');
fs.writeFileSync('docx_output_utf8.txt', text.trim(), 'utf8');

const xmlContent2 = fs.readFileSync('roadmap_extracted/word/document.xml', 'utf8');
let text2 = xmlContent2.replace(/<\/w:p>/g, '\n')
                     .replace(/<\/w:tr>/g, '\n')
                     .replace(/<[^>]+>/g, '')
                     .replace(/&lt;/g, '<')
                     .replace(/&gt;/g, '>')
                     .replace(/&amp;/g, '&');
fs.writeFileSync('roadmap_output_utf8.txt', text2.trim(), 'utf8');
