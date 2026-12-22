package org.mosqueethonon.adhesion.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.Formula;
import org.mosqueethonon.common.audit.Auditable;
import org.mosqueethonon.common.audit.EntityListener;
import org.mosqueethonon.common.audit.Signature;
import org.mosqueethonon.inscription.enums.StatutInscriptionEnum;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@EntityListeners(EntityListener.class)
@Table(name = "adhesion", schema = "moth")
@Data
public class AdhesionEntity implements Auditable {

    @Id
    @Column(name = "idadhe")
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cdadhetitre")
    private String titre;
    @Column(name = "txadhenom")
    private String nom;
    @Column(name = "txadheprenom")
    private String prenom;
    @Column(name = "dtadhenaissance")
    private LocalDate dateNaissance;
    @Column(name = "idtari")
    private Long idTarif;
    @Column(name = "txadhemobile")
    private String mobile;
    @Column(name = "txadheemail")
    private String email;
    @Column(name = "txadhenumrue")
    private String numeroEtRue;
    @Column(name = "noadhecodepostal")
    private Integer codePostal;
    @Column(name = "txadheville")
    private String ville;
    @Column(name = "mtadheautre")
    private BigDecimal montantAutre;
    @Column(name = "cdadhestatut")
    @Enumerated(EnumType.STRING)
    private StatutInscriptionEnum statut;
    @Column(name = "dtadheinscription")
    private LocalDateTime dateInscription;
    @Formula("(select tari.mttari from moth.tarif tari where tari.idtari = idtari)")
    private BigDecimal montant;
    @Column(name = "noadhemembre")
    private Integer noMembre;
    @Column(name = "cdadheprofession")
    private String profession;
    @Embedded
    private Signature signature;
    @Version
    @Column(name = "oh_version")
    private Long version;
}
