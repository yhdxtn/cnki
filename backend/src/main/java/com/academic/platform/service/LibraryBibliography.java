package com.academic.platform.service;

import com.academic.platform.model.LibraryReference;
import de.undercouch.citeproc.CSL;
import de.undercouch.citeproc.ListItemDataProvider;
import de.undercouch.citeproc.csl.CSLItemData;
import de.undercouch.citeproc.csl.CSLItemDataBuilder;
import de.undercouch.citeproc.csl.CSLName;
import de.undercouch.citeproc.csl.CSLNameBuilder;
import de.undercouch.citeproc.csl.CSLType;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LibraryBibliography {
    private static final Map<String, String> STYLES = Map.of(
        "APA 7th", "apa.csl", "GB/T 7714", "china-national-standard-gb-t-7714-2015-numeric.csl",
        "MLA 9th", "modern-language-association.csl", "Chicago", "chicago-author-date.csl");
    private static final Map<String, String> LOCALES = Map.of("en-US", "locales-en-US.xml", "zh-CN", "locales-zh-CN.xml");
    private final Map<String, String> assets = new ConcurrentHashMap<>();

    public String format(List<LibraryReference> references, String style) throws IOException {
        if (references.isEmpty()) return "";
        var items = new ListItemDataProvider(references.stream().map(this::item).toList());
        String language = style.equals("GB/T 7714") ? "zh-CN" : "en-US";
        CSL processor = new CSL(items, locale -> {
            String file = LOCALES.get(locale);
            return file == null ? null : asset(file);
        }, null, asset(STYLES.get(style)), language);
        processor.setOutputFormat("text");
        processor.registerCitationItems(references.stream().map(LibraryReference::getId).toList());
        return String.join("\n\n", Arrays.stream(processor.makeBibliography().getEntries()).map(String::strip).toList());
    }

    private String asset(String file) {
        return assets.computeIfAbsent(file, name -> {
            try (var stream = LibraryBibliography.class.getResourceAsStream("/csl/" + name)) {
                if (stream == null) throw new IllegalStateException("Missing CSL asset: " + name);
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        });
    }

    private CSLItemData item(LibraryReference reference) {
        CSLType type = CSLType.fromString(reference.getType());
        String source = populated(reference.getSource());
        String publisher = populated(reference.getPublisher());
        if (publisher == null && (type == CSLType.BOOK || type == CSLType.THESIS || type == CSLType.REPORT)) {
            publisher = source;
            source = null;
        }
        var item = new CSLItemDataBuilder().id(reference.getId()).type(type).title(reference.getTitle())
            .author(authors(reference.getAuthors())).containerTitle(source).publisher(publisher)
            .volume(populated(reference.getVolume())).issue(populated(reference.getIssue())).page(populated(reference.getPages()))
            .DOI(stripDoiPrefix(reference.getDoi())).URL(populated(reference.getUrl())).language(populated(reference.getLanguage()));
        if (reference.getYear() != null) item.issued(reference.getYear());
        return item.build();
    }

    private CSLName[] authors(String value) {
        if (populated(value) == null) return new CSLName[0];
        String names = value.replace('，', ',');
        String separator = names.matches("[\\p{IsHan}·\\s,]+") ? "[,;；\\n]+" : "[;；\\n]|(?i)\\s+(?:and|&)\\s+";
        return Arrays.stream(names.split(separator)).map(String::strip).filter(name -> !name.isEmpty())
            .map(this::author).toArray(CSLName[]::new);
    }

    private CSLName author(String name) {
        var builder = new CSLNameBuilder();
        if (name.startsWith("{") && name.endsWith("}")) return builder.literal(name.substring(1, name.length() - 1)).build();
        String[] parts = name.split("\\s*,\\s*");
        if (parts.length > 1) return builder.family(parts[0]).given(parts[1]).suffix(parts.length > 2 ? parts[2] : null).build();
        int lastSpace = name.lastIndexOf(' ');
        if (lastSpace < 0) return builder.literal(name).build();
        return builder.family(name.substring(lastSpace + 1)).given(name.substring(0, lastSpace)).build();
    }

    private String stripDoiPrefix(String doi) {
        return populated(Objects.toString(doi, "").strip().replaceFirst("(?i)^(?:https?://(?:dx\\.)?doi\\.org/|doi:\\s*)", ""));
    }

    private String populated(String value) { return value == null || value.isBlank() ? null : value.strip(); }
}
