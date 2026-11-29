# F4 : Recherche d'offres

| | |
|---|---|
| Responsable | Fatou SARR (`@SARR-Fatou`) |
| Version visée | v0.1.0 |
| Statut | En cours |

## 1. Idéation

### Besoin

Un candidat perd du temps à chercher des offres sur plusieurs sites, puis à recopier à la main celles qui
l'intéressent pour les suivre. Il veut trouver des offres d'emploi, de stage et d'alternance depuis l'application,
et y enregistrer en un clic une offre vue ailleurs, à partir de son lien. Les offres enregistrées servent ensuite
aux autres features : adaptation du CV, lettre de motivation et suivi des candidatures.

### Scénarios d'usage

- *En tant que* candidat, je recherche des offres d'alternance par mots-clés, métier et département **afin de**
  trouver celles qui correspondent à mon profil sans quitter l'application.
- *En tant que* candidat, j'enregistre une offre trouvée dans les résultats **afin de** la retrouver et de préparer
  ma candidature.
- *En tant que* candidat, je colle le lien d'une offre vue sur un autre site **afin que** l'application en remplisse
  les informations (titre, entreprise, lieu, description) à ma place.
- *En tant que* candidat, je garde ou je passe une offre **afin de** ne plus revoir celles qui ne m'intéressent pas.
- *En tant que* candidat, je retrouve mes derniers filtres de recherche **afin de** ne pas les ressaisir à chaque
  visite.
- *En tant que* candidat, je consulte mes offres gardées et je peux en retirer.

### Fonctionnement

**Source d'offres : API La bonne alternance** (gratuite pour un usage non commercial, clé sur
api.apprentissage.beta.gouv.fr). Elle regroupe les offres d'alternance de La bonne alternance et de France Travail.

> **Changement du 2026-11-26.** L'API générale « Offres d'emploi v2 » de France Travail n'est plus proposée dans leur
> catalogue (seule l'alternance reste), et Adzuna demande désormais une carte bancaire. Les stages et les offres
> vues ailleurs passent par l'import depuis un lien.

1. **Authentification** : chaque appel envoie la clé d'API dans l'en-tête `Authorization: Bearer <clé>`. La clé est
   lue dans la variable d'environnement `LBA_API_KEY` (fichier `.env`), jamais commitée. Sans clé, l'application
   démarre, mais la recherche répond HTTP 503.
2. **Recherche** : l'API ne cherche pas par mots-clés libres, mais par **codes ROME** (référentiel des métiers de
   France Travail). Le candidat tape des **mots-clés** (filtrés par notre serveur dans le titre, l'entreprise et la
   description, sans tenir compte des majuscules ni des accents) et peut choisir un **métier** dans une liste
   (`MetierRecherche` : développement, data, systèmes et réseaux, gestion de projet SI), qui correspond à plusieurs
   codes ROME, ainsi qu'un **département**. Tous les critères sont facultatifs. Le client `LaBonneAlternanceClient` appelle `GET /job/v1/search` et convertit la
   réponse en objets `Offre` de notre application : le reste du code ne dépend pas du format de La bonne alternance.
   Les offres que le candidat a **déjà gardées ou passées ne lui sont plus proposées**.
   Les offres trouvées **sont enregistrées** dans la table `offre` (sans doublon, 100 au maximum par recherche) :
   elles ont ainsi un identifiant que la page de détail, le tri et l'analyse du CV peuvent utiliser.
3. **Enregistrement et tri** : une offre vient d'une source externe, elle est donc **la même pour tous les
   candidats** et n'est enregistrée qu'une fois dans la table `offre`. Ce qui est propre à chaque candidat, c'est son
   **tri** : il garde l'offre ou la passe (table `tri_offre`). Les offres des résultats étant déjà enregistrées, garder
   une offre consiste seulement à enregistrer le tri du candidat sur son identifiant.
4. **Import depuis un lien** :
   - lien d'un site → on télécharge la page et on cherche les données structurées `JobPosting` (format schema.org,
     présent dans le code de nombreux sites d'offres) ; on en tire titre, entreprise, lieu, type de contrat,
     description et date ;
   - si rien n'est trouvé → l'offre est créée avec le lien seul (titre par défaut : le nom du site).
5. **Doublons** : chaque offre a un identifiant dans sa source (`id_externe` : l'identifiant La bonne alternance, ou
   l'URL pour un import par lien). Le couple (`source`, `id_externe`) est unique : une offre déjà connue n'est pas
   créée deux fois, on réutilise l'existante.
6. **Préférences de recherche** : la dernière recherche du candidat est enregistrée et sert de filtres par défaut à
   sa prochaine visite. Plus tard, le parcours d'accueil (onboarding) pourra remplir ces préférences en appelant
   la même API.

Pour pouvoir ajouter d'autres sites plus tard, chaque source implémente une même interface
`SourceOffres` (pattern **Strategy**), et le téléchargement d'une page passe par l'interface `TelechargeurPage` (remplacée par un faux dans les tests).

**Exemple** : recherche `motsCles=java`, `metier=DEVELOPPEMENT`, `departement=75`
→ les offres d'alternance correspondantes (titre, entreprise, adresse, contrat, date, description, lien pour postuler).

### Impact sur les couches

- **Base de données** :
  - `offre` (`id`, `source` [LA_BONNE_ALTERNANCE, LIEN, et FRANCE_TRAVAIL gardé pour l'historique], `id_externe`, `url`, `titre`, `entreprise`, `lieu`,
    `type_contrat`, `description`, `date_publication`, `date_import`), partagée par tous les candidats,
    unicité sur (`source`, `id_externe`) ;
  - `tri_offre` (`id`, `utilisateur_id`, `offre_id`, `choix` [GARDEE, PASSEE], `date_choix`),
    unicité sur (`utilisateur_id`, `offre_id`). `utilisateur_id` n'a pas encore de clé étrangère : elle sera ajoutée
    par une migration quand la table `utilisateur` existera (socle, Kyrylo) ;
  - `preferences_recherche` (`utilisateur_id`, `mots_cles`, `lieu`, `type_contrat`, `date_modification`).
- **Back-end** :
  - `SourceOffres` (interface), `LaBonneAlternanceClient` (client de l'API), `MetierRecherche` (métiers et codes ROME) ;
  - `VerificateurLien` (protection SSRF), `TelechargeurPage` (interface) et `TelechargeurPageHttp`,
    `ExtracteurOffre` (lecture du `JobPosting` JSON-LD), `ImportOffreService` ;
  - `RechercheOffresService`, `OffreService` (enregistrement, doublons), `TriOffreService`,
    `PreferencesRechercheService` ;
  - validation des liens importés (voir Limites et sécurité).
- **API REST** :
  - `GET /api/v1/offres/{id}` : détail d'une offre (utilisé aussi par l'analyse de Kyrylo et le suivi de Laura) ;
  - `GET /api/v1/offres/recherche?motsCles=java&metier=DEVELOPPEMENT&departement=92` : rechercher (tout est facultatif) (les offres trouvées sont
    enregistrées et renvoyées avec leur identifiant) ;
  - `GET /api/v1/offres/metiers` : la liste des métiers proposés dans le filtre ;
  - `POST /api/v1/offres/tri` : garder ou passer une offre (`{ "offreId": 12, "choix": "GARDEE" }`) ;
  - `POST /api/v1/offres/import` : importer depuis un lien et garder l'offre (`{ "url": "https://..." }`) ;
  - `GET /api/v1/offres?choix=GARDEE` : lister mes offres triées ;
  - `DELETE /api/v1/offres/{id}/tri` : retirer mon tri ;
  - `GET` / `PUT /api/v1/offres/preferences` : lire ou modifier mes préférences de recherche.
- **Interface** (HTML, CSS et JavaScript simples dans `src/main/resources/static`, qui appellent l'API REST) :
  écran « Mes offres gardées » (`mes-offres.html` : liste, lien vers le détail et l'analyse, bouton « Retirer ») ;
  écran « Rechercher des offres » (formulaire prérempli avec les préférences, résultats paginés, boutons
  « Garder » et « Passer »), champ « Importer depuis un lien », écran « Mes offres » (liste, détail).

### Critères d'acceptation

- [x] Une recherche par métier (et éventuellement département) renvoie des offres d'alternance, chacune avec un
      identifiant, un titre, un lieu, un type de contrat et un lien vers l'offre d'origine.
- [x] Une recherche sans résultat renvoie une liste vide (HTTP 200), pas une erreur.
- [x] Un paramètre invalide (métier inconnu, département qui n'est pas un numéro) renvoie HTTP 400.
- [x] Si La bonne alternance ne répond pas ou renvoie une erreur, l'API renvoie HTTP 502 avec un message clair, sans
      exposer la réponse brute ni la clé ; sans clé configurée, elle renvoie HTTP 503.
- [x] Une offre trouvée deux fois (dans la même recherche ou dans deux recherches) n'est enregistrée qu'une fois.
- [x] `GET /api/v1/offres/{id}` renvoie le détail d'une offre, et HTTP 404 si elle n'existe pas.
- [x] Garder une offre des résultats la fait apparaître dans « Mes offres » (`GET /api/v1/offres?choix=GARDEE`) ;
      une offre passée n'y apparaît pas.
- [ ] Deux candidats qui gardent la même offre partagent une seule ligne dans `offre`.
- [x] Importer un lien d'un site qui fournit un `JobPosting` crée l'offre avec titre, entreprise et description.
- [x] Importer un lien sans données exploitables crée une offre avec l'URL seule (titre « Offre sur <site> »).
- [x] Importer deux fois la même offre ne crée pas de doublon.
- [ ] Après une recherche, le formulaire suivant est prérempli avec les mêmes filtres.
- [x] Un lien qui n'est pas en `http`/`https`, ou qui vise une adresse interne (`localhost`, `127.0.0.1`,
      `192.168.x.x`, `169.254.169.254`, etc.), est refusé avec HTTP 400.
- [x] Un candidat ne voit et ne modifie que ses propres tris (le candidat vient de la session, jamais de la page).
- [ ] Un candidat ne voit et ne modifie que ses propres préférences.

### Limites

- **Une seule source de recherche, l'alternance** : La bonne alternance. Les stages et les CDI ne sont trouvés que
  par l'import d'un lien. D'autres sources pourront être ajoutées grâce à l'interface `SourceOffres`.
- **Mots-clés filtrés par notre serveur** : l'API ne cherche pas par mots-clés. Sans métier, elle ne renvoie que les
  offres les plus récentes (environ 450 pour toute la France, constaté le 2026-11-28) : les mots-clés ne filtrent que
  celles-là. Choisir un métier élargit la recherche à toutes les offres de ce métier. La liste des métiers (et de
  leurs codes ROME) couvre l'informatique pour l'instant ; on pourra l'étendre dans `MetierRecherche`.
- **Champs pas encore enregistrés** : compétences demandées, télétravail, durée du contrat et niveau de diplôme
  existent dans l'API mais pas encore dans la table `offre` (à ajouter pour les cartes de la page « Offres »).
- **Sites qui bloquent l'import** : LinkedIn, Indeed et d'autres refusent les accès automatiques ; pour eux,
  l'import tombe sur le cas « URL seule ». On ne contourne pas ces protections.
- **Offres partagées, non modifiables** : une offre étant commune à tous les candidats, un candidat ne peut pas la
  modifier. Une note personnelle sur une offre pourra être ajoutée plus tard dans `tri_offre`.
- **Sécurité de l'import (OWASP, SSRF)** : le serveur télécharge une page choisie par l'utilisateur ; on n'accepte
  que `http`/`https`, on refuse les adresses internes et privées, on limite le temps de réponse et la taille de la
  page (2 Mo), et on ne suit que 3 redirections au plus (chacune revérifiée). On refuse aussi les ports autres que
  80/443 et les liens contenant un identifiant. Risque restant : le « DNS rebinding » (le nom de domaine change
  d'adresse entre la vérification et le téléchargement), non traité dans cette version.
- **Quotas** : pas de limite annoncée par La bonne alternance ; pas de cache dans cette version
  (piste : Redis ou cache Spring si nécessaire).
- **Pas de recherche automatique** ni d'alertes sur de nouvelles offres (piste pour plus tard, avec le Scheduler).
- Le score de correspondance offre / profil relève de la feature *Adaptation du CV*.
- Le tri utilise le candidat connecté (`CandidatCourant`, authentification de Kyrylo). La clé étrangère de
  `tri_offre.utilisateur_id` vers `utilisateur` reste à ajouter par une migration. Les préférences de recherche ne
  sont pas encore exposées.

## 2. Bilan

### Tests

**74 tests** pour cette feature (117 pour tout le projet), lancés par `./gradlew build` en local et dans la CI, sur une
vraie base PostgreSQL. Ils n'appellent **jamais Internet** : les réponses de La bonne alternance et les pages
importées sont simulées.

| Ce qui est testé | Comment | Classe de test |
|---|---|---|
| Règles d'une offre (titre et identifiant obligatoires) | Tests unitaires | `OffreTest` |
| Unicité en base (`offre`, `tri_offre`), deux candidats sur la même offre | Base réelle, migrations Flyway | `OffreRepositoryTest` |
| Détail d'une offre : 200, 404, 400, et 401 sans connexion | `MockMvc` avec la sécurité active | `OffreControllerTest` |
| Appel à La bonne alternance : paramètres, clé, conversion du JSON, `&amp;`, liens `javascript:` refusés, 502 et 503 | Faux serveur (`MockRestServiceServer`) | `LaBonneAlternanceClientTest` |
| Recherche : mots-clés (accents, majuscules, plusieurs mots), doublons, offres déjà triées masquées, 400 et 401 | `MockMvc`, client simulé (`@MockitoBean`) | `CriteresRechercheTest`, `RechercheOffresControllerTest` |
| Garder / passer : changer d'avis, annuler, **isolation entre candidats**, 404, 400, 401, **403 sans jeton CSRF** | `MockMvc`, candidat simulé (`@CandidatConnecte`) | `TriOffreControllerTest` |
| Protection SSRF : 18 liens dangereux refusés (`localhost`, réseaux privés, `169.254.169.254`, IPv6, ports, identifiants…) | Adresses IP écrites en chiffres (pas besoin d'Internet) | `VerificateurLienTest` |
| Lecture d'une page : `JobPosting` simple, dans `@graph`, bloc mal formé, titre de la page, HTML encodé deux fois | Tests unitaires sur du HTML | `ExtracteurOffreTest` |
| Import : offre lue, lien seul si le site bloque, pas de doublon, adresses internes refusées sans téléchargement, 401, 403 | `MockMvc`, téléchargement simulé | `ImportOffreControllerTest` |

**Vérifier que les tests servent à quelque chose.** Pour les règles importantes, j'ai cassé le code exprès et
vérifié qu'un test échouait, puis je l'ai remis : filtre par candidat du tri, protection des adresses internes
(12 tests en échec), décodage des `&amp;`, accents des mots-clés, masquage des offres déjà triées.

**Vérifications à la main.** Dans le navigateur, connectée avec un compte de test sur une base séparée : recherche
réelle (« Développement informatique » : 21 offres), garder / passer / annuler, import d'un lien La bonne alternance
(informations lues), d'un lien Welcome to the Jungle (lien seul) et de `http://169.254.169.254/` (refusé), page
« Mes offres gardées » (liste, liens, « Retirer »). Pour la revue de la PR #11, deux scénarios Flyway : base vide, et
base où `main` avait déjà appliqué la migration `utilisateur`.

**Non testé automatiquement** : `TelechargeurPageHttp` (vrai téléchargement, redirections), car il faudrait un
serveur web de test public ; et le JavaScript des pages, vérifié seulement à la main.

### Usage de l'IA

- **Outil** : Claude (Claude Code), utilisé tout au long de la feature, étape par étape.
- **Pour quoi faire** : proposer le découpage en étapes, écrire le code Java, les migrations, les tests et les pages,
  chercher dans les documentations des API (France Travail, Adzuna, La bonne alternance), lancer les tests et
  vérifier les pages dans le navigateur, rédiger les messages pour l'équipe et les descriptions de PR.
- **Ce que j'ai fait moi-même** : les décisions (source des offres, mots-clés, page « Mes offres gardées »), la
  création des comptes et des clés d'API, la relecture du code avant chaque commit, les échanges avec l'équipe.
  Les clés sont restées dans `.env` : je les ai saisies avec un script qui ne les affiche pas, et elles n'ont
  jamais été données à l'IA.
- **Rejeté ou corrigé** :
  - la première source proposée, l'API « Offres d'emploi v2 » de France Travail, n'était plus disponible ;
  - la deuxième, **Adzuna**, présentée comme gratuite, demandait en fait une carte bancaire : rejetée ;
  - une première clé La bonne alternance avait été mal copiée (tronquée) : vue grâce au test de l'API ;
  - les migrations de la PR #11 avaient des versions plus anciennes que celle de Kyrylo, et les tests ne tenaient
    pas compte de l'authentification : erreurs relevées par Kyrylo en revue, puis corrigées ;
  - la recherche par métier seul ne convenait pas à un candidat : j'ai demandé des mots-clés libres.
- **Ce qu'il faut retenir** : l'IA va vite mais peut se tromper (l'information sur Adzuna, l'ordre des migrations).
  La relecture humaine, la revue de l'équipe et les tests qui échouent quand on casse le code ont permis de corriger
  ces erreurs.
