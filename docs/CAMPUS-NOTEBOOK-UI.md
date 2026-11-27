# Campus Notebook UI and PPT export

## Visual system
- Warm paper background, navy ink outlines, lake-blue actions and restrained orange sticky-note accents.
- Unified global navigation, cards, forms, buttons and responsive breakpoints.
- Text-free mascot asset: `frontend/public/mascot-book.svg`, original SVG created for this project; no third-party illustration is included.
- Main writing surface remains plain warm white for long-form readability.
- Mobile slide workspace turns the thumbnail rail into a horizontal strip and moves settings below the canvas.

## PPTX
- Library: PptxGenJS 4.0.1, MIT License.
- Official project: https://github.com/gitbrent/PptxGenJS
- PPTX generation is performed in the browser and does not use a paid conversion API.
- Preview and export share the same reactive `slides` array. Text is exported as native PowerPoint text objects.
- Missing facts are marked `待补充`; the editor does not fabricate research results or citations.

## Integration checks

- Routes use existing email registration and session authentication.
- Slide text updates immediately, including when selecting another slide or deleting a slide.
- PptxGenJS loads when exporting. Overfull pages prompt the user to split content before downloading.
- System fonts avoid a blocking external font request.
- TypeScript and Vite builds passed.
- Chromium verified desktop and 390px layouts, slide editing, page reordering and PPTX download.
- The exported ZIP/XML contained eight slides with edited Chinese text and the expected page order as native text objects.
- PowerPoint and LibreOffice rendering of the exported file was not available in this environment.
