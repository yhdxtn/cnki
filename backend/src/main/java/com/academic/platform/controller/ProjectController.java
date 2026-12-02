package com.academic.platform.controller;
import com.academic.platform.model.Project;
import com.academic.platform.repository.ProjectRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/projects")
@CrossOrigin(origins="http://localhost:5173")
public class ProjectController {
 private final ProjectRepository repository;
 public ProjectController(ProjectRepository repository){this.repository=repository;}
 public record CreateProjectRequest(
     @NotBlank @Size(max=300) String title,
     @NotBlank @Pattern(regexp="THESIS|PROPOSAL|PRESENTATION") String projectType,
     @Size(max=120) String discipline, @Size(max=60) String degreeLevel,
     @Min(500) @Max(200000) Integer targetWords, @Size(max=40) String citationStyle,
     @Pattern(regexp="ZH|EN") String language,
     @Size(max=8000) String writingRequirements, @Size(max=8000) String templateRequirements,
     UUID requestId){}
 @GetMapping public List<Project> list(@RequestHeader("X-Cnki-Owner") String owner){return owner.equals("admin") ? repository.findAll() : repository.findAllByOwnerId(Long.valueOf(owner));}
 @PostMapping public ResponseEntity<Project> create(@RequestHeader("X-Cnki-Owner") String owner,@Valid @RequestBody CreateProjectRequest r){
  Long ownerId="admin".equals(owner)?null:Long.valueOf(owner);
  String requestId=r.requestId()==null?null:r.requestId().toString();
  Project p=new Project();
  p.setOwnerId(ownerId);
  p.setTitle(r.title().strip());
  p.setProjectType(r.projectType());
  p.setDiscipline(r.discipline());
  p.setDegreeLevel(r.degreeLevel());
  p.setTargetWords(r.targetWords());
  p.setCitationStyle(r.citationStyle());
  if(r.language()!=null)p.setLanguage(r.language());
  p.setWritingRequirements(r.writingRequirements());
  p.setTemplateRequirements(r.templateRequirements());
  p.setRequestId(requestId);
  try {
   return ResponseEntity.status(HttpStatus.CREATED).body(repository.saveAndFlush(p));
  } catch(DataIntegrityViolationException failure) {
   if(requestId==null)throw failure;
   var existing=repository.findByRequestId(requestId);
   if(existing.isEmpty())throw failure;
   var prior=existing.get();
   if(!Objects.equals(prior.getOwnerId(),ownerId)
       || !Objects.equals(prior.getTitle(),p.getTitle())
       || !Objects.equals(prior.getProjectType(),p.getProjectType())
       || !Objects.equals(prior.getLanguage(),p.getLanguage())
       || !Objects.equals(prior.getDiscipline(),p.getDiscipline())
       || !Objects.equals(prior.getDegreeLevel(),p.getDegreeLevel())
       || !Objects.equals(prior.getTargetWords(),p.getTargetWords())
       || !Objects.equals(prior.getCitationStyle(),p.getCitationStyle())
       || !Objects.equals(prior.getWritingRequirements(),p.getWritingRequirements())
       || !Objects.equals(prior.getTemplateRequirements(),p.getTemplateRequirements()))
    throw new ResponseStatusException(HttpStatus.CONFLICT,"创建请求已被使用，请重新提交");
   return ResponseEntity.ok(prior);
  }
 }
 @GetMapping("/{id}") public ResponseEntity<Project> get(@PathVariable Long id,@RequestHeader("X-Cnki-Owner") String owner){return (owner.equals("admin") ? repository.findById(id) : repository.findByIdAndOwnerId(id,Long.valueOf(owner))).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());}
}
