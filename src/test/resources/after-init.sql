drop table if exists moth.v_adhesion_light;
drop table if exists moth.v_inscription_light;

CREATE VIEW moth.v_adhesion_light AS
SELECT
    a.idadhe AS id,
    a.txadhenom AS nom,
    a.txadheprenom AS prenom,
    a.txadheville AS ville,
    a.cdadhestatut AS statut,
    COALESCE(a.mtadheautre, t.mttari) AS montant,
    a.dtadheinscription AS dateinscription,
    d.iddocu AS iddocument,
    EXISTS (
        SELECT 1 FROM moth.document_request dr
        WHERE dr.cddoretype = 'ADHESION'
          AND dr.iddorebusi = a.idadhe
          AND dr.cddorestatut = 'PENDING'
    ) AS documentpending,
    a.txadhemobile AS mobile,
    a.txadheemail AS email,
    a.cdadheprofession AS profession,
    tr.txtradfr AS libelleprofession
FROM moth.adhesion a
         INNER JOIN moth.tarif t ON t.idtari = a.idtari
         LEFT JOIN (moth.document_metadata dm
    JOIN moth.document d ON d.iddocu = dm.iddocu)
                   ON (dm.cddomecle = 'ID_ADHESION' AND dm.txdomevaleur = CAST(a.idadhe AS VARCHAR))
         LEFT JOIN moth.ref_traduction tr
                   ON (tr.cdtradcle = 'cdprofcode' AND tr.cdtradvaleur = a.cdadheprofession)
;

CREATE VIEW moth.v_inscription_light AS
SELECT
    e.idelev AS id,
    i.idinsc AS idinscription,
    i.dtinscinscription AS dateinscription,
    i.cdinscstatut AS statut,
    e.txelevnom AS nom,
    e.txelevprenom AS prenom,
    e.dtelevnaissance AS datenaissance,
    e.cdelevniveau AS niveau,
    e.cdelevniveauinterne AS niveauinterne,
    r.txrespnom AS nomresponsablelegal,
    r.txrespprenom AS prenomresponsablelegal,
    r.txrespmobile AS mobile,
    r.txrespnomautre AS nomcontacturgence,
    r.txrespprenomautre AS prenomcontacturgence,
    r.txrespphoneautre AS mobilecontacturgence,
    r.txrespville AS ville,
    r.txrespphoneautre AS mobileautre,
    r.lorespautonomie AS autorisationautonomie,
    r.lorespmedia AS autorisationmedia,
    i.noinscinscription AS noinscription,
    i.loinscreinscription AS reinscription,
    p.idperi AS idperiode,
    r.txrespemail AS email,
    i.cdinsctype AS type,
    d.iddocu AS iddocument,
    i.mtinsctotal AS montanttotal,
    COALESCE((SELECT SUM(pa.mtpaie) FROM moth.paiement pa
              WHERE pa.cdpaietypecible = 'INSCRIPTION'
                AND pa.idpaiecible = i.idinsc
                AND pa.cdpaiestatut = 'VALIDE'), 0) AS montantregle,
    EXISTS (
        SELECT 1 FROM moth.document_request dr
        WHERE dr.cddoretype = 'INSCRIPTION_' || i.cdinsctype
          AND dr.iddorebusi = i.idinsc
          AND dr.cddorestatut = 'PENDING'
    ) AS documentpending
FROM ((((moth.inscription i
    JOIN moth.eleve e ON (e.idinsc = i.idinsc))
    JOIN moth.resplegal r ON (i.idresp = r.idresp))
    JOIN moth.tarif t ON (t.idtari = i.idtari))
    JOIN moth.periode p ON (p.idperi = t.idperi))
         LEFT JOIN (moth.document_metadata dm
    JOIN moth.document d ON d.iddocu = dm.iddocu)
                   ON (dm.cddomecle = 'ID_INSCRIPTION' AND dm.txdomevaleur = CAST(i.idinsc AS VARCHAR))
;
-- Hibernate génère le schéma H2 depuis les entités, sans les contraintes NOT NULL portées par
-- Liquibase (cf. db.sql). On rétablit celle de eleve.idtari pour que les tests échouent au
-- même endroit que la base réelle. Devient inutile avec Testcontainers + Liquibase.
ALTER TABLE moth.eleve ALTER COLUMN idtari SET NOT NULL;
