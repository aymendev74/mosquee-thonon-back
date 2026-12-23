package org.mosqueethonon.adhesion.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.Sets;
import lombok.AllArgsConstructor;
import org.mosqueethonon.common.security.context.SecurityContext;
import org.mosqueethonon.adhesion.entity.AdhesionEntity;
import org.mosqueethonon.document.entity.DocumentRequestEntity;
import org.mosqueethonon.mail.entity.MailRequestDocumentRequestEntity;
import org.mosqueethonon.mail.entity.MailRequestEntity;
import org.mosqueethonon.document.enums.DocumentMetadataKeyEnum;
import org.mosqueethonon.document.enums.DocumentRequestTypeEnum;
import org.mosqueethonon.mail.enums.MailRequestStatutEnum;
import org.mosqueethonon.mail.enums.MailRequestTypeEnum;
import org.mosqueethonon.lock.enums.ResourceTypeEnum;
import org.mosqueethonon.common.exception.BadRequestException;
import org.mosqueethonon.common.exception.ResourceNotFoundException;
import org.mosqueethonon.adhesion.repository.AdhesionRepository;
import org.mosqueethonon.document.repository.DocumentRepository;
import org.mosqueethonon.document.repository.DocumentRequestRepository;
import org.mosqueethonon.mail.repository.MailRequestRepository;
import org.mosqueethonon.adhesion.service.AdhesionService;
import org.mosqueethonon.document.service.AsyncDocumentService;
import org.mosqueethonon.document.service.DocumentService;
import org.mosqueethonon.lock.service.LockService;
import org.mosqueethonon.adhesion.v1.dto.AdhesionDto;
import org.mosqueethonon.adhesion.v1.dto.AdhesionSaveCriteria;
import org.mosqueethonon.inscription.enums.StatutInscriptionEnum;
import org.mosqueethonon.adhesion.v1.mapper.AdhesionMapper;
import org.mosqueethonon.referentiel.service.ProfessionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@AllArgsConstructor
@Service
public class AdhesionServiceImpl implements AdhesionService {

    private Clock clock;

    private AdhesionRepository adhesionRepository;

    private AdhesionMapper adhesionMapper;

    private MailRequestRepository mailRequestRepository;

    private LockService lockService;

    private SecurityContext securityContext;

    private AsyncDocumentService asyncDocumentService;

    private DocumentRepository documentRepository;

    private DocumentRequestRepository documentRequestRepository;

    private DocumentService documentService;

    private ProfessionService professionService;

    @Override
    @Transactional
    public AdhesionDto createAdhesion(AdhesionDto adhesionDto) {
        // Normalisation des chaines de caractères saisies par l'utilisateur
        adhesionDto.normalize();
        this.validateProfession(adhesionDto);
        AdhesionEntity adhesionEntity = new AdhesionEntity();
        this.adhesionMapper.updateAdhesion(adhesionDto, adhesionEntity);
        adhesionEntity.setDateInscription(LocalDateTime.now(clock));
        adhesionEntity.setStatut(StatutInscriptionEnum.PROVISOIRE);
        adhesionEntity = this.adhesionRepository.save(adhesionEntity);
        AdhesionDto resultAdhesionDto = this.adhesionMapper.fromEntityToDto(adhesionEntity);
        DocumentRequestEntity documentRequest = this.asyncDocumentService.requestDocumentGeneration(DocumentRequestTypeEnum.ADHESION, resultAdhesionDto.getId());
        this.createMailRequest(resultAdhesionDto, documentRequest);
        this.documentRepository.findByMetadataKeyAndValue(DocumentMetadataKeyEnum.ID_ADHESION, String.valueOf(resultAdhesionDto.getId()))
                .ifPresent(doc -> resultAdhesionDto.setIdDocument(doc.getId()));
        return resultAdhesionDto;
    }

    @Override
    public AdhesionDto findAdhesionById(Long id) {
        AdhesionEntity adhesionEntity = this.adhesionRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("L'adhesion recherché n'existe pas ! id = " + id));
        AdhesionDto dto = this.adhesionMapper.fromEntityToDto(adhesionEntity);
        this.documentRepository.findByMetadataKeyAndValue(DocumentMetadataKeyEnum.ID_ADHESION, String.valueOf(id))
                .ifPresent(doc -> dto.setIdDocument(doc.getId()));
        return dto;
    }

    @Override
    @Transactional
    public Set<Long> deleteAdhesions(Set<Long> ids) {
        for(Long id : ids) {
            this.lockService.acquireLock(ResourceTypeEnum.ADHESION, id, this.securityContext.getUser());
            this.mailRequestRepository.deleteByTypeAndBusinessIdIn(MailRequestTypeEnum.ADHESION, Sets.newHashSet(id));
            // Supprimer les DocumentRequests d'adhésion avant de supprimer le document (contrainte FK)
            this.documentRequestRepository.deleteByTypeAndBusinessIdIn(DocumentRequestTypeEnum.ADHESION, Sets.newHashSet(id));
            // Supprimer le document associé (DB + filesystem après commit)
            this.documentRepository.findByMetadataKeyAndValue(DocumentMetadataKeyEnum.ID_ADHESION, String.valueOf(id))
                    .ifPresent(doc -> this.documentService.deleteDocument(doc.getId()));
            this.adhesionRepository.deleteById(id);
            this.lockService.releaseLock(ResourceTypeEnum.ADHESION, id, this.securityContext.getUser());
        }
        return ids;
    }

    @Override
    @Transactional
    public Set<Long> patchAdhesions(JsonNode patchesNode) {
        Set<Long> ids = new HashSet<>();
        if (patchesNode.has("adhesions")
                && patchesNode.get("adhesions").elements().hasNext()) {
            patchesNode.get("adhesions").forEach(node -> ids.add(this.patchAdhesion(node)));
        } else {
            throw new BadRequestException("Missing non empty 'adhesions' field to patch adhesions !");
        }
        return ids;
    }

    private Long patchAdhesion(JsonNode patchNode) {
        if (!patchNode.has("id") || !patchNode.get("id").isNumber()) {
            throw new BadRequestException("Missing 'id' field or wrong type (expect Long) to patch adhesion !");
        }
        Long id = patchNode.get("id").asLong();
        this.lockService.acquireLock(ResourceTypeEnum.ADHESION, id, this.securityContext.getUser());
        AdhesionEntity adhesion = this.adhesionRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Adhesion not found ! id = " + id));
        if (patchNode.has("statut")) {
            if (patchNode.get("statut").isNull()) {
                adhesion.setStatut(null);
            } else {
                StatutInscriptionEnum newStatut = StatutInscriptionEnum.valueOf(patchNode.get("statut").asText());
                if (isStatutChangedToValidated(adhesion.getStatut(), newStatut)) {
                    DocumentRequestEntity documentRequest = this.asyncDocumentService.requestDocumentGeneration(DocumentRequestTypeEnum.ADHESION, adhesion.getId());
                    this.createMailRequest(this.adhesionMapper.fromEntityToDto(adhesion), documentRequest);
                }
                adhesion.setStatut(newStatut);
            }
        }
        this.adhesionRepository.save(adhesion);
        this.lockService.releaseLock(ResourceTypeEnum.ADHESION, id, this.securityContext.getUser());
        return id;
    }

    @Override
    @Transactional
    public AdhesionDto updateAdhesion(Long id, AdhesionDto adhesiondto, AdhesionSaveCriteria saveCriteria) {
        AdhesionEntity adhesion = this.adhesionRepository.findById(id).orElse(null);
        if (adhesion == null) {
            throw new IllegalArgumentException("Inscription not found ! idinsc = " + id);
        }
        this.validateProfession(adhesiondto);
        boolean isStatutChangedToValidated = this.isStatutChangedToValidated(adhesion.getStatut(), adhesiondto.getStatut());
        this.adhesionMapper.updateAdhesion(adhesiondto, adhesion);
        adhesion = this.adhesionRepository.save(adhesion);
        AdhesionDto resultAdhesiondto = this.adhesionMapper.fromEntityToDto(adhesion);
        DocumentRequestEntity documentRequest = this.asyncDocumentService.requestDocumentGeneration(DocumentRequestTypeEnum.ADHESION, resultAdhesiondto.getId());
        if (isStatutChangedToValidated || Boolean.TRUE.equals(saveCriteria.getSendMailConfirmation())) {
            this.createMailRequest(resultAdhesiondto, documentRequest);
        }
        this.documentRepository.findByMetadataKeyAndValue(DocumentMetadataKeyEnum.ID_ADHESION, String.valueOf(resultAdhesiondto.getId()))
                .ifPresent(doc -> resultAdhesiondto.setIdDocument(doc.getId()));
        return resultAdhesiondto;
    }

    /**
     * Une profession blanche est ramenée à {@code null} ; un code renseigné doit exister dans le référentiel.
     */
    private void validateProfession(AdhesionDto adhesionDto) {
        String code = adhesionDto.getProfession();
        if (code == null) {
            return;
        }
        if (code.isBlank()) {
            adhesionDto.setProfession(null);
        } else if (!this.professionService.exists(code)) {
            throw new BadRequestException("La profession " + code + " n'existe pas dans le référentiel");
        }
    }

    private boolean isStatutChangedToValidated(StatutInscriptionEnum oldStatut, StatutInscriptionEnum newStatut) {
        return oldStatut == StatutInscriptionEnum.PROVISOIRE && newStatut == StatutInscriptionEnum.VALIDEE;
    }

    private void createMailRequest(AdhesionDto adhesion, DocumentRequestEntity documentRequest) {
        MailRequestStatutEnum statut = documentRequest != null ? MailRequestStatutEnum.NOT_READY : MailRequestStatutEnum.PENDING;
        MailRequestEntity mailRequest = MailRequestEntity.builder()
                .businessId(adhesion.getId())
                .type(MailRequestTypeEnum.ADHESION)
                .statut(statut)
                .build();

        if (documentRequest != null) {
            mailRequest.getDocumentRequests().add(
                    MailRequestDocumentRequestEntity.builder().documentRequestId(documentRequest.getId()).build()
            );
        }

        this.mailRequestRepository.save(mailRequest);
    }
}
