package com.academic.platform.repository;
import com.academic.platform.model.LibraryReference;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface LibraryReferenceRepository extends JpaRepository<LibraryReference,String> {
 List<LibraryReference> findAllByOwnerOrderByUpdatedAtDesc(String owner);
 Optional<LibraryReference> findByIdAndOwner(String id,String owner);
}
