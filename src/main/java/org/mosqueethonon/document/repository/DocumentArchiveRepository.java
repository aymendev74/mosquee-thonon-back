package org.mosqueethonon.document.repository;

import org.mosqueethonon.document.entity.DocumentArchiveEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DocumentArchiveRepository extends JpaRepository<DocumentArchiveEntity, Long> {

    List<DocumentArchiveEntity> findByIdDocument(Long idDocument);

    void deleteByIdDocument(Long idDocument);

}
