package org.mosqueethonon.document.service.impl;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.mosqueethonon.common.security.ApplicationConfiguration;
import org.mosqueethonon.document.entity.DocumentArchiveEntity;
import org.mosqueethonon.document.entity.DocumentEntity;
import org.mosqueethonon.document.entity.DocumentMetadataEntity;
import org.mosqueethonon.common.exception.ResourceNotFoundException;
import org.mosqueethonon.document.repository.DocumentArchiveRepository;
import org.mosqueethonon.document.repository.DocumentRepository;
import org.mosqueethonon.document.service.DocumentGenerator;
import org.mosqueethonon.document.service.DocumentService;
import org.mosqueethonon.document.service.PdfGeneratorService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@AllArgsConstructor
@Slf4j
public class DocumentServiceImpl implements DocumentService {

    private static final String ARCHIVES_DIRECTORY = "archives";
    private static final DateTimeFormatter ARCHIVE_TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final DocumentRepository documentRepository;
    private final DocumentArchiveRepository documentArchiveRepository;
    private final PdfGeneratorService pdfGeneratorService;
    private final ApplicationConfiguration applicationConfiguration;
    private final Clock clock;

    @Override
    public <T> DocumentEntity generateOrUpdateDocument(DocumentGenerator<T> generator, T entity) {
        String newHash = generator.computeHash(entity);
        String fileName = generator.generateFileName(entity);
        String annee = generator.getAnnee(entity);

        String relativePath = buildRelativePath(generator.getPath(), annee, fileName);

        Optional<DocumentEntity> existingDoc = this.findExistingDocument(relativePath);

        if (existingDoc.isPresent()) {
            DocumentEntity doc = existingDoc.get();
            if (newHash.equals(doc.getHash())) {
                log.info("Le hash n'a pas changé pour le document {}, pas de regénération", doc.getChemin());
                return doc;
            }
            log.info("Le hash a changé pour le document {}, regénération en cours", doc.getChemin());
            return this.regenerateDocument(doc, generator, entity, newHash, relativePath);
        }
        log.info("Le document {} n'existe pas, création en cours", relativePath);
        return this.createNewDocument(generator, entity, newHash, relativePath, fileName, annee);
    }

    @Override
    public byte[] getDocumentContent(Long documentId) {
        DocumentEntity document = this.findById(documentId);
        Path filePath = resolveAbsolutePath(document.getChemin());
        try {
            return Files.readAllBytes(filePath);
        } catch (IOException e) {
            log.error("Erreur lors de la lecture du document : {}", filePath, e);
            throw new RuntimeException("Impossible de lire le document", e);
        }
    }

    @Override
    public DocumentEntity findById(Long documentId) {
        return this.documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Document non trouvé avec l'id : " + documentId));
    }

    private <T> Optional<DocumentEntity> findExistingDocument(String relativePath) {
        return this.documentRepository.findByChemin(relativePath);
    }

    private <T> DocumentEntity regenerateDocument(DocumentEntity doc, DocumentGenerator<T> generator, T entity, String newHash, String relativePath) {
        Map<String, Object> variables = generator.buildTemplateVariables(entity);
        byte[] pdfContent = this.pdfGeneratorService.generatePdf(generator.getTemplateName(), variables);
        this.archivePreviousVersion(doc);
        this.writeFile(relativePath, pdfContent);

        doc.setCode(generator.getCode());
        doc.setHash(newHash);
        doc.getMetadonnees().clear();
        doc.getMetadonnees().addAll(generator.buildMetadata(entity));
        return this.documentRepository.save(doc);
    }

    /**
     * Copie le PDF courant dans le sous-dossier "archives" de son dossier, puis enregistre l'archive en base.
     * Sans fichier courant (déjà perdu), il n'y a rien à archiver.
     */
    private void archivePreviousVersion(DocumentEntity doc) {
        Path currentFile = resolveAbsolutePath(doc.getChemin());
        if (!Files.exists(currentFile)) {
            log.warn("Fichier courant introuvable, aucune archive créée : {}", currentFile);
            return;
        }
        LocalDateTime now = LocalDateTime.now(this.clock);
        Path archiveFile = this.buildUniqueArchivePath(currentFile, now);
        try {
            Files.createDirectories(archiveFile.getParent());
            Files.copy(currentFile, archiveFile);
        } catch (IOException e) {
            log.error("Erreur lors de l'archivage du document PDF : {}", currentFile, e);
            throw new RuntimeException("Impossible d'archiver le document PDF", e);
        }

        DocumentArchiveEntity archive = new DocumentArchiveEntity();
        archive.setIdDocument(doc.getId());
        archive.setCode(doc.getCode());
        archive.setHash(doc.getHash());
        archive.setChemin(this.toRelativePath(archiveFile));
        archive.setDateArchivage(now);
        this.documentArchiveRepository.save(archive);
        log.info("Document archivé : {}", archiveFile);
    }

    private Path buildUniqueArchivePath(Path currentFile, LocalDateTime now) {
        String fileName = currentFile.getFileName().toString();
        String baseName = fileName.toLowerCase().endsWith(".pdf") ? fileName.substring(0, fileName.length() - 4) : fileName;
        Path archivesDir = currentFile.getParent().resolve(ARCHIVES_DIRECTORY);
        String prefix = baseName + "_" + now.format(ARCHIVE_TIMESTAMP_FORMAT);
        Path candidate = archivesDir.resolve(prefix + ".pdf");
        for (int suffix = 2; Files.exists(candidate); suffix++) {
            candidate = archivesDir.resolve(prefix + "_" + suffix + ".pdf");
        }
        return candidate;
    }

    private String toRelativePath(Path absolutePath) {
        Path basePath = Paths.get(this.applicationConfiguration.getDocuments().getBasePath());
        return basePath.relativize(absolutePath).toString().replace('\\', '/');
    }

    private <T> DocumentEntity createNewDocument(DocumentGenerator<T> generator, T entity, String hash, String relativePath, String fileName, String annee) {
        Map<String, Object> variables = generator.buildTemplateVariables(entity);
        byte[] pdfContent = this.pdfGeneratorService.generatePdf(generator.getTemplateName(), variables);
        this.writeFile(relativePath, pdfContent);

        DocumentEntity document = new DocumentEntity();
        document.setLibelle(fileName);
        document.setCode(generator.getCode());
        document.setChemin(relativePath);
        document.setHash(hash);
        document.setAnnee(annee);
        document.setIdUtilisateur(generator.getIdUtilisateur(entity));

        List<DocumentMetadataEntity> metadata = generator.buildMetadata(entity);
        document.getMetadonnees().addAll(metadata);

        return this.documentRepository.save(document);
    }

    private void writeFile(String relativePath, byte[] content) {
        Path filePath = resolveAbsolutePath(relativePath);
        try {
            Files.createDirectories(filePath.getParent());
            Files.write(filePath, content);
            log.info("Document PDF écrit sur le filesystem : {}", filePath);
        } catch (IOException e) {
            log.error("Erreur lors de l'écriture du document PDF : {}", filePath, e);
            throw new RuntimeException("Impossible d'écrire le document PDF", e);
        }
    }

    @Override
    @Transactional
    public void deleteDocument(Long documentId) {
        DocumentEntity doc = this.documentRepository.findById(documentId).orElse(null);
        if (doc == null) {
            log.warn("Document non trouvé pour suppression, id = {}", documentId);
            return;
        }
        List<Path> filesToDelete = new ArrayList<>();
        filesToDelete.add(resolveAbsolutePath(doc.getChemin()));
        this.documentArchiveRepository.findByIdDocument(documentId)
                .forEach(archive -> filesToDelete.add(resolveAbsolutePath(archive.getChemin())));
        this.documentArchiveRepository.deleteByIdDocument(documentId);
        this.documentRepository.delete(doc); // suppression en base dans la transaction

        // Suppression physique planifiée après commit (irréversible, donc hors transaction)
        TransactionSynchronizationManager.registerSynchronization(
            new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    for (Path filePath : filesToDelete) {
                        try {
                            boolean deleted = Files.deleteIfExists(filePath);
                            if (deleted) log.info("Fichier physique supprimé : {}", filePath);
                            else log.warn("Fichier physique introuvable lors de la suppression : {}", filePath);
                        } catch (IOException e) {
                            log.error("Erreur lors de la suppression physique du fichier : {}", filePath, e);
                        }
                    }
                }
            }
        );
    }

    private Path resolveAbsolutePath(String relativePath) {
        return Paths.get(this.applicationConfiguration.getDocuments().getBasePath()).resolve(relativePath);
    }

    private String buildRelativePath(String type, String annee, String fileName) {
        if (annee != null && !annee.isBlank()) {
            return type + "/" + annee + "/" + fileName;
        }
        return type + "/" + fileName;
    }

}
