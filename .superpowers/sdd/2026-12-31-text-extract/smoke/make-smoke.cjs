const fs = require('fs')
const path = require('path')
const XLSX = require('xlsx')
const JSZip = require('jszip')

const dir = __dirname

const workbook = XLSX.utils.book_new()
XLSX.utils.book_append_sheet(
  workbook,
  XLSX.utils.aoa_to_sheet([['名称', '备注'], ['甲', '第一行\n第二行']]),
  '数据',
)
XLSX.writeFile(workbook, path.join(dir, 'sample.xlsx'))

async function makeDocx() {
  const zip = new JSZip()
  zip.file(
    '[Content_Types].xml',
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
      + '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
      + '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
      + '<Default Extension="xml" ContentType="application/xml"/>'
      + '<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>'
      + '</Types>',
  )
  zip.folder('_rels').file(
    '.rels',
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
      + '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
      + '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>'
      + '</Relationships>',
  )
  zip.folder('word').file(
    'document.xml',
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
      + '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>'
      + '<w:p><w:r><w:t>第一段文字</w:t></w:r></w:p>'
      + '<w:p><w:r><w:t>第二段文字</w:t></w:r></w:p>'
      + '</w:body></w:document>',
  )
  const buffer = await zip.generateAsync({ type: 'nodebuffer' })
  fs.writeFileSync(path.join(dir, 'sample.docx'), buffer)
}

makeDocx().then(() => console.log('files:', fs.readdirSync(dir).join(', ')))
