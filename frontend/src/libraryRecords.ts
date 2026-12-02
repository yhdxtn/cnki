import type { CSL, CSLName } from '@citation-js/core'

export const referenceTypes = {
  'article-journal': '期刊论文', thesis: '学位论文', book: '图书',
  'paper-conference': '会议论文', chapter: '图书章节', report: '报告',
  webpage: '网页', document: '其他文献',
} as const

export type ReferenceType = keyof typeof referenceTypes
export type ReferenceFields = {
  type: ReferenceType
  title: string
  authors: string
  year: number | null
  source: string
  publisher: string
  volume: string
  issue: string
  pages: string
  doi: string
  url: string
  language: string
  notes: string
}
export type Reference = ReferenceFields & { id: string; citationStyle: string }
export type ImportEntry = { line: number; reference: ReferenceFields; missing: string[]; errors: string[]; citationStyle?: string }
export type ImportPreview = { entries: ImportEntry[]; errors: string[] }

const textLimits = {
  title: 600, authors: 800, source: 500, publisher: 400, volume: 60, issue: 60,
  pages: 100, doi: 200, url: 1000, language: 40, notes: 10000,
} as const
const fieldLabels = {
  title: '题名', authors: '作者', year: '年份', source: '来源', publisher: '出版社／学校',
  volume: '卷', issue: '期', pages: '页码', doi: 'DOI', url: '网址', language: '语言', notes: '备注',
} as const
const aliases: Record<keyof ReferenceFields, string[]> = {
  type: ['type', 'reference type', 'item type', '文献类型', '类型'],
  title: ['title', '文献题名', '文献标题', '题名', '标题', '篇名'],
  authors: ['authors', 'author', '作者', '著者'],
  year: ['year', 'publication year', 'publication date', '出版年', '出版年份', '发表时间', '年份'],
  source: ['source', 'journal', 'publication title', 'booktitle', '来源', '文献来源', '刊名', '期刊', '会议'],
  publisher: ['publisher', 'institution', 'school', '出版社', '出版者', '学校'],
  volume: ['volume', '卷', '卷号'], issue: ['issue', 'number', '期', '期号'],
  pages: ['pages', 'page', '页码', '页'], doi: ['doi', 'digital object identifier'],
  url: ['url', 'link', '链接', '网址'], language: ['language', 'langid', '语言', '语种'],
  notes: ['notes', 'note', 'abstract', 'remarks', '备注', '摘要'],
}
const typeAliases: Record<string, ReferenceType> = {
  article: 'article-journal', journal: 'article-journal', jour: 'article-journal', 期刊: 'article-journal',
  phdthesis: 'thesis', mastersthesis: 'thesis', thes: 'thesis', 博士论文: 'thesis', 硕士论文: 'thesis', 学位: 'thesis',
  conference: 'paper-conference', conf: 'paper-conference', cpaper: 'paper-conference', inproceedings: 'paper-conference',
  incollection: 'chapter', chap: 'chapter', online: 'webpage', elec: 'webpage', techreport: 'report', rpt: 'report',
}

export function emptyReference(): ReferenceFields {
  return { type:'document', title:'', authors:'', year:null, source:'', publisher:'', volume:'', issue:'', pages:'', doi:'', url:'', language:'', notes:'' }
}

function text(value: unknown): string {
  return (typeof value === 'string' || typeof value === 'number') ? String(value).trim() : ''
}

function normalizeType(value: unknown): ReferenceType {
  const key = text(value).normalize('NFKC').toLowerCase()
  if (Object.prototype.hasOwnProperty.call(referenceTypes, key)) return key as ReferenceType
  return Object.entries(referenceTypes).find(([, label]) => label === key)?.[0] as ReferenceType | undefined
    ?? (Object.prototype.hasOwnProperty.call(typeAliases, key) ? typeAliases[key] : 'document')
}

export function normalizeDoi(value: string): string {
  return value.trim().replace(/^(?:https?:\/\/(?:dx\.)?doi\.org\/|doi:\s*)/i, '').toLowerCase()
}

function normalizeTitle(value: string): string {
  return value.normalize('NFKC').toLowerCase().replace(/[\p{P}\p{Z}\s]+/gu, '')
}

export function findReferenceDuplicate<T extends ReferenceFields>(candidate: ReferenceFields, existing: readonly T[]) {
  const doi = normalizeDoi(candidate.doi)
  const doiMatch = doi && existing.find(item => normalizeDoi(item.doi) === doi)
  if (doiMatch) return { item: doiMatch, reason: 'DOI' }
  const title = normalizeTitle(candidate.title)
  const titleMatch = title && existing.find(item => {
    return normalizeTitle(item.title) === title && (!candidate.year || !item.year || candidate.year === item.year)
  })
  return titleMatch ? { item: titleMatch, reason: '题名' } : undefined
}

export function referenceIssues(reference: ReferenceFields): string[] {
  const sourceRequired = ['article-journal', 'paper-conference', 'chapter'].includes(reference.type)
  const publisherRequired = ['book', 'thesis', 'report'].includes(reference.type)
  return [!reference.authors && '作者', !reference.year && '年份',
    sourceRequired && !reference.source && '来源', publisherRequired && !reference.publisher && '出版社／学校',
    reference.type === 'webpage' && !reference.url && '网址'].filter((field): field is string => Boolean(field))
}

function importEntry(line: number, raw: Partial<Record<keyof ReferenceFields, unknown>>, errors: string[] = [], preserveText = false): ImportEntry {
  const reference = emptyReference()
  reference.type = normalizeType(raw.type)
  for (const field of Object.keys(textLimits) as (keyof typeof textLimits)[]) {
    const value = raw[field]
    reference[field] = preserveText && field !== 'title' && typeof value === 'string' ? value : text(value)
    if (reference[field].length > textLimits[field]) errors.push(`${fieldLabels[field]}超过 ${textLimits[field]} 个字符`)
  }
  const year = text(raw.year).replace(/^(\d{4})(?:[-/.]\d{1,2}(?:[-/.]\d{1,2})?|年(?:\d{1,2}月(?:\d{1,2}日)?)?)$/u, '$1')
  if (year && (!/^\d{4}$/.test(year) || Number(year) < 1000 || Number(year) > 2100)) errors.push('年份应在 1000 至 2100 之间')
  else reference.year = year ? Number(year) : null
  if (!reference.title) errors.push('缺少文献题名')
  return { line, reference, missing: referenceIssues(reference), errors }
}

function plainMarkup(value: string): string {
  return value.replace(/<\/?(?:i|b|em|strong|sup|sub|span)(?:\s[^>]*)?>/gi, '')
}

function serializeName(person: CSLName): string {
  if (person.literal) return `{${person.literal}}`
  const family = [person['non-dropping-particle'], person.family].filter(Boolean).join(' ')
  const given = [person.given, person['dropping-particle']].filter(Boolean).join(' ')
  if (!given && !person.suffix && /[\s,]/.test(family)) return `{${family}}`
  return [family, given, person.suffix].filter(Boolean).join(', ')
}

function fromCsl(entry: CSL): Partial<Record<keyof ReferenceFields, unknown>> {
  return {
    type: entry.type, title: plainMarkup(text(entry.title)), authors: entry.author?.map(serializeName).join('; '),
    year: entry.issued?.['date-parts']?.[0]?.[0], source: entry['container-title'], publisher: entry.publisher,
    volume: entry.volume, issue: entry.issue, pages: entry.page, doi: entry.DOI, url: entry.URL,
    language: entry.language, notes: plainMarkup([entry.abstract, entry.note].filter(Boolean).join('\n\n')),
  }
}

async function parseCsv(raw: string): Promise<ImportPreview> {
  const { default: Papa } = await import('papaparse')
  const entries: ImportEntry[] = []
  const errors: string[] = []
  let headers: string[] | undefined
  let startLine = 1
  let previousCursor = 0
  Papa.parse<string[]>(raw, {
    delimiter: ',',
    step(result) {
      const row = result.data
      const line = startLine
      const end = result.meta.cursor
      startLine += (raw.slice(previousCursor, end).match(/\r\n|\r|\n/g) || []).length
      previousCursor = end
      if (row.every(value => !value.trim()) && !result.errors.length) return
      const rowErrors: string[] = result.errors.map(error => error.code === 'MissingQuotes' ? 'CSV 引号未闭合' : 'CSV 引号格式错误')
      if (!headers) {
        headers = row.map(value => value.normalize('NFKC').trim().toLowerCase())
        if (!aliases.title.some(name => headers?.includes(name))) errors.push('CSV 表头缺少 title 或题名列')
        if (new Set(headers.filter(Boolean)).size !== headers.filter(Boolean).length) errors.push('CSV 表头有重复字段')
        errors.push(...rowErrors)
        return
      }
      if (row.length !== headers.length) rowErrors.push('此行的列数与 CSV 表头不一致')
      if (errors.length) return
      const values = Object.fromEntries(headers.map((header, i) => [header, row[i]]))
      const mapped = Object.fromEntries(Object.entries(aliases).map(([key, names]) => {
        return [key, names.map(name => values[name]).find(value => value?.trim())]
      }))
      const entry = importEntry(line, mapped, rowErrors)
      entry.citationStyle = text(values.citationstyle) || undefined
      entries.push(entry)
    },
  })
  return { entries, errors }
}

async function parseBibtex(raw: string): Promise<ImportPreview> {
  const { plugins } = await import('@citation-js/core')
  await import('@citation-js/plugin-bibtex')
  const parse = (input: string) => plugins.input.chain(plugins.input.data(input, '@biblatex/text'))
  const blockStarts = [...raw.matchAll(/^[\t ]*@([a-z]+)\s*[{(]/gim)]
  const directives = /^(comment|string|preamble)$/i
  let position = 0
  let line = 1
  const blocks = blockStarts.map((match, index) => {
    line += (raw.slice(position, match.index).match(/\r\n|\r|\n/g) || []).length
    position = match.index
    return { line, type: match[1], contents: raw.slice(match.index, blockStarts[index + 1]?.index ?? raw.length) }
  })
  const entries = blocks.filter(block => !directives.test(block.type))
  try {
    return { entries: parse(raw).map((item, i) => importEntry(entries[i]?.line ?? 1, fromCsl(item))), errors: [] }
  } catch {
    const definitions = blocks.filter(block => /^string$/i.test(block.type)).map(block => block.contents).join('\n')
    return {
      entries: entries.flatMap(block => {
        try { return parse(`${definitions}\n${block.contents}`).map(item => importEntry(block.line, fromCsl(item))) }
        catch { return [importEntry(block.line, {}, ['BibTeX 记录格式错误，请检查大括号、字段值或字符串定义'])] }
      }),
      errors: entries.length ? [] : ['无法识别 BibTeX 记录'],
    }
  }
}

async function parseRis(raw: string): Promise<ImportPreview> {
  const { plugins } = await import('@citation-js/core')
  await import('@citation-js/plugin-ris')
  const entries: ImportEntry[] = []
  const errors: string[] = []
  let start = 0
  let record: Record<string, string[]> = {}
  let previousTag = ''
  const finish = (closed: boolean) => {
    const issue = closed ? [] : ['RIS 记录缺少结束标记 ER']
    try {
      const fields = Object.fromEntries(Object.entries(record).map(([tag, values]) => [tag, values.length === 1 ? values[0] : values]))
      const item = plugins.input.data(fields, '@ris/record')
      entries.push(importEntry(start, fromCsl(item), issue))
    } catch { entries.push(importEntry(start, {}, [...issue, 'RIS 记录格式错误'])) }
    record = {}
    start = 0
    previousTag = ''
  }
  raw.split(/\r\n|\r|\n/).forEach((line, i) => {
    const match = /^([A-Z][A-Z0-9])\s+-(?:\s+|$)(.*)$/.exec(line.trimEnd())
    const tag = match?.[1]
    if (tag === 'TY') {
      if (start) finish(false)
      start = i + 1
    }
    if (!start) {
      if (line.trim()) errors.push(`第 ${i + 1} 行位于 RIS 记录之外`)
      return
    }
    if (tag === 'ER') { finish(true); return }
    if (match && tag) {
      // Both variants appear in real exports for the same kind of contributor.
      previousTag = tag === 'A1' ? 'AU' : tag
      ;(record[previousTag] ??= []).push(match[2].trim())
    } else if (previousTag && line.trim()) {
      const values = record[previousTag]
      values[values.length - 1] += ` ${line.trim()}`
    }
  })
  if (start) finish(false)
  return { entries, errors }
}

function parseJson(raw: string): ImportPreview {
  let envelope: { format?: string; version?: number; references?: unknown[] }
  try { envelope = JSON.parse(raw) }
  catch { return { entries: [], errors: ['JSON 文件无法解析'] } }
  if (envelope?.format !== 'cnki-help-references' || ![1, 2].includes(envelope.version ?? -1) || !Array.isArray(envelope.references)) {
    return { entries: [], errors: ['请选择文献中心导出的第 1 或第 2 版 JSON 文件'] }
  }
  return { errors: [], entries: envelope.references.map((reference, index) => {
    if (!reference || typeof reference !== 'object' || Array.isArray(reference)) return importEntry(index + 1, {}, ['JSON 条目应为对象'])
    const values = reference as Record<string, unknown>
    const invalidFields = (Object.keys(emptyReference()) as (keyof ReferenceFields)[]).filter(field => {
      const value = values[field]
      return value != null && typeof value !== (field === 'year' ? 'number' : 'string')
    })
    const entry = importEntry(index + 1, values, invalidFields.map(field => `${field} 字段类型不正确`), envelope.version === 2)
    entry.citationStyle = text(values.citationStyle) || undefined
    return entry
  }) }
}

export async function parseReferenceFile(filename: string, content: string): Promise<ImportPreview> {
  const raw = content.replace(/^\uFEFF/, '')
  if (!raw.trim()) return { entries: [], errors: ['文件没有内容'] }
  let result: ImportPreview
  if (/\.json$/i.test(filename)) result = parseJson(raw)
  else if (/\.csv$/i.test(filename)) result = await parseCsv(raw)
  else if (/\.ris$/i.test(filename) || /^\s*TY\s+-/.test(raw)) result = await parseRis(raw)
  else if (/\.bib(tex)?$/i.test(filename) || /^\s*@[a-z]+\s*[{(]/i.test(raw)) result = await parseBibtex(raw)
  else result = await parseCsv(raw)
  if (!result.entries.length && !result.errors.length) result.errors.push('文件没有可导入的文献')
  return result
}

export async function readReferenceFile(file: File): Promise<ImportPreview> {
  const bytes = new Uint8Array(await file.arrayBuffer())
  const encoding = bytes[0] === 0xff && bytes[1] === 0xfe ? 'utf-16le'
    : bytes[0] === 0xfe && bytes[1] === 0xff ? 'utf-16be' : 'utf-8'
  let content: string
  try { content = new TextDecoder(encoding, { fatal: true }).decode(bytes) }
  catch { return { entries: [], errors: ['文件编码无法读取，请另存为 UTF-8 后重试'] } }
  return parseReferenceFile(file.name, content)
}

export async function exportReferenceCsv(rows: readonly Reference[]): Promise<string> {
  const { default: Papa } = await import('papaparse')
  const fields = [...Object.keys(emptyReference()), 'citationStyle'] as (keyof Reference)[]
  return '\uFEFF' + Papa.unparse({ fields, data: rows.map(row => fields.map(field => row[field] ?? '')) }, { escapeFormulae: true })
}

export function exportReferenceJson(rows: readonly Reference[]): string {
  return JSON.stringify({
    format: 'cnki-help-references', version: 2, exportedAt: new Date().toISOString(),
    references: rows.map(row => ({
      ...Object.fromEntries(Object.entries(emptyReference()).map(([field, fallback]) => [field, row[field as keyof ReferenceFields] ?? fallback])),
      citationStyle: row.citationStyle || 'APA 7th',
    })),
  }, null, 2)
}
