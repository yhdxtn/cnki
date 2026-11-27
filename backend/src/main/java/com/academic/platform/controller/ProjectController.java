package com.academic.platform.controller;
import com.academic.platform.model.Project;
import com.academic.platform.repository.ProjectRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequestMapping("/api/projects")
@CrossOrigin(origins="http://localhost:5173")
public class ProjectController {
 private final ProjectRepository repository;
 public ProjectController(ProjectRepository repository){this.repository=repository;}
 public record CreateProjectRequest(@NotBlank String title,@NotBlank String projectType,String discipline,String degreeLevel,Integer targetWords,String citationStyle){}
 @GetMapping public List<Project> list(@RequestHeader("X-Cnki-Owner") String owner){return owner.equals("admin") ? repository.findAll() : repository.findAllByOwnerId(Long.valueOf(owner));}
 @PostMapping public ResponseEntity<Project> create(@RequestHeader("X-Cnki-Owner") String owner,@Valid @RequestBody CreateProjectRequest r){
  Project p=new Project(); if (!owner.equals("admin")) p.setOwnerId(Long.valueOf(owner)); p.setTitle(r.title());p.setProjectType(r.projectType());p.setDiscipline(r.discipline());p.setDegreeLevel(r.degreeLevel());p.setTargetWords(r.targetWords());p.setCitationStyle(r.citationStyle());
  return ResponseEntity.status(HttpStatus.CREATED).body(repository.save(p));
 }
 @GetMapping("/{id}") public ResponseEntity<Project> get(@PathVariable Long id,@RequestHeader("X-Cnki-Owner") String owner){return (owner.equals("admin") ? repository.findById(id) : repository.findByIdAndOwnerId(id,Long.valueOf(owner))).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());}
}
