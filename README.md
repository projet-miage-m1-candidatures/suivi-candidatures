<div align="center">

# Suivi de candidatures

**Trouver des offres, préparer ses candidatures avec l'IA et les suivre au même endroit.**

[![Version](https://img.shields.io/github/v/release/projet-miage-m1-candidatures/suivi-candidatures?label=version)](https://github.com/projet-miage-m1-candidatures/suivi-candidatures/releases)
[![Licence](https://img.shields.io/github/license/projet-miage-m1-candidatures/suivi-candidatures?label=licence)](LICENSE)
[![CI](https://github.com/projet-miage-m1-candidatures/suivi-candidatures/actions/workflows/ci.yml/badge.svg)](https://github.com/projet-miage-m1-candidatures/suivi-candidatures/actions/workflows/ci.yml)
[![Couverture](https://sonarcloud.io/api/project_badges/measure?project=projet-miage-m1-candidatures_suivi-candidatures&metric=coverage)](https://sonarcloud.io/summary/new_code?id=projet-miage-m1-candidatures_suivi-candidatures)
[![Qualité](https://sonarcloud.io/api/project_badges/measure?project=projet-miage-m1-candidatures_suivi-candidatures&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=projet-miage-m1-candidatures_suivi-candidatures)

Projet S7 · M1 MIAGE · Université Paris Nanterre

</div>

---

## Sommaire

- [Présentation](#présentation)
- [Aperçu](#aperçu)
- [Fonctionnalités](#fonctionnalités)
- [Architecture](#architecture)
- [Technologies](#technologies)
- [Démarrage rapide](#démarrage-rapide)
- [Configuration](#configuration)
- [Structure du projet](#structure-du-projet)
- [Tests et qualité](#tests-et-qualité)
- [Documentation](#documentation)
- [Équipe](#équipe)
- [Licence](#licence)

## Présentation

Chercher un emploi, un stage ou une alternance, c'est jongler entre les sites d'offres, plusieurs versions
de son CV, des lettres de motivation et un tableur pour s'y retrouver. **Suivi de candidatures** réunit
tout le parcours dans une seule application web :

1. **Trouver** des offres qui correspondent à son profil.
2. **Préparer** chaque candidature avec l'IA : un CV adapté à l'offre et une lettre de motivation.
3. **Suivre** chaque candidature, de l'envoi à la réponse, depuis un tableau de bord.

## Aperçu

![Tableau de bord](doc/images/tableau-de-bord.png)
<p align="center"><em>Le tableau de bord : où en sont mes candidatures, le prochain entretien, les dernières candidatures.</em></p>

| | |
|:---:|:---:|
| ![Mes offres gardées](doc/images/mes-offres.png) | ![Mes candidatures](doc/images/mes-candidatures.png) |
| *Les offres gardées, prêtes à analyser* | *Toutes les candidatures et leur statut* |
| ![Mes CV](doc/images/mes-cv.png) | ![Atelier CV](doc/images/atelier-cv.png) |
| *Plusieurs versions du CV, en français ou en anglais* | *L'IA relit le CV section par section* |
| ![Rapport d'analyse](doc/images/rapport-analyse.png) | ![Adapter mon CV](doc/images/adapter-cv.png) |
| *Le score du CV face à l'offre et ce qui manque* | *Le CV adapté à l'offre, avant / après* |
| ![Lettre de motivation](doc/images/lettre.png) | ![Dossier de candidature](doc/images/candidature.png) |
| *La lettre rédigée et réécrite avec l'IA* | *Le dossier : offre, CV, lettre et envoi* |

## Fonctionnalités

### 🔎 Trouver des offres
- Recherche d'offres d'emploi, de stage et d'alternance via l'API **La bonne alternance**.
- Import d'une offre depuis son lien, enregistrement dans « Mes offres ».

### 📄 Créer et améliorer son CV
- Formulaire guidé, **6 modèles**, choix de la police, de la taille, de l'interligne et des couleurs.
- Aperçu en direct et **téléchargement en PDF**.
- Import d'un CV existant (PDF), lu par l'IA.
- Atelier d'amélioration : l'IA relit le CV **section par section** et les changements sont surlignés.

### 🎯 Analyser un CV face à une offre
- **Score de correspondance** entre le CV et l'offre.
- Rapport détaillé : points forts, compétences manquantes, pistes d'amélioration.

### ✉️ Rédiger une lettre de motivation
- Lettre générée à partir de l'offre et du CV, puis réécrite avec l'IA selon ses consignes.

### 📊 Suivre ses candidatures
- Statuts (à préparer, en attente, entretien, refusée) et historique de chaque candidature.
- **Dossier de candidature** : offre, CV, analyse, lettre et entretien au même endroit.
- Fiche de préparation à l'entretien et **tableau de bord** de synthèse.

## Architecture

```mermaid
flowchart LR
    U([Candidat]) --> N[Navigateur<br/>HTML, CSS, JavaScript]
    N -- "API REST (JSON)" --> S[Application Spring Boot]
    S -- "JPA + Flyway" --> DB[(PostgreSQL 17)]
    S -- "HTTP" --> IA[Fournisseur d'IA<br/>OpenAI ou Ollama]
    S -- "HTTP" --> LBA[API La bonne alternance]
    S -- "Thymeleaf + openhtmltopdf" --> PDF[CV et lettres en PDF]
```

- **Front** : pages HTML statiques et JavaScript sans framework, qui appellent l'API REST.
- **Back** : Spring Boot organisé **par fonctionnalité** ; chaque package regroupe son `Controller`, son
  `Service`, son `Repository` et ses entités.
- **Base** : PostgreSQL, dont la structure est créée uniquement par les migrations **Flyway** ;
  Hibernate vérifie seulement que les entités y correspondent.
- **IA** : un assistant partagé, interchangeable (OpenAI, Ollama en local, ou mode `faux` pour développer
  et tester sans clé).

## Technologies

| Domaine | Outils |
|---|---|
| Langage | Java 21 |
| Back | Spring Boot 4 : Web MVC, Security, Data JPA, Validation, Actuator |
| Base de données | PostgreSQL 17, Flyway |
| Front | HTML, CSS, JavaScript (modules ES), sans framework |
| PDF | Thymeleaf (gabarits) et openhtmltopdf |
| Tests | JUnit 5, Spring Boot Test |
| Qualité | JaCoCo, SonarCloud |
| Outillage | Gradle, Docker (Dockerfile + Compose), GitHub Actions |

## Démarrage rapide

**Prérequis** : Java 21, Git et Docker (avec Docker Compose). Gradle et PostgreSQL ne sont pas à installer.

```bash
git clone https://github.com/projet-miage-m1-candidatures/suivi-candidatures.git
cd suivi-candidatures
cp .env.example .env      # puis remplacer « change-moi » par un mot de passe
docker compose up -d      # démarre PostgreSQL
./gradlew bootRun         # démarre l'application
```

L'application est disponible sur <http://localhost:8080>, et son état sur
<http://localhost:8080/actuator/health>.

Sous Windows, remplacer `cp` par `copy` et `./gradlew` par `gradlew.bat`.

### Tout lancer avec Docker

Sans installer Java : la base **et** l'application tournent dans des conteneurs (après avoir créé `.env`).

```bash
docker compose --profile app up -d --build
```

L'image est construite par le [Dockerfile](Dockerfile) en deux étapes (compilation avec le JDK 21,
exécution avec le JRE seul). `docker compose --profile app down` arrête tout ; les données restent dans le volume.

## Configuration

Toute la configuration passe par le fichier `.env`, qui n'est **jamais commité**.

| Variable | Rôle | Par défaut |
|---|---|---|
| `DB_NAME`, `DB_USER`, `DB_PASSWORD` | Base PostgreSQL | à définir |
| `DB_PORT` | Port de la base | `5432` |
| `IA_FOURNISSEUR` | `faux` (sans clé) ou `openai` | `faux` |
| `IA_MODELE`, `IA_CLE`, `IA_URL` | Modèle, clé et adresse de l'API d'IA | API OpenAI |
| `LBA_API_KEY` | Clé gratuite de l'API La bonne alternance | vide : la recherche d'offres répond 503 |

Pour utiliser l'IA gratuitement en local avec [Ollama](https://ollama.com) :

```properties
IA_FOURNISSEUR=openai
IA_URL=http://localhost:11434
IA_MODELE=mistral
IA_CLE=ollama
```

## Structure du projet

```text
src/main/java/fr/miage/suivicandidatures
├── authentification   inscription, connexion
├── offres             recherche, import et enregistrement des offres
├── cv                 création, import, modèles et PDF des CV
├── analyses           analyse d'un CV face à une offre
├── lettres            lettres de motivation
├── candidatures       suivi, statuts, dossier et entretien
└── commun             configuration, erreurs, assistant IA partagé
src/main/resources
├── static             pages HTML, CSS et JavaScript
└── db/migration       migrations Flyway
doc                    dossier du projet, fiches des fonctionnalités, diagrammes
```

## Tests et qualité

```bash
./gradlew test            # la base PostgreSQL doit être démarrée
```

- Plus de **430 tests** (unitaires et d'intégration), lancés avec l'IA en mode `faux`.
- La **CI GitHub Actions** compile le projet et lance les tests sur chaque pull request et sur `main`,
  avec une base PostgreSQL temporaire.
- **JaCoCo** mesure la couverture des tests et **SonarCloud** analyse la qualité du code
  (voir les badges en haut de la page).

## Documentation

| Document | Contenu |
|---|---|
| [Dossier du projet](doc/dossier.md) | Vision, fonctionnalités, architecture, organisation (compilé en PDF par la CI) |
| [Fiches des fonctionnalités](doc/features) | Description détaillée de chaque fonctionnalité |
| [DEVELOPPEMENT.md](DEVELOPPEMENT.md) | Installation, base de données, migrations, tests |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Branches, commits, pull requests et usage de l'IA |

## Équipe

| Membre | GitHub |
|---|---|
| Kyrylo NEBYLYTSIA | [@NebylytsiaKyrylo](https://github.com/NebylytsiaKyrylo) |
| Fatou SARR | [@SARR-Fatou](https://github.com/SARR-Fatou) |
| Laura MRIDHA | [@sharikamrdh](https://github.com/sharikamrdh) |

## Licence

Distribué sous licence [MIT](LICENSE).
