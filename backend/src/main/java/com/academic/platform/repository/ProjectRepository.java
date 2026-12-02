package com.academic.platform.repository;
import com.academic.platform.model.Project;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ProjectRepository extends JpaRepository<Project,Long> {
 java.util.List<Project> findAllByOwnerId(Long ownerId);
 java.util.Optional<Project> findByIdAndOwnerId(Long id, Long ownerId);
 java.util.Optional<Project> findByRequestId(String requestId);
}
