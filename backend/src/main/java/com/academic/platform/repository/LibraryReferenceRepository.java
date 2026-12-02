package com.academic.platform.repository;
import com.academic.platform.model.LibraryReference;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface LibraryReferenceRepository extends JpaRepository<LibraryReference,String> {
 List<LibraryReference> findAllByOwnerOrderByUpdatedAtDesc(String owner);
 Optional<LibraryReference> findByIdAndOwner(String id,String owner);
 Optional<LibraryReference> findByOwnerAndImportKey(String owner,String importKey);
 List<LibraryReference> findByOwnerAndIdIn(String owner,Collection<String> ids);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("SELECT reference FROM LibraryReference reference WHERE reference.id=:id AND reference.owner=:owner")
 Optional<LibraryReference> findForUpdate(@Param("id") String id,@Param("owner") String owner);
}
