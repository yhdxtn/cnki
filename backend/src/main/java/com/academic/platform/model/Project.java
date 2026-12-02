package com.academic.platform.model;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Entity @Table(name="projects")
public class Project {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(nullable=false,length=300) private String title;
 @Column(name="project_type",nullable=false,length=40) private String projectType;
 private String discipline;
 @Column(name="degree_level") private String degreeLevel;
 @Column(name="target_words") private Integer targetWords;
 @Column(name="citation_style") private String citationStyle="APA 7th";
 @Column(name="owner_id") private Long ownerId;
 @Column(length=2,nullable=false) private String language="ZH";
 @Column(name="writing_requirements",columnDefinition="TEXT") private String writingRequirements;
 @Column(name="template_requirements",columnDefinition="TEXT") private String templateRequirements;
 @Column(name="request_id",columnDefinition="CHAR(36)") private String requestId;
 public void setOwnerId(Long id){this.ownerId=id;}
 public Long getOwnerId(){return ownerId;}
 public String getLanguage(){return language;}
 public void setLanguage(String value){language=value;}
 public String getWritingRequirements(){return writingRequirements;}
 public void setWritingRequirements(String value){writingRequirements=value;}
 public String getTemplateRequirements(){return templateRequirements;}
 public void setTemplateRequirements(String value){templateRequirements=value;}
 public void setRequestId(String value){requestId=value;}
 private String status="DRAFT"; private Integer progress=0;
 @Column(name="created_at",insertable=false,updatable=false) private LocalDateTime createdAt;
 @Column(name="updated_at",insertable=false,updatable=false) private LocalDateTime updatedAt;
 public Long getId(){return id;} public String getTitle(){return title;} public void setTitle(String v){title=v;}
 public String getProjectType(){return projectType;} public void setProjectType(String v){projectType=v;}
 public String getDiscipline(){return discipline;} public void setDiscipline(String v){discipline=v;}
 public String getDegreeLevel(){return degreeLevel;} public void setDegreeLevel(String v){degreeLevel=v;}
 public Integer getTargetWords(){return targetWords;} public void setTargetWords(Integer v){targetWords=v;}
 public String getCitationStyle(){return citationStyle;} public void setCitationStyle(String v){citationStyle=v;}
 public String getStatus(){return status;} public Integer getProgress(){return progress;}
 public LocalDateTime getCreatedAt(){return createdAt;} public LocalDateTime getUpdatedAt(){return updatedAt;}
}
