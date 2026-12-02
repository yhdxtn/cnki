package com.academic.platform.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.xwpf.usermodel.XWPFStyles;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTDocDefaults;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTFonts;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPPrBase;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTStyle;

/** Extracts Word text and commonly used paragraph styles while keeping the source file untouched. */
public final class WordTemplateParser {
    public static final int MAX_FILE_SIZE = 8 * 1024 * 1024;
    private static final int MAX_UNCOMPRESSED_SIZE = 32 * 1024 * 1024;
    private static final int MAX_XML_SIZE = 8 * 1024 * 1024;
    private static final int MAX_RULES = 120;
    private static final int MAX_EXTRACTED_CHARS = 50000;
    private static final Pattern HEADING = Pattern.compile("(?:heading|标题)\\s*([1-9])", Pattern.CASE_INSENSITIVE);

    public record Paragraph(String text, String style, String font, double fontSize, boolean bold,
                            String alignment, String lineSpacing, String latinFont, int headingLevel,
                            Double firstLineIndentMm, Double firstLineIndentCharacters) {}
    public record Result(String text, List<Paragraph> paragraphs, Map<String,Object> detectedRules) {}

    private WordTemplateParser() {}

    public static Result read(InputStream source) throws Exception {
        byte[] contents = boundedPackage(source);
        try (var document = new XWPFDocument(new ByteArrayInputStream(contents)); var extractor = new XWPFWordExtractor(document)) {
            var paragraphs = new ArrayList<Paragraph>();
            var styles = document.getStyles();
            CTDocDefaults defaults = styles == null || styles.getCtStyles() == null ? null : styles.getCtStyles().getDocDefaults();
            var allParagraphs = new ArrayList<>(document.getParagraphs());
            for (XWPFTable table : document.getTables()) collectTableParagraphs(table, allParagraphs);
            for (XWPFParagraph paragraph : allParagraphs) {
                if (paragraphs.size() >= MAX_RULES) break;
                String text = Objects.toString(paragraph.getText(), "").strip();
                if (!text.isEmpty()) paragraphs.add(readParagraph(paragraph, text, styles, defaults));
            }

            // POI extraction retains table contents and document order. Formatting metadata is kept separately.
            String text = Objects.toString(extractor.getText(), "").strip();
            var detected = new LinkedHashMap<String,Object>();
            detected.put("paragraphCount", paragraphs.size());
            detected.put("tableCount", document.getTables().size());
            detected.put("headerCount", document.getHeaderList().size());
            detected.put("footerCount", document.getFooterList().size());
            detected.put("embeddedImageCount", document.getAllPackagePictures().size());
            var section = document.getDocument().getBody().getSectPr();
            detected.put("sectionCount", 1 + document.getParagraphs().stream().filter(p -> p.getCTP().isSetPPr() && p.getCTP().getPPr().isSetSectPr()).count());
            detected.put("pageMarginsMm", pageMargins(section));
            detected.put("textTruncated", text.length() > MAX_EXTRACTED_CHARS);
            detected.put("styles", paragraphs.stream().map(Paragraph::style).filter(value -> !value.isBlank()).distinct().toList());
            detected.put("fonts", paragraphs.stream().map(Paragraph::font).filter(value -> !value.isBlank()).distinct().limit(10).toList());
            return new Result(truncate(text, MAX_EXTRACTED_CHARS), List.copyOf(paragraphs), detected);
        }
    }

    static byte[] boundedPackage(InputStream source) throws IOException {
        byte[] contents;
        try (source) { contents = source.readNBytes(MAX_FILE_SIZE + 1); }
        if (contents.length > MAX_FILE_SIZE) throw new IOException("Word 文件超过 8 MB");
        int count = 0, total = 0;
        byte[] buffer = new byte[16384];
        try (var zip = new ZipInputStream(new ByteArrayInputStream(contents))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (++count > 1000) throw new IOException("Word 文件包含过多组件");
                int expanded = 0;
                boolean xml = entry.getName().endsWith(".xml") || entry.getName().endsWith(".rels");
                for (int read = zip.read(buffer); read != -1; read = zip.read(buffer)) {
                    total += read;
                    expanded += read;
                    if (total > MAX_UNCOMPRESSED_SIZE || (xml && expanded > MAX_XML_SIZE))
                        throw new IOException("Word 文件内部内容过大，请拆分后重新上传");
                }
            }
        }
        return contents;
    }

    private static void collectTableParagraphs(XWPFTable table, List<XWPFParagraph> paragraphs) {
        for (var row : table.getRows()) {
            for (var cell : row.getTableCells()) {
                paragraphs.addAll(cell.getParagraphs());
                for (XWPFTable nested : cell.getTables()) collectTableParagraphs(nested, paragraphs);
            }
        }
    }

    private static Paragraph readParagraph(XWPFParagraph paragraph, String text, XWPFStyles styles, CTDocDefaults defaults) {
        String styleId = Objects.toString(paragraph.getStyle(), "");
        if (styleId.isBlank() && styles != null) {
            styleId = styles.getStyles().stream()
                .filter(candidate -> "paragraph".equals(String.valueOf(candidate.getType())) && enabled(candidate.getCTStyle().getDefault()))
                .map(XWPFStyle::getStyleId).findFirst().orElse("");
        }
        List<CTStyle> paragraphStyles = styleChain(styles, styleId);
        var runProperties = new ArrayList<CTRPr>();
        var firstRun = paragraph.getRuns().stream().filter(run -> !run.text().isBlank()).findFirst().orElse(null);
        if (firstRun != null) {
            if (firstRun.getCTR().isSetRPr()) runProperties.add(firstRun.getCTR().getRPr());
            for (CTStyle style : styleChain(styles, firstRun.getStyle())) if (style.isSetRPr()) runProperties.add(style.getRPr());
        }
        for (CTStyle style : paragraphStyles) if (style.isSetRPr()) runProperties.add(style.getRPr());
        if (defaults != null && defaults.isSetRPrDefault() && defaults.getRPrDefault().isSetRPr()) runProperties.add(defaults.getRPrDefault().getRPr());

        var paragraphProperties = new ArrayList<CTPPrBase>();
        if (paragraph.getCTP().isSetPPr()) paragraphProperties.add(paragraph.getCTP().getPPr());
        for (CTStyle style : paragraphStyles) if (style.isSetPPr()) paragraphProperties.add(style.getPPr());
        if (defaults != null && defaults.isSetPPrDefault() && defaults.getPPrDefault().isSetPPr()) paragraphProperties.add(defaults.getPPrDefault().getPPr());

        List<CTFonts> fonts = runProperties.stream().flatMap(property -> property.getRFontsList().stream()).toList();
        String latin = first(fonts, font -> font.getAscii() == null ? font.getHAnsi() : font.getAscii());
        String eastAsia = first(fonts, CTFonts::getEastAsia);
        Double size = first(runProperties, property -> property.getSzList().isEmpty() ? null : numeric(property.getSzArray(0).getVal()));
        Boolean bold = first(runProperties, property -> property.getBList().isEmpty() ? null : enabled(property.getBArray(0).getVal()) || property.getBArray(0).getVal() == null);
        String alignment = first(paragraphProperties, property -> property.isSetJc() ? String.valueOf(property.getJc().getVal()) : null);
        String spacing = first(paragraphProperties, WordTemplateParser::lineSpacing);
        Double indentTwips = first(paragraphProperties, property -> property.isSetInd() ? numeric(property.getInd().getFirstLine()) : null);
        Double indentChars = first(paragraphProperties, property -> property.isSetInd() ? numeric(property.getInd().getFirstLineChars()) : null);
        Number outline = first(paragraphProperties, property -> property.isSetOutlineLvl() ? property.getOutlineLvl().getVal() : null);
        String styleName = paragraphStyles.isEmpty() || !paragraphStyles.getFirst().isSetName() ? styleId : paragraphStyles.getFirst().getName().getVal();
        var heading = HEADING.matcher(styleName == null ? "" : styleName);
        int level = outline != null && outline.intValue() >= 0 && outline.intValue() < 9 ? outline.intValue() + 1
            : heading.matches() ? Integer.parseInt(heading.group(1)) : 0;
        return new Paragraph(truncate(text, 100), Objects.toString(styleName, ""), Objects.toString(eastAsia, Objects.toString(latin, "")),
            size == null ? 0 : size / 2, Boolean.TRUE.equals(bold), Objects.toString(alignment, "").toUpperCase(Locale.ROOT),
            Objects.toString(spacing, ""), Objects.toString(latin, ""), level, millimeters(indentTwips), indentChars == null ? null : indentChars / 100);
    }

    private static List<CTStyle> styleChain(XWPFStyles styles, String name) {
        var seen = new HashSet<String>();
        var chain = new ArrayList<CTStyle>();
        while (styles != null && name != null && !name.isBlank() && seen.add(name) && chain.size() < 12) {
            var current = styles.getStyle(name);
            if (current == null) break;
            CTStyle style = current.getCTStyle();
            chain.add(style);
            name = style.isSetBasedOn() ? style.getBasedOn().getVal() : null;
        }
        return chain;
    }

    private static <T, V> V first(List<T> layers, Function<T, V> extract) {
        for (T layer : layers) {
            V value = extract.apply(layer);
            if (value != null && (!(value instanceof String text) || !text.isBlank())) return value;
        }
        return null;
    }

    private static String lineSpacing(CTPPrBase properties) {
        if (!properties.isSetSpacing()) return null;
        var spacing = properties.getSpacing();
        Double line = numeric(spacing.getLine());
        if (line == null) return null;
        return switch (Objects.toString(spacing.getLineRule(), "auto")) {
            case "exact" -> String.format(Locale.ROOT, "%.2f pt（固定值）", line / 20);
            case "atLeast" -> String.format(Locale.ROOT, "%.2f pt（最小值）", line / 20);
            default -> String.format(Locale.ROOT, "%.2f 倍", line / 240);
        };
    }

    private static boolean enabled(Object value) {
        return List.of("true", "1", "on").contains(Objects.toString(value, ""));
    }

    private static Double numeric(Object value) {
        return value instanceof Number number ? number.doubleValue() : null;
    }

    private static Double millimeters(Double value) {
        return value == null ? null : Math.round(value * 25.4 / 1440 * 100.0) / 100.0;
    }

    private static Map<String, Double> pageMargins(CTSectPr section) {
        var result = new LinkedHashMap<String, Double>();
        if (section != null && section.isSetPgMar()) {
            var margins = section.getPgMar();
            result.put("top", millimeters(numeric(margins.getTop())));
            result.put("right", millimeters(numeric(margins.getRight())));
            result.put("bottom", millimeters(numeric(margins.getBottom())));
            result.put("left", millimeters(numeric(margins.getLeft())));
            result.values().removeIf(Objects::isNull);
        }
        return result;
    }

    private static String truncate(String value, int limit) {
        if (value.length() <= limit) return value;
        return value.substring(0, Character.isHighSurrogate(value.charAt(limit - 1)) ? limit - 1 : limit);
    }
}
