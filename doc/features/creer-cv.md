# Créer un CV

| | |
|---|---|
| Issue | #17 |
| Responsable | Kyrylo NEBYLYTSIA (`@NebylytsiaKyrylo`) |
| Version visée | v1.0.0 |
| Statut | Idéation |

## 1. Idéation

### Besoin

Un candidat doit pouvoir préparer plusieurs versions de son CV selon le poste visé ou la langue de la candidature. Il doit pouvoir reprendre un brouillon, vérifier la mise en page pendant la saisie et télécharger un PDF à joindre à sa candidature.

### Scénarios d’usage

- *En tant que* candidat, je remplis un formulaire guidé et j’enregistre un brouillon **afin de** reprendre mon CV plus tard.
- *En tant que* candidat, je duplique un CV existant **afin de** l’adapter à une autre offre ou de préparer une version en anglais.
- *En tant que* candidat, je consulte les points à compléter et je relis l’aperçu **afin de** vérifier mon CV avant de le télécharger.

### Fonctionnement

**Mes CV.** Le candidat connecté retrouve ses CV par date de modification décroissante. Chaque carte présente une miniature, le titre, la langue, le modèle, la police, la date de modification, la progression sur les cinq sections essentielles et l’état « Sections essentielles remplies » ou « À compléter ». Un CV amélioré par l’IA porte l’étiquette « Amélioré avec l’IA », sur la même ligne. Le candidat peut filtrer par langue, créer un CV, modifier ou dupliquer un CV existant, le supprimer après confirmation ou le télécharger en PDF.

**Formulaire.** La création et la modification suivent les mêmes huit étapes. Le grand titre de la page est le titre du CV : un double-clic ou le crayon permet de le renommer depuis n’importe quelle étape (Entrée pour valider, Échap pour annuler).

1. **Profil.** Donner un titre au CV, choisir sa langue et saisir le prénom et le nom. Le poste visé, les coordonnées, les liens, le permis, la disponibilité et la mobilité apparaissent dans l’en-tête. Le résumé forme la section Profil.
2. **Compétences.** Regrouper les compétences techniques par thème et ajouter les savoir-être.
3. **Expériences.** Renseigner le poste, l’entreprise, le lieu, la période et la description. Les réalisations suivent la description sous forme de puces.
4. **Projets.** Ajouter un titre, une description et un lien éventuel.
5. **Formation.** Renseigner le diplôme, l’établissement, la mention, la période et la description.
6. **Certifications.** Indiquer le nom, l’organisme, la date d’obtention et un lien éventuel.
7. **Langues.** Indiquer les langues parlées, leur niveau de A1 à C2 ou « Langue maternelle », et les centres d’intérêt.
8. **Vérification.** Relire le récapitulatif : une ligne par section avec son état, un résumé court (le nom pour le Profil, des nombres pour les autres sections) et un lien « Modifier ». Accéder aux sections concernées par les conseils. « Terminer » enregistre le CV et ramène à « Mes CV ».

Le titre du CV, le prénom et le nom sont obligatoires pour enregistrer un brouillon. Les dates de période et de certification acceptent une année (`AAAA`), une année et un mois (`AAAA-MM`) ou une valeur vide. Une date en cours de saisie reste dans le formulaire jusqu’à ce qu’elle soit valide. La fin d’une période doit être compatible avec son début et une formation ne peut pas commencer après le mois courant. Une expérience avec un début et sans fin s’affiche jusqu’à « aujourd’hui » ou « Present ». Les expériences et formations sont affichées de la plus récente à la plus ancienne d’après leurs dates. La disponibilité est immédiate ou datée au format `AAAA-MM-JJ`.

**Sauvegarde automatique.** Dès que le titre, le prénom et le nom sont renseignés, le formulaire enregistre le brouillon 1,2 seconde après la dernière modification. La première sauvegarde crée le brouillon. Les suivantes enregistrent les modifications. En cas d’échec, le formulaire affiche la cause et fait un nouvel essai à la prochaine modification. Il avertit le candidat s’il tente de quitter la page alors qu’une modification reste à enregistrer.

**Format du contenu.** En plus de ses métadonnées, chaque CV contient un document `contenu`.

| Champ | Données |
|---|---|
| `identite` | Prénom, nom, poste visé, ville, e-mail, téléphone, `mobilite` (texte facultatif de 160 caractères maximum), codes de permis et liens `{ libelle, url }` |
| `profil`, `savoirEtre`, `centresInteret` | Résumé et listes de textes |
| `competences` | Groupes `{ groupe, elements }` |
| `experiences`, `formations` | Périodes `{ debut, fin, enCours }` et descriptions. Les expériences ont leurs réalisations et les formations leur établissement et leur mention. |
| `projets`, `certifications`, `langues` | Projets avec leurs liens et descriptions, certifications avec organisme, date et lien, langues avec leur niveau |
| `disponibilite` | `{ immediate, date }` |

Les listes acceptent jusqu’à 30 éléments. À la lecture d’un ancien CV, le serveur remonte le profil dans `contenu`, transforme le lien unique en entrée de `liens`, renomme `ecole` en `etablissement` et convertit les dates comme `04/2026` en `2026-04`. Les autres dates en texte libre restent visibles à la lecture et dans le PDF. Il faut les mettre au nouveau format ou les effacer avant de réenregistrer le CV. Le nom enregistré est conservé et le prénom reste à renseigner.

**Aperçu et réglages.** `cv-rendu.js` calcule l’aperçu pendant la saisie et utilise le même rendu pour les miniatures. Le choix du modèle applique une police et une couleur par défaut. Le candidat peut les modifier. Le menu « Taille de police » propose une taille petite, normale ou grande, et le menu « Interligne » un interligne serré, normal ou aéré. Les deux sont normaux par défaut. L’aperçu affiche de vraies feuilles A4 séparées, sans numéro de page. Comme dans le PDF, un bloc qui ne tient pas en bas d’une page passe en haut de la suivante, et une section qui commence en bas de page passe entière (filet, titre et premier bloc). Dans l’étape Vérification, les conseils couvrent aussi la mise en page : un CV de plus d’une page (réduire la taille de police ou l’interligne) et un modèle à deux colonnes, moins bien lu par certains ATS. Toute section vide a au moins un conseil (test `src/test/js/cv-rendu.test.mjs`). À l’import, la première page d’un PDF est dessinée par PDF.js (Mozilla, licence Apache 2.0, copié dans `static/vendor/pdfjs/`).

| Modèle | Police par défaut | Couleur par défaut |
|---|---|---|
| Classique | Source Serif 4 | Noir |
| Moderne | Inter | Bleu |
| Compact | IBM Plex Sans | Noir |
| Élégant | EB Garamond | Bleu marine |
| Épuré | Lato | Anthracite |
| Chronologique | Gelasio | Bleu |

Les dix polices sont Carlito, Inter, IBM Plex Sans, Lato, Open Sans, Roboto, EB Garamond, Lora, Source Serif 4 et Gelasio. Les six thèmes sont Noir, Bleu marine, Bleu, Bordeaux, Vert sapin et Anthracite. Le thème définit la couleur des titres et du texte courant.

**Complétude.** `sectionRemplie()` indique si une section est remplie. Projets et Certifications sont facultatives lorsqu’elles sont vides. Une entrée commencée sans ses champs requis est signalée, y compris dans ces deux sections. Les cinq autres sections sont essentielles et `sectionsEssentiellesManquantes()` calcule la progression affichée dans « Mes CV » et dans Vérification. La section Langues n’est remplie que si chaque langue a un niveau de la liste (A1 à C2 ou « Langue maternelle ») : « Courant » reste à préciser. Chaque section manquante ouvre directement l’étape correspondante. L’étape Vérification affiche les conseils produits par les règles de `evaluerCv()` dans `cv-rendu.js`, sans IA. Un brouillon incomplet peut être enregistré si les données saisies sont valides.

**PDF.** Depuis le formulaire, « Télécharger le PDF » enregistre d’abord le CV. Depuis « Mes CV », le bouton télécharge la version enregistrée. Le serveur reprend le HTML de `rendreContenu()` et la feuille `cv-modeles.css`. Dans les modèles à une colonne, les rubriques suivent l’ordre Profil, Compétences, Expériences, Projets, Formation, Certifications, Langues et Centres d’intérêt. Dans Élégant, la colonne de gauche contient Profil, Compétences, Langues, Certifications et Centres d’intérêt. Celle de droite contient Expériences, Projets et Formation. Les liens de l’identité sont visibles et cliquables. Pour les projets et les certifications, le titre est cliquable si le lien utilise HTTP ou HTTPS. Le PDF a sa propre pagination A4. Un bloc d’expérience ou de formation qui tient sur une page reste entier. Un titre de section reste avec le contenu qui suit. La police choisie est intégrée et la génération se fait sans accès au réseau.

### Impact sur les couches

- **Base de données.** Flyway gère la table `cv` dans PostgreSQL. `couleur`, `taille` et `interligne` sont stockés avec le modèle et la police. Les migrations initialisent la couleur des anciens CV selon leur modèle, la taille à `NORMALE` et l’interligne à `NORMAL`. Le champ `contenu` est stocké en `JSONB`, car le CV est un document lu et écrit en entier. La conversion des anciens documents se fait à la lecture.
- **Back-end.** Le package `cv` valide et enregistre les documents, gère les copies et génère le PDF. Les opérations utilisent l’identifiant du candidat connecté fourni par `CandidatCourant.id()`. Si une demande omet la police ou la couleur, le serveur utilise celle du modèle. Si elle omet la taille ou l’interligne, le serveur utilise `NORMALE` ou `NORMAL` pour le réglage correspondant. Il actualise la date de modification à chaque mise à jour.
- **API REST.** `GET` et `POST /api/v1/cv` listent les CV complets et créent un CV. `GET`, `PUT` et `DELETE /api/v1/cv/{id}` lisent, remplacent et suppriment un CV. `POST /api/v1/cv/{id}/copie` en crée une copie. `GET /api/v1/cv/{id}/pdf` renvoie le PDF en pièce jointe. Le navigateur et l’API utilisent la même structure de CV. Les erreurs de l’API sont renvoyées en `ProblemDetail` avec un message lisible dans `detail`.
- **Interface.** `mes-cv.html` et `creer-cv.html` conservent le design validé. `cv-api.js` reste leur seul accès aux données et utilise `appelerApi` pour les requêtes HTTP. `cv-rendu.js` et `cv-modeles.css` produisent l’aperçu et les miniatures. `commun.css` donne à toutes les pages de l’application la même largeur maximale (1 280 px), les mêmes marges et le menu latéral fixe.

### Critères d’acceptation

- [ ] Un candidat connecté peut créer un brouillon avec un titre, un prénom et un nom, puis le retrouver et le modifier. Un champ obligatoire vide donne une réponse `400` avec un message lisible.
- [ ] « Mes CV » affiche les miniatures et les filtres de langue. Une modification fait remonter le CV en tête de liste. La duplication crée un CV indépendant avec le suffixe « (copie) ». La suppression confirmée retire le CV de la liste.
- [ ] La liste contient uniquement les CV du candidat connecté. Toute tentative de lire, modifier, supprimer, copier ou exporter le CV d’un autre candidat renvoie `404`.
- [ ] L’aperçu réagit à la saisie et aux changements de langue, de modèle, de police, de couleur, de taille et d’interligne. Chaque modèle applique ses valeurs par défaut. Les réglages choisis sont retrouvés à la réouverture du CV et dans sa copie. Les anciens CV restent consultables et exportables.
- [ ] « Mes CV » affiche la progression sur les sections essentielles et un lien par section manquante. Projets et Certifications vides ne rendent pas le CV « à compléter ». Une langue sans niveau de la liste laisse la section Langues à compléter.
- [ ] Dans le mode IA, le candidat renseigne les champs simples et répond aux conseils sans quitter la relecture. Chaque conseil de Vérification permet d’accéder à la section concernée.
- [ ] Les deux pages permettent de télécharger un fichier A4 nommé `CV-<Prénom>-<Nom>.pdf` en ASCII. Le fichier reprend le contenu, la langue, le modèle, la police, la couleur, la taille et l’interligne de l’aperçu. Depuis le formulaire, il contient les dernières modifications.
- [ ] Sur un CV de plusieurs pages, les expériences et les formations qui tiennent sur une page restent entières. Les titres de section restent avec leur contenu.

## Importer un CV

Le candidat connecté peut préremplir le formulaire en joignant son CV. Le navigateur envoie le champ
`fichier` à `POST /api/v1/cv/import` avec le jeton CSRF. L’API renvoie la langue `FR` ou `EN` et le
`contenu` du CV. Le navigateur crée un nouveau brouillon et ouvre l’étape Vérification. Si le prénom
ou le nom manque, le formulaire s’ouvre avec le contenu importé et le candidat complète les champs
manquants pour déclencher la sauvegarde automatique.

| Format | Traitement |
|---|---|
| PDF | PDFBox extrait le texte. En dessous de 50 caractères hors espaces, les trois premières pages au maximum sont converties en PNG à 150 dpi. Un PDF protégé par mot de passe est refusé. |
| DOCX | Le serveur extrait le texte du corps, des en-têtes et des pieds de page, y compris les tableaux et les zones de texte. La décompression est limitée à 20 Mo. |
| TXT | Le serveur lit le fichier en UTF-8 et utilise Windows-1252 si le décodage UTF-8 échoue. |
| PNG, JPG, JPEG | Le serveur transmet l’image d’origine. |

Le fichier doit faire au plus 10 Mo et son extension doit correspondre à son contenu. Le texte extrait
est limité à 20 000 caractères. L’application envoie le texte ou les images extraits à OpenAI via Chat
Completions. Elle utilise le modèle configuré dans `IA_MODELE`, qui doit accepter les images pour
les fichiers image et les PDF scannés. Le mode `faux` renvoie une erreur 503.

L’API d’import traite le fichier en mémoire pendant la requête. La création du brouillon passe par une
requête distincte. Le serveur ne conserve pas le fichier et ne journalise ni le texte du CV ni ses images.

## Améliorer le CV avec l’IA

Le candidat lance la relecture depuis le formulaire. Le navigateur enregistre d’abord le CV, puis
`POST /api/v1/cv/{id}/ameliorations` demande à l’assistant IA de relire cette version dans sa langue.
La route exige une session et un jeton CSRF et renvoie `{propositions, conseils}`. Elle relit tous les
champs dans l’ordre du formulaire : profil, compétences, expériences, projets, formation, certifications
et langues. Elle renvoie jusqu’à 25 propositions, une par champ, dans l’ordre des sections. Chaque
proposition contient `chemin`, `avant`, `apres` et `raison`. Les choix acceptés suivent la sauvegarde
habituelle du formulaire.
La première sauvegarde avec `amelioreParIa: true` fixe `dateAmeliorationIa` pour l’étiquette « Amélioré avec l’IA » dans Mes CV, et les copies conservent cette date.

Le serveur vérifie que le texte actuel correspond exactement à `avant`. Les champs modifiables sont
le résumé, le poste visé, les thèmes et listes de compétences, les savoir-être, les descriptions
d’expérience, de projet et de formation, les réalisations, les titres de projet, les noms de
certification et de langue, et les centres d’intérêt. Le résumé, le poste visé et les descriptions
peuvent être proposés à partir des faits du CV avec `avant: ""` quand le champ est vide ou absent
et que son parent existe. Les noms de certification et de langue reçoivent des corrections
d’orthographe, de casse ou de libellé officiel.

Un conseil `{section, message, chemin}` demande un renseignement que le candidat peut fournir ou vérifier,
par exemple un outil précis, un résultat ou un lien vers un projet. Les codes de
section sont `PROFIL`, `COMPETENCES`, `EXPERIENCES`, `PROJETS`, `FORMATION`, `CERTIFICATIONS` et `LANGUES`.
Le serveur accepte jusqu’à 12 conseils distincts de 300 caractères au plus. Sans conseils, la route
renvoie `conseils: []`. `chemin` cible un champ texte du CV, ou une nouvelle réalisation
`experiences.N.realisations.M` quand M est le nombre actuel de réalisations. Un chemin invalide ou un
élément absent donne `chemin: null` et le conseil reste affiché ; un conseil qui vise une réalisation
hors limites est retiré. L’interface demande elle-même la ville, le téléphone, l’e-mail, les liens, la
disponibilité, le niveau des langues et la mention des formations. Le serveur retire les conseils qui
visent ces champs, ainsi que ceux dont le chemin est déjà visé par une proposition retenue contenant
`[nombre]`.

Les réalisations commencent par un verbe d’action au participe passé en français ou au prétérit en
anglais. Chaque marqueur `[nombre]` à compléter est suivi de son unité, par exemple
« [nombre] participants ». Une réalisation en contient deux au plus, une description de projet un au
plus, les autres champs aucun. Le serveur retire une proposition qui ne respecte pas ces règles. Pour
une reformulation (« Plus court », « Autre version ») ou une intégration, il fait un seul nouvel essai en
indiquant à l’IA la règle enfreinte. Si ce second essai échoue aussi, il renvoie une erreur `502` avec le
message « L’IA n’a pas réussi à rédiger ce texte. Réessayez ou précisez votre réponse. »
Le serveur reconnaît les nombres du CV et les écarts positifs entre les années de début, de fin et de
certification, avec l’année courante pour une période en cours. Il remplace les autres nombres par
`[nombre]`. La comparaison ignore les espaces de groupement, par exemple entre `1 000` et `1000`.

`POST /api/v1/cv/{id}/ameliorations/reformuler` demande une version plus courte, une autre formulation,
une version sans nombre à compléter ou une amélioration après une saisie guidée. L’assistant reçoit
uniquement la consigne demandée. Le serveur
applique les mêmes règles de validation du champ et de comparaison du texte actuel, y compris pour les
champs vides autorisés.
Pour la consigne « Sans chiffre », le serveur renvoie une erreur `502` si le texte proposé contient
`[nombre]` ou un nombre non reconnu. Il transmet les reformulations valides avec leur raison telle
que l’IA l’a rédigée. Une réponse illisible ou une reformulation vide renvoie aussi une erreur `502`.

`AMELIORER` est réservé au titre et à la description des projets, au diplôme, à l’établissement et à
la description des formations, ainsi qu’au nom et à l’organisme des certifications. Un autre chemin
renvoie `400`. Le titre d’un projet peut être précisé à partir de la seule description de ce projet.
Il garde la langue et les termes techniques d’origine. Le serveur limite les nouveaux titres à huit
mots et refuse les nombres. Si la description n’apporte aucun élément, la consigne se limite à
l’orthographe et à la casse. Pour les autres intitulés, la consigne autorise aussi la graphie officielle
certaine, dans la langue du texte saisi. Une description est retravaillée dans la langue du CV à partir
des faits fournis. Un projet peut contenir au plus un `[nombre]` suivi de son unité et une formation
aucun. Un texte renvoyé à l’identique est valide.

`POST /api/v1/cv/{id}/ameliorations/integrer` transforme la réponse du candidat à un conseil en une
proposition `{apres, raison}`. Le corps contient `chemin`, `avant`, `question` (300 caractères au plus)
et `reponse` (obligatoire, 500 caractères au plus). La route exige une session et un jeton CSRF. Le
chemin doit cibler un champ texte du CV du candidat, ou une nouvelle réalisation, et `avant` doit
correspondre à sa valeur exacte, ou être vide si le champ est vide. La question et la réponse sont transmises comme données. Seule la
réponse du candidat fournit des nombres supplémentaires que le serveur peut conserver. Les réponses
illisibles ou dont `apres` est vide renvoient une erreur `502`, comme pour une variante. Les trois
routes renvoient leurs résultats sans modifier le CV en base.

**Relecture section par section.** Le mode IA remplace la barre d’étapes par les sections du CV. Chaque
proposition nomme le champ visé (par exemple « Description du poste » ou « Réalisation 2 ») et affiche
l’ancien texte, le nouveau et la raison, avec « Accepter », « Refuser » et un menu
« Reformuler » : « Plus court », « Autre version » et, s’il reste des chiffres à compléter, « Sans chiffre ».
Chaque `[nombre]` devient une case placée dans la phrase. « Accepter » reste désactivé tant qu’une case
est vide.
Le bandeau de chaque section indique le nombre de propositions à revoir et de points à compléter. Il
affiche « rien à améliorer » lorsque les deux compteurs sont à zéro. Les éléments suivent le même
ordre dans toutes les sections : bandeau, points à compléter, propositions, puis liste des entrées
pour Projets, Formation et Certifications.

**À compléter par vous.** Ce bloc réunit, sans quitter le mode IA :

- les questions rapides de l’application, posées seulement si le champ est vide : disponibilité, ville,
  téléphone, e-mail, profil LinkedIn et niveau de chaque langue. La réponse s’enregistre directement,
  sans appel à l’IA. Seule une adresse linkedin.com est acceptée pour le profil LinkedIn ;
- le formulaire de première saisie d’une section vide (Projets, Formation ou Certifications), avec
  les mêmes champs qu’en mode manuel et les boutons « Ajouter » et « Passer » ;
- les conseils de l’IA qui visent un champ, avec une zone de réponse et « Intégrer ». Une réponse peut
  créer une nouvelle réalisation ;
- les autres règles de Vérification, à traiter dans l’étape concernée après la relecture. Les règles
  sur les descriptions et les réalisations n’y figurent pas : les propositions de l’IA s’en chargent.

« Passer » écarte un point jusqu’à la fin de la relecture.

**Vos projets, Votre formation et Vos certifications.** Dès la première entrée enregistrée, un bloc
blanc récapitule les éléments de la section. « Modifier » ouvre le formulaire prérempli sous l’entrée
concernée. Le bouton « + Ajouter un autre… » ouvre un formulaire vide. Les champs d’un même élément
sont enregistrés avant la relecture `AMELIORER`. Seuls les champs de texte remplis et modifiés sont
relus, et chaque correction effective donne une carte Avant / Après. Quand aucun champ n’est amélioré,
le message « Rien à améliorer : c’est bien rédigé. » apparaît.

La mention d’une formation se choisit dans une liste commune aux deux modes de saisie (vide, Passable,
Assez bien, Bien, Très bien). À l’import, une valeur connue est normalisée sans tenir compte de la
casse ni des accents. Une valeur ancienne ou importée hors liste reste sélectionnée avec l’indication
« à préciser ».

**Améliorer en un clic.** Le candidat compare son CV avec une version qui applique les reformulations
prêtes à l’emploi. `POST /api/v1/cv/{id}/ameliorations?enUnClic=true` demande dans le même appel une
variante `apresSansChiffre` pour chaque proposition qui contient `[nombre]`. Le serveur omet la variante
si elle est vide, identique au texte d’origine ou contient un nombre à compléter ou inconnu. Une
variante validée est appliquée dans la comparaison et la version chiffrée reste disponible dans la
relecture guidée. Le candidat peut générer une autre version. « Garder cette version » crée une copie
« (amélioré) », un suffixe ajouté une seule fois. Sous la comparaison, un bloc indique combien de chiffres
et d’informations restent à compléter, section par section. Il propose « Garder cette version » et
« Garder et parcourir section par section », qui crée la copie et ouvre la relecture sur ces points, sans
nouvel appel à l’IA.
