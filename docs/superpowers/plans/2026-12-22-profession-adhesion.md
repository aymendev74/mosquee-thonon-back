# Profession des adhérents et archivage des documents — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ajouter une profession facultative (référentiel ROME) à l'adhésion, exploitable dans l'admin, avec un PDF d'adhésion 002 et l'archivage systématique des PDF régénérés.

**Architecture:** Back Spring Boot : nouveau référentiel `ref_profession` (libellés dans `ref_traduction`) exposé en entier par `GET /v1/professions` ; colonne `cdadheprofession` sur `adhesion` ; `DocumentServiceImpl` copie l'ancien PDF dans `archives/` + ligne `document_archive` avant toute régénération. Front React/antd : liste chargée une fois, filtrée dans le navigateur par un `Select` réutilisé dans le formulaire et le filtre admin.

**Tech Stack:** Java 17 / Spring Boot / Liquibase / PostgreSQL (H2 en test) / MapStruct / Thymeleaf ; React + TypeScript + antd 5 + vitest.

**Spec:** `docs/superpowers/specs/2026-12-22-profession-adhesion-design.md` (dépôt back)

**Branches :** `feat/profession-adhesion` créée depuis `master` dans `mosquee-thonon-back` **et** dans `mosquee-thonon-front-2`.

## Global Constraints

- Build back avec le **JDK 18** (pas le JDK 25 de `JAVA_HOME` : Lombok 1.18.28 casse) : `JAVA_HOME=<jdk18> mvn test`.
- Changesets Liquibase dans `src/main/resources/db/changelog/2026/`, numérotés à partir de `068`, `author: Aymen`, format YAML comme `067-…`.
- Toute modification de vue / nouvelle vue est répercutée dans `src/test/resources/after-init.sql` (Liquibase désactivé en test, tables créées par Hibernate `create-drop`).
- Nommage colonnes : quadrigramme `prof` pour `ref_profession`, `doar` pour `document_archive`.
- Traductions des professions : `cdtradcle = 'cdprofcode'`, `cdtradvaleur = <code>`, `txtradfr = <libellé>`.
- Champ front libellé « Profession », sans astérisque, aide : « Permet à l'association de faire appel à vos compétences pour des actions bénévoles. »
- Texte de consentement (identique front et `adhesion-002.html`) : « En soumettant ce formulaire, vous consentez à ce que l'association musulmane du chablais collecte et traite vos données personnelles aux fins de votre adhésion à l'association. Si vous indiquez votre profession, elle pourra être utilisée par l'association pour faire appel à vos compétences dans le cadre d'actions bénévoles. Vos données seront conservées pendant toute la durée de votre adhésion et seront accessibles pour consultation ou modification sur demande, par e-mail à l'adresse de l'association : amcinscription@gmail.com. »
- Commentaires : Javadoc/JSDoc OK ; dans les corps de méthode, seulement ce qui apporte une vraie plus-value.
- Commits en français, style `feat(scope): …`, terminés par `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Ne pas commiter le spec ni ce plan sans accord explicite.

## Review Focus

1. Adhésion existante **sans profession** rouverte et réenregistrée dans l'admin : pas de 400, PDF régénéré sans ligne « Profession ». → tests Task 2 et Task 4.
2. Régénération alors que **le PDF courant n'existe plus sur le disque** : pas d'archive, pas d'exception, nouveau PDF écrit. → test Task 3.
3. **Deux régénérations dans la même seconde** : la seconde archive n'écrase pas la première. → test Task 3.
4. **`/v1/professions` en échec** : le formulaire public reste soumissible, champ désactivé avec message. → test Task 7.
5. Recherche avec **accents, majuscules, apostrophes** (« ELECTR », « chef d'equipe ») : trouve les libellés accentués. → test Task 6.

---

## Partie back — `C:\Projets dev\mosquee-thonon-back`

### Task 1: Référentiel des professions + endpoint

**Files:**
- Create: `src/main/resources/db/changelog/2026/068-createTable-ref_profession.yml`
- Create: `src/main/resources/db/changelog/data/profession.csv`, `src/main/resources/db/changelog/data/traduction-profession.csv`
- Create: `src/main/java/org/mosqueethonon/referentiel/entity/ProfessionEntity.java`
- Create: `src/main/java/org/mosqueethonon/referentiel/repository/ProfessionRepository.java`
- Create: `src/main/java/org/mosqueethonon/referentiel/service/ProfessionService.java` + `service/impl/ProfessionServiceImpl.java`
- Create: `src/main/java/org/mosqueethonon/referentiel/v1/dto/ProfessionDto.java`
- Create: `src/main/java/org/mosqueethonon/referentiel/v1/controller/ProfessionController.java`
- Modify: `src/main/java/org/mosqueethonon/common/security/SecurityConfig.java` (près de la ligne 82 `/v1/matieres`)
- Test: `src/test/java/org/mosqueethonon/referentiel/service/impl/TestProfessionServiceImpl.java`, `src/test/java/org/mosqueethonon/referentiel/v1/controller/TestProfessionController.java`

**Interfaces:**
- Produces:
  - `ProfessionEntity` : table `moth.ref_profession`, `Long id` (`idprof`, identity), `String code` (`cdprofcode`, unique, not null).
  - `ProfessionDto(String code, String libelle)` (record ou Lombok `@Value`, constructeur utilisable en JPQL `select new`).
  - `ProfessionRepository extends JpaRepository<ProfessionEntity, Long>` avec `List<ProfessionDto> findAllWithLibelle()` (JPQL : `select new …ProfessionDto(p.code, t.fr) from ProfessionEntity p join TraductionEntity t on t.cle = 'cdprofcode' and t.valeur = p.code`) et `boolean existsByCode(String code)`.
  - `ProfessionService` : `List<ProfessionDto> findAll()` (trié par `Collator.getInstance(Locale.FRENCH)` sur le libellé), `boolean exists(String code)`, `Optional<String> findLibelle(String code)`.
  - `GET /v1/professions` → `200`, corps `List<ProfessionDto>`, en-tête `Cache-Control: max-age=86400, public`, accessible sans authentification.

- [ ] **Step 1: Générer les CSV**

  Script jetable dans le scratchpad (pas dans le dépôt), lancé avec `python -I script.py <json> <dossier-data>` sur `C:\Users\Aymen et Marina\Downloads\metiers_referentiel_france_travail.json`. Il échoue si un code ou libellé est vide, dédoublonne par code, trie par code, écrit en UTF-8 :
  - `profession.csv` : en-tête `cdprofcode` ;
  - `traduction-profession.csv` : en-tête `cdtradcle;cdtradvaleur;txtradfr`, séparateur `;`, valeurs entre guillemets (les libellés contiennent `'` et `/`).
  Vérifier : 1 923 lignes de données dans chaque fichier (ou le nombre après dédoublonnage, à reporter).

- [ ] **Step 2: Écrire le changeset `068`**

  `createTable ref_profession` (schéma `moth`, `idprof` bigint autoIncrement PK, `cdprofcode` varchar(5) not null unique), puis `loadData` des deux CSV (`separator: ';'`, `encoding: UTF-8`, `file: db/changelog/data/<fichier>.csv`, `quotchar: '"'`, comme le `loadData` de `tarif.csv` dans `db.changelog-master.yml` l.915-925).

- [ ] **Step 3: Écrire les tests qui échouent**

  `TestProfessionServiceImpl` (Mockito, mock `ProfessionRepository`) :
  - `testFindAllTrieParLibelleEnOrdreFrancais` : repo renvoie `[("B1","Zingueur"),("A1","Électricien"),("C1","Ebéniste")]` → ordre `Ebéniste`, `Électricien`, `Zingueur`.
  - `testFindAllNeFaitQuUnAppelAuRepository` : `verify(repo, times(1)).findAllWithLibelle()` et `verifyNoMoreInteractions(repo)`.
  - `testExistsDelegueAuRepository` (true/false).
  - `testFindLibelleRenvoieLeLibelleDuCode` / `testFindLibelleVideSiCodeInconnu`.

  `TestProfessionController extends TestController` : insère un `ProfessionEntity("F1602")` et sa `TraductionEntity` (si l'entité `@Immutable` empêche l'insertion via repository, insérer par `JdbcTemplate`) :
  - `testFindAllProfessionsSansAuthentificationRetourne200` : `GET /v1/professions` sans `@WithMockUser` → 200, `$[0].code == "F1602"`, `$[0].libelle == "Électricien / Électricienne du bâtiment"`, header `Cache-Control` contient `max-age=86400`.

- [ ] **Step 4: Lancer les tests → échec** (`mvn test -Dtest=TestProfessionServiceImpl,TestProfessionController`, classes manquantes).

- [ ] **Step 5: Implémenter** entité, DTO, repository, service, controller (`ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())`), et `.requestMatchers(HttpMethod.GET, "/v1/professions").permitAll()` dans `SecurityConfig`.

- [ ] **Step 6: Relancer → PASS.**

- [ ] **Step 7: Commit** `feat(referentiel): référentiel des professions ROME et endpoint GET /v1/professions`

### Task 2: Profession sur l'adhésion (persistance, validation, liste, filtre)

**Files:**
- Create: `src/main/resources/db/changelog/2026/069-addColumn-adhesion-profession-and-updateView.yml`
- Modify: `src/test/resources/after-init.sql` (vue `v_adhesion_light`)
- Modify: `adhesion/entity/AdhesionEntity.java`, `adhesion/entity/AdhesionLightEntity.java`, `adhesion/v1/dto/AdhesionDto.java`, `adhesion/v1/dto/AdhesionLightDto.java`, `adhesion/v1/criteria/AdhesionCriteria.java`, `adhesion/repository/specification/AdhesionLightEntitySpecifications.java`, `adhesion/service/impl/AdhesionServiceImpl.java` (`createAdhesion` l.64, `updateAdhesion` l.145) ; mappers MapStruct si un champ n'est pas mappé automatiquement.
- Test: `TestAdhesionServiceImpl.java`, `TestAdhesionController.java`, `TestAdhesionLightDto.java`

**Interfaces:**
- Consumes: `ProfessionService.exists(String code)` (Task 1).
- Produces:
  - `AdhesionEntity.profession` (`cdadheprofession`), `AdhesionDto.profession` (String, code ROME ou `null`).
  - `AdhesionLightEntity`/`AdhesionLightDto` : `mobile`, `email`, `profession`, `libelleProfession` (colonnes de vue `mobile`, `email`, `profession`, `libelleprofession`).
  - `AdhesionCriteria.profession` (String) → filtre d'égalité.
  - Code inconnu → `BadRequestException("La profession " + code + " n'existe pas dans le référentiel")` → HTTP 400.

- [ ] **Step 1: Changeset `069`** : `addColumn adhesion.cdadheprofession varchar(5)` nullable, `addForeignKeyConstraint` vers `ref_profession(cdprofcode)`, puis `DROP VIEW … CASCADE` / `CREATE VIEW moth.v_adhesion_light` = définition actuelle (reprendre la dernière, changeset `061-updateView-adhesion-inscription-add-documentpending.yml`) + `a.txadhemobile AS mobile`, `a.txadheemail AS email`, `a.cdadheprofession AS profession`, `t.txtradfr AS libelleprofession` via `LEFT JOIN moth.ref_traduction t ON t.cdtradcle = 'cdprofcode' AND t.cdtradvaleur = a.cdadheprofession`. Si `061` recrée aussi une autre vue dépendante via `CASCADE`, la recréer à l'identique. Mêmes colonnes dans `after-init.sql`.

- [ ] **Step 2: Tests qui échouent**
  - `TestAdhesionServiceImpl.testCreateAdhesionAvecProfessionInconnueLeveBadRequest` : `professionService.exists("ZZZ99")` → false ⇒ `assertThrows(BadRequestException.class, …)`, rien sauvegardé.
  - `testCreateAdhesionSansProfessionNeValidePas` : `profession = null` ⇒ OK, `verifyNoInteractions(professionService)`.
  - `testUpdateAdhesionAvecProfessionInconnueLeveBadRequest` et `testUpdateAdhesionSansProfessionReussit` (**Review Focus 1**).
  - `testCreateAdhesionAvecProfessionValidePersisteLeCode` : entité sauvegardée a `profession == "F1602"`.
  - `TestAdhesionController.testSearchAdhesionsFiltreParProfession` : deux adhésions (une `F1602`, une sans) → `GET` liste avec `profession=F1602` ne renvoie que la première, avec `libelleProfession`, `mobile` et `email` renseignés.
  - `TestAdhesionController.testCreateAdhesionProfessionInconnueRetourne400`.
  - `TestAdhesionLightDto` : compléter selon son style existant pour les 4 nouveaux champs.

- [ ] **Step 3: Lancer → FAIL.**
- [ ] **Step 4: Implémenter** champs, critère dans `withCriteria`, validation privée `validateProfession(String code)` appelée dans `createAdhesion` et `updateAdhesion` (ignore `null`/blanc ; une chaîne blanche est ramenée à `null`).
- [ ] **Step 5: Relancer → PASS.**
- [ ] **Step 6: Commit** `feat(adhesion): profession facultative sur l'adhésion, exposée et filtrable dans la liste admin`

### Task 3: Archivage systématique des PDF régénérés

**Files:**
- Create: `src/main/resources/db/changelog/2026/070-createTable-document_archive.yml`
- Create: `src/main/java/org/mosqueethonon/document/entity/DocumentArchiveEntity.java`, `document/repository/DocumentArchiveRepository.java`
- Modify: `src/main/java/org/mosqueethonon/document/service/impl/DocumentServiceImpl.java` (`regenerateDocument` l.80, `deleteDocument` l.125, constructeur)
- Test: `src/test/java/org/mosqueethonon/document/service/impl/TestDocumentServiceImpl.java` (+ adapter `setUp` au nouveau constructeur)

**Interfaces:**
- Produces:
  - Table `moth.document_archive` : `iddoar` bigint identity PK ; `iddocu` bigint not null FK → `document(iddocu)` `ON DELETE CASCADE` ; `cddoartype` varchar ; `txdoarchemin` varchar not null ; `txdoarhash` varchar ; `dtdoararchivage` timestamp not null.
  - `DocumentArchiveEntity` (`id`, `idDocument`, `code`, `chemin`, `hash`, `dateArchivage` `LocalDateTime`).
  - `DocumentArchiveRepository` : `List<DocumentArchiveEntity> findByIdDocument(Long)`, `void deleteByIdDocument(Long)`.
  - `DocumentServiceImpl(DocumentRepository, DocumentArchiveRepository, PdfGeneratorService, ApplicationConfiguration, Clock)` — horloge injectée pour l'horodatage (un bean `Clock` existe déjà : `AdhesionServiceImpl` utilise `clock`).
  - Chemin d'archive : `<dossier du PDF>/archives/<nom sans .pdf>_<yyyyMMdd-HHmmss>.pdf`, suffixe `_2`, `_3`… si le fichier existe déjà.

- [ ] **Step 1: Changeset `070`** (création table + FK cascade).
- [ ] **Step 2: Tests qui échouent** (`@TempDir`, horloge fixe `2027-01-15T10:30:00`), sur le modèle des tests de régénération existants :
  - `testRegenerationArchiveLAncienPdfAvantDeLEcraser` : fichier `TYPE/2025/fichier.pdf` contenant `ANCIEN`, doc existant code `TYPE-001` hash `h1`, générateur code `TYPE-002` hash `h2` ⇒ `TYPE/2025/archives/fichier_20270115-103000.pdf` contient `ANCIEN` ; `TYPE/2025/fichier.pdf` contient le nouveau PDF ; `documentArchiveRepository.save` reçoit `code="TYPE-001"`, `hash="h1"`, `chemin="TYPE/2025/archives/fichier_20270115-103000.pdf"`, `dateArchivage` = horloge ; document sauvegardé avec `code="TYPE-002"`, `hash="h2"`.
  - `testRegenerationSansChangementDeCodeArchiveAussi` : codes identiques, hash différent ⇒ une archive.
  - `testHashInchangePasDArchive` : `verifyNoInteractions(documentArchiveRepository)`, aucun dossier `archives`.
  - `testRegenerationFichierCourantAbsentPasDArchiveNiErreur` (**Review Focus 2**).
  - `testDeuxRegenerationsMemeSecondeNEcrasentPasLArchive` (**Review Focus 3**) : deux régénérations successives, horloge figée ⇒ `fichier_20270115-103000.pdf` et `fichier_20270115-103000_2.pdf`, contenus respectifs des deux anciennes versions.
  - `testDeleteDocumentSupprimeAussiLesArchives` : 2 archives existantes ⇒ `deleteByIdDocument(id)` appelé ; après `afterCommit()` simulé (comme les tests de suppression existants), fichier courant **et** fichiers d'archive supprimés.
- [ ] **Step 3: Lancer → FAIL.**
- [ ] **Step 4: Implémenter** : dans `regenerateDocument`, `archivePreviousVersion(doc)` (copie `Files.copy`, puis save de l'archive) avant `writeFile`, puis `doc.setCode(generator.getCode())` ; dans `deleteDocument`, récupérer les chemins des archives avant `deleteByIdDocument`, et les supprimer dans le même `afterCommit` que le fichier courant.
- [ ] **Step 5: Relancer → PASS**, plus toute la classe `TestDocumentServiceImpl`.
- [ ] **Step 6: Commit** `feat(document): archiver chaque PDF avant régénération et purger les archives à la suppression`

### Task 4: Document d'adhésion 002

**Files:**
- Create: `src/main/resources/templates/documents/adhesion-002.html` (copie de `adhesion-001.html`, qui reste **intact**)
- Modify: `src/main/java/org/mosqueethonon/document/service/impl/AdhesionDocumentGenerator.java`
- Modify: `src/main/java/org/mosqueethonon/document/v1/controller/DocumentController.java:54`
- Test: `TestAdhesionDocumentGenerator.java`, `TestDocumentController.java`

**Interfaces:**
- Consumes: `ProfessionService.findLibelle(String)` (Task 1), `AdhesionEntity.getProfession()` (Task 2).
- Produces: `getCode() == "ADHESION-002"`, `getTemplateName() == "documents/adhesion-002"`, variable de template `profession` (libellé ou `null`).

- [ ] **Step 1: Template 002** : après le bloc mobile, `<div class="form-element" th:if="${profession}">Profession : <span class="bold" th:text="${profession}"></span></div>` (déplacer le `margin-bottom: 20px` du bloc mobile sur le dernier bloc affiché, pour garder l'espacement) ; remplacer le texte de consentement par celui des Global Constraints.
- [ ] **Step 2: Tests qui échouent**
  - `TestAdhesionDocumentGenerator` : `testGetCodeEstAdhesion002`, `testGetTemplateNameEstAdhesion002`, `testBuildTemplateVariablesContientLeLibelleProfession` (`findLibelle("F1602")` → libellé), `testBuildTemplateVariablesProfessionNullSiAbsente` (**Review Focus 1**), `testComputeHashChangeQuandLaProfessionChange`.
  - Test de rendu (si un test rend déjà `adhesion-001` via Thymeleaf, le dupliquer pour 002 ; sinon via `SpringTemplateEngine` en test) : profession présente ⇒ HTML contient « Profession : … » et la phrase « Si vous indiquez votre profession » ; profession absente ⇒ pas de « Profession : ».
  - `TestDocumentController` : `ADHESION-002` accessible à TRESORIER et ADMIN, 403 pour ENSEIGNANT (calquer les tests `ADHESION-001` existants).
- [ ] **Step 3: Lancer → FAIL.**
- [ ] **Step 4: Implémenter** : générateur (injecter `ProfessionService`, constructeur `@AllArgsConstructor` existant), `DocumentController` : `if ("ADHESION-001".equals(documentCode) || "ADHESION-002".equals(documentCode))`.
- [ ] **Step 5: Relancer → PASS.**
- [ ] **Step 6: Commit** `feat(document): fiche adhérent v002 avec profession et consentement mis à jour`

### Task 5: Vérification back complète

- [ ] **Step 1:** `JAVA_HOME=<jdk18> mvn clean test` → `BUILD SUCCESS`, 0 échec. Corriger toute régression (constructeurs modifiés, mocks manquants dans `TestDocumentRequestProcessor`, etc.).
- [ ] **Step 2:** Si une base PostgreSQL locale est disponible, lancer l'appli une fois pour valider les changesets 068–070 sur Postgres (le `loadData` et la FK ne sont pas couverts par H2), puis `curl http://localhost:<port>/v1/professions | head -c 300`. Sinon le signaler explicitement dans le compte rendu.
- [ ] **Step 3: Commit** des éventuelles corrections.

---

## Partie front — `C:\Projets dev\mosquee-thonon-front-2`

### Task 6: Types, endpoint et hook `useProfessions`

**Files:**
- Modify: `src/services/services.ts` (près de `MATIERES_ENDPOINT` l.45), `src/services/adhesion.ts`
- Create: `src/services/profession.ts`, `src/hooks/useProfessions.ts`, `src/utils/normalizeSearch.ts`
- Test: `src/utils/normalizeSearch.test.ts`, `src/hooks/useProfessions.test.tsx`

**Interfaces:**
- Produces:
  - `PROFESSIONS_ENDPOINT = "/professions"`.
  - `type Profession = { code: string; libelle: string }` ; `type ProfessionOption = { value: string; label: string; searchKey: string }`.
  - `Adhesion.profession?: string | null` ; `AdhesionLight` + `mobile: string; email: string; profession?: string | null; libelleProfession?: string | null`.
  - `normalizeSearch(text: string): string` — NFD, suppression des diacritiques, minuscules, apostrophes typographiques `’` ramenées à `'`.
  - `useProfessions(): { options: ProfessionOption[]; loading: boolean; error: boolean }` — un seul appel par session (promesse mémorisée au niveau du module, via `execute` de `useApi`), `resetProfessionsCacheForTests()` exporté.

- [ ] **Step 1: Tests qui échouent**
  - `normalizeSearch("Électricien")` → `"electricien"` ; `normalizeSearch("ELECTR")` → `"electr"` ; `normalizeSearch("Chef d’équipe")` → `"chef d'equipe"` (**Review Focus 5**).
  - `useProfessions` : deux hooks montés ⇒ un seul appel réseau (mock de `useApi`/`execute`) ; `options[0].searchKey` normalisé ; en erreur ⇒ `error === true`, `options` vide.
- [ ] **Step 2: `npx vitest run src/utils/normalizeSearch.test.ts src/hooks/useProfessions.test.tsx` → FAIL.**
- [ ] **Step 3: Implémenter.**
- [ ] **Step 4: Relancer → PASS.**
- [ ] **Step 5: Commit** `feat(adhesion): chargement unique et normalisation du référentiel des professions`

### Task 7: Composant `ProfessionSelectFormItem`

**Files:**
- Create: `src/components/common/ProfessionSelectFormItem.tsx`
- Modify: feuille de style globale où vivent les classes de formulaire (ex. `container-form`) pour le retour à la ligne des options
- Test: `src/components/common/ProfessionSelectFormItem.test.tsx`

**Interfaces:**
- Consumes: `useProfessions`, `normalizeSearch` (Task 6).
- Produces: `ProfessionSelectFormItem: FunctionComponent<{ name: string; label: string; disabled?: boolean; extra?: ReactNode; testid?: string } & Omit<SelectProps, "options">>` — `Form.Item` + `Select` `showSearch`, `allowClear`, `popupMatchSelectWidth`, `optionFilterProp` non utilisé : `filterOption` = `option.searchKey.includes(normalizeSearch(input))` ; options vides tant que `normalizeSearch(input).length < 2`, `notFoundContent` = « Tapez au moins 2 lettres » (puis « Aucune profession trouvée » au-delà) ; `loading` pendant le chargement ; en erreur : `disabled` + `help` « Liste des professions indisponible pour le moment ». Options rendues avec `white-space: normal` (classe `profession-option`).

- [ ] **Step 1: Tests qui échouent** (mock de `useProfessions`, dans un `Form`) :
  - `n'affiche aucune option avant 2 lettres` (taper « e » ⇒ texte « Tapez au moins 2 lettres »).
  - `trouve un libellé accentué sans accent` (taper « electr » ⇒ option « Électricien / Électricienne du bâtiment »).
  - `affiche le libellé de la valeur sélectionnée en lecture seule` (`disabled`, valeur initiale `F1602`).
  - `reste soumissible quand le chargement échoue` (**Review Focus 4**) : `error: true` ⇒ champ désactivé, message affiché, `form.submit()` déclenche `onFinish` avec `profession` `undefined`.
- [ ] **Step 2: Lancer → FAIL.** **Step 3: Implémenter.** **Step 4: Relancer → PASS.**
- [ ] **Step 5: Commit** `feat(adhesion): champ de sélection de profession avec recherche locale`

### Task 8: Formulaire d'adhésion

**Files:**
- Modify: `src/routes/public/AdhesionForm.tsx` (carte *Identité*, après la `Row` date de naissance l.96-103)
- Modify: `src/utils/FormUtils.ts:149-150` (`getConsentementAdhesionLibelle`)
- Modify si besoin : `src/routes/public/hooks/useAdhesionManagement.tsx` (envoi/chargement de `profession`, `null` si vidé)
- Test: test existant du formulaire ou du hook s'il y en a ; sinon `src/routes/public/AdhesionForm.test.tsx` minimal

- [ ] **Step 1: Tests qui échouent** : `getConsentementAdhesionLibelle()` égal au texte exact des Global Constraints ; le formulaire affiche le champ « Profession » sans astérisque (pas de classe `ant-form-item-required` sur ce label) avec l'aide exacte ; la valeur sélectionnée part dans le payload `profession`, un champ vidé part en `null`.
- [ ] **Step 2: FAIL.** **Step 3: Implémenter** : nouvelle `Row gutter={[16, 0]}` → `Col xs={24} md={12}` → `ProfessionSelectFormItem name="profession" label="Profession" disabled={isReadOnly} extra="Permet à l'association…" testid="profession"`. **Step 4: PASS.**
- [ ] **Step 5: Commit** `feat(adhesion): champ profession et consentement mis à jour dans le formulaire d'adhésion`

### Task 9: Admin adhésions (colonne, filtre, export)

**Files:**
- Modify: `src/components/common/AdminSearchFilter.tsx` (`inputType` : ajouter `"Profession"`, rendu `ProfessionSelectFormItem` avec `sharedProps`)
- Modify: `src/routes/admin/adhesion/AdhesionDesktopView.tsx` (`doSearch` l.33, `inputFiltersConfig` l.55, colonnes), `src/routes/admin/adhesion/AdhesionMobileView.tsx` (`doSearch` l.101, filtres l.121, carte), `src/routes/admin/AdminAdhesion.tsx` (`excelColumnHeaders` l.29)
- Test: tests existants de ces vues s'il y en a ; sinon `src/routes/admin/AdminAdhesion.test.tsx` ciblé

- [ ] **Step 1: Tests qui échouent**
  - `excelColumnHeaders` contient `libelleProfession: "Profession"`, `mobile: "Tél. mobile"`, `email: "E-mail"` (exporter la constante si nécessaire pour la tester).
  - Vue desktop : colonne « Profession » affichant `libelleProfession` (« - » si vide).
  - Filtre : sélectionner une profession puis rechercher ⇒ `onSearch` reçoit `profession: "F1602"` ; puce de filtre affiche le libellé, pas le code (passer `selectOptions` = options du hook pour `AdminFilterPanel`).
  - Vue mobile : ligne Profession présente seulement si renseignée.
- [ ] **Step 2: FAIL.** **Step 3: Implémenter** (colonne desktop avec `ellipsis: { showTitle: false }` + `Tooltip`). **Step 4: PASS.**
- [ ] **Step 5: Commit** `feat(admin): profession dans la liste, le filtre et l'export des adhésions, ajout tél. et e-mail à l'export`

### Task 10: Vérification front et responsive

- [ ] **Step 1:** `npm run test:ci` → tous verts ; `npx tsc --noEmit` (ou le script de build/lint du projet) → 0 erreur.
- [ ] **Step 2:** Lancer l'appli (skill `run` ou `npm run dev`, back démarré si possible) et vérifier le formulaire d'adhésion à **360 px** et **768 px** : champ pleine largeur sur mobile, liste déroulante de la largeur du champ, libellé long (« Régulateur / Régulatrice poste central transport sanitaire de personnes ») sur plusieurs lignes sans débordement horizontal. Captures à joindre au compte rendu. Si le back n'est pas disponible, le dire explicitement.
- [ ] **Step 3:** E2E (`C:\Projets dev\mosquee-thonon-e2e`) : repérer le scénario d'adhésion ; s'il dépend d'éléments modifiés (texte de consentement…), l'adapter, et ajouter « adhésion avec profession » (testid `profession`). Ne pas lancer la suite E2E sans back/front démarrés ; signaler ce qui n'a pas été exécuté.
- [ ] **Step 4: Commit** des éventuelles corrections.
