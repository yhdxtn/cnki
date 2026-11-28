package com.academic.platform.controller;

import com.academic.platform.model.Project;
import com.academic.platform.repository.ProjectRepository;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/thesis")
public class ThesisController {
 private final ProjectRepository projects;
 private final JdbcTemplate jdbc;
 private static final String[] HEADINGS={"摘要与关键词","绪论","文献综述","研究设计与方法","研究结果与分析","讨论","结论与展望","参考文献"};
 public ThesisController(ProjectRepository projects,JdbcTemplate jdbc){this.projects=projects;this.jdbc=jdbc;}
 private Project owned(long id,String owner){
  Project p=(owner.equals("admin")?projects.findById(id):projects.findByIdAndOwnerId(id,Long.parseLong(owner)))
   .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
  if(!"THESIS".equals(p.getProjectType()))throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  return p;
 }
 @GetMapping
 public List<Project> list(@RequestHeader("X-Cnki-Owner") String owner){
  return (owner.equals("admin")?projects.findAll():projects.findAllByOwnerId(Long.parseLong(owner)))
   .stream().filter(p->"THESIS".equals(p.getProjectType())).toList();
 }
 @GetMapping("/{id}")
 @Transactional
 public Map<String,Object> get(@PathVariable long id,@RequestHeader("X-Cnki-Owner") String owner){
  Project p=owned(id,owner);
  jdbc.queryForObject("SELECT id FROM projects WHERE id=? FOR UPDATE",Long.class,id);
  Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM project_sections WHERE project_id=?",Integer.class,id);
  if(count!=null&&count==0){for(int i=0;i<HEADINGS.length;i++)
   jdbc.update("INSERT INTO project_sections(project_id,title,sort_order,content,word_count,status) VALUES(?,?,?,'',0,'DRAFT')",id,HEADINGS[i],i);
  }
  return Map.of("project",p,"sections",sections(id));
 }
 private List<Map<String,Object>> sections(long id){
  return jdbc.queryForList("SELECT id,title,content,word_count AS wordCount,sort_order AS sortOrder FROM project_sections WHERE project_id=? ORDER BY sort_order,id",id);
 }
 public record SectionChange(String content){}
 @PutMapping("/{id}/sections/{sectionId}")
 @Transactional
 public Map<String,Object> save(@PathVariable long id,@PathVariable long sectionId,@RequestHeader("X-Cnki-Owner") String owner,@RequestBody SectionChange change){
  owned(id,owner);
  String content=change.content()==null?"":change.content();
  if(content.length()>200000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Section exceeds 200000 characters");
  int words=content.replaceAll("\\s","").codePointCount(0,content.replaceAll("\\s","").length());
  int changed=jdbc.update("UPDATE project_sections SET content=?,word_count=?,status='DRAFT' WHERE id=? AND project_id=?",content,words,sectionId,id);
  if(changed==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  return Map.of("id",sectionId,"wordCount",words);
 }
}
