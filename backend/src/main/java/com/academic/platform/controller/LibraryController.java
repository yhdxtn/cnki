package com.academic.platform.controller;
import com.academic.platform.model.LibraryReference;
import com.academic.platform.repository.LibraryReferenceRepository;
import com.academic.platform.service.LibraryBibliography;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.util.*;
@RestController @RequestMapping("/api/library")
public class LibraryController {
 private final LibraryReferenceRepository repo;
 private final LibraryBibliography bibliography;
 public LibraryController(LibraryReferenceRepository repo,LibraryBibliography bibliography){this.repo=repo;this.bibliography=bibliography;}
 public record Input(@NotBlank @Size(max=600) String title, @Size(max=800) String authors,
                     @Min(1000) @Max(2100) Integer year, @Size(max=500) String source,
                     @Size(max=200) String doi, @Size(max=1000) String url, @Size(max=10000) String notes,
                     @Size(max=40) String citationStyle,
                     @Pattern(regexp="article-journal|thesis|book|paper-conference|chapter|report|webpage|document") String type,
                     @Size(max=60) String volume, @Size(max=60) String issue, @Size(max=100) String pages,
                     @Size(max=400) String publisher, @Size(max=40) String language) {}
 @GetMapping public List<LibraryReference> list(@RequestHeader("X-Cnki-Owner") String owner){return repo.findAllByOwnerOrderByUpdatedAtDesc(owner);}
 public record BibliographyRequest(@NotNull @Pattern(regexp="APA 7th|GB/T 7714|MLA 9th|Chicago") String style,
                                   @NotEmpty @Size(max=500) List<@NotNull UUID> ids) {}
 @PostMapping("/bibliography") public Map<String,String> bibliography(@RequestHeader("X-Cnki-Owner") String owner,
                                      @Valid @RequestBody BibliographyRequest request) throws IOException {
  var ids=request.ids().stream().map(UUID::toString).distinct().toList();
  var byId=new HashMap<String,LibraryReference>();
  repo.findByOwnerAndIdIn(owner,ids).forEach(reference->byId.put(reference.getId(),reference));
  if(byId.size()!=ids.size())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"部分文献不存在或不可访问");
  return Map.of("bibliography",bibliography.format(ids.stream().map(byId::get).toList(),request.style()));
 }
 @PostMapping public LibraryReference create(@RequestHeader("X-Cnki-Owner") String owner,
                                             @RequestHeader(value="X-Cnki-Import-Key",required=false) UUID importKey,
                                             @Valid @RequestBody Input in) {
  String key=importKey==null?null:importKey.toString();
  if(key!=null){
   var prior=repo.findByOwnerAndImportKey(owner,key);
   if(prior.isPresent())return prior.get();
  }
  LibraryReference reference=new LibraryReference();
  reference.setOwner(owner);
  reference.setImportKey(key);
  apply(reference,in);
  try{return repo.saveAndFlush(reference);}
  catch(DataIntegrityViolationException collision){
   if(key!=null)return repo.findByOwnerAndImportKey(owner,key).orElseThrow(()->collision);
   throw collision;
  }
 }
 @Transactional
 @PutMapping("/{id}") public LibraryReference update(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable String id,@Valid @RequestBody Input in){LibraryReference r=repo.findForUpdate(id,owner).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));apply(r,in);return r;}
 @Transactional
 @PostMapping("/{id}/merge") public LibraryReference merge(@RequestHeader("X-Cnki-Owner") String owner,
                                           @PathVariable UUID id,@Valid @RequestBody Input input){
  var reference=repo.findForUpdate(id.toString(),owner).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
  if(blank(reference.getAuthors()))reference.setAuthors(input.authors());
  if(reference.getYear()==null)reference.setYear(input.year());
  if(blank(reference.getSource()))reference.setSource(input.source());
  if(blank(reference.getDoi()))reference.setDoi(input.doi());
  if(blank(reference.getUrl()))reference.setUrl(input.url());
  if(blank(reference.getNotes()))reference.setNotes(input.notes());
  if("document".equals(reference.getType())&&input.type()!=null)reference.setType(input.type());
  if(blank(reference.getVolume()))reference.setVolume(input.volume());
  if(blank(reference.getIssue()))reference.setIssue(input.issue());
  if(blank(reference.getPages()))reference.setPages(input.pages());
  if(blank(reference.getPublisher()))reference.setPublisher(input.publisher());
  if(blank(reference.getLanguage()))reference.setLanguage(input.language());
  return reference;
 }
 @DeleteMapping("/{id}") public void delete(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable String id){LibraryReference r=repo.findByIdAndOwner(id,owner).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));repo.delete(r);}
 private void apply(LibraryReference r,Input i){
  r.setTitle(i.title().trim());
  r.setAuthors(i.authors());
  r.setYear(i.year());
  r.setSource(i.source());
  r.setDoi(i.doi());
  r.setUrl(i.url());
  r.setNotes(i.notes());
  if(i.citationStyle()!=null)r.setCitationStyle(i.citationStyle());
  if(i.type()!=null)r.setType(i.type());
  if(i.volume()!=null)r.setVolume(i.volume());
  if(i.issue()!=null)r.setIssue(i.issue());
  if(i.pages()!=null)r.setPages(i.pages());
  if(i.publisher()!=null)r.setPublisher(i.publisher());
  if(i.language()!=null)r.setLanguage(i.language());
 }
 private static boolean blank(String value){return value==null||value.isBlank();}
}
