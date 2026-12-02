export type WordFormat = {
  font?: string
  latinFont?: string
  language?: 'ZH' | 'EN'
  fontSize?: number
  lineSpacing?: number
  firstLineIndentMm?: number
  marginTop?: number
  marginRight?: number
  marginBottom?: number
  marginLeft?: number
  titleFont?: string
  headingFont?: string
  tableOfContents?: boolean
}

const ns = 'http://schemas.openxmlformats.org/wordprocessingml/2006/main'
const rel = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships'
const declaration = '<?xml version="1.0" encoding="UTF-8"?>'
const mimeType = 'application/vnd.openxmlformats-officedocument.wordprocessingml.document'
const xml = (text: string) => text.replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\uFFFE\uFFFF]/g, '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
const twips = (mm: number) => Math.round(mm * 56.6929)
const bounded = (value: number | undefined, low: number, high: number, fallback: number) => Number.isFinite(value) ? Math.max(low, Math.min(high, value!)) : fallback
const lines = (content: string) => content.replace(/\r\n?/g, '\n').split('\n')
const fence = /^\s{0,3}(?:`{3,}|~{3,})\s*[\w-]*\s*$/
const referenceHeading = /^(?:(?:\d+[.、]|[一二三四五六七八九十]+、)\s*)?(?:参考文献|引用文献|references|bibliography|works cited)[:：]?$/i

type DocumentLine = { role: 'body' | 'heading' | 'reference' | 'blank'; text: string; level?: number }

function heading(line: string): DocumentLine | undefined {
  const text = line.trim()
  const markdown = /^(#{1,6})\s+(.+?)\s*#*$/u.exec(text)
  if (markdown) return { role: 'heading', text: markdown[2], level: markdown[1].length }
  if (referenceHeading.test(text) || (text.length <= 100 && /^(?:第[一二三四五六七八九十百\d]+章|[一二三四五六七八九十]+[、.]|[（(][一二三四五六七八九十]+[）)])/u.test(text))) {
    return { role: 'heading', text, level: /^[（(]/.test(text) ? 2 : 1 }
  }
  const numbered = /^(\d+(?:\.\d+)*)(?:[.．、])?\s+\p{L}/u.exec(text)
  if (numbered && text.length < 80 && !/[。；;!?！？]$/.test(text)) return { role: 'heading', text, level: Math.min(6, numbered[1].split('.').length) }
}

function splitTableRow(line: string) {
  return line.trim().replace(/^\|/, '').replace(/(?<!\\)\|$/, '').split(/(?<!\\)\|/).map(cell => cell.trim().replace(/\\\|/g, '|'))
}

function simpleTable(rows: string[], index: number) {
  if (!/^\s*\|/.test(rows[index]) || !/^\s*\|/.test(rows[index + 1] ?? '')) return undefined
  const cells = splitTableRow(rows[index]); const divider = splitTableRow(rows[index + 1])
  if (cells.length < 2 || cells.length > 8 || cells.length !== divider.length || !divider.every(cell => /^:?-{3,}:?$/.test(cell))) return undefined
  const table = [cells]
  let end = index + 2
  while (end < rows.length && /^\s*\|/.test(rows[end])) {
    const row = splitTableRow(rows[end])
    if (row.length !== cells.length) break
    table.push(row)
    end++
  }
  return { table, end }
}

export function inspectWordContent(content: string) {
  const issues: string[] = []
  const contentLines = lines(content)
  let lastLevel = 0
  let inFence = false
  let blankLines = 0
  for (let index = 0; index < contentLines.length; index++) {
    const line = contentLines[index]
    const location = `第 ${index + 1} 行`
    if (fence.test(line)) {
      if (!inFence) issues.push(`${location}的代码围栏会在导出时移除，围栏内文字会保留。`)
      inFence = !inFence
      continue
    }
    if (inFence) continue
    blankLines = line.trim() ? 0 : blankLines + 1
    if (blankLines === 2) issues.push(`${location}附近存在连续空段落，导出时会合并。`)
    const title = heading(line)
    if (title?.level) {
      if (lastLevel && title.level > lastLevel + 1) issues.push(`${location}从标题 ${lastLevel} 跳到标题 ${title.level}，请核对目录层级。`)
      lastLevel = title.level
    }
    const table = simpleTable(contentLines, index)
    if (table) { index = table.end - 1; continue }
    if (/^\s*\|/.test(line)) issues.push(`${location}的表格列数或分隔行不符合简单表格格式，会按普通文字保留。`)
    if (/!\[[^\]]*\]\(/.test(line)) issues.push(`${location}含外部图片语法，导出时会保留图片名称或网址。`)
    if (/\[待补充\]|【待补充[^】]*】|［待补充[^］]*］|\[to be (?:added|verified)\]/i.test(line)) issues.push(`${location}含待补充信息，请在提交前核对。`)
    if (issues.length >= 12) break
  }
  return issues.slice(0, 12)
}

function run(text: string, properties = '') {
  const fragments = text.split('\t').map(part => `<w:t xml:space="preserve">${xml(part)}</w:t>`)
  return `<w:r>${properties ? `<w:rPr>${properties}</w:rPr>` : ''}${fragments.join('<w:tab/>')}</w:r>`
}

function inline(text: string) {
  // Keep link labels and addresses visible in plain Word text. Images are never fetched by export.
  const linked = text.replace(/!?\[([^\]]*)\]\((https?:\/\/[^\s)]+)\)/g, (_, label, url) => label ? `${label} (${url})` : url)
  const expression = /\*\*([^*\r\n]+)\*\*|__([^_\r\n]+)__|(?<!\*)\*([^*\r\n]+)\*(?!\*)|`([^`\r\n]+)`/g
  let cursor = 0
  let output = ''
  for (const match of linked.matchAll(expression)) {
    const start = match.index!
    if (start > cursor) output += run(linked.slice(cursor, start))
    output += run(match[1] ?? match[2] ?? match[3] ?? match[4], match[1] || match[2] ? '<w:b/>' : match[3] ? '<w:i/>' : '')
    cursor = start + match[0].length
  }
  return output + run(linked.slice(cursor))
}

function paragraph(content: string, style: string, extra = '') {
  return `<w:p><w:pPr><w:pStyle w:val="${style}"/></w:pPr>${extra}${content}</w:p>`
}

function simpleEditableTable(table: string[][], width: number) {
  const cellWidth = Math.floor(width / table[0].length)
  const borders = ['top', 'left', 'bottom', 'right', 'insideH', 'insideV'].map(edge => `<w:${edge} w:val="single" w:sz="4" w:color="B8C5CE"/>`).join('')
  const grid = table[0].map(() => `<w:gridCol w:w="${cellWidth}"/>`).join('')
  const rows = table.map((row, index) => `<w:tr>${index ? '' : '<w:trPr><w:tblHeader/></w:trPr>'}${row.map(cell => `<w:tc><w:tcPr><w:tcW w:w="${cellWidth}" w:type="dxa"/>${index ? '' : '<w:shd w:fill="EAF1F6"/>'}</w:tcPr>${paragraph(inline(cell), index ? 'TableText' : 'TableHeader')}</w:tc>`).join('')}</w:tr>`).join('')
  return `<w:tbl><w:tblPr><w:tblW w:w="${width}" w:type="dxa"/><w:tblBorders>${borders}</w:tblBorders></w:tblPr><w:tblGrid>${grid}</w:tblGrid>${rows}</w:tbl>`
}

function fields(code: string, contents: string, dirty = false) {
  return `<w:r><w:fldChar w:fldCharType="begin"${dirty ? ' w:dirty="true"' : ''}/></w:r><w:r><w:instrText xml:space="preserve"> ${xml(code)} </w:instrText></w:r><w:r><w:fldChar w:fldCharType="separate"/></w:r>${contents}<w:r><w:fldChar w:fldCharType="end"/></w:r>`
}

function documentBody(content: string, width: number) {
  const contentLines = lines(content)
  const output: string[] = []
  const headings: { text: string; level: number; id: number }[] = []
  let inFence = false
  let inReferences = false
  let needsBlank = false
  for (let index = 0; index < contentLines.length; index++) {
    const line = contentLines[index]
    if (fence.test(line)) { inFence = !inFence; continue }
    if (!line.trim()) { if (output.length) needsBlank = true; continue }
    if (needsBlank) { output.push(paragraph('', 'Blank')); needsBlank = false }
    if (inFence) { output.push(paragraph(run(line), 'Code')); continue }
    const table = simpleTable(contentLines, index)
    if (table) { output.push(simpleEditableTable(table.table, width)); index = table.end - 1; continue }
    const title = heading(line)
    if (title?.level && (!inReferences || title.level === 1 && (/^#/.test(line) || referenceHeading.test(title.text)))) {
      const id = headings.length + 1
      headings.push({ text: title.text, level: title.level, id })
      const anchored = `<w:bookmarkStart w:id="${id}" w:name="Section${id}"/>${inline(title.text)}<w:bookmarkEnd w:id="${id}"/>`
      output.push(paragraph(anchored, `Heading${title.level}`))
      inReferences = referenceHeading.test(title.text)
    } else {
      const bodyLine = line.replace(/^\s*[-*+]\s+/, '– ')
      output.push(paragraph(inline(bodyLine), inReferences ? 'Reference' : 'Normal'))
    }
  }
  return { body: output.join(''), headings }
}

function documentStyles(format: WordFormat, language: 'ZH' | 'EN') {
  const eastAsia = format.font || '宋体'
  const latin = format.latinFont || 'Times New Roman'
  const heading = format.headingFont || '黑体'
  const title = format.titleFont || heading
  const size = bounded(format.fontSize, 8, 24, 12)
  const spacing = Math.round(bounded(format.lineSpacing, 1, 3, 1.5) * 240)
  const indent = twips(bounded(format.firstLineIndentMm, 0, 20, 0))
  const languageTag = language === 'EN' ? 'en-US' : 'zh-CN'
  const fonts = (east: string, west: string) => `<w:rFonts w:ascii="${xml(west)}" w:hAnsi="${xml(west)}" w:eastAsia="${xml(east)}"/>`
  const fontSize = (points: number) => `<w:sz w:val="${Math.round(points * 2)}"/><w:szCs w:val="${Math.round(points * 2)}"/>`
  const style = (id: string, name: string, paragraphProperties: string, runProperties = '', normal = false) => `<w:style w:type="paragraph" w:styleId="${id}"${normal ? ' w:default="1"' : ''}><w:name w:val="${name}"/>${normal ? '' : '<w:basedOn w:val="Normal"/>'}<w:pPr>${paragraphProperties}</w:pPr>${runProperties ? `<w:rPr>${runProperties}</w:rPr>` : ''}</w:style>`
  const headingStyles = Array.from({ length: 6 }, (_, index) => style(`Heading${index + 1}`, `heading ${index + 1}`, `<w:keepNext/><w:keepLines/><w:spacing w:before="${index ? 160 : 220}" w:after="90"/><w:ind w:firstLine="0"/><w:outlineLvl w:val="${index}"/>`, `${fonts(heading, latin)}<w:b/>${fontSize(index ? size : size + 2)}`)).join('')
  const tocStyles = Array.from({ length: 6 }, (_, index) => style(`TOC${index + 1}`, `toc ${index + 1}`, `<w:spacing w:after="70"/><w:ind w:left="${index * 300}" w:firstLine="0"/>`)).join('')
  return `${declaration}<w:styles xmlns:w="${ns}">
    <w:docDefaults><w:rPrDefault><w:rPr>${fonts(eastAsia, latin)}${fontSize(size)}<w:lang w:val="${languageTag}" w:eastAsia="zh-CN"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="100" w:line="${spacing}" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>
    ${style('Normal', 'Normal', `<w:ind w:firstLine="${indent}"/>`, '', true)}
    ${style('Title', 'Title', '<w:keepNext/><w:spacing w:after="260"/><w:ind w:firstLine="0"/><w:jc w:val="center"/>', `${fonts(title, latin)}<w:b/>${fontSize(18)}`)}
    ${headingStyles}${tocStyles}
    ${style('TOCHeading', 'TOC Heading', '<w:keepNext/><w:spacing w:before="140" w:after="100"/><w:ind w:firstLine="0"/>', '<w:b/>')}
    ${style('Blank', 'Blank', '<w:spacing w:after="0" w:line="100" w:lineRule="exact"/><w:ind w:firstLine="0"/>')}
    ${style('Reference', 'Reference', '<w:spacing w:after="110"/><w:ind w:left="300" w:hanging="300"/>')}
    ${style('TableText', 'Table Text', '<w:spacing w:after="80"/><w:ind w:firstLine="0"/>')}
    ${style('TableHeader', 'Table Header', '<w:keepNext/><w:spacing w:after="80"/><w:ind w:firstLine="0"/>', '<w:b/>')}
    ${style('Code', 'Code', '<w:spacing w:after="40"/><w:ind w:firstLine="0"/>', fonts(eastAsia, 'Consolas'))}
  </w:styles>`
}

export async function createDocxBlob(title: string, content: string, format: WordFormat = {}) {
  const { default: JSZip } = await import('jszip')
  const zip = new JSZip()
  const language = format.language || (/\p{Script=Han}/u.test(title + content.slice(0, 1000)) ? 'ZH' : 'EN')
  const [top, right, bottom, left] = [format.marginTop, format.marginRight, format.marginBottom, format.marginLeft].map(value => twips(bounded(value, 12.7, 50.8, 25.4)))
  const { body, headings } = documentBody(content, 11906 - left - right)
  const tocEntries = format.tableOfContents ? headings : []
  // Each cached heading is an internal link. Word/WPS can update the native field after pagination.
  const tocInstruction = String.raw`<w:r><w:fldChar w:fldCharType="begin" w:dirty="true"/></w:r><w:r><w:instrText xml:space="preserve"> TOC \o &quot;1-6&quot; \h \z </w:instrText></w:r><w:r><w:fldChar w:fldCharType="separate"/></w:r>`
  const toc = tocEntries.length ? paragraph(run(language === 'EN' ? 'Contents' : '目录'), 'TOCHeading')
    + tocEntries.map((entry, index) => paragraph(`${index === 0 ? tocInstruction : ''}<w:hyperlink w:anchor="Section${entry.id}">${inline(entry.text)}</w:hyperlink>${index === tocEntries.length - 1 ? '<w:r><w:fldChar w:fldCharType="end"/></w:r>' : ''}`, `TOC${entry.level}`)).join('') : ''
  const parts = { document: 'document.main', styles: 'styles', settings: 'settings', footer1: 'footer' }
  const overrides = Object.entries(parts).map(([file, type]) => `<Override PartName="/word/${file}.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.${type}+xml"/>`).join('')
  zip.file('[Content_Types].xml', `${declaration}<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>${overrides}</Types>`)
  const relationships = (entries: [string, string, string][]) => `${declaration}<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">${entries.map(([id, type, target]) => `<Relationship Id="${id}" Type="${rel}/${type}" Target="${target}"/>`).join('')}</Relationships>`
  zip.file('_rels/.rels', relationships([['rId1', 'officeDocument', 'word/document.xml']]))
  zip.file('word/_rels/document.xml.rels', relationships([['rId1', 'styles', 'styles.xml'], ['rId2', 'footer', 'footer1.xml'], ['rId3', 'settings', 'settings.xml']]))
  zip.file('word/styles.xml', documentStyles(format, language))
  zip.file('word/settings.xml', `${declaration}<w:settings xmlns:w="${ns}"><w:updateFields w:val="true"/></w:settings>`)
  zip.file('word/footer1.xml', `${declaration}<w:ftr xmlns:w="${ns}"><w:p><w:pPr><w:ind w:firstLine="0"/><w:jc w:val="center"/></w:pPr>${fields('PAGE', run('1'))}</w:p></w:ftr>`)
  zip.file('word/document.xml', `${declaration}<w:document xmlns:w="${ns}" xmlns:r="${rel}"><w:body>${paragraph(inline(title), 'Title')}${toc}${body}<w:sectPr><w:footerReference w:type="default" r:id="rId2"/><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="${top}" w:right="${right}" w:bottom="${bottom}" w:left="${left}" w:header="540" w:footer="540" w:gutter="0"/></w:sectPr></w:body></w:document>`)
  return zip.generateAsync({ type: 'blob', mimeType, compression: 'DEFLATE' })
}

export async function exportDocx(title: string, content: string, format: WordFormat = {}) {
  const blob = await createDocxBlob(title, content, format)
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = (title.replace(/[\\/:*?"<>|]/g, '_').trim().slice(0, 80) || 'document') + '.docx'
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
