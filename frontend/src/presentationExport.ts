export type SlideChart={categories:string[];series:{name:string;values:number[]}[];unit:string;source:string}
export type DeckSlide={id:number;kind:string;title:string;subtitle:string;bullets:string[];speakerNotes:string;visualSuggestion?:string;imageData?:string;imageUrl?:string;chart?:SlideChart}
export type SlideTheme={bg:string;primary:string;accent:string;text:string;muted:string}
export const slideWidth=40/3
export const slideHeight=7.5
type Box={x:number;y:number;w:number;h:number}
type SlideElement=(Box & {type:'text';name:string;text:string;size:number;spacing:number;color:string;bold?:boolean;align?:'left'|'center'|'right';bullet?:boolean})|
 (Box & {type:'image';source:string})|(Box & {type:'rect';color:string})|(Box & {type:'chart';chart:SlideChart})
type Layout={background:string;elements:SlideElement[];warnings:string[]}

function estimatedWidth(line:string,fontSize:number){
  let em=0
  for(const char of line){
    if(/\p{Mark}/u.test(char))continue
    if(/[\u0020\t]/.test(char)){em+=.3;continue}
    if(/^[iIl1.,':;|!]$/.test(char)){em+=.28;continue}
    if(/^[MWmw@%&]$/.test(char)){em+=.85;continue}
    em+=char.codePointAt(0)!>255?1:.57
  }
  return em*fontSize
}

export function makeSlideLayout(slide:DeckSlide,index:number,count:number,theme:SlideTheme):Layout{
  const cover=slide.kind==='cover'
  const elements:SlideElement[]=[]
  const warnings=new Set<string>()
  const text=(name:string,value:string,box:Box,size:number,color:string,options:{bold?:boolean;align?:'left'|'center'|'right';check?:boolean;bullet?:boolean}={})=>{
    if(!value)return
    const spacing=Math.round(size*1.23*2)/2
    if(options.check){
      const available=(box.w-(options.bullet ? .21 : 0))*72*.93
      const lines=value.split('\n').reduce((total,line)=>total+Math.max(1,Math.ceil(estimatedWidth(line,size)/available)),0)
      if(lines*spacing>box.h*72)warnings.add(`${name}可能超出页面空间，请精简文字或拆页。`)
    }
    elements.push({type:'text',name,text:value,...box,size,spacing,color,bold:options.bold,align:options.align,bullet:options.bullet})
  }
  elements.push({type:'rect',x:.68,y:.56,w:11.97,h:.034,color:theme.accent})
  const chart=slide.chart?.categories.length&&slide.chart.series.length?slide.chart:null
  const image=chart?null:slide.imageData||slide.imageUrl
  if(image&&!slide.imageData)warnings.add('配图尚未嵌入，只能在线预览。')
  if(cover){
    text('标题',slide.title,{x:.9,y:1.2,w:11.53,h:1.5},32,theme.primary,{align:'center',bold:true,check:true})
    text('副标题',slide.subtitle,{x:1.15,y:2.82,w:11.03,h:.7},18,theme.text,{align:'center',check:true})
  }else{
    text('标题',slide.title,{x:.72,y:.8,w:11.9,h:1.06},26,theme.primary,{bold:true,check:true})
    text('副标题',slide.subtitle,{x:.74,y:1.9,w:11.85,h:.62},14,theme.accent,{check:true})
  }
  const top=cover?3.72:2.73
  const bottom=6.81
  const bullets=slide.bullets.map(bullet=>bullet.trim()).filter(Boolean)
  const wide=chart?5:image?7.7:11.75
  const row=(bottom-top)/Math.max(1,bullets.length)
  const size=cover?17:18
  for(const [bulletIndex,bullet] of bullets.entries()){
    text('页面要点',bullet,{x:cover&&!image&&!chart?1.2:.82,y:top+row*bulletIndex,w:cover&&!image&&!chart?10.93:wide,h:row*.92},size,theme.text,
      {align:cover&&!image&&!chart?'center':'left',check:true,bullet:!cover})
  }
  if(image){
    elements.push({type:'image',source:image,x:8.92,y:top,w:3.55,h:bottom-top-.3})
    text('配图说明','AI 示意图',{x:8.92,y:bottom-.24,w:3.55,h:.21},10,theme.muted,{align:'center'})
  }
  if(chart){
    elements.push({type:'chart',chart,x:6.02,y:top,w:6.45,h:bottom-top-.45})
    text('图表来源',`来源 ${chart.source}`,{x:6.02,y:bottom-.4,w:6.45,h:.38},10,theme.muted,{check:true})
    if(chart.categories.length>6||chart.categories.some(label=>estimatedWidth(label,9)>60))warnings.add('图表类别较多或标签较长，请检查轴标签是否清晰。')
  }
  if(!cover)text('页码',`${index+1} / ${count}`,{x:11.46,y:7.06,w:1.12,h:.26},10,theme.muted,{align:'right'})
  return {background:theme.bg,elements,warnings:[...warnings]}
}

export async function createPresentation(slides:DeckSlide[],theme:SlideTheme,font:string){
  const {default:PptxGenJS}=await import('pptxgenjs')
  const deck=new PptxGenJS()
  deck.layout='LAYOUT_WIDE'
  deck.author='学术写作与演示平台'
  deck.subject='论文答辩演示'
  deck.title=slides[0]?.title||'学术答辩演示'
  deck.theme={headFontFace:font,bodyFontFace:font}
  for(const [index,slide] of slides.entries()){
    const layout=makeSlideLayout(slide,index,slides.length,theme)
    const page=deck.addSlide()
    page.background={color:layout.background}
    for(const item of layout.elements){
      const {x,y,w,h}=item
      if(item.type==='rect'){
        page.addShape(deck.ShapeType.rect,{x,y,w,h,fill:{color:item.color},line:{color:item.color,transparency:100}})
      }else if(item.type==='text'){
        if(item.name==='配图说明'&&!slide.imageData)continue
        page.addText(item.text,{x,y,w,h,objectName:item.name,fontFace:font,fontSize:item.size,lineSpacing:item.spacing,color:item.color,
          bold:item.bold,align:item.align,valign:'top',margin:0,fit:'shrink',breakLine:false,
          ...(item.bullet?{bullet:{indent:item.size*.85},hanging:item.size*.2}:{})})
      }else if(item.type==='chart'){
        const colors=[theme.accent,theme.primary,'60917D']
        page.addChart(deck.ChartType.bar,item.chart.series.map(series=>({name:series.name,labels:item.chart.categories,values:series.values})),{
          x,y,w,h,barDir:'col',barGrouping:'clustered',chartColors:colors,catAxisLabelFontFace:font,catAxisLabelFontSize:9,
          valAxisLabelFontFace:font,valAxisLabelFontSize:9,showLegend:item.chart.series.length>1,legendPos:'t',legendFontFace:font,legendFontSize:9,
          showValAxisTitle:!!item.chart.unit,valAxisTitle:item.chart.unit,valAxisTitleFontFace:font,valAxisTitleFontSize:9,
          showValue:false,showTitle:false,
        })
      }else if(slide.imageData){
        // The browser decodes dimensions to preserve the artwork's aspect ratio in PowerPoint.
        const size=await imageDimensions(item.source)
        const scale=Math.min(w/size.width,h/size.height),width=size.width*scale,height=size.height*scale
        page.addImage({data:item.source,x:x+(w-width)/2,y:y+(h-height)/2,w:width,h:height,altText:'AI 示意图'})
      }
    }
    if(slide.speakerNotes.trim())page.addNotes(slide.speakerNotes)
  }
  return deck
}

export function parseChartData(text:string,unit:string,source:string):SlideChart{
  const rows=text.trim().split(/\r?\n/).filter(line=>line.trim()).map(line=>line.split('\t').map(value=>value.trim()))
  const [head,...data]=rows
  if(!head||head.length<2||head.length>4||data.length<1||data.length>8)
    throw new Error('请提供表头和 1 至 8 行数据，每行包含类别和 1 至 3 个数值。')
  if(!source.trim())throw new Error('请填写数据来源，示例数据可标注“演示数据”。')
  if(head.some(value=>!value)||data.some(row=>row.length!==head.length||!row[0]||row.slice(1).some(value=>
    !/^[+-]?(?:\d+(?:\.\d+)?|\.\d+)$/.test(value)||!Number.isFinite(Number(value)))))
    throw new Error('请检查列数、类别和数值。数值使用数字，单位单独填写。')
  return {unit:unit.trim(),source:source.trim(),categories:data.map(row=>row[0]),
    series:head.slice(1).map((name,index)=>({name,values:data.map(row=>Number(row[index+1]))}))}
}

export function chartDataText(chart:SlideChart){
  return [['类别',...chart.series.map(series=>series.name)],...chart.categories.map((category,index)=>[category,...chart.series.map(series=>series.values[index])])]
    .map(columns=>columns.join('\t')).join('\n')
}

export function chartPreview(chart:SlideChart,theme:SlideTheme){
  const values=chart.series.flatMap(series=>series.values)
  const low=Math.min(0,...values),high=Math.max(0,...values),range=high-low||1
  const plot={left:38,right:320,top:22,bottom:166}
  const y=(value:number)=>plot.bottom-(value-low)/range*(plot.bottom-plot.top)
  const zero=y(0),span=(plot.right-plot.left)/chart.categories.length
  const barWidth=span*.7/chart.series.length
  const colors=[theme.accent,theme.primary,'60917D']
  const groups=chart.categories.map((label,index)=>({label,x:plot.left+span*(index+.5),bars:chart.series.map((series,position)=>({
    x:plot.left+span*(index+.15)+barWidth*position,y:Math.min(zero,y(series.values[index])),w:barWidth*.9,
    h:Math.max(1,Math.abs(zero-y(series.values[index]))),color:'#'+colors[position],
  }))}))
  return {plot,zero,groups,colors,high,low}
}

function imageDimensions(data:string):Promise<{width:number;height:number}>{
  return new Promise((resolve,reject)=>{
    const image=new Image()
    image.onload=()=>resolve({width:image.naturalWidth,height:image.naturalHeight})
    image.onerror=()=>reject(new Error('演示配图无法读取'))
    image.src=data
  })
}
