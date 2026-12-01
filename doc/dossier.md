---
title: "Suivi de candidatures"
subtitle: "Dossier du projet · version 1.0.0 · Projet S7 · M1 MIAGE, Université Paris Nanterre"
author:
  - Kyrylo NEBYLYTSIA
  - Fatou SARR
  - Laura MRIDHA
date: 1er décembre 2026
---

<!--
  Dossier de lancement (Rendu 1, 16 novembre 2026), enrichi à chaque livraison ; ici, la version 1.0.0.
  Compilation automatique par GitHub Actions (make -C doc : pandoc + WeasyPrint, mise en page dans style.css).
  Les commentaires HTML comme celui-ci n'apparaissent pas dans le PDF.
  Pour signaler un passage à écrire : [À compléter]{.todo}
  Pour étiqueter une feature : [F1]{.tag}

  Le texte reprend le dossier final rédigé par l'équipe. Les seuls changements dans ce texte :
  numéros de version (v3.0.0 -> v1.0.0, v2.0.0 -> v0.2.0, d'après les vrais tags), renvois aux figures
  retirés (les captures ne sont pas les mêmes), et mises à jour des parties de Kyrylo devenues livrées.
  Les ajouts de la v1.0.0 sont dans des blocs à part.
-->

Une application web qui accompagne l'étudiant de la recherche d'une offre de stage ou d'alternance jusqu'à
la réponse de l'entreprise, avec l'aide de l'IA.

Ce document prolonge le dossier de lancement (rendu 1) et la note de version v0.1.0 (rendu 2). Il présente
ce que l'équipe a réellement construit, comment le site fonctionne, comment nous nous sommes organisés et ce
qu'il reste à faire.

# Liens de la livraison

| Élément | Lien |
|---------|------|
| Dépôt | <https://github.com/projet-miage-m1-candidatures/suivi-candidatures> |
| Release finale | <https://github.com/projet-miage-m1-candidatures/suivi-candidatures/releases/tag/v1.0.0> (tag `v1.0.0`) |
| Release des fonctionnalités (rendu 3) | <https://github.com/projet-miage-m1-candidatures/suivi-candidatures/releases/tag/v0.2.0> (tag `v0.2.0`) |
| Release du socle (rendu 2) | <https://github.com/projet-miage-m1-candidatures/suivi-candidatures/releases/tag/v0.1.0> (tag `v0.1.0`) |
| Guide de lancement | `DEVELOPPEMENT.md` à la racine du dépôt |
| Règles de contribution | `CONTRIBUTING.md` à la racine du dépôt |
| Fiches des fonctionnalités | dossier `doc/features/` |

**Comptes développeurs.** Kyrylo NEBYLYTSIA : <https://github.com/NebylytsiaKyrylo> · Fatou SARR :
<https://github.com/SARR-Fatou> · Laura MRIDHA : <https://github.com/sharikamrdh>

# Le projet

## Le besoin

Un étudiant qui cherche un stage ou une alternance envoie souvent des dizaines de candidatures. Il cherche
les offres sur plusieurs sites, recopie celles qui l'intéressent, adapte son CV à chaque poste, puis perd la
trace de ce qu'il a envoyé et de qui lui a répondu. Les outils existants ne couvrent qu'une partie de ce
parcours : un site d'offres, un éditeur de CV, un tableur.

## Notre réponse

*Suivi de candidatures* réunit ces étapes dans une seule application :

- **Trouver** des offres d'alternance depuis l'application (API publique La bonne alternance), ou importer
  une offre vue ailleurs à partir de son lien ;
- **Préparer** sa candidature : créer, importer et améliorer son CV avec l'IA, puis préparer son entretien
  grâce à une fiche générée par l'IA ;
- **Suivre** chaque candidature, de l'envoi à la réponse : statut, date d'entretien, filtres et tableau de bord.

> **Caractère innovant.** L'IA n'est pas un gadget ajouté à côté : elle intervient aux deux moments où
> l'étudiant en a le plus besoin, quand il adapte son CV et quand il prépare un entretien. Elle travaille
> sur ses vraies données (son CV, l'offre visée) et a pour règle de ne rien inventer. Le module IA est
> commun à toute l'application et fonctionne aussi bien avec une API en ligne (OpenAI) qu'avec un modèle
> gratuit installé sur le poste (Ollama).

**Ajouté dans la version 1.0.0.** La préparation comprend aussi l'analyse du CV face à l'offre, avec un score
calculé par l'application et non par l'IA, l'adaptation du CV à l'offre et la lettre de motivation (voir
« Analyse, adaptation, lettre et dossier »).

## Scénarios d'usage

Le diagramme présente tout ce qu'un candidat peut faire dans l'application. Deux services externes :
l'API **La bonne alternance** pour les offres, et une **IA** appelée par API (OpenAI) ou en modèle local (Ollama).

![Cas d'utilisation du candidat](diagrammes/cas-utilisation.png)

# Équipe et répartition

Le dossier de lancement proposait une répartition par couche technique (deux personnes sur le back-end, une
sur le front-end). Nous l'avons remplacée dès le début du développement par une règle plus simple : **une
fonctionnalité, une personne, de bout en bout**. Chacun conçoit sa base de données, son back-end, son API
REST et ses pages, puis les fait relire par un autre membre. Cela évite les dépendances bloquantes et rend
chacun responsable d'un résultat visible.

| Membre | Fonctionnalités portées | Contributions communes |
|--------|-------------------------|------------------------|
| Kyrylo NEBYLYTSIA | Authentification ; module IA commun ; Mon CV (création, import, amélioration par l'IA, PDF) ; préparation de la candidature : analyse du CV face à une offre, adaptation du CV, lettre de motivation, dossier de candidature et archive ZIP, page « Préparer mon entretien », saisie d'une offre à la main | Socle Spring Boot, CI GitHub Actions, guides `CONTRIBUTING.md` et `DEVELOPPEMENT.md`, dossier PDF automatique, feuille `commun.css` ; JaCoCo, SonarCloud et Docker |
| Fatou SARR | Recherche d'offres (La bonne alternance), détail d'une offre, tri « garder / passer », import d'une offre depuis un lien | Fiche de la fonctionnalité, tests du client d'API et de la protection SSRF |
| Laura MRIDHA | Suivi des candidatures (statuts, filtres, compteurs), préparation d'entretien par l'IA, tableau de bord, liaison des pages avec l'API | Maquette statique de toutes les pages (accueil, connexion, pages de l'application), correctif du module IA (rôle `system`), tests avec un modèle local |

Fiches des fonctionnalités, dans `doc/features/` :
[authentification.md](https://github.com/projet-miage-m1-candidatures/suivi-candidatures/blob/main/doc/features/authentification.md),
[assistant-ia.md](https://github.com/projet-miage-m1-candidatures/suivi-candidatures/blob/main/doc/features/assistant-ia.md),
[recherche-offres.md](https://github.com/projet-miage-m1-candidatures/suivi-candidatures/blob/main/doc/features/recherche-offres.md),
[creer-cv.md](https://github.com/projet-miage-m1-candidatures/suivi-candidatures/blob/main/doc/features/creer-cv.md),
[adaptation-cv.md](https://github.com/projet-miage-m1-candidatures/suivi-candidatures/blob/main/doc/features/adaptation-cv.md).

Le parcours d'accueil (onboarding) prévu dans le dossier de lancement n'a pas été retenu pour la version 1.0.0.

# Du dossier de lancement au produit

Le dossier de lancement listait huit modules. Le tableau ci-dessous indique honnêtement ce qui a été livré.
Nous avons préféré terminer et tester un parcours complet plutôt que commencer tous les modules.

| Module prévu | État | Ce qui existe |
|--------------|------|---------------|
| Compte et sécurité | Réalisé | Inscription, connexion, déconnexion, session sécurisée, protection CSRF, chaque candidat ne voit que ses propres données. |
| Recherche d'offres | Réalisé | Recherche par mots-clés, métier et département via l'API La bonne alternance ; détail d'une offre ; tri « garder / passer » ; import depuis un lien. |
| Candidatures | Réalisé | Création, consultation, statuts avec transitions contrôlées, date d'entretien, filtres et compteurs, lien avec l'offre, suppression. La modification, les notes et les tags restent à faire. |
| Organisation | Réalisé | Liste filtrable par statut et tableau de bord. Pas de Kanban, de calendrier ni de rappels automatiques. |
| Documents | Réalisé | Plusieurs CV par candidat, formulaire en 8 étapes, 6 modèles, import PDF/Word/image, export PDF ; lettre de motivation rattachée à la candidature et archive ZIP. |
| IA : CV | Réalisé | Amélioration du CV section par section ou en un clic. Analyse face à une offre, adaptation du CV et lettre de motivation. |
| IA : entretien | Réalisé | Fiche de préparation générée à partir de l'offre, enregistrée et régénérable (module non prévu au départ). |
| Statistiques | Réalisé | Totaux par statut et répartition sur le tableau de bord. Pas de taux de réponse ni de conversion. |

# Visite du site

Le site se lance en local (voir « Lancer le projet ») et s'ouvre sur <http://localhost:8080>. Toutes les
pages partagent la même charte : menu latéral, cartes blanches, police *Instrument Serif* pour les titres,
bleu et jaune pour les actions.

## Accueil, inscription et connexion

La page d'accueil présente l'application. Le candidat crée un compte (prénom, nom, e-mail, mot de passe d'au
moins 15 caractères), puis se connecte. Toutes les autres pages exigent une session : un visiteur non
connecté est redirigé vers la page de connexion.

## Offres

La page **Offres** permet de chercher des offres d'alternance. Le candidat saisit des mots-clés et peut
préciser un métier et un département ; les offres viennent de l'API La bonne alternance. À droite, l'encadré
*Ma session* compte les offres postulées et passées, et donne accès aux offres gardées et aux candidatures.
En bas, l'encadré *Une offre vue ailleurs ?* permet de coller le lien d'une offre trouvée sur un autre site :
le serveur lit la page et remplit le titre, l'entreprise, le lieu et la description.

Après la recherche, les offres s'affichent une par une, sous forme de cartes : le nombre de résultats, le
type de contrat, la date de publication, l'entreprise, le lieu et le début de la description. Le candidat
glisse la carte à droite si l'offre l'intéresse : elle est gardée et part dans « Mes candidatures ». Il la
glisse à gauche pour la passer. Un bouton « Annuler » revient sur le dernier choix, et chaque offre a une
page de détail.

Les offres glissées à droite, ou importées depuis un lien, se retrouvent dans **Mes offres gardées**. Chaque
carte indique le contrat, la date de publication, l'entreprise, le lieu, la source (« La bonne alternance »
ou « Importée par lien ») et le début de la description, avec un lien vers l'offre complète. Trois actions
sont proposées :

- **Analyser avec mon CV** : comparer son CV à cette offre (score et rapport) ;
- **Préparer ma candidature** : créer la candidature, au statut « À préparer ». Si elle existe déjà, le
  bouton devient **Ouvrir ma candidature** ;
- **Retirer** : enlever l'offre de la liste si elle n'intéresse plus.

![Mes offres gardées : analyser, préparer sa candidature ou retirer l'offre](images/mes-offres.png)

## Mes candidatures

La page **Mes candidatures** suit chaque candidature, de la préparation à la réponse. Le candidat postule
sur le site de l'offre ; ici, il prépare et il suit.

- **Ajouter une candidature** : à partir d'une offre gardée ou du lien d'une offre. La candidature est créée
  au statut « À préparer ».
- **Filtres** : Toutes, À préparer, En attente, Entretien et Refusée, avec le nombre de candidatures dans
  chaque statut.
- **Une ligne par candidature** : poste, entreprise, lieu, date d'envoi et statut actuel, avec depuis quand
  il dure. Un clic sur le statut ouvre la liste des changements autorisés : « J'ai postulé » (À préparer
  vers En attente, la date d'envoi est alors enregistrée), « Entretien obtenu », ou « Refusée ».
- **Ouvrir ma candidature** : tant qu'elle est « À préparer », la ligne est surlignée en jaune et rappelle
  ce qu'il reste à faire (adapter son CV, postuler sur le site de l'offre, puis indiquer « J'ai postulé »).
- **Voir le dossier** : le détail de l'offre et, au statut « Entretien », la fiche de préparation d'entretien
  générée par l'IA (voir « Préparation d'entretien par l'IA »).
- **Supprimer** : l'icône de corbeille retire la candidature.

![Mes candidatures](images/mes-candidatures.png)

### Le dossier d'une candidature

« Voir le dossier » ou « Ouvrir ma candidature » mène à la page qui réunit tout ce qui concerne une
candidature.

- **En haut** : le numéro de la candidature, le poste, l'entreprise et le statut actuel, modifiable depuis
  le menu (« Envoyée, en attente »). Une frise montre les étapes déjà franchies (CV analysé avec son score,
  lettre prête, candidature envoyée le 30 nov.) et rappelle la situation : « en attente d'une réponse depuis
  le 30 novembre ».
- **L'offre** : le début de l'annonce, le lieu, la date de publication et la source, avec un lien vers
  l'annonce complète.
- **Mes documents** : ce qui sera envoyé à l'entreprise. Pour le CV, son score face à l'offre et son
  évolution (ici de 62 à 56), avec les boutons « Adapter à l'offre avec l'IA », « Voir le rapport »,
  « Télécharger le CV » ou « Analyser un autre CV ». Pour la lettre de motivation, son titre, sa longueur,
  et les mêmes actions.
- **Ce que l'offre demande** : la liste des exigences de l'offre, chacune marquée « Prouvée », « Seulement
  listée » ou « Absente du CV », et « Obligatoire » ou « Souhaitée ».

Plus bas, le candidat peut télécharger une archive ZIP contenant son CV et sa lettre, prêts à envoyer.
L'encadré *Candidature envoyée* confirme la date d'envoi et renvoie vers l'annonce sur le site d'origine.
Enfin, l'historique retrace chaque événement daté : candidature ajoutée depuis une offre gardée, CV analysé
(score 62), analyse relancée (62 puis 56), candidature envoyée.

![Dossier d'une candidature : étapes, offre, documents et exigences](images/candidature.png)

### Préparer mon entretien (ajouté dans la version 1.0.0)

Au statut « Entretien », une carte du dossier ouvre la page **Préparer mon entretien**, aussi accessible
depuis le prochain entretien du tableau de bord. La fiche générée par l'IA y occupe la colonne principale ;
à droite, la date de l'entretien, un extrait de l'offre et le bouton pour régénérer la fiche. Un lien
« Revenir au dossier » ramène à la candidature.

## Tableau de bord

Après la connexion, le candidat arrive sur son tableau de bord, qui résume en un coup d'œil où en est sa
recherche :

- le nombre de candidatures suivies, avec une barre colorée et un compteur par statut (À préparer, En
  attente, Entretien, Refusée) ;
- le prochain entretien, ou « Aucun entretien prévu » ;
- les candidatures en attente de réponse, avec leur date d'envoi ;
- les dernières candidatures, avec leur statut et leur date ; « Tout voir » mène à Mes candidatures.

Chaque élément renvoie vers son détail, et les chiffres se mettent à jour quand le candidat revient sur la page.

![Tableau de bord : compteurs par statut, entretiens et dernières candidatures](images/tableau-de-bord.png)

## Mes CV et Créer un CV

En général, tout commence quand quelqu'un arrive sur le site : soit il a déjà un CV, soit il n'en a pas.
Dans les deux cas, il se rend sur la page **Mes CV**, qui propose de créer un CV avec un formulaire guidé ou
d'importer celui qu'il possède déjà. La page annonce aussi la suite du parcours : améliorer le CV avec l'IA,
l'analyser face à une offre, puis l'adapter à chaque candidature.

![Mes CV](images/mes-cv.png)

### Importer un CV existant

Quand on choisit d'importer, une petite fenêtre s'ouvre. On y glisse son fichier, ou on le choisit sur son
ordinateur : PDF, Word (DOCX), texte ou image, jusqu'à 10 Mo. La fenêtre précise que le CV sera lu par une
intelligence artificielle et que le fichier n'est pas conservé.

Une fois le fichier sélectionné, son aperçu s'affiche directement dans la fenêtre, ce qui permet de vérifier
qu'il s'agit du bon document avant de lancer l'import. Pendant l'analyse, une barre de progression indique
les étapes : lecture du fichier, analyse par l'IA, puis création d'un brouillon.

### Relire et modifier son CV

Une fois le CV chargé, on est redirigé vers l'éditeur. À gauche, les huit étapes du formulaire (profil,
compétences, expériences, projets, formation, certifications, langues, vérification) ; l'étape
*Vérification* indique les sections essentielles déjà remplies. À droite, l'aperçu du PDF se met à jour en
direct et la sauvegarde est automatique.

Le candidat peut aussi changer le design de son CV : choisir parmi six mises en page (Classique, Moderne,
Compact, Élégant, Épuré, Chronologique), changer la couleur des titres principaux, la police, la taille de
police et l'interligne. Sous la vérification, des conseils facultatifs lui signalent ce qui peut être
amélioré : préciser sa disponibilité, commencer chaque réalisation par un verbe d'action, indiquer le niveau
des langues, ou ramener le CV à une seule page.

Chaque section reste modifiable à la main. Par exemple, pour un projet, le candidat saisit son nom, un lien,
les dates et une description ; dans le PDF, le titre du projet devient cliquable.

### Améliorer son CV avec l'IA

L'application utilise l'intelligence artificielle de deux façons différentes : pour améliorer un CV, ou pour
l'adapter à une offre. Ce second cas part d'une offre d'emploi et passe par l'analyse du CV face à cette
offre (Kyrylo ; voir « Analyser un CV face à une offre »).

Ici, il s'agit du premier cas : une personne arrive sur le site et veut simplement créer ou améliorer son
CV, sans avoir encore analysé d'offre. Le bouton **Améliorer avec l'IA** propose deux modes :

- **Section par section** : l'IA relit chaque section et le candidat accepte ou refuse chaque proposition ;
- **En un clic** : l'IA retravaille tout le CV d'un coup ; le candidat compare avant et après, puis garde
  une copie, sans modifier son CV d'origine.

Dans les deux cas, l'IA a pour consigne de ne rien inventer : elle reformule ce qui existe et laisse à
compléter ce qu'elle ne connaît pas.

En mode *Section par section*, l'éditeur passe en mode IA. L'IA relit d'abord chaque section du CV, ce qui
prend une quinzaine de secondes ; rien n'est modifié sans l'accord du candidat. La barre du haut indique
ensuite, pour chaque section, le nombre de propositions ou les points à compléter.

Pour chaque section, l'IA commence par lister ce qu'elle ne peut pas inventer, dans un encadré *À compléter
par vous* : par exemple la date de disponibilité ou l'intitulé de poste visé. Le candidat répond
directement, sans quitter la relecture, et l'IA intègre sa réponse au CV. Viennent ensuite les propositions,
présentées en avant / après avec la raison du changement.

Pour chaque proposition, le candidat peut accepter, refuser ou demander à l'IA de reformuler : une version
plus courte (mêmes faits, moins de mots) ou une autre version (autre tournure, même sens). Les passages
concernés sont soulignés dans l'aperçu du PDF, et un bouton mène à la section suivante.

Quand on améliore son CV rubrique par rubrique, on passe ainsi en revue chacune d'elles, et l'IA propose de
la reformuler et de l'améliorer. Chaque rubrique a son propre prompt, qui précise ce qu'il faut améliorer,
comment le faire, et ce que l'IA peut ou ne peut pas modifier.

Dans l'aperçu du PDF, à droite, les passages déjà validés apparaissent en vert, et ceux qui restent à
retravailler en jaune : ce sont les endroits que l'IA propose d'améliorer, pour une raison ou une autre. Ici,
dans la section *Expériences*, l'IA pose aussi des questions précises, comme le nombre de personnes
coordonnées, pour que le candidat chiffre lui-même ses réalisations.

![Atelier du CV en mode IA](images/atelier-cv.png)

Le second mode, **Améliorer en un clic**, retravaille tout le CV d'un seul coup. Une fenêtre montre
l'avancement : lecture du CV, recherche des formulations à améliorer, vérification des faits et des
chiffres, puis préparation de la version améliorée. Rien n'est enregistré tant que le candidat n'a pas
choisi de garder cette version.

Les deux versions s'affichent ensuite côte à côte : à gauche la version d'origine, telle qu'elle est
enregistrée, à droite la version améliorée, où les passages modifiés sont surlignés en vert. Le bandeau du
haut résume les changements (ici, 9 modifications dans 2 sections). Le candidat peut alors annuler, générer
une autre version, ou appliquer la nouvelle version à son CV. Comme « Appliquer à mon CV » remplace le
contenu, l'application conseille de dupliquer d'abord le CV pour garder l'original.

## Analyser un CV face à une offre

Le second usage de l'IA consiste à adapter son CV à une offre précise. Il commence sur la page **Analyser un
CV**, qui liste les analyses déjà faites avec leur score sur 100. Le bouton « Analyser un CV » ouvre la
fenêtre *Nouvelle analyse*, en deux étapes :

1. **Le CV** : le candidat choisit l'un de ses CV, affiché en miniature avec sa langue et sa date de
   modification, ou en importe un nouveau (PDF, DOCX, texte ou image). Un CV importé est lu par l'IA et le
   fichier n'est pas conservé.
2. **L'offre** : l'offre visée s'affiche avec son titre, l'entreprise, le lieu, la date de publication, sa
   source et le début de sa description. Le badge « Offre prête » confirme qu'elle est complète. Le candidat
   peut ouvrir l'annonce, modifier le texte de l'offre ou en choisir une autre.

Un clic sur **Analyser** lance la comparaison et ouvre le rapport d'analyse. En haut, il rappelle le CV
analysé, l'offre visée, avec des liens vers l'offre et vers la candidature, et affiche un score sur 100 (ici
56, « À renforcer »). Un court résumé explique ce score. Le rapport présente ensuite deux colonnes :

- **Vos points forts** (en vert) : ce que le CV prouve déjà, avec la phrase exacte du CV qui le démontre
  (par exemple SQL, Git et CI/CD dans l'expérience ou un projet) ;
- **Ce qui manque** (en rouge) : les compétences demandées par l'offre que le CV ne documente pas (ici GCP,
  Linux, Agile Scrum, BigQuery), avec un conseil pour chacune. L'IA ajoute toujours « si vous l'avez fait » :
  elle ne pousse jamais à inventer une expérience.

Des onglets donnent plus de détails : *Exigences de l'offre*, *Lecture ATS* (le CV tel qu'un logiciel de
recrutement le lit) et *Détail du score*. Le bouton **Adapter mon CV à l'offre** mène à l'adaptation du CV.
Une fois ses corrections faites, le candidat peut relancer l'analyse pour mesurer ce qu'il a gagné, ou
supprimer le rapport.

![Rapport d'analyse : score, points forts et ce qui manque face à l'offre](images/rapport-analyse.png)

L'onglet *Exigences de l'offre* détaille, ligne par ligne, tout ce que demande l'offre. Un résumé indique
combien d'exigences sont prouvées, partielles ou manquantes (ici 3, 3 et 6), et des filtres permettent de
n'afficher que celles à traiter. Pour chaque exigence (outil, compétence, formation...), le rapport montre :

- **Trouvé dans votre CV** : le passage du CV qui y répond, ou « Rien de trouvé » ;
- **Pour la prouver** : un conseil concret pour la mettre en valeur, toujours « si vous l'avez fait » ;
- quand c'est utile, les mots de l'offre à reprendre tels quels (par exemple « Bac+5 » ou « Docker
  Compose »), pour qu'un logiciel de recrutement les retrouve.

L'onglet *Détail du score* explique d'où viennent les points. Point important : le score n'est pas donné par
l'IA. L'IA lit l'offre une seule fois pour en extraire les exigences ; ensuite, chaque critère est calculé
par l'application à partir de ce qui est écrit dans le CV. Le même CV et la même offre donnent donc toujours
le même score. Les 100 points se répartissent en six critères :

| Critère | Poids | Ce qui est mesuré |
|---------|------:|-------------------|
| Exigences clés | 45 | outils, compétences, diplôme, expérience, langues demandés |
| Lisibilité ATS | 15 | un logiciel de recrutement lit-il le CV sans erreur ? |
| Mots-clés exacts | 10 | mots de l'offre retrouvés tels quels dans le CV |
| Intitulé du poste | 10 | mots du titre de l'offre repris sous le nom |
| Résultats mesurables | 10 | réalisations chiffrées |
| Compétences souhaitées | 10 | atouts « appréciés » par l'offre |

Dans l'exemple, le CV obtient 56 points : 23 sur 45 pour les exigences clés, 15 sur 15 pour la lisibilité,
5 sur 10 pour les mots-clés et pour l'intitulé, 8 sur 10 pour les résultats mesurables et 0 sur 10 pour les
compétences souhaitées. Trois niveaux guident le candidat : 75 et plus, le CV est prêt à envoyer ; de 50 à
74, il est à renforcer ; en dessous de 50, il est à retravailler.

## Adapter son CV et écrire sa lettre (ajouté dans la version 1.0.0)

Le bouton **Adapter mon CV à l'offre** ouvre une copie du CV en regard des exigences de l'offre : l'IA
propose des reformulations qui mettent en avant ce que le candidat a réellement fait, et le CV adapté est
rattaché à la candidature. Le candidat peut ensuite relancer l'analyse pour voir le nouveau score.

![Adaptation du CV à l'offre](images/adapter-cv.png)

La **lettre de motivation** est rédigée à partir du CV et de l'offre, en cinq parties (objet, accroche,
corps, conclusion, politesse) : chacune peut être régénérée ou modifiée à la main, avec un aperçu fidèle et
un export PDF. Elle est rattachée à la candidature, et la page *Mes lettres* les regroupe toutes.

![Lettre de motivation](images/lettre.png)

# Les fonctionnalités en détail

## Socle et authentification (Kyrylo)

- Projet Spring Boot 4.1.2 (Java 21, Gradle), PostgreSQL 17 lancé avec Docker Compose, migrations Flyway,
  vérification du schéma par Hibernate au démarrage.
- Inscription avec adresse e-mail normalisée et unique, mot de passe haché avec BCrypt (longueur bornée pour
  respecter la limite de 72 octets de BCrypt).
- Connexion par session (Spring Security), jeton CSRF envoyé dans un cookie et renvoyé dans l'en-tête
  `X-XSRF-TOKEN` à chaque requête qui modifie des données. Le message d'erreur est identique pour une adresse
  inconnue et un mauvais mot de passe.
- `CandidatCourant` donne l'identifiant du candidat connecté à toutes les fonctionnalités, et `api.js` offre
  une fonction commune `appelerApi` pour les pages.

## Module IA commun (Kyrylo, correctif de Laura)

Toutes les fonctionnalités appellent l'IA à travers une seule interface : `AssistantIa.generer(consignes,
demande)`. Deux implémentations existent et le choix se fait dans le fichier `.env`, sans changer le code :

- `faux` : une réponse de démonstration, pour développer et tester sans coût ;
- `openai` : un appel au format *Chat Completions*. L'adresse est réglable (`IA_URL`) : le même code
  fonctionne avec OpenAI ou avec Ollama, un modèle gratuit installé en local.

En testant avec Ollama, Laura a constaté que le modèle ignorait complètement les consignes : la fiche
d'entretien sortait sans aucune structure. Un test direct a montré la cause : les consignes étaient envoyées
avec le rôle `developer`, que seul OpenAI comprend. Avec le rôle `system`, compris par OpenAI, Mistral et
Ollama, les consignes sont respectées. La correction tient en une ligne et son test (issue #19, pull request #20).

## Recherche d'offres (Fatou)

- **Source** : l'API publique La bonne alternance, qui regroupe les offres d'alternance de La bonne
  alternance et de France Travail. Elle recherche par codes ROME : le candidat choisit un métier
  (développement, data, systèmes et réseaux, gestion de projet SI) qui correspond à plusieurs codes, et le
  serveur filtre ensuite les mots-clés dans le titre, l'entreprise et la description, sans tenir compte des
  majuscules ni des accents.
- **Offres partagées, tri personnel** : une offre est enregistrée une seule fois dans la table `offre`
  (unicité sur la source et l'identifiant externe). Ce qui est propre au candidat, c'est son choix « gardée »
  ou « passée » (table `tri_offre`).
- **Import depuis un lien** : le serveur télécharge la page et lit les données `JobPosting` (schema.org). Le
  lien est d'abord vérifié pour bloquer les adresses internes (protection contre les attaques SSRF).
- **Changement de cap** : l'API générale de France Travail a disparu de leur catalogue en cours de projet et
  Adzuna exige désormais une carte bancaire. Les stages et les offres d'autres sites passent donc par
  l'import depuis un lien.

## Suivi des candidatures (Laura)

### Statuts et transitions

Une candidature naît « À préparer », liée à l'offre choisie (une seule candidature par offre et par
candidat). Le clic sur « J'ai postulé » la fait passer « En attente » et enregistre la date d'envoi. Les
transitions autorisées sont définies dans l'énumération `StatutCandidature` (pattern *State*) ; toute autre
demande est refusée par le serveur avec une erreur 409.

| Depuis | Vers |
|--------|------|
| *(création)* | À préparer |
| À préparer | En attente |
| En attente | Entretien, Refusée |
| Entretien | Refusée |

### Données et sécurité

- Chaque candidature appartient au candidat connecté (colonne `utilisateur_id`). Toutes les requêtes
  filtrent sur ce candidat : une candidature d'un autre compte répond 404, comme si elle n'existait pas.
- Les compteurs par statut et la liste filtrée sont calculés par le serveur.
- Les textes saisis et ceux de l'IA sont affichés comme du texte, jamais injectés en HTML, et seuls les
  liens http(s) sont rendus cliquables.

### Préparation d'entretien par l'IA

Pour une candidature au statut « Entretien », le service envoie au module IA des consignes fixes
(`PromptEntretien`) et les informations de l'offre. La fiche suit toujours la même structure :

1. L'entreprise en bref ;
2. À savoir avant l'entretien (secteur, clients, taille, valeurs, concurrents, actualité) ;
3. Le poste et ce que l'entreprise cherche ;
4. Questions types, classées en Motivation, Technique et Comportement, avec pour chacune la raison pour
   laquelle le recruteur la pose ;
5. Questions à poser au recruteur ;
6. Checklist de dernière minute.

L'IA n'a pas accès à Internet : la consigne lui interdit d'inventer des faits sur l'entreprise et lui demande
d'écrire « À vérifier » quand elle ne sait pas. La fiche est enregistrée en base, ce qui permet de la relire
sans nouvel appel à l'IA, et un bouton permet de la régénérer. Un avertissement invite toujours à vérifier
les informations sur le site de l'entreprise. L'appel à l'IA se fait hors transaction, pour ne pas garder
une connexion à la base pendant la génération.

> **Limite observée.** Avec le modèle local *mistral* (Ollama), la structure est respectée, mais le modèle
> invente parfois des informations malgré la consigne : bureaux, effectifs ou concurrents pour une
> entreprise fictive. Les modèles en ligne, plus gros, suivent mieux cette règle. C'est la raison d'être de
> l'avertissement affiché avec chaque fiche.

### Liaison avec les pages

Les pages « Mes candidatures » et « Tableau de bord » sont des modules JavaScript sans framework
(`candidatures.js`, `tableau-de-bord.js`) qui partagent leurs outils dans `candidatures-outils.js` : libellés
et couleurs des statuts, dates, messages d'erreur et rendu sûr du Markdown de l'IA. Ces outils sont couverts
par des tests `node --test`.

Un défaut a été corrigé après la fusion (issue #26) : le bouton « Postuler » de la page Offres ne créait
aucune candidature, et le tableau de bord restait donc à zéro. Il appelle désormais l'API des candidatures,
et le tableau de bord recharge ses chiffres quand on revient sur la page.

## Mon CV (Kyrylo)

- **Mes CV** : liste avec miniatures, progression sur les cinq sections essentielles, filtre par langue,
  copie, suppression et téléchargement en PDF.
- **Formulaire en 8 étapes** (profil, compétences, expériences, projets, formation, certifications, langues,
  vérification), sauvegarde automatique et aperçu en direct : 6 modèles, 10 polices, 6 couleurs, taille et
  interligne réglables.
- **Import** d'un CV PDF, Word, texte ou image : le texte est extrait (PDFBox pour le PDF, lecture directe du
  XML pour le DOCX) puis l'IA remplit le formulaire. Le fichier n'est ni conservé ni journalisé.
- **Amélioration par l'IA** : relecture section par section (accepter, refuser, reformuler) ou en un clic sur
  une copie. Le serveur vérifie chaque proposition : aucun chiffre inventé, les valeurs à compléter
  apparaissent sous la forme `[nombre]`.
- **PDF** généré côté serveur, identique à l'aperçu, polices intégrées.

Cette fonctionnalité représente la plus grosse part du code (issue #17).

## Analyse, adaptation, lettre et dossier (Kyrylo, ajouté dans la version 1.0.0)

- **Analyse d'un CV face à une offre** : l'IA extrait une seule fois les exigences de l'offre (table
  `grille_offre`, réutilisée ensuite) ; le score sur 100 est calculé par l'application selon les six
  critères décrits plus haut, donc reproductible. Chaque analyse est enregistrée (table `analyse_cv`) pour
  suivre l'évolution du score.
- **Adaptation du CV** : une copie du CV, retravaillée face aux exigences, est rattachée à la candidature
  (colonne ajoutée à la table `candidature`).
- **Lettre de motivation** : rédaction en cinq parties à partir du CV et de l'offre, mise en forme réglable,
  export PDF ; une lettre par candidature (table `lettre_motivation`).
- **Dossier de candidature** : frise des étapes, documents, exigences, historique, et archive ZIP contenant
  le CV et la lettre.
- **Page « Préparer mon entretien »** : la fiche de Laura s'affiche sur sa propre page, reliée au dossier et
  au tableau de bord.
- **Offre saisie à la main**, quand l'import par lien ne peut pas lire la page.

# Architecture technique

## Choix techniques

| Couche | Choix réalisé |
|--------|---------------|
| Front-end | HTML, CSS et JavaScript (modules ES), sans framework ; une feuille commune `commun.css` ; les pages ne parlent au serveur que par l'API REST |
| API REST | Spring MVC, routes versionnées sous `/api/v1`, erreurs au format `ProblemDetail` avec un message lisible |
| Back-end | Java 21, Spring Boot 4.1.2, Spring Data JPA, Bean Validation, Spring Security |
| Base de données | PostgreSQL 17, migrations Flyway ; JSONB pour le contenu des CV |
| IA | Module commun `AssistantIa` : OpenAI (*Chat Completions*) ou Ollama en local |
| Services externes | API La bonne alternance (offres d'alternance) |
| Documents | Apache PDFBox et lecture du DOCX (import), génération PDF côté serveur (export) |
| Qualité | JUnit 5, MockMvc, tests JavaScript avec `node --test`, GitHub Actions |
| Conteneurs | Docker Compose pour la base de données |

**Ajouté dans la version 1.0.0** : couverture JaCoCo et analyse SonarCloud dans la CI ; `Dockerfile` de
l'application et service `app` dans Docker Compose.

## Vue d'ensemble

![Architecture générale : front, API REST, back, base de données et services externes](diagrammes/architecture.png)

Le navigateur (pages HTML/JS) échange du JSON avec l'API REST (Spring MVC). Les services portent les règles
métier et s'appuient sur le module IA (OpenAI ou Ollama), sur les repositories (Spring Data JPA) et sur
l'API La bonne alternance ; les données sont dans PostgreSQL 17, géré par Flyway.

Le code est organisé **par fonctionnalité** et non par couche : chaque package (`authentification`,
`candidatures`, `offres`, `cv`) contient ses entités, ses repositories, ses services et ses contrôleurs. Le
package `commun` regroupe ce qui sert à tous : utilisateur, candidat courant, gestion des erreurs et module
IA. Chaque membre travaille ainsi dans son propre dossier, ce qui limite les conflits. Les packages
`analyses` et `lettres` de la version 1.0.0 suivent la même organisation.

## Base de données

| Table | Feature | Rôle |
|-------|---------|------|
| `utilisateur` | Authentification | Comptes, e-mail unique, mot de passe haché |
| `candidature` | Suivi | Offre visée, statut, dates, propriétaire (`utilisateur_id`) |
| `preparation_entretien` | Suivi | Fiche générée par l'IA, une par candidature, modèle utilisé |
| `offre` | Offres | Offres partagées par tous, unicité (source, identifiant externe) |
| `tri_offre` | Offres | Choix « gardée / passée » de chaque candidat |
| `cv` | Mon CV | Métadonnées et réglages ; contenu du CV en JSONB |
| `grille_offre` | Analyse (v1.0.0) | Exigences extraites d'une offre par l'IA, réutilisées |
| `analyse_cv` | Analyse (v1.0.0) | Score et rapport d'un CV face à une offre |
| `lettre_motivation` | Lettre (v1.0.0) | Lettre rattachée à une candidature, mise en forme |

Les migrations sont horodatées (`VAAAAMMJJ_HHMM__description.sql`). Avant de fusionner, chacun vérifie que
sa migration est plus récente que celles déjà présentes dans `main`, sinon Flyway refuse de l'appliquer.

## API REST

| Méthode | Route | Rôle |
|---------|-------|------|
| | **Authentification** | |
| GET | `/api/v1/auth/csrf` | Obtenir le jeton CSRF |
| POST | `/api/v1/auth/inscription` | Créer un compte |
| POST | `/api/v1/auth/connexion`, `/deconnexion` | Ouvrir ou fermer la session |
| GET | `/api/v1/auth/moi` | Profil du candidat connecté |
| | **Offres** | |
| GET | `/api/v1/offres/recherche` | Rechercher (mots-clés, métier, département) |
| GET | `/api/v1/offres/metiers` | Liste des métiers proposés |
| GET | `/api/v1/offres/{id}` | Détail d'une offre |
| POST | `/api/v1/offres/import` | Importer une offre depuis un lien |
| POST, GET | `/api/v1/offres/tri`, `/api/v1/offres?choix=` | Garder ou passer ; offres gardées ou passées |
| DELETE | `/api/v1/offres/{id}/tri` | Annuler un choix |
| | **Candidatures** | |
| POST, GET | `/api/v1/candidatures` | Créer ; lister (filtre `?statut=`) |
| GET | `/api/v1/candidatures/compteurs` | Nombre de candidatures par statut |
| GET | `/api/v1/candidatures/{id}` | Détail |
| PATCH | `/api/v1/candidatures/{id}/statut` | Changer de statut (409 si interdit) |
| GET | `/api/v1/candidatures/{id}/preparation-entretien` | Fiche d'entretien (`?regenerer=true` pour une nouvelle version) |
| | **Mon CV** | |
| GET, POST | `/api/v1/cv` | Lister ; créer |
| GET, PUT, DELETE | `/api/v1/cv/{id}` | Lire, enregistrer, supprimer |
| POST | `/api/v1/cv/import`, `/{id}/copie` | Importer un fichier ; dupliquer |
| POST | `/api/v1/cv/{id}/ameliorations` (+ `/reformuler`, `/integrer`) | Propositions de l'IA |
| GET | `/api/v1/cv/{id}/pdf` | Télécharger le PDF |
| | **Analyse, CV adapté et lettre (v1.0.0)** | |
| POST, GET | `/api/v1/analyses` | Lancer une analyse ; lister |
| GET, DELETE | `/api/v1/analyses/{id}` | Rapport ; supprimer |
| GET, PUT | `/api/v1/candidatures/{id}/cv` | CV adapté rattaché à la candidature |
| GET, POST, PUT | `/api/v1/candidatures/{id}/lettre` (+ `/{partie}`, `/mise-en-forme`) | Lettre : lire, rédiger, modifier |
| GET | `/api/v1/candidatures/{id}/lettre/pdf`, `/archive`, `/apercu` | PDF, archive ZIP, aperçu |
| GET | `/api/v1/lettres` | Toutes les lettres du candidat |

## Patterns et principes appliqués

- **State** : `StatutCandidature` porte les transitions autorisées ; le service refuse toute autre transition.
- **Strategy** : `AssistantIa` (faux, OpenAI) et `SourceOffres` (La bonne alternance, extensible à d'autres
  sites) se remplacent sans toucher au code qui les utilise. Les tests utilisent une lambda ou un faux à la
  place du vrai service.
- **Adaptateur** : le client La bonne alternance convertit les réponses externes en objets `Offre` : le reste
  du code ne dépend pas du format de l'API.
- **DTO immuables** : les requêtes et réponses de l'API sont des `record` Java ; les entités JPA ne sont
  jamais exposées directement.
- **Sécurité (OWASP)** : CSRF, mots de passe hachés, isolation des données par candidat, protection SSRF,
  secrets uniquement dans `.env` (jamais commité), pas d'injection HTML des textes de l'IA.

# Tests et intégration continue

| Partie | Tests Java | Exemples de cas vérifiés |
|--------|-----------:|--------------------------|
| Authentification | 13 | jeton CSRF obligatoire, même erreur pour adresse inconnue et mauvais mot de passe, doublon d'e-mail détecté par PostgreSQL |
| Module IA | 11 | format de la requête, rôle `system`, choix du fournisseur |
| Offres | 55 | client La bonne alternance, critères de recherche, extraction JSON-LD, protection SSRF, tri et annulation |
| Candidatures | 13 | transitions de statut, prompt d'entretien, fiche relue sans rappeler l'IA, mode démonstration |
| Démarrage | 1 | chargement complet de l'application |
| **Total sur main** | **93** | méthodes de test, + 11 tests JavaScript (`api.js`, outils des candidatures) ; la feature CV ajoute ses propres tests à sa fusion |

- GitHub Actions compile le projet et lance tous les tests à chaque pull request et à chaque push sur
  `main`, avec une base PostgreSQL temporaire.
- La branche `main` est protégée : fusion uniquement par pull request, avec une approbation et une CI verte
  obligatoires.
- Un second workflow compile automatiquement le dossier du projet en PDF.
- Les tests n'appellent jamais une vraie IA : elle est remplacée par un faux ou par une lambda, ce qui les
  rend rapides, gratuits et reproductibles.

**À la version 1.0.0**, avec Mon CV, l'analyse et la lettre fusionnés, le projet compte **plus de 430 tests**
Java, qui couvrent **92 % des lignes** (rapport JaCoCo). SonarCloud analyse le code dans la CI ; les problèmes
bloquants relevés à la première analyse ont été corrigés, et le détail est consultable sur
[SonarCloud](https://sonarcloud.io/project/overview?id=projet-miage-m1-candidatures_suivi-candidatures).

# Organisation de l'équipe

## Méthode de travail

1. **Idéation d'abord** : avant de coder, chaque fonctionnalité est décrite dans une fiche `doc/features/`
   (besoin, scénarios, fonctionnement, impact sur chaque couche, critères d'acceptation), relue par un autre
   membre.
2. **Une issue par tâche** : chaque fonctionnalité ou correctif commence par une issue GitHub. La branche
   porte son numéro (par exemple `fix/19-ia-role-system`).
3. **GitHub flow** : une branche par sujet, partie de `main` à jour, puis une pull request qui ferme l'issue
   (`Closes #19`) et qui est relue par un autre membre.
4. **Commits conventionnels** : `feat(...)`, `fix(...)`, `docs:`, `ci:`, en français, un sujet par commit.
5. **Documentation vivante** : `CONTRIBUTING.md` (règles), `DEVELOPPEMENT.md` (installation et lancement) et
   une fiche par fonctionnalité.

## La relecture en pratique

La relecture a réellement changé le code. Quelques exemples :

- **PR #14** (suivi des candidatures) : Kyrylo a demandé de remplacer le client Mistral propre à la
  fonctionnalité par le module IA commun, de tester avec une lambda et de lier chaque candidature à son
  propriétaire. Toutes ces demandes ont été intégrées avant la fusion.
- **Issue #19 / PR #20** : en testant le module IA commun avec Ollama, Laura a trouvé et prouvé (test
  « BANANE » : la consigne est suivie avec `system`, ignorée avec `developer`) un défaut qui touchait toute
  l'application. Elle l'a corrigé dans une petite pull request séparée, relue par l'auteur du module.
- **Attribution des commits** : la relecture a aussi porté sur la forme. Les commits ont été réécrits pour
  être signés par leur autrice, avec une mention de l'aide de l'IA dans le message, conformément à notre
  protocole.

## Chronologie

| Date | Étape |
|------|-------|
| 10 nov. 2026 | Création du dépôt, guide de contribution, modèle de fiche |
| 16 nov. 2026 | Dossier de lancement (rendu 1) compilé automatiquement en PDF |
| 17 nov. 2026 | Socle technique et CI ; release v0.1.0 (rendu 2) |
| 20 nov. 2026 | Maquette statique de toutes les pages ; tables des offres |
| 21–26 nov. 2026 | Authentification ; module IA commun ; recherche La bonne alternance |
| 27–28 nov. 2026 | Suivi des candidatures et préparation d'entretien ; correctif IA ; import d'une offre par lien ; recherche par mots-clés ; release v0.2.0 (rendu 3) |
| 29–30 nov. 2026 | Nouveau parcours de candidature (à préparer, en attente, entretien, refusée) ; Mon CV et analyse d'un CV face à une offre ; lettre de motivation et dossier de candidature |
| Déc. 2026 | Page « Préparer mon entretien », saisie d'une offre à la main, JaCoCo, SonarCloud, Docker ; release finale v1.0.0 |

# Protocole d'usage de l'IA

**Principe : l'IA assiste, l'humain reste l'auteur.** On ne laisse jamais l'IA tout faire sans comprendre :
tout ce qui est commité a été relu et compris par son auteur, capable de l'expliquer, de le modifier et de
le refaire sans aide.

## L'IA dans l'application

- L'IA reçoit toujours les données réelles du candidat (CV, offre) et des consignes qui lui interdisent
  d'inventer des faits.
- Ses réponses sont vérifiées par le serveur quand c'est possible (format, structure, nombres du CV) et
  présentées comme des propositions : le candidat accepte, refuse ou modifie.
- Un avertissement accompagne les contenus qui peuvent contenir des erreurs.
- Aucune clé n'est commitée : chacun configure son fournisseur dans `.env`. Le mode `faux` et Ollama
  permettent de développer gratuitement ; un modèle en ligne donne de meilleurs résultats pour la démonstration.

## L'IA dans notre travail

Notre règle est restée celle du dossier de lancement : l'IA assiste, l'humain reste l'auteur. Nous avons
utilisé des assistants (ChatGPT, Claude) pour critiquer des choix de conception, expliquer des erreurs,
proposer des premiers jets de code et de tests, et aider à la rédaction. Concrètement :

- tout ce qui est commité a été relu, compris, testé en local et défendu en relecture par son auteur ;
- chaque commit est signé par son auteur réel ; quand une partie a été produite avec l'aide d'une IA, le
  message du commit le mentionne ;
- aucune clé d'API ni donnée personnelle n'a été confiée à un assistant ;
- les tests ont été lancés et vérifiés par nous, et les défauts trouvés en test (rôle `system`, bouton
  « Postuler ») ont été diagnostiqués par nous avant d'être corrigés.

Rappel du dossier de lancement :

| Activité | Ce que fait l'IA | Ce que fait l'humain |
|----------|------------------|----------------------|
| Idéation et conception | Critique les idées, propose des options | Choisit, justifie, rédige la fiche |
| Algorithme | Explique, relit, signale les cas oubliés | **Conçoit et écrit le cœur de l'algorithme** |
| Code technique | Peut générer un premier jet | Relit chaque ligne, adapte, assume |
| Tests | Suggère des cas | Définit cas limites et propriétés ; vérifie qu'un test échoue quand on casse le code |
| CI/CD, conteneurisation | Peut générer workflows et Dockerfile | Comprend chaque étape, vérifie l'exécution, gère les secrets |
| Documentation | Aide à rédiger et mettre en forme | Valide le contenu, vérifie les faits |

**Interdits.** Commiter du code qu'on ne comprend pas ; confier des secrets ou des données personnelles à
l'IA ; commiter sous une autre identité ; présenter comme humain un travail de l'IA.

# Difficultés rencontrées

| Difficulté | Solution retenue |
|------------|------------------|
| L'API générale de France Travail a disparu, Adzuna exige une carte bancaire | API La bonne alternance pour l'alternance ; import par lien pour les autres offres |
| Coût d'une IA en ligne pendant le développement | Module IA configurable : mode `faux`, Ollama en local, OpenAI pour la démonstration |
| Consignes ignorées par Ollama et Mistral | Diagnostic par un test minimal, passage au rôle `system` (PR #20) |
| Ordre des migrations entre plusieurs branches | Migrations horodatées, vérification de l'ordre avant chaque fusion |
| Installation sur des postes différents (macOS ancien, Windows sans WSL) | Guide `DEVELOPPEMENT.md`, Docker Desktop avec WSL 2, base PostgreSQL identique pour tous |
| Fonctionnalités qui se rejoignent (offres, candidatures, CV) | Contrats d'API documentés dans les fiches ; une issue dédiée quand une page touche la fonctionnalité d'un autre membre (issue #26) |
| Un score donné par l'IA change à chaque appel (v1.0.0) | L'IA extrait seulement les exigences ; le score est calculé par l'application |

# Limites et perspectives

## Limites actuelles

- L'application fonctionne en local : elle n'est pas encore déployée sur un serveur accessible en ligne.
- Une candidature ne peut pas encore être modifiée (poste, entreprise, notes).
- Quatre statuts seulement : pas encore de « Relancée » ni d'« Offre reçue ».
- Avec un modèle local, la qualité des textes de l'IA est variable.

## Suites prévues

- **Candidature (Kyrylo)** : parcours d'accueil, lettre de motivation indépendante d'une candidature.
- **Suivi (Laura)** : modification d'une candidature, statuts « Relancée » et « Offre reçue », relances
  après sept jours sans réponse.
- **Offres (Fatou)** : préférences de recherche enregistrées, autres sources d'offres derrière la même
  interface `SourceOffres`.
- **Statistiques avancées** (taux de réponse, de conversion), vue Kanban et calendrier.
- **Déploiement** : conteneur de l'application, base hébergée, IA en ligne.

# Lancer le projet

Prérequis : Java 21, Docker Desktop et Git. Pour une IA gratuite en local : Ollama avec le modèle *mistral*.

```bash
git clone https://github.com/projet-miage-m1-candidatures/suivi-candidatures.git
cd suivi-candidatures
cp .env.example .env    # mot de passe et fournisseur d'IA
docker compose up -d    # base PostgreSQL
./gradlew build         # compilation et tests
./gradlew bootRun       # application sur http://localhost:8080
```

| Variable du `.env` | Rôle |
|--------------------|------|
| `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_PORT` | Connexion à PostgreSQL |
| `IA_FOURNISSEUR` | `faux` (démonstration) ou `openai` (format *Chat Completions*) |
| `IA_URL` | Adresse de l'API (OpenAI par défaut, `http://localhost:11434` pour Ollama) |
| `IA_MODELE`, `IA_CLE` | Modèle et clé (n'importe quel texte pour Ollama) |
| `LBA_API_KEY` | Clé de l'API La bonne alternance (sans clé, la recherche répond 503) |

Le guide complet (installation, arrêt, tests, résolution des problèmes courants) se trouve dans `DEVELOPPEMENT.md`.

**Ajouté dans la version 1.0.0** : pour tout lancer dans des conteneurs (base et application),
`docker compose --profile app up -d --build`.
