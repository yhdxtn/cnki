package com.academic.platform.project;
import jakarta.validation.constraints.*;
public record CreateProjectRequest(@NotBlank @Size(max=300) String title, @NotNull ProjectType type,
  @Size(max=200) String discipline, String citationStyle, @Min(100) @Max(1000000) Integer targetWordCount) {}
