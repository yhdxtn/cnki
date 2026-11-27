package com.academic.platform.project;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/projects")
public class ProjectController {
    private final ProjectRepository repository;
    public ProjectController(ProjectRepository repository){this.repository=repository;}
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public Project create(@Valid @RequestBody CreateProjectRequest request){
        return repository.save(new Project(request.title(), request.type(), request.discipline(),
            request.citationStyle()==null?"APA7":request.citationStyle(), request.targetWordCount()));
    }
    @GetMapping public List<Project> list(){return repository.findAll();}
    @GetMapping("/{id}") public Project get(@PathVariable Long id){return repository.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Project not found"));}
}
