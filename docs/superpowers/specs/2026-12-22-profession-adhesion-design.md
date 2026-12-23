# Profession des adhérents et archivage des documents — design

Date : 2026-12-22 — Périmètre : `mosquee-thonon-back` + `mosquee-thonon-front-2`

## Intention

Le bureau de l'AMC veut **identifier parmi les adhérents les personnes qui peuvent être utiles à la mosquée** (un électricien pour des travaux, un comptable pour la trésorerie…). On ajoute une profession, choisie dans le référentiel officiel ROME 4 de France Travail, au formulaire d'adhésion, et on la rend exploitable côté administration (liste, filtre, export Excel).

Le PDF d'adhésion change donc de version (002). Pour **ne plus jamais perdre un document généré**, toute régénération d'un PDF (adhésion, inscriptions, bulletin) archive désormais l'ancien fichier au lieu de l'écraser.

Demande annexe traitée dans la foulée : ajouter le téléphone mobile et l'e-mail à l'export Excel des adhésions.

## Objectifs

1. Champ **Profession facultatif** dans le formulaire d'adhésion (public et admin), choisi dans une liste ; pas de saisie libre (valeurs comparables pour pouvoir chercher).
2. Référentiel des professions **en base**, libellés gérés par `ref_traduction`, alimenté depuis `metiers_referentiel_france_travail.json` (1 923 entrées `{code, libelle}`, libellés déjà épicènes).
3. Recherche **réactive, sans appel réseau pendant la frappe**.
4. Champ **responsive** (mobile en priorité : c'est un formulaire public).
5. **Transparence RGPD** : l'adhérent sait pourquoi on lui demande sa profession (aide sous le champ + paragraphe de consentement mis à jour, dans le formulaire et dans le PDF).
6. Document PDF d'adhésion **versionné** : nouveau template `adhesion-002.html` ; `adhesion-001.html` conservé tel quel.
7. **Archivage systématique** : un PDF existant n'est jamais écrasé ; il est archivé (fichier + trace en base) avant chaque régénération, pour tous les types de documents.
8. Admin adhésions : colonne Profession (desktop + vue mobile), filtre Profession, export Excel avec Profession, Tél. mobile, E-mail.

## Non-objectifs

- Filtre par grand domaine ROME (lettre du code : F = BTP, M = gestion…) — idée retenue pour plus tard.
- Champ « statut professionnel » sur l'adhésion (celui des cours adultes sert au calcul du tarif, autre notion).
- Saisie libre d'une profession hors référentiel.
- Régénération en masse des PDF existants.
- Écran de consultation des archives de documents, et purge automatique des archives (un ménage sera fait manuellement dans quelques années ; volumes faibles).
- Écran d'administration du référentiel des professions.

## Anti-objectifs

- Rendre l'adhésion plus pénible : aucun champ obligatoire en plus.
- Un formulaire qui rame ou fait une requête par touche.
- Conserver des documents d'une personne après suppression de son adhésion / inscription.

## Approches envisagées

### Récupération des professions par le front

| | Approche | Verdict |
|---|---|---|
| **A** | `GET /v1/professions` renvoie toute la liste (≈ 20 Ko gzip), chargée une fois et mise en cache ; filtrage instantané côté navigateur (insensible aux accents/casse) | **Retenue** : zéro requête pendant la frappe, zéro latence, un seul composant pour formulaire et filtre admin |
| B | Recherche serveur `?q=` à partir de 3 lettres, debounce ~300 ms, `unaccent` + index trigramme Postgres | Écartée : pertinente pour des dizaines de milliers de lignes ; ici plus de code, latence visible, extension Postgres, appel en plus pour réafficher un libellé |
| C | JSON embarqué dans le bundle front | Écartée : sort le référentiel de la base et des traductions |

### Traçabilité des versions de documents

| | Approche | Verdict |
|---|---|---|
| 1 | Garder seulement `adhesion-001.html` dans le code ; le PDF régénéré écrase l'ancien et passe en 002 | Écartée : on perd le PDF reçu par l'adhérent et toute trace qu'il a existé en 001 |
| 2 | Archiver l'ancien PDF seulement quand la version du template change | Écartée au profit de 3 : même mécanisme, mais laisse perdre les PDF écrasés par une simple modification de données |
| **3** | Archiver l'ancien PDF **à chaque régénération**, quel que soit le motif | **Retenue** (choix du porteur) : aucun document généré n'est perdu, règle simple, surcoût négligeable |
| 4 | Un fichier et une ligne `document` par version, l'entité métier pointant sur la dernière | Écartée : touche le lien adhésion ↔ document, les vues, le contrôleur et les droits pour le même résultat que 3 |

## Conception

### 1. Base de données (Liquibase, `db/changelog/2026/068-…` et suivants)

- **`moth.ref_profession`** : `idprof` (identity, PK), `cdprofcode` varchar(5) **unique not null**.
- **Libellés** dans `moth.ref_traduction` : `cdtradcle = 'cdprofcode'`, `cdtradvaleur = <code ROME>`, `txtradfr = <libellé>` (même convention que `cdmaticode` pour les matières).
- **Données** chargées par `loadData` depuis deux CSV versionnés dans `db/changelog/data/` (`profession.csv`, `traduction-profession.csv`), générés une fois depuis le JSON. Le script de conversion n'est pas commité ; il dédoublonne les codes et échoue si un code ou un libellé est vide.
- **`moth.adhesion`** : colonne `cdadheprofession` varchar(5) **nullable**, FK vers `ref_profession(cdprofcode)`.
- **`moth.document_archive`** :
  - `iddoar` (identity, PK) — quadrigramme `doar`, sur le modèle de `document_metadata` (`dome`) et `document_request` (`dore`)
  - `iddocu` not null, FK vers `document(iddocu)` **ON DELETE CASCADE** (filet de sécurité ; la suppression des fichiers reste gérée par le service)
  - `cddoartype` : code du template qui avait produit le PDF archivé (ex. `ADHESION-001`)
  - `txdoarchemin` : chemin relatif du fichier archivé
  - `txdoarhash` : hash du document archivé
  - `dtdoararchivage` : timestamp d'archivage
- **Vue `moth.v_adhesion_light`** recréée avec en plus : `mobile`, `email`, `profession` (code), `libelleprofession` (LEFT JOIN `ref_traduction`).
- Tout ceci (tables, colonne, vue) est répercuté dans `src/test/resources/after-init.sql` (H2, Liquibase désactivé en test).

### 2. Back — référentiel des professions

- Package `org.mosqueethonon.referentiel` : `ProfessionEntity`, `ProfessionRepository`, `ProfessionService`, `ProfessionController` sur `GET /v1/professions`.
- Réponse : `[{ "code": "F1602", "libelle": "Électricien / Électricienne du bâtiment" }]`, triée par libellé selon l'ordre alphabétique français.
- **Une seule requête** (jointure profession ↔ traduction). Ne pas reprendre le schéma de `MatiereServiceImpl`, qui fait une requête de traduction par élément (ici 1 923 requêtes).
- En-tête `Cache-Control: public, max-age=86400`.
- `SecurityConfig` : `GET /v1/professions` en `permitAll` (formulaire public).
- `ProfessionService` expose aussi la résolution code → libellé (pour le PDF) et un test d'existence (pour la validation).

### 3. Back — adhésion

- `AdhesionEntity.profession` (String, colonne `cdadheprofession`), `AdhesionDto.profession` (code), mapper.
- Validation à l'enregistrement : si `profession` est renseignée et absente du référentiel → 400 avec message explicite. Valeur vide ou `null` acceptée.
- `AdhesionLightEntity` / `AdhesionLightDto` : `mobile`, `email`, `profession`, `libelleProfession`.
- `AdhesionCriteria.profession` (code) → égalité dans `AdhesionLightEntitySpecifications`.

### 4. Back — document d'adhésion 002

- `templates/documents/adhesion-002.html` = copie de `adhesion-001.html`, avec :
  - une ligne `Profession : <libellé>` après le mobile, affichée seulement si renseignée (`th:if`) ;
  - le paragraphe de consentement mis à jour (texte en §7).
- `adhesion-001.html` **n'est pas modifié**.
- `AdhesionDocumentGenerator` : code `ADHESION-002`, template `documents/adhesion-002`, variable `profession` (libellé résolu via `ProfessionService`), code profession ajouté à `computeHash`.
- `DocumentController` : les droits « adhésion » (TRESORIER, ADMIN) s'appliquent à `ADHESION-001` **et** `ADHESION-002`. Sinon les nouveaux PDF deviennent inaccessibles : le contrôleur refuse par défaut tout code inconnu.
- Conséquence assumée : ajouter la profession au hash change le hash de toutes les adhésions existantes. Chacune sera régénérée en 002 (et son PDF 001 archivé) à sa prochaine modification, pas avant.

### 5. Back — archivage des documents (générique, tous types)

Dans `DocumentServiceImpl` :

- **`regenerateDocument`**, avant d'écrire le nouveau PDF :
  1. **copier** le fichier existant vers `<type>/<année>/archives/<nom-sans-extension>_<yyyyMMdd-HHmmss>.pdf` (ex. `ADHESION/2026/archives/adhesion-42_20270115-103000.pdf`). On copie plutôt que de déplacer : si la transaction échoue ensuite, il ne reste qu'une copie orpheline sans conséquence, et le PDF courant est intact. En cas de collision de nom (deux régénérations dans la même seconde), suffixer.
  2. insérer une ligne `document_archive` avec le **code, le hash et le chemin de l'ancien document**, et la date ;
  3. écrire le nouveau PDF à l'emplacement habituel, puis mettre à jour la ligne `document` : hash, métadonnées et **code** (`doc.setCode(generator.getCode())` ; aujourd'hui le code n'est posé qu'à la création, si bien qu'un PDF régénéré en 002 resterait étiqueté 001).
  - Si le fichier courant est introuvable sur le disque : journaliser un avertissement, ne pas créer d'archive, régénérer normalement.
- **`deleteDocument`** supprime aussi toutes les archives du document : les lignes en base dans la transaction, puis les fichiers après le commit, sur le modèle actuel (`TransactionSynchronization.afterCommit`).
- Aucun changement du lien entité métier ↔ document : adhésions, inscriptions et bulletins pointent toujours sur la même ligne `document`, qui représente le PDF courant. Écrans, téléchargements et droits inchangés.
- Entité `DocumentArchiveEntity` + repository. Pas d'endpoint de consultation (non-objectif).

### 6. Front

- **Chargement** : hook `useProfessions()` qui appelle `/v1/professions` une seule fois par session (promesse mémorisée au niveau du module, partagée par le formulaire et le filtre admin). Il précalcule pour chaque entrée une clé de recherche normalisée (`NFD`, suppression des diacritiques, minuscules).
- **Composant** `ProfessionSelectFormItem` (dans `components/common`, à côté des autres `*FormItem`) :
  - `Select` antd `showSearch`, `allowClear`, `filterOption` sur la clé normalisée (« electr » trouve « Électricien »), liste virtualisée (par défaut dans antd) ;
  - pas d'options tant que moins de 2 caractères sont tapés ; message « Tapez au moins 2 lettres » ;
  - en lecture seule : affiche le libellé ;
  - si le chargement échoue : champ désactivé avec un message, l'adhésion reste possible (champ facultatif).
- **Formulaire d'adhésion** (`AdhesionForm.tsx`) : champ « Profession » (sans astérisque, donc visiblement facultatif) dans la carte *Identité*, sur sa propre ligne sous la date de naissance, `Col xs={24} md={12}`, avec l'aide (`extra`) décrite en §7.
- **Consentement** : `getConsentementAdhesionLibelle()` (`utils/FormUtils.ts`) mis à jour avec le texte du §7.
- **Responsive** : pleine largeur sur mobile ; liste déroulante de la largeur du champ (`popupMatchSelectWidth`) ; libellés longs qui passent à la ligne au lieu d'être tronqués (ex. « Régulateur / Régulatrice poste central transport sanitaire de personnes ») ; vérification à 360 px et 768 px.
- **Admin** (`AdminAdhesion`, `AdhesionDesktopView`, `AdhesionMobileView`) :
  - colonne « Profession » (libellé, `ellipsis` + tooltip) sur desktop ; ligne Profession dans la carte mobile si renseignée ;
  - filtre « Profession » dans le panneau de filtres, réutilisant `ProfessionSelectFormItem`, envoyé comme `profession` dans les critères ;
  - export Excel : colonnes `libelleProfession` « Profession », `mobile` « Tél. mobile », `email` « E-mail ».
- Types : `AdhesionLight` et le type d'adhésion complet mis à jour.

### 7. Textes RGPD (proposition, modifiable à la relecture)

- **Aide sous le champ** :
  > Permet à l'association de faire appel à vos compétences pour des actions bénévoles.
- **Paragraphe de consentement** (formulaire et `adhesion-002.html`, texte identique) :
  > En soumettant ce formulaire, vous consentez à ce que l'association musulmane du chablais collecte et traite vos données personnelles aux fins de votre adhésion à l'association. Si vous indiquez votre profession, elle pourra être utilisée par l'association pour faire appel à vos compétences dans le cadre d'actions bénévoles. Vos données seront conservées pendant toute la durée de votre adhésion et seront accessibles pour consultation ou modification sur demande, par e-mail à l'adresse de l'association : amcinscription@gmail.com.

### 8. Tests

- **Back** :
  - service profession : une seule requête, tri français ;
  - validation d'un code inconnu (400), profession vide acceptée ;
  - générateur : code 002, variable profession, hash ;
  - specification : filtre `profession` ;
  - `DocumentController` : droits sur `ADHESION-002` ;
  - archivage : régénération ⇒ fichier archivé + ligne `document_archive` avec l'ancien code/hash, et code du document mis à jour ; hash inchangé ⇒ pas d'archive ; fichier courant absent ⇒ pas d'archive, pas d'erreur ;
  - suppression : document + archives supprimés (base et fichiers).
- **Front** : normalisation/filtrage (accents, casse, seuil 2 caractères), composant en lecture seule, colonnes d'export.
- **E2E** (`mosquee-thonon-e2e`) : adapter le scénario d'adhésion s'il casse ; ajouter un cas « adhésion avec profession ».

## Décisions prises par le concepteur (à vérifier à la relecture)

- Emplacement du champ (carte *Identité*, sous la date de naissance) et seuil de 2 caractères.
- Arborescence et nommage des archives (`…/archives/<nom>_<horodatage>.pdf`).
- Copie (et non déplacement) du fichier avant régénération.
- Formulation exacte des textes RGPD du §7.

## Laissé au builder

- Nom exact des changesets et découpage en fichiers.
- Rendu précis du filtre Profession dans `AdminSearchFilter` (nouvel `inputType` ou composant dédié).
- Tri en base ou en Java, tant que l'ordre est alphabétique français.
- Transactionnalité exacte autour de la génération, dans le respect de « copie avant écriture, fichiers supprimés après commit ».
