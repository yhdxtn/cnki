package com.academic.platform.controller;
import com.academic.platform.model.LibraryReference;
import com.academic.platform.repository.LibraryReferenceRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
@RestController @RequestMapping("/api/library")
public class LibraryController {
 private final LibraryReferenceRepository repo;
 public LibraryController(LibraryReferenceRepository repo){this.repo=repo;}
 public record Input(@NotBlank @Size(max=600) String title,@Size(max=800) String authors,@Min(1000) @Max(2100) Integer year,@Size(max=500) String source,@Size(max=200) String doi,@Size(max=1000) String url,@Size(max=10000) String notes,@Size(max=40) String citationStyle){}
 @GetMapping public List<LibraryReference> list(@RequestHeader("X-Cnki-Owner") String owner){return repo.findAllByOwnerOrderByUpdatedAtDesc(owner);}
 @PostMapping public LibraryReference create(@RequestHeader("X-Cnki-Owner") String owner,@Valid @RequestBody Input in){LibraryReference r=new LibraryReference();r.setOwner(owner);apply(r,in);return repo.save(r);}
 @PutMapping("/{id}") public LibraryReference update(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable String id,@Valid @RequestBody Input in){LibraryReference r=repo.findByIdAndOwner(id,owner).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));apply(r,in);return repo.save(r);}
 @DeleteMapping("/{id}") public void delete(@RequestHeader("X-Cnki-Owner") String owner,@PathVariable String id){LibraryReference r=repo.findByIdAndOwner(id,owner).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));repo.delete(r);}
 private void apply(LibraryReference r,Input i){r.setTitle(i.title().trim());r.setAuthors(i.authors());r.setYear(i.year());r.setSource(i.source());r.setDoi(i.doi());r.setUrl(i.url());r.setNotes(i.notes());r.setCitationStyle(i.citationStyle()==null?"APA 7th":i.citationStyle());}
}
