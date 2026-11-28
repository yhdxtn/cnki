// cnlint 0.1.0, MIT, Pi112138: browser adaptation of its lintText function.
// The original sources and license are included beside this file.
// @ts-ignore Upstream JavaScript is intentionally kept unmodified.
import {splitLines,markFencedCodeLines,inlineCodeRanges,inRanges,classifyLine,isSkippedKind} from './text.js'
// @ts-ignore Upstream JavaScript is intentionally kept unmodified.
import {rules,defaultRuleLevels} from './rules.js'

export type QualityIssue={line:number;column:number;message:string;original:string;suggestion:string;ruleId:string;severity:string}

export function lintChineseText(text:string):QualityIssue[]{
 const lines=splitLines(text),skipLines=markFencedCodeLines(lines)
 const active=rules.filter((rule:{id:string})=>defaultRuleLevels[rule.id])
 const issues:QualityIssue[]=[]
 for(let i=0;i<lines.length;i++){
  if(skipLines[i])continue
  const line=lines[i],info=classifyLine(line)
  if(isSkippedKind(info.kind))continue
  const skipped=[...inlineCodeRanges(line),...info.markers]
  const context={isSkipped:(column:number)=>inRanges(column,skipped)}
  for(const rule of active){
   for(const issue of rule.check(line,context))issues.push({...issue,severity:defaultRuleLevels[rule.id],line:i+1})
  }
 }
 return issues
}
