package org.mosqueethonon.document.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Version précédente d'un document PDF, conservée avant sa régénération.
 */
@Entity
@Table(name = "document_archive", schema = "moth")
@Getter
@Setter
public class DocumentArchiveEntity {

    @Id
    @Column(name = "iddoar")
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "iddocu")
    private Long idDocument;

    @Column(name = "cddoartype")
    private String code;

    /** Chemin relatif au dossier de base des documents. */
    @Column(name = "txdoarchemin")
    private String chemin;

    @Column(name = "txdoarhash")
    private String hash;

    @Column(name = "dtdoararchivage")
    private LocalDateTime dateArchivage;

}
