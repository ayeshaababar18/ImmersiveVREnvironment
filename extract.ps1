Copy-Item "SE FYP Template - Game Development.docx" "temp.zip"
Expand-Archive -Path "temp.zip" -DestinationPath "temp_docx2" -Force
$xml = Get-Content "temp_docx2\word\document.xml" -Raw
$text = $xml -replace '<w:p\b[^>]*>', "`n" -replace '<[^>]+>', ''
$text | Out-File "template_text.txt" -Encoding utf8
