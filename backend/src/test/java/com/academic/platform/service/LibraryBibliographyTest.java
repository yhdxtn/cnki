package com.academic.platform.service;

import com.academic.platform.controller.LibraryController;
import com.academic.platform.model.LibraryReference;
import com.academic.platform.repository.LibraryReferenceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LibraryBibliographyTest {
    private final LibraryBibliography service = new LibraryBibliography();

    @Test void rendersOfficialStylesWithActualMetadata() throws Exception {
        var article = new LibraryReference();
        article.setTitle("An Example of Scholarly Editing");
        article.setAuthors("Smith, Anne; Brown, Ian");
        article.setYear(2024);
        article.setType("article-journal");
        article.setSource("Journal of Editing");
        article.setVolume("8");
        article.setIssue("2");
        article.setPages("11-14");
        article.setDoi("https://doi.org/10.1234/editing");
        var thesis = new LibraryReference();
        thesis.setTitle("学术文本修订研究");
        thesis.setAuthors("张三，李四");
        thesis.setYear(2023);
        thesis.setType("thesis");
        thesis.setPublisher("示例大学");

        var apa = service.format(List.of(article), "APA 7th");
        assertThat(apa).contains("Smith, A.", "Brown, I.", "2024", "Journal of Editing", "8(2)", "10.1234/editing");
        var chinese = service.format(List.of(thesis, article), "GB/T 7714");
        assertThat(chinese).contains("[1]", "[2]", "张三", "李四", "学术文本修订研究[D]", "示例大学", "[J/OL]");
        var mla = service.format(List.of(article), "MLA 9th");
        assertThat(mla).contains("Smith, Anne", "vol. 8", "no. 2", "pp. 11");
        var chicago = service.format(List.of(article), "Chicago");
        assertThat(chicago).contains("Smith, Anne", "2024", "Journal of Editing", "8 (2)");
    }

    @Test void blocksBibliographyForIdsOutsideAuthenticatedOwner() {
        var repository = mock(LibraryReferenceRepository.class);
        var api = new LibraryController(repository, service);
        UUID privateId = UUID.randomUUID();
        when(repository.findByOwnerAndIdIn("second", List.of(privateId.toString()))).thenReturn(List.of());
        assertThatThrownBy(() -> api.bibliography("second", new LibraryController.BibliographyRequest("APA 7th", List.of(privateId))))
            .isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    }

    @Test void repeatedAndConcurrentImportsReturnTheExistingOwnerScopedResult() {
        var repository = mock(LibraryReferenceRepository.class);
        var api = new LibraryController(repository, service);
        UUID importKey = UUID.randomUUID();
        var existing = new LibraryReference();
        var request = new LibraryController.Input("Test", "Author", 2024, null, null, null, null, null,
            "book", null, null, null, "Some publisher", "en-US");
        when(repository.findByOwnerAndImportKey("one", importKey.toString())).thenReturn(Optional.of(existing));
        assertThat(api.create("one", importKey, request)).isSameAs(existing);
        verify(repository, never()).saveAndFlush(any());

        when(repository.findByOwnerAndImportKey("two", importKey.toString())).thenReturn(Optional.empty(), Optional.of(existing));
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("record inserted concurrently"));
        assertThat(api.create("two", importKey, request)).isSameAs(existing);
        verify(repository, times(2)).findByOwnerAndImportKey("two", importKey.toString());
    }

    @Test void mergePreservesExistingDataAndUsesOwnerScopedLock() {
        var repository = mock(LibraryReferenceRepository.class);
        var api = new LibraryController(repository, service);
        var existing = new LibraryReference();
        existing.setTitle("Original title");
        existing.setAuthors("Original author");
        existing.setYear(2023);
        UUID id = UUID.fromString(existing.getId());
        var incoming = new LibraryController.Input("Imported alternative title", "Another author", 2024,
            "Journal", "10.1234/example", null, null, null, "article-journal", "8", null, null, null, null);
        when(repository.findForUpdate(id.toString(), "one")).thenReturn(Optional.of(existing));
        assertThat(api.merge("one", id, incoming).getDoi()).isEqualTo("10.1234/example");
        assertThat(existing.getTitle()).isEqualTo("Original title");
        assertThat(existing.getAuthors()).isEqualTo("Original author");
        assertThat(existing.getYear()).isEqualTo(2023);
        assertThat(existing.getSource()).isEqualTo("Journal");
        assertThatThrownBy(() -> api.merge("two", id, incoming)).isInstanceOf(ResponseStatusException.class);
    }
}
