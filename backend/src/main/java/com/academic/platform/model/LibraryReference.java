package com.academic.platform.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="library_references", indexes={@Index(name="idx_library_owner", columnList="owner,updated_at")})
public class LibraryReference {
 @Id @Column(length=36) private String id=UUID.randomUUID().toString();
 @Column(nullable=false,length=80) private String owner;
 @Column(nullable=false,length=600) private String title;
 @Column(nullable=false,length=40) private String type="document";
 @Column(length=800) private String authors;
 private Integer year;
 @Column(length=500) private String source;
 @Column(length=400) private String publisher;
 @Column(length=60) private String volume;
 @Column(length=60) private String issue;
 @Column(length=100) private String pages;
 @Column(length=40) private String language;
 @Column(length=36,updatable=false) private String importKey;
 @Column(length=200) private String doi;
 @Column(length=1000) private String url;
 @Column(columnDefinition="TEXT") private String notes;
 @Column(nullable=false,length=40) private String citationStyle="APA 7th";
 @Column(nullable=false,updatable=false) private Instant createdAt=Instant.now();
 @Column(nullable=false) private Instant updatedAt=Instant.now();
 @PreUpdate void update(){updatedAt=Instant.now();}
 public LibraryReference(){}
 public void setType(String value){type=value;}
 public void setPublisher(String value){publisher=value;}
 public void setVolume(String value){volume=value;}
 public void setIssue(String value){issue=value;}
 public void setPages(String value){pages=value;}
 public void setLanguage(String value){language=value;}
 public void setImportKey(String value){importKey=value;}
 public String getType(){return type;}
 public String getPublisher(){return publisher;}
 public String getVolume(){return volume;}
 public String getIssue(){return issue;}
 public String getPages(){return pages;}
 public String getLanguage(){return language;}
 public void setOwner(String v){owner=v;} public void setTitle(String v){title=v;} public void setAuthors(String v){authors=v;} public void setYear(Integer v){year=v;} public void setSource(String v){source=v;} public void setDoi(String v){doi=v;} public void setUrl(String v){url=v;} public void setNotes(String v){notes=v;} public void setCitationStyle(String v){citationStyle=v;}
 public String getId(){return id;} public String getTitle(){return title;} public String getAuthors(){return authors;} public Integer getYear(){return year;} public String getSource(){return source;} public String getDoi(){return doi;} public String getUrl(){return url;} public String getNotes(){return notes;} public String getCitationStyle(){return citationStyle;} public Instant getCreatedAt(){return createdAt;} public Instant getUpdatedAt(){return updatedAt;}
}
