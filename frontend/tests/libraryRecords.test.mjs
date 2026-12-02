import assert from 'node:assert/strict'
import test from 'node:test'
import {
  emptyReference, exportReferenceCsv, exportReferenceJson, findReferenceDuplicate, parseReferenceFile, readReferenceFile,
} from '../src/libraryRecords.ts'

test('CSV parses BOM, embedded line breaks, quotes and physical line numbers', async () => {
  const csv = '\uFEFF题名,作者,年份,来源,页码,备注\r\n"A, ""quoted"" title",“张三”,2022,Journal,23-28,"First line\r\nSecond line"\r\nB,Li,2024,Journal,50,\r\n"invalid end'
  const {entries,errors}=await parseReferenceFile('references.csv',csv)
  assert.deepEqual(errors,[])
  assert.equal(entries.length,3)
  assert.equal(entries[0].reference.title,'A, "quoted" title')
  assert.equal(entries[0].reference.notes,'First line\r\nSecond line')
  assert.equal(entries[0].reference.pages,'23-28')
  assert.equal(entries[1].line,4)
  assert.ok(entries[2].errors.includes('CSV 引号未闭合'))
})

test('CSV accepts UTF-16 BOM and reports invalid file encodings', async () => {
  const file=new File([Buffer.from('\uFEFF题名,备注\r\n示例,"资料\nTY  - JOUR"','utf16le')],'references.csv')
  const parsed=await readReferenceFile(file)
  assert.equal(parsed.entries[0].reference.title,'示例')
  assert.equal(parsed.entries[0].reference.notes,'资料\nTY  - JOUR')
  assert.ok((await readReferenceFile(new File([Uint8Array.of(0xc3,0x28)],'invalid.csv'))).errors.length)
})

test('BibTeX resolves nested groups, accents, name lists, string macros and types', async () => {
  const bib=String.raw`@string{journal = "Studies"}
@article{entry, title={An {Inner {Nested}} Case \& Analysis}, author={Garc{\'i}a, Ana and Lin, Yi and {Science Foundation}}, journal=journal # " Journal", year=2023, volume=9, number=4, pages={18--22}}
@phdthesis(thesis, title="A {\"u} test", author={李四}, school={清华大学}, year=2024)
@inproceedings{conference, title={Conference paper}, booktitle={Conference Proceedings}, year=2025}`
  const {entries,errors}=await parseReferenceFile('references.bib',bib)
  assert.deepEqual(errors,[])
  assert.equal(entries.length,3)
  assert.equal(entries[0].reference.title,'An Inner Nested Case & Analysis')
  assert.equal(entries[0].reference.source,'Studies Journal')
  assert.equal(entries[0].reference.authors,'García, Ana; Lin, Yi; {Science Foundation}')
  assert.equal(entries[0].reference.pages,'18-22')
  assert.equal(entries[1].reference.title,'A ü test')
  assert.equal(entries[1].reference.type,'thesis')
  assert.equal(entries[1].reference.publisher,'清华大学')
  assert.equal(entries[2].reference.type,'paper-conference')
})

test('BibTeX recovers separate valid entries after a malformed entry', async () => {
  const bib='@book{good,title={A},year=2020}\n@article{bad,title={Missing brace}\n@book{later,title={B},year=2022}'
  const {entries}=await parseReferenceFile('references.bib',bib)
  assert.equal(entries[0].reference.title,'A')
  assert.ok(entries[1].errors.length)
  assert.equal(entries[2].reference.title,'B')
})

test('RIS handles alternate author tags, continuation lines, delimiters in content and missing ER', async () => {
  const ris=[
    'TY  - JOUR','TI  - First title  - with delimiter','      and continuation','AU  - Smith, Ana',
    'AU  - Wang, Lei','      Jr.','A1  - Jones, Ji','JF  - A Journal','PY  - 2021/05/02','VL  - 4',
    'IS  - 2','SP  - 14','EP  - 18','DO  - 10.1234/test','N1  - First note','      Second line','ER  -',
    'TY  - BOOK','TI  - The Book','PB  - Book Press',
  ].join('\r\n')
  const {entries,errors}=await parseReferenceFile('references.ris',ris)
  assert.deepEqual(errors,[])
  assert.equal(entries[0].reference.title,'First title  - with delimiter and continuation')
  assert.match(entries[0].reference.authors,/Smith, Ana.*Wang, Lei Jr\..*Jones, Ji/)
  assert.equal(entries[0].reference.year,2021)
  assert.equal(entries[0].reference.pages,'14-18')
  assert.equal(entries[0].reference.notes,'First note Second line')
  assert.equal(entries[1].reference.type,'book')
  assert.deepEqual(entries[1].errors,['RIS 记录缺少结束标记 ER'])
})

test('DOI dedupe takes priority; normalized title takes publication year into account', () => {
  const first={...emptyReference(),id:'first',title:'同名论文',year:2024}
  const second={...emptyReference(),id:'second',title:'Another title',year:2024,doi:'https://doi.org/10.1234/example'}
  assert.deepEqual(findReferenceDuplicate({...first,doi:'DOI:10.1234/Example'},[first,second]),{item:second,reason:'DOI'})
  assert.equal(findReferenceDuplicate({...first,title:'同名　论文！'},[first])?.item.id,'first')
  assert.equal(findReferenceDuplicate({...first,year:2025},[first]),undefined)
})

test('CSV round-trip and versioned JSON round-trip retain metadata; JSON v1 remains accepted', async () => {
  const record={...emptyReference(),id:'id-private',citationStyle:'GB/T 7714',title:'中文，文章',authors:'张三；Smith, Anne',year:2024,
    type:'article-journal',source:'Journal, A',publisher:'出版方',volume:'4',issue:'2',pages:'18-22',doi:'10.1234/abcd',url:'https://example.test/item',language:'zh-CN',notes:'Two\nlines'}
  const {id,citationStyle,...fields}=record
  for(const [name,contents] of [['references.csv',await exportReferenceCsv([record])],['references.json',exportReferenceJson([record])]]){
    const {entries,errors}=await parseReferenceFile(name,contents)
    assert.deepEqual(errors,[])
    assert.deepEqual(entries[0].errors,[])
    assert.deepEqual(entries[0].reference,fields)
    assert.equal(entries[0].citationStyle,citationStyle)
    assert.equal(contents.includes(id),false)
  }
  const legacy=await parseReferenceFile('old.json',JSON.stringify({format:'cnki-help-references',version:1,references:[{title:'Original',notes:null}]}))
  assert.equal(legacy.entries[0].reference.type,'document')
  assert.equal(legacy.entries[0].reference.title,'Original')
  const preserved=await parseReferenceFile('references.json', exportReferenceJson([{...record,notes:'  Indented note\n'}]))
  assert.equal(preserved.entries[0].reference.notes,'  Indented note\n')
})
