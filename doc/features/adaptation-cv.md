# Analyser un CV face à une offre

| | |
|---|---|
| Issue | #22 |
| Responsable | Kyrylo NEBYLYTSIA (`@NebylytsiaKyrylo`) |
| Version visée | v1.0.0 |
| Statut | Conception |

## 1. Idéation

### Besoin

Avant de postuler, un candidat veut savoir si son CV correspond à l’offre et quoi corriger en priorité. Les logiciels de recrutement (ATS) trient souvent les candidatures avant qu’un recruteur les lise : un CV qui ne reprend pas les termes de l’offre ou qui est mal lu peut être écarté. Le candidat a besoin d’un score clair, de preuves tirées de son propre CV et d’une liste courte d’actions concrètes.

### Scénarios d’usage

- *En tant que* candidat, je choisis un de mes CV et je décris une offre trouvée sur Internet (en collant son lien ou à la main) **afin de** savoir s’il correspond au poste.
- *En tant que* candidat, je consulte les exigences prouvées, partielles et manquantes **afin de** savoir ce que mon CV montre vraiment.
- *En tant que* candidat, je suis le plan d’action, puis je relance l’analyse **afin de** mesurer ce que j’ai gagné.
- *En tant que* candidat, je rouvre une analyse passée depuis « Mes analyses » **afin de** retrouver le rapport sans relancer l’IA.

### Fonctionnement

**Menu.** « Analyser une offre » devient « Analyser un CV » sur toutes les pages et mène à `analyser-cv.html`. Les maquettes `analyser-offre.html` et `analyse-offre.html` sont supprimées.

**Page « Analyser un CV »** (`analyser-cv.html`). Trois étapes.

1. **Choisir le CV.** Les deux CV modifiés le plus récemment s’affichent en miniatures (même rendu que « Mes CV »). Les autres sont dans un menu. Un lien mène à l’import d’un CV.
2. **Décrire l’offre.** Un seul formulaire, avec les champs et les limites de la création d’une candidature (`CreerCandidatureRequest`) : intitulé du poste (obligatoire, 200 caractères), entreprise (obligatoire, 200), lieu (facultatif, 200), lien de l’annonce (facultatif, 1 000) et description (obligatoire ici, 10 000). Sans description, l’analyse ne vaudrait pas mieux qu’une comparaison avec un intitulé : elle est donc exigée.
   - « Remplir avec le lien » appelle l’import par lien de la recherche d’offres (`POST /api/v1/offres/import`, protégé contre les adresses internes) et pré-remplit le formulaire. L’import ne trouve pas toujours tout (page sans fiche « JobPosting », site protégé) : le candidat complète ou corrige les champs.
   - `?offre={id}` (lien « Analyser avec mon CV » d’une offre) pré-remplit le formulaire de la même façon.
   Les champs envoyés font foi : ce sont eux qui sont analysés et copiés dans le rapport.
3. **Lancer l’analyse.** Une fenêtre de progression affiche des étapes indicatives pendant l’appel (environ 20 secondes), puis le rapport s’ouvre.

« Mes analyses », en bas de la page, liste les rapports du candidat, du plus récent au plus ancien : date, CV, offre et score. Chaque ligne rouvre le rapport.

**Page « Rapport »** (`rapport-analyse.html?id={id}`). L’en-tête présente le poste, le score sur 100 et son niveau, un résumé de deux phrases, les points forts et les manques, ainsi que « Modifier mon CV », « Relancer l’analyse » et « Supprimer le rapport ». Cinq onglets détaillent le rapport.

| Onglet | Contenu |
|---|---|
| Plan d’action | Six actions au plus, triées par gain de points. Chaque action indique l’exigence visée, sa priorité, le gain estimé et un lien vers l’étape du formulaire concernée. Le candidat coche les actions faites (mémorisé dans son navigateur). |
| Face à l’offre | Les exigences de l’offre, prouvées, partielles ou manquantes, avec la citation du CV qui sert de preuve et la partie du CV d’où elle vient. Un filtre affiche chaque statut. |
| Lecture ATS | Ce qu’un logiciel de recrutement lit : format, nombre de pages et de mots, problèmes à corriger, six règles de lisibilité et fiche candidat (identité, expériences, formation, langues, compétences reconnues). |
| Réécritures | Des phrases du CV reformulées avec les termes de l’offre (avant, après, raison), avec « Copier ». Quand une exigence n’a aucune matière dans le CV, l’onglet propose des questions plutôt qu’une phrase inventée. |
| Détail du score | Les six critères, leur note sur 100, leur poids, les points obtenus et le calcul détaillé. |

Plus tard, le rapport pourra aussi s’ouvrir depuis le dossier « Préparer ma candidature » (#23) : `rapport-analyse.html?id={id}&candidature={id}`, avec le fil d’Ariane de la candidature et « Revenir à ma candidature ». Le CV adapté à l’offre et la lettre de motivation viendront dans d’autres issues.

**Analyse.** Le serveur fait un seul appel à l’assistant IA, avec le contenu du CV, l’offre et la langue du CV. L’IA renvoie un JSON : les exigences de l’offre (libellé, catégorie, importance, mots-clés, statut, citation), le résumé, les points forts et les manques, les actions, les réécritures et les questions. Le code vérifie ensuite tout ce qui peut l’être.

- **Citations.** Une citation doit figurer mot pour mot dans le CV (comparaison qui ignore la casse, les espaces multiples et la forme des apostrophes et des guillemets). Une citation introuvable est retirée et l’exigence passe de « prouvée » à « partielle ». Le code retrouve lui-même la partie du CV d’où vient chaque citation.
- **Mots-clés.** La présence de chaque mot-clé dans le CV est vérifiée par le code, jamais déclarée par l’IA.
- **Réécritures.** Mêmes règles que « Améliorer avec l’IA » : champ autorisé, texte « avant » identique au CV, nombre absent du CV remplacé par `[nombre]`, unité après chaque `[nombre]`.
- **Limites.** 20 exigences, 6 actions, 6 réécritures et 3 questions par exigence au plus. Une réponse illisible renvoie une erreur `502`.

**Lecture ATS.** Elle est calculée par le code, sans IA : nombre de pages du PDF généré, nombre de mots, fiche candidat tirée du contenu, compétences reconnues et six règles.

| Règle | Vérification |
|---|---|
| Une seule colonne, sans tableau | Le modèle du CV n’a pas deux colonnes. |
| Titres de sections standard | Toujours vrai pour un CV de l’application. |
| Du vrai texte, pas une image | Toujours vrai pour un CV de l’application. |
| Ni icônes ni photo à la place du texte | Toujours vrai pour un CV de l’application. |
| Dates au même format | Les dates des expériences, formations et certifications sont au format `AAAA` ou `AAAA-MM`. La date de disponibilité est une date complète et n’est pas contrôlée. |
| Coordonnées complètes | L’e-mail et le téléphone sont renseignés. |

**Score.** Le score est calculé par le code, jamais par l’IA : les mêmes réponses de l’IA donnent toujours le même score. Chaque critère est noté sur 100, puis pondéré. Un critère sans élément à évaluer (par exemple aucune exigence souhaitée) obtient 100, sauf « Résultats mesurables » : un CV sans réalisation obtient 0. La note de chaque critère est arrondie à l’entier, les points valent note × poids / 100 arrondis, et le score est la somme des points.

| Critère | Poids | Calcul |
|---|---|---|
| Exigences clés | 35 % | Exigences obligatoires : prouvée = 1, partielle = 0,5, manquante = 0, rapporté à leur nombre. |
| Mots-clés exacts | 20 % | Part des mots-clés de l’offre présents mot pour mot dans le CV. |
| Lisibilité ATS | 15 % | Part des six règles respectées. |
| Intitulé du poste | 10 % | 100 si le poste visé du CV contient l’intitulé de l’offre, 50 s’il en reprend au moins la moitié des mots, 0 sinon. |
| Résultats mesurables | 10 % | Part des réalisations qui contiennent un nombre, rapportée à un objectif de 50 % (100 au-delà). |
| Atouts | 10 % | Exigences souhaitées, avec le même barème que les exigences clés. |

Le gain affiché pour une action est la différence de score si l’exigence visée devenait prouvée. Niveaux : 75 et plus, « Prêt à envoyer » (`PRET`) ; de 50 à 74, « À renforcer » (`A_RENFORCER`) ; moins de 50, « À retravailler » (`A_RETRAVAILLER`).

**Enregistrement.** Un rapport garde une copie du CV analysé (titre, langue, contenu) et de l’offre (intitulé, entreprise, lieu, lien, texte) : il reste lisible, et ses citations restent vérifiables, même si le CV ou l’offre change ou disparaît. Relancer l’analyse crée un nouveau rapport avec le même CV (dans sa version actuelle) et la même copie de l’offre. L’IA peut alors répondre autrement, et le score peut changer.

### Contrat de l’API

`POST /api/v1/analyses` (session et jeton CSRF) crée l’analyse et renvoie le rapport complet (`201`).

```json
{ "cvId": 3, "offre": { "offreId": 12, "intitule": "Data engineer junior", "entreprise": "Nova Logistique",
                        "lieu": "Lyon", "url": "https://…", "texte": "…" } }
```

`intitule` (200), `entreprise` (200) et `texte` (10 000) sont obligatoires ; `lieu` (200), `url` (1 000) et `offreId` sont facultatifs. Ce sont les limites de `CreerCandidatureRequest`, pour pouvoir créer ensuite une candidature sans rien ressaisir. `offreId` relie seulement le rapport à l’offre de l’application d’où viennent les champs : l’offre n’est pas relue. Un champ manquant ou trop long renvoie `400`. Un CV ou une offre introuvable, ou le CV d’un autre candidat, renvoie `404`. L’IA indisponible renvoie `503`, une réponse illisible `502`.

`GET /api/v1/analyses/{id}` renvoie le rapport complet :

```json
{
  "id": 7,
  "dateCreation": "2026-11-29T10:32:00Z",
  "cv": { "id": 3, "titre": "Data engineer", "langue": "FR" },
  "offre": { "offreId": 12, "intitule": "Data engineer junior", "entreprise": "Nova Logistique",
             "lieu": "Lyon", "url": "https://…", "texte": "…" },
  "score": 64,
  "niveau": "A_RENFORCER",
  "resume": "Votre CV prouve déjà l’essentiel du poste…",
  "pointsForts": ["SQL avancé prouvé par un résultat chiffré (−40 % de temps de chargement)."],
  "manques": ["Spark ou PySpark n’apparaît nulle part, alors que c’est obligatoire."],
  "exigences": [
    { "id": "e1", "libelle": "Traitement de données avec Spark ou PySpark", "categorie": "OUTIL", "importance": "OBLIGATOIRE",
      "statut": "MANQUANTE", "citation": null, "source": null, "motsClesAbsents": ["Spark"],
      "commentaire": "Aucune phrase de votre CV ne parle de Spark ou de PySpark." }
  ],
  "motsCles": [ { "terme": "Spark", "present": false } ],
  "actions": [
    { "id": "a1", "titre": "Montrez votre expérience de Spark, même en projet d’études", "detail": "…", "exigenceId": "e1",
      "priorite": "HAUTE", "gain": 8, "etape": 3, "lien": "AJOUTER_PROJET" }
  ],
  "reecritures": [
    { "chemin": "experiences.0.realisations.0", "section": "Stagiaire data · Nordlys", "exigences": ["Airflow"],
      "avant": "…", "apres": "…", "raison": "…" }
  ],
  "questions": [ { "exigenceId": "e1", "exigence": "Spark ou PySpark", "questions": ["…", "…"] } ],
  "ats": {
    "format": "PDF texte", "pages": 1, "mots": 412,
    "problemes": [ { "titre": "Numéro de téléphone introuvable", "detail": "…", "gravite": "GENANT", "etape": 0 } ],
    "regles": [ { "libelle": "Coordonnées complètes", "respectee": false, "detail": "Le téléphone manque." } ],
    "fiche": { "nom": "…", "titre": "…", "ville": "…", "email": "…", "telephone": null, "liens": ["…"] },
    "experiences": [ { "poste": "…", "entreprise": "…", "lieu": "…", "periode": "2024 – 2026", "realisations": ["…"] } ],
    "formations": [ { "diplome": "…", "etablissement": "…", "periode": "…" } ],
    "langues": ["Anglais · B2"],
    "competences": ["SQL", "Python"]
  },
  "detailScore": [
    { "code": "EXIGENCES", "libelle": "Exigences clés", "poids": 35, "note": 77, "points": 27,
      "calcul": ["7 prouvées × 1 = 7", "3 partielles × 0,5 = 1,5", "1 manquante × 0 = 0", "8,5 sur 11 → 77 / 100 → 27 points"] }
  ]
}
```

Valeurs : `categorie` `COMPETENCE`, `OUTIL`, `EXPERIENCE`, `FORMATION`, `LANGUE`, `METHODE`, `AUTRE` ; `importance` `OBLIGATOIRE` ou `SOUHAITEE` ; `statut` `PROUVEE`, `PARTIELLE`, `MANQUANTE` ; `priorite` `HAUTE`, `MOYENNE`, `BASSE` ; `lien` `MODIFIER_CV`, `AJOUTER_PROJET`, `REECRITURE` ; `gravite` `BLOQUANT`, `GENANT`. `etape` est le numéro d’étape du formulaire « Mon CV » (0 Profil … 6 Langues). `source` (exigence) et `section` (réécriture) nomment la partie du CV concernée (« Compétences », « Stagiaire data · Nordlys »). `regles[].detail` explique une règle non respectée (`null` sinon). `commentaire` est rédigé par l’IA : une phrase concrète sur la preuve trouvée ou ce qui manque. `cv.id` et `offre.offreId` deviennent `null` si le CV ou l’offre est supprimé.

`GET /api/v1/analyses` renvoie les résumés, du plus récent au plus ancien : `id`, `dateCreation`, `score`, `niveau`, `cvTitre`, `intitule`, `entreprise`. `DELETE /api/v1/analyses/{id}` supprime le rapport (`204`). Le rapport d’un autre candidat renvoie `404`.

### Impact sur les couches

- **Base de données** : table `analyse_cv` (candidat, CV d’origine et offre d’origine avec `ON DELETE SET NULL`, copie du CV en JSONB, copie de l’offre, rapport vérifié en JSONB, score, date de création).
- **Back-end** : package `analyses` : appel à `AssistantIa`, vérification des citations et des mots-clés, lecture ATS, calcul du score. Les contrôles des réécritures et le PDF du CV sont réutilisés depuis le package `cv`.
- **API REST** : `POST`, `GET`, `GET /{id}` et `DELETE /{id}` sur `/api/v1/analyses`.
- **Interface** : `analyser-cv.html`, `rapport-analyse.html` et `analyse-api.js`. Le lien du menu change sur toutes les pages ; le lien « Analyser avec mon CV » de `offre.html` mène à `analyser-cv.html?offre={id}`.

### Critères d’acceptation

- [ ] Le candidat n’analyse que ses propres CV, et ne voit et ne supprime que ses propres rapports.
- [ ] Une offre sans intitulé, sans entreprise ou sans description, ou un champ plus long que sa limite, renvoie `400`.
- [ ] Le CV ou le rapport d’un autre candidat renvoie `404`.
- [ ] Le rapport affiche le score, les exigences (prouvées, partielles, manquantes), le plan d’action, la lecture ATS, les réécritures et le détail du score.
- [ ] Les mêmes réponses de l’IA donnent toujours le même score (test avec le faux fournisseur).
- [ ] Une citation absente du CV n’est jamais affichée comme preuve : l’exigence devient partielle.
- [ ] Un mot-clé déclaré présent par l’IA mais absent du CV est compté comme absent.
- [ ] Une réécriture ne contient aucun nombre absent du CV : il est remplacé par `[nombre]`.
- [ ] Une réponse illisible de l’IA renvoie `502` avec un message clair.
- [ ] Un rapport reste lisible après la modification ou la suppression du CV analysé.

### Limites

- « Créer ma candidature » depuis le rapport attend le statut « À préparer » des candidatures. Le dossier « Préparer ma candidature » (#23) et la lettre de motivation sont traités dans d’autres issues.
- Le CV adapté à l’offre (appliquer les réécritures dans une copie) viendra plus tard.
- Seuls les CV de l’application peuvent être analysés. Un CV externe doit d’abord être importé.
- Le contenu du CV et l’offre sont envoyés à l’IA d’OpenAI. Les tests n’appellent jamais OpenAI.
- L’analyse est synchrone et dure environ 20 secondes.

## 2. Bilan (à compléter en fin de feature)

### Tests

### Usage de l’IA
