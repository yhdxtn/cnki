---
name: cnki-word-tools
description: Use when improving DOCX import, template analysis, editable Word export, or format checks in the cnki.help academic writing platform.
---

# CNKI Word tools

Use the platform's existing DOCX processing path when working on the writing workspace.

- `backend/src/main/java/com/academic/platform/service/WordTemplateParser.java` reads DOCX text and paragraph styles with Apache POI XWPF.
- `backend/src/main/java/com/academic/platform/controller/TemplateController.java` exposes the 8 MB authenticated upload endpoint for template analysis and正文 import. Uploaded files are processed in memory and are not retained.
- `frontend/src/views/Workspace.vue` supports template requirements before purchase and DOCX正文 import after purchase. Imported text enters the editable draft and is saved only when the user chooses 保存修改.
- `frontend/src/exportReport.ts` creates editable DOCX with native Word title and heading styles. The Word 工具 dialog controls body font, font size and line spacing.

When changing these flows, preserve existing user text and purchased reports. Keep DOCX uploads bounded, verify extracted content before replacing the draft, and keep the user's confirmation for replacement. Treat template text as formatting or writing requirements unless the user explicitly supplies it as research evidence. Preserve Chinese and English output options. Validate with Maven tests and `npm run build`, then inspect an exported DOCX if the export code changed.
