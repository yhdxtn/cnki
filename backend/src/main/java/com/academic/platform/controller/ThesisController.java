package com.academic.platform.controller;

import com.academic.platform.model.Project;
import com.academic.platform.repository.ProjectRepository;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.HashSet;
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
 private static final String[] EN_HEADINGS={"Abstract and Keywords","Introduction","Literature Review","Research Design and Methods","Results and Analysis","Discussion","Conclusion","References"};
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
  lockProject(id);
  Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM project_sections WHERE project_id=?",Integer.class,id);
  if(count!=null&&count==0){
   String[] headings="EN".equals(p.getLanguage())?EN_HEADINGS:HEADINGS;
   for(int i=0;i<headings.length;i++)insertSection(id,headings[i],i);
  }
  return Map.of("project",p,"sections",sections(id));
 }
 private List<Map<String,Object>> sections(long id){
  return jdbc.queryForList("SELECT id,title,content,word_count AS wordCount,sort_order AS sortOrder,revision FROM project_sections WHERE project_id=? ORDER BY sort_order,id",id);
 }
 public record SectionChange(@Size(max=200000) String content,@PositiveOrZero Integer revision,
     @Size(max=255) String title){}
 public record SectionName(@NotBlank @Size(max=255) String title){}
 public record SectionOrder(@NotEmpty @Size(max=100) List<@NotNull Long> ids){}

 private void lockProject(long id){
  jdbc.queryForObject("SELECT id FROM projects WHERE id=? FOR UPDATE",Long.class,id);
 }

 private void insertSection(long id,String title,int position){
  jdbc.update("INSERT INTO project_sections(project_id,title,sort_order,content,word_count,status) VALUES(?,?,?,'',0,'DRAFT')",
      id,title,position);
 }

 @PostMapping("/{id}/sections")
 @Transactional
 public List<Map<String,Object>> add(@PathVariable long id,@RequestHeader("X-Cnki-Owner") String owner,
     @Valid @RequestBody SectionName section){
  owned(id,owner);
  lockProject(id);
  Integer position=jdbc.queryForObject("SELECT COUNT(*) FROM project_sections WHERE project_id=?",Integer.class,id);
  if(position==null||position>=100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"最多可添加 100 个章节");
  insertSection(id,section.title().strip(),position);
  return sections(id);
 }

 @PutMapping("/{id}/sections/order")
 @Transactional
 public List<Map<String,Object>> reorder(@PathVariable long id,@RequestHeader("X-Cnki-Owner") String owner,
     @Valid @RequestBody SectionOrder order){
  owned(id,owner);
  lockProject(id);
  var existing=jdbc.queryForList("SELECT id FROM project_sections WHERE project_id=?",Long.class,id);
  if(existing.size()!=order.ids().size()||!new HashSet<>(existing).equals(new HashSet<>(order.ids())))
   throw new ResponseStatusException(HttpStatus.CONFLICT,"章节列表已更新，请重新打开项目后再排序");
  for(int i=0;i<order.ids().size();i++)
   jdbc.update("UPDATE project_sections SET sort_order=? WHERE project_id=? AND id=?",i,id,order.ids().get(i));
  return sections(id);
 }

 @PutMapping("/{id}/sections/{sectionId}")
 @Transactional
 public Map<String,Object> save(@PathVariable long id,@PathVariable long sectionId,@RequestHeader("X-Cnki-Owner") String owner,
     @Valid @RequestBody SectionChange change){
  owned(id,owner);
  var rows=jdbc.queryForList("SELECT title,content,revision FROM project_sections WHERE id=? AND project_id=? FOR UPDATE",sectionId,id);
  if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"章节不存在");
  var previous=rows.getFirst();
  int revision=((Number)previous.get("revision")).intValue();
  String title=change.title()==null?String.valueOf(previous.get("title")):change.title().strip();
  if(title.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"请填写章节标题");
  String oldContent=java.util.Objects.toString(previous.get("content"),"");
  String content=change.content()==null?oldContent:change.content();
  String compact=content.replaceAll("(?U)\\s","");
  int words=compact.codePointCount(0,compact.length());
  if(title.equals(previous.get("title"))&&content.equals(oldContent))
   return Map.of("id",sectionId,"wordCount",words,"revision",revision,"title",title);
  if(change.revision()!=null&&change.revision()!=revision)
   throw new ResponseStatusException(HttpStatus.CONFLICT,"章节已有新的云端版本，当前草稿保留在本机");
  jdbc.update("UPDATE project_sections SET title=?,content=?,word_count=?,revision=revision+1,status='DRAFT' WHERE id=? AND project_id=?",
      title,content,words,sectionId,id);
  return Map.of("id",sectionId,"wordCount",words,"revision",revision+1,"title",title);
 }
}
