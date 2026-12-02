import type { CSL, CSLName } from '@citation-js/core'
import type { Reference } from './libraryRecords'
import { request } from './commerce'

export const citationStyles = {
  'APA 7th': 'APA（第 7 版）',
  'GB/T 7714': 'GB/T 7714—2015（顺序编码）',
  'MLA 9th': 'MLA（第 9 版）',
  Chicago: 'Chicago（第 18 版，著者—出版年）',
} as const
export type CitationStyle = keyof typeof citationStyles

function authorName(value: string): CSLName {
  if (value.startsWith('{') && value.endsWith('}')) return { literal: value.slice(1, -1) }
  const [family, given, suffix] = value.split(/\s*,\s*/)
  if (given) return { family, given, suffix }
  if (/^[\p{Script=Han}·]+$/u.test(value)) return { literal: value }
  const words = value.split(/\s+/)
  if (words.length > 1) return { family: words.pop(), given: words.join(' ') }
  return { literal: value }
}

function authors(value: string): CSLName[] {
  if (!value.trim()) return []
  // Preserve the family/given comma in imported names. The former form permitted comma-separated Chinese authors.
  const clean = value.replace(/，/g, ',')
  const legacyChinese = /^[\p{Script=Han}·\s,]+$/u.test(clean)
  const people = clean.split(legacyChinese ? /[,;；\n]+/ : /[;；\n]|\s+(?:and|&)\s+/i)
  return people.map(person => person.trim()).filter(Boolean).map(authorName)
}

function toCsl(records: readonly Reference[]): CSL[] {
  return records.map((item, index) => {
    const publisher = item.publisher || (['book', 'thesis', 'report'].includes(item.type) ? item.source : '')
    return {
      id: `ref${index + 1}`, type: item.type, title: item.title, author: authors(item.authors),
      issued: item.year ? { 'date-parts': [[item.year]] } : undefined,
      'container-title': item.source && item.source !== publisher ? item.source : undefined, publisher: publisher || undefined,
      volume: item.volume || undefined, issue: item.issue || undefined, page: item.pages || undefined,
      DOI: item.doi?.replace(/^(?:https?:\/\/(?:dx\.)?doi\.org\/|doi:\s*)/i, '') || undefined,
      URL: item.url || undefined, language: item.language || undefined,
    }
  })
}

export async function formatBibliography(records: readonly Reference[], style: CitationStyle): Promise<string> {
  if (!records.length) return ''
  const { bibliography } = await request<{ bibliography: string }>('library/bibliography', { style, ids: records.map(item => item.id) })
  return bibliography
}

export async function formatBibtex(records: readonly Reference[]): Promise<string> {
  const { Cite } = await import('@citation-js/core')
  await import('@citation-js/plugin-bibtex')
  return new Cite(toCsl(records)).format('bibtex')
}
