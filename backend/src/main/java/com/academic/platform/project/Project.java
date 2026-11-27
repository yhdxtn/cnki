package com.academic.platform.project;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "projects")
public class Project {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, length = 300) private String title;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ProjectType type;
    @Column(length = 200) private String discipline;
    @Column(length = 40) private String citationStyle = "APA7";
    private Integer targetWordCount;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ProjectStatus status = ProjectStatus.DRAFT;
    @Column(nullable = false, updatable = false) private Instant createdAt = Instant.now();
    @Column(nullable = false) private Instant updatedAt = Instant.now();
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
    protected Project() {}
    public Project(String title, ProjectType type, String discipline, String citationStyle, Integer targetWordCount) {
        this.title=title; this.type=type; this.discipline=discipline; this.citationStyle=citationStyle; this.targetWordCount=targetWordCount;
    }
    public Long getId(){return id;} public String getTitle(){return title;} public ProjectType getType(){return type;}
    public String getDiscipline(){return discipline;} public String getCitationStyle(){return citationStyle;}
    public Integer getTargetWordCount(){return targetWordCount;} public ProjectStatus getStatus(){return status;}
    public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
