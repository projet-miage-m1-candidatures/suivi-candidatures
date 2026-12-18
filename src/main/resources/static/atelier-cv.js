// Atelier « Adapter mon CV » : atelier-cv.html?candidature=ID.
// On travaille sur une copie du CV liée à la candidature (le CV de base ne change pas) : la feuille se modifie
// sur place et s'enregistre seule ; à droite, le score de la dernière analyse et son plan d'action.
import { appelerApi } from "/api.js";
import { apiCandidatures, messageErreur } from "/candidatures-outils.js";
import { afficherCv, echapper, evaluerCv, normaliserContenu, reglages } from "/cv-rendu.js";
import { CHEVRON, barreReglages, basculerMenu, brancherReglages, fermerMenus } from "/reglages-apercu.js";
import { brancherFeuille, ecrireChemin, LIGNE, lireChemin, placerCurseur } from "/feuille-modifiable.js";
import { dessinerPages, LARGEUR_PAGE } from "/pages-cv.js";
import { creerAnalyse, demandeDeRelance, NIVEAUX } from "/analyse-api.js";
import { proposerAmeliorationsEnArrierePlan, proposerPourExigence, reformulerProposition } from "/cv-api.js";
import { resteARemplir, synchroniser } from "/proposition-ia.js";
import { changerPhoto, supprimerPhoto } from "/photo-cv.js";

const $ = selecteur => document.querySelector(selecteur);
const id = new URLSearchParams(location.search).get("candidature");
const article = $("[data-feuille] article");
const normaliser = texte => (texte ?? "").normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().trim();
const COULEURS_NIVEAU = { PRET: "#3a9a6a", A_RENFORCER: "#e09a12", A_RETRAVAILLER: "#c2364a" };
const PRIORITES = { HAUTE: "Priorité haute", MOYENNE: "Priorité moyenne", BASSE: "Priorité basse" };
// Champs que l'IA sait rédiger à partir d'une réponse (AmeliorationsCv.Champ) : seules destinations proposées.
const CHAMP_IA = /^(profil|experiences\.\d+\.(description|realisations\.\d+)|projets\.\d+\.description)$/;

let candidature;
let rapport = null; // dernière analyse de la candidature
let cv = null;      // la copie adaptée
let reference = null; // analyse du CV de base : l'« avant » de la comparaison (null s'il n'y en a pas)
let base = null;      // CV de base dans son état actuel (null s'il a été supprimé)
let vue = "adapte";   // feuille affichée : « adapte » (modifiable) ou « base » (lecture seule)

function creer(balise, classe, texte) {
	const element = document.createElement(balise);
	if (classe) element.className = classe;
	if (texte !== undefined) element.textContent = texte;
	return element;
}

function erreurPage(texte) {
	$("[data-erreur-page]").textContent = texte;
	$("[data-erreur-page]").hidden = false;
	$("main").removeAttribute("aria-busy");
}

let minuteurNotification;
function notifier(texte) {
	const zone = $("[data-notification]");
	zone.textContent = texte;
	zone.hidden = false;
	clearTimeout(minuteurNotification);
	minuteurNotification = setTimeout(() => { zone.hidden = true; }, 4000);
}

async function lireJson(chemin) {
	const reponse = await appelerApi("GET", chemin);
	return reponse.ok && reponse.status !== 204 ? reponse.json() : null;
}

// ---------- Contenu : lecture et écriture par chemin (« experiences.0.realisations.2 ») ----------

const valeur = chemin => lireChemin(cv.contenu, chemin);
const ecrire = (chemin, texte) => ecrireChemin(cv.contenu, chemin, texte);
// Texte actuel d'un champ, comme le serveur l'envoie : une liste de compétences devient « SQL, Python ».
const texteActuel = chemin => { const v = valeur(chemin); return Array.isArray(v) ? v.join(", ") : v ?? ""; };

// ---------- Feuille ----------

// ---------- Changements : ce qui diffère entre le CV de base et la copie ----------

// Textes du contenu par chemin ; une liste de compétences est comparée comme une ligne.
function aplatir(objet, prefixe = "", textes = new Map()) {
	for (const [cle, valeur] of Object.entries(objet ?? {})) {
		const chemin = prefixe ? `${prefixe}.${cle}` : cle;
		if (cle === "elements" && Array.isArray(valeur)) textes.set(chemin, valeur.join(", "));
		else if (typeof valeur === "string") textes.set(chemin, valeur.trim());
		else if (valeur && typeof valeur === "object") aplatir(valeur, chemin, textes);
	}
	return textes;
}

// Une ligne de liste (réalisation, savoir-être…) est cherchée dans toute sa liste : en insérer une ne marque pas les suivantes.
const cleComparaison = (chemin, texte) => LIGNE.test(chemin) ? `${chemin.replace(/\.\d+$/, "")}|${normaliser(texte)}` : `${chemin}|${normaliser(texte)}`;

/**
 * Chemins de « de » dont le texte n'existe pas (au même endroit) dans « vers ».
 * Avec une classe, chaque chemin reçoit aussi sa marque : seulement les mots changés (voir marquerMots).
 */
function differences(de, vers, classe) {
	const textesVers = aplatir(vers);
	const presents = new Set([...textesVers].map(([chemin, texte]) => cleComparaison(chemin, texte)));
	return new Map([...aplatir(de)].filter(([chemin, texte]) => texte && !presents.has(cleComparaison(chemin, texte)))
		.map(([chemin, texte]) => [chemin, classe && marquerMots(texte, textesVers.get(chemin), classe)]));
}

/**
 * Surligne les mots de « texte » absents de « autre » (plus longue sous-suite commune, mot à mot).
 * Renvoie la classe seule (toute la ligne) quand la ligne est nouvelle ou presque réécrite,
 * null quand aucun mot ne manque (par exemple dans le CV de base, après un simple ajout dans la copie).
 */
function marquerMots(texte, autre, classe) {
	const morceaux = texte.match(/\S+|\s+/g) ?? [];
	const mots = morceaux.filter(m => /\S/.test(m));
	const autres = (autre ?? "").match(/\S+/g) ?? [];
	const lcs = Array.from({ length: mots.length + 1 }, () => new Uint16Array(autres.length + 1));
	for (let i = mots.length - 1; i >= 0; i--) {
		for (let j = autres.length - 1; j >= 0; j--) {
			lcs[i][j] = mots[i] === autres[j] ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
		}
	}
	if (lcs[0][0] * 2 < mots.length) return classe;
	// Mots communs : on suit la table depuis le début.
	const communs = new Set();
	for (let i = 0, j = 0; i < mots.length && j < autres.length;) {
		if (mots[i] === autres[j]) { communs.add(i); i++; j++; }
		else if (lcs[i + 1][j] >= lcs[i][j + 1]) i++;
		else j++;
	}
	if (communs.size === mots.length) return null;
	// Les mots changés qui se suivent forment une seule marque, avec leurs espaces.
	let html = "", ouverte = false, indice = -1, espace = "";
	for (const morceau of morceaux) {
		if (!/\S/.test(morceau)) { espace += morceau; continue; }
		const change = !communs.has(++indice);
		if (change && !ouverte) { html += `${echapper(espace)}<mark class="${classe}">`; ouverte = true; }
		else if (!change && ouverte) { html += `</mark>${echapper(espace)}`; ouverte = false; }
		else html += echapper(espace);
		espace = "";
		html += echapper(morceau);
	}
	return { html: html + (ouverte ? "</mark>" : "") + echapper(espace) };
}

function afficherFeuille(focus) {
	const montrer = base && $("[data-montrer-changements]").checked;
	if (vue === "base" && base) {
		afficherCv(article, base, montrer ? differences(base.contenu, cv.contenu, "cv-retire") : null);
		article.setAttribute("aria-label", "CV de base, en lecture seule");
		resumerChangements();
		paginerFeuille();
		return;
	}
	afficherCv(article, cv, montrer ? differences(cv.contenu, base.contenu, "cv-modifie") : null, { editable: true });
	article.setAttribute("aria-label", "CV adapté à l'offre, modifiable");
	resumerChangements();
	paginerFeuille();
	placerCurseur(article, focus);
}

// Feuilles A4 séparées, coupées comme dans le PDF (même découpage que l'aperçu de Mon CV).
function paginerFeuille() {
	if (!article.offsetWidth) return; // atelier encore caché : on paginera à son affichage
	const pages = dessinerPages($("[data-feuille]"));
	const alerte = $("[data-alerte-page]");
	alerte.hidden = pages <= 1;
	alerte.textContent = `Votre CV tient sur ${pages} pages : le PDF aussi. Une seule page est l'idéal.`;
}
document.fonts?.ready.then(paginerFeuille);

// Saisie sur la feuille (module partagé avec Mon CV) : pendant la frappe, la feuille n'est pas redessinée
// (le curseur reste en place) ; les mots surlignés d'un champ sont recalculés quand on le quitte.
brancherFeuille(article, {
	contenu: () => cv.contenu,
	saisie: () => {
		planifier();
		resumerChangements();
		paginerFeuille(); // ajoute seulement des sauts entre les blocs : le curseur reste en place
	},
	structure: focus => {
		afficherFeuille(focus);
		planifier();
	},
});

article.addEventListener("focusout", evenement => {
	const champ = evenement.target.closest("[data-chemin]");
	if (!champ || vue === "base") return;
	afficherQualite();
	if (!base) return;
	const marque = $("[data-montrer-changements]").checked
		? differences(cv.contenu, base.contenu, "cv-modifie").get(champ.dataset.chemin) : null;
	champ.classList.toggle("cv-modifie", typeof marque === "string");
	const texte = valeur(champ.dataset.chemin) ?? "";
	champ.innerHTML = marque?.html ?? echapper(Array.isArray(texte) ? texte.join(", ") : texte);
	paginerFeuille();
});

function resumerChangements() {
	if (!base) return;
	const nombre = differences(cv.contenu, base.contenu).size;
	$("[data-resume-changements]").textContent = nombre
		? `${nombre} ligne${nombre > 1 ? "s" : ""} modifiée${nombre > 1 ? "s" : ""} ou ajoutée${nombre > 1 ? "s" : ""} par rapport au CV de base`
		: "Identique au CV de base pour l'instant";
}

function changerVue(nouvelle) {
	vue = nouvelle;
	document.querySelectorAll("[data-vue]").forEach(b => b.setAttribute("aria-pressed", String(b.dataset.vue === vue)));
	$(".bureau").classList.toggle("vue-base", vue === "base");
	afficherFeuille();
}
document.querySelectorAll("[data-vue]").forEach(b => b.addEventListener("click", () => changerVue(b.dataset.vue)));
$("[data-montrer-changements]").addEventListener("change", () => afficherFeuille());

// ---------- Enregistrement automatique ----------

let minuterie = null;
let enCours = Promise.resolve();
const enAttente = () => minuterie !== null;

// Comme Mon CV : « Sauvegarde automatique · 30 nov., 19:33 » une fois enregistré.
const HORODATAGE = new Intl.DateTimeFormat("fr-FR", { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });

function etatSauvegarde(classe, texte, date = new Date()) {
	const zone = $("[data-etat-sauvegarde]");
	zone.dataset.etat = { ok: "ok", ko: "erreur" }[classe] ?? "";
	zone.textContent = classe === "ok" ? `Sauvegarde automatique · ${HORODATAGE.format(date)}` : texte;
}

// ---------- Mise en forme : les mêmes menus que Mon CV ----------

function afficherReglages() {
	const valeurs = { ...reglages(cv), langue: cv.langue === "EN" ? "EN" : "FR" };
	$("[data-reglages]").innerHTML = barreReglages(["modele", "entete", "couleur", "police", "taille", "interligne", "langue"], valeurs);
}

// Changer de modèle garde la police et la couleur choisies, comme dans Mon CV.
brancherReglages($("[data-reglages]"), (cle, valeur) => {
	cv[cle] = valeur;
	afficherReglages();
	afficherFeuille();
	planifier();
});

// Photo de l'en-tête avec photo : enregistrée à part, tout de suite (photo-cv.js), comme dans Mon CV.
article.addEventListener("click", async evenement => {
	const bouton = evenement.target.closest("[data-photo], [data-retirer-photo]");
	if (!bouton) return;
	try {
		if (bouton.matches("[data-photo]")) {
			const photo = await changerPhoto(cv.id);
			if (!photo) return; // aucun fichier choisi
			cv.photo = photo;
		} else {
			await supprimerPhoto(cv.id);
			cv.photo = null;
		}
		afficherFeuille();
	} catch (erreur) {
		notifier(erreur.message || "La photo n'a pas pu être enregistrée. Réessayez.");
	}
});

function planifier() {
	etatSauvegarde("", "Modifications non enregistrées…");
	clearTimeout(minuterie);
	minuterie = setTimeout(enregistrer, 1000);
	afficherScore();
}

/** Enregistre ce qui est à l'écran ; les enregistrements passent les uns après les autres. */
function enregistrer() {
	clearTimeout(minuterie);
	minuterie = null;
	enCours = enCours.then(async () => {
		const { titre, langue, modele, police, couleur, taille, interligne, entete, contenu } = cv;
		try {
			const reponse = await appelerApi("PUT", `/api/v1/cv/${cv.id}`, { titre, langue, modele, police, couleur, taille, interligne, entete, contenu });
			if (!reponse.ok) throw new Error(await messageErreur(reponse, "Le CV n'a pas pu être enregistré."));
			// Ce qui a été tapé entre-temps reste prioritaire sur le contenu renvoyé.
			cv = { ...(await reponse.json()), contenu: cv.contenu };
			if (!enAttente()) etatSauvegarde("ok");
		} catch (probleme) {
			etatSauvegarde("ko", probleme.message || "Le CV n'a pas pu être enregistré. Réessayez.");
		}
	});
	return enCours;
}

// Les liens qui quittent l'atelier (y compris ceux du plan d'action) enregistrent d'abord.
document.addEventListener("click", async evenement => {
	const lien = evenement.target.closest("[data-retour], [data-pdf], [data-rapport], [data-editeur-complet], [data-mon-cv]");
	if (!lien || !enAttente()) return;
	evenement.preventDefault();
	await enregistrer();
	location.href = lien.href;
});
window.addEventListener("beforeunload", evenement => {
	if (enAttente()) evenement.preventDefault();
});

// ---------- Score ----------

function afficherScore() {
	const couleur = COULEURS_NIVEAU[rapport.niveau] ?? COULEURS_NIVEAU.A_RETRAVAILLER;
	const anneau = $("[data-anneau]");
	anneau.style.cssText = `--v:${rapport.score};--couleur:${couleur}`;
	anneau.setAttribute("aria-label", `Score ${rapport.score} sur 100`);
	$("[data-score]").textContent = rapport.score;
	const niveau = NIVEAUX[rapport.niveau] ?? NIVEAUX.A_RETRAVAILLER;
	$("[data-niveau]").className = `pastille ${niveau.classe}`;
	$("[data-niveau]").textContent = niveau.libelle;
	const evolution = $("[data-evolution]");
	const avant = comparable() ? reference.score : null;
	const ecart = avant === null ? 0 : rapport.score - avant;
	evolution.className = `evolution ${ecart > 0 ? "plus" : ecart < 0 ? "moins" : ""}`;
	evolution.hidden = avant === null;
	if (avant !== null) evolution.innerHTML = `<span>Par rapport au CV de base</span><b>${avant} → ${rapport.score} <span>(${signe(ecart)})</span></b>`;

	// Le score décrit le CV analysé : le CV de base, ou cette copie avant les dernières modifications.
	const dateAnalyse = new Date(rapport.dateCreation);
	const surLaCopie = rapport.cv.id === cv.id;
	const modifie = enAttente() || new Date(cv.dateModification) > dateAnalyse;
	const aJour = $("[data-a-jour]");
	aJour.hidden = surLaCopie && !modifie;
	aJour.textContent = surLaCopie
		? "Vous avez modifié le CV depuis cette analyse : relancez-la pour mesurer vos changements."
		: `Ce score est celui de votre CV de base « ${rapport.cv.titre} ». Relancez l'analyse pour noter cette copie.`;
}

async function relancer(bouton) {
	if (enAttente()) await enregistrer();
	await enCours;
	bouton.disabled = true;
	const libelle = bouton.textContent;
	bouton.textContent = "Analyse en cours… (quelques secondes)";
	try {
		rapport = await creerAnalyse({ ...demandeDeRelance(rapport), cvId: cv.id });
		afficherOutils();
		notifier(`Nouveau score : ${rapport.score} sur 100.`);
	} catch (probleme) {
		notifier(probleme.message || "L'analyse n'a pas pu être relancée.");
	} finally {
		bouton.disabled = false;
		bouton.textContent = libelle;
	}
}
$("[data-relancer]").addEventListener("click", evenement => relancer(evenement.currentTarget));

// ---------- Plan d'action ----------

const cleFaites = () => `atelier:${candidature.id}:faites`;
function faites() {
	try { return new Set(JSON.parse(localStorage.getItem(cleFaites()) ?? "[]")); } catch { return new Set(); }
}
function basculer(exigenceId, faite) {
	const ensemble = faites();
	if (faite) ensemble.add(exigenceId); else ensemble.delete(exigenceId);
	try { localStorage.setItem(cleFaites(), JSON.stringify([...ensemble])); } catch { /* reste coché jusqu'au rechargement */ }
}

const termes = exigence => [exigence.libelle, ...(exigence.termesOffre ?? []), ...(exigence.variantes ?? [])].map(normaliser).filter(t => t.length > 1);
const citent = exigence => [...article.querySelectorAll("[data-chemin]")]
	.filter(champ => termes(exigence).some(t => normaliser(champ.textContent).includes(t)));

// Une action à la fois ; la position reste la même quand le plan est redessiné (après une relance, par exemple).
// Le plan s'ouvre à la demande (« Adapter le CV »), comme « Améliorer le CV » : ouvrir l'atelier n'appelle pas l'IA.
let actionCourante = 0;
let planOuvert = false;

function montrerAction(position) {
	const lignes = [...$("[data-actions]").children];
	actionCourante = Math.max(0, Math.min(position, lignes.length - 1));
	lignes.forEach((li, i) => { li.hidden = i !== actionCourante; });
	$("[data-actions]").hidden = false;
	$("[data-fin-adaptation]").hidden = true;
	$("[data-terminer-adaptation]").hidden = lignes.length === 0;
	lignes[actionCourante]?.querySelectorAll(".champ-apres textarea").forEach(synchroniser);
	$("[data-sans-action]").hidden = lignes.length > 0;
	$("[data-plan-nav]").hidden = lignes.length < 2;
	$("[data-plan-position]").textContent = `${actionCourante + 1} / ${lignes.length}`;
	$("[data-plan-precedente]").disabled = actionCourante === 0;
	$("[data-plan-suivante]").disabled = actionCourante === lignes.length - 1;
	lignes[actionCourante]?.dispatchEvent(new Event("affichee")); // la proposition se prépare quand l'action est vue
}
$("[data-plan-precedente]").addEventListener("click", () => montrerAction(actionCourante - 1));
$("[data-plan-suivante]").addEventListener("click", () => montrerAction(actionCourante + 1));
$("[data-adapter]").addEventListener("click", () => { // à l'ouverture : la première action qui reste à faire
	planOuvert = true;
	$("[data-adapter]").parentElement.hidden = true;
	montrerAction([...$("[data-actions]").children].findIndex(li => !li.classList.contains("faite")));
});

// « Terminer » en bas d'un bloc masque ses propositions sans les traiter (« Plus rien à corriger » serait faux) ;
// « Reprendre » y revient là où on en était. Une relance de l'analyse affiche le nouveau plan d'adaptation.
function brancherTerminer(bloc, caches, reprendre) {
	$(`[data-terminer-${bloc}]`).addEventListener("click", () => {
		for (const cache of [...caches, `[data-terminer-${bloc}]`]) $(cache).hidden = true;
		$(`[data-fin-${bloc}]`).hidden = false;
	});
	$(`[data-reprendre-${bloc}]`).addEventListener("click", reprendre);
}
brancherTerminer("adaptation", ["[data-actions]", "[data-plan-nav]"], () => montrerAction(actionCourante));

const ETATS = {
	MANQUANTE: { libelle: "Absent du CV", classe: "etat-manquante" },
	PARTIELLE: { libelle: "Cité sans preuve", classe: "etat-partielle" },
};

// Deux actions de plus, tirées du détail du score : l'intitulé du poste et les résultats chiffrés. Chacune porte une
// pseudo-exigence (id, libellé, mot attendu) pour suivre le même chemin que les exigences de l'offre.
function actionsDuScore() {
	const manque = code => {
		const critere = rapport.detailScore?.find(c => c.code === code);
		return critere && critere.poids > 0 ? critere.poids - critere.points : 0;
	};
	const liste = [];
	// Sans mention de genre (« H/F », « (m/f/d) »), marque inclusive (« (e) », « ·e ») ni tiret isolé, comme le serveur
	// (AccordDeGenre) : « Chargé(e) de clientèle - Lyon H/F » → « Chargé de clientèle Lyon ». L'IA l'accorde ensuite au titre.
	const intitule = rapport.offre?.intitule
		?.replace(/\(?(?<![\p{L}\p{N}])[HFMWXD](?:\s*\/\s*[HFMWXD]){1,2}(?![\p{L}\p{N}])\)?/giu, " ")
		.replace(/\s\((?:e|es|ne|nes|le|les|se|ses|ère|ères|euse|euses|rice|trice)\)/giu, "")
		.replace(/(?<=\p{L})(?:\(\p{L}{1,4}\)|·\p{L}{1,4})/gu, "")
		.replace(/\s+[-–—|]\s+/g, " ").replace(/\s+/g, " ").trim();
	if (intitule && manque("INTITULE") > 0) {
		liste.push({
			action: { exigenceId: "intitule", titre: "Reprendre l'intitulé de l'offre", priorite: "HAUTE", gain: manque("INTITULE"),
				detail: "Les recruteurs et les logiciels de tri filtrent d'abord sur l'intitulé : reprenez celui de l'offre dans le poste visé, s'il vous correspond." },
			exigence: { id: "intitule", libelle: `Intitulé de l'offre : ${intitule}`, termesAbsents: [intitule], chemins: ["identite.titre"] },
		});
	}
	if (manque("RESULTATS") > 0) {
		liste.push({
			action: { exigenceId: "resultats", titre: "Chiffrer vos résultats", priorite: "MOYENNE", gain: manque("RESULTATS"), jusqua: true,
				detail: "Un chiffre rend une réalisation crédible. Une réalisation à la fois : remplacez [nombre] par votre vraie valeur, ou refusez si vous ne la connaissez pas." },
			exigence: { id: "resultats", libelle: "Résultats mesurables" },
			chiffres: true,
		});
	}
	return liste;
}

function afficherPlan() {
	const deja = faites();
	const exigences = new Map(rapport.exigences.map(e => [e.id, e]));
	const elements = [...rapport.actions.filter(a => exigences.has(a.exigenceId))
		.map(action => ({ action, exigence: exigences.get(action.exigenceId) })), ...actionsDuScore()]
		.sort((a, b) => b.action.gain - a.action.gain); // le plus rentable d'abord (tri stable)

	$("[data-actions]").replaceChildren(...elements.map(({ action, exigence, chiffres }) => {
		const faite = deja.has(exigence.id);
		const li = creer("li", faite ? "faite" : "");
		// Acceptée ou refusée, l'action est traitée ; « Revoir » la rouvre avec une proposition.
		const etatTraitee = creer("p", "traitee", "✓ Traitée · ");
		const revoir = creer("button", "lien", "Revoir");
		revoir.type = "button";
		etatTraitee.append(revoir);
		etatTraitee.hidden = !faite;
		const estFaite = () => li.classList.contains("faite");
		const marquerFaite = oui => { basculer(exigence.id, oui); li.classList.toggle("faite", oui); etatTraitee.hidden = !oui; };

		const corps = creer("div", "action-corps");
		const tete = creer("div", "action-tete");
		tete.append(creer("strong", "", action.titre));
		if (action.gain > 0) tete.append(creer("span", "gain", `${action.jusqua ? "jusqu'à " : ""}+${action.gain} pt${action.gain > 1 ? "s" : ""}`));
		const pastilles = creer("div", "pastilles");
		const etat = ETATS[exigence.statut];
		if (etat) pastilles.append(creer("span", `pastille ${etat.classe}`, etat.libelle));
		pastilles.append(creer("span", `pastille priorite-${action.priorite}`, PRIORITES[action.priorite] ?? ""));
		corps.append(tete, pastilles);
		if (action.detail) corps.append(creer("p", "", action.detail));
		const absents = exigence.termesAbsents ?? [];
		if (absents.length) {
			const mots = creer("div", "mots", "Mot exact attendu :");
			for (const terme of absents) {
				const mot = creer("button", "mot", terme);
				mot.type = "button";
				mot.title = "Copier ce mot";
				mot.addEventListener("click", () => navigator.clipboard?.writeText(terme)
					.then(() => notifier(`« ${terme} » copié : collez-le là où vous le prouvez.`))
					.catch(() => notifier(terme)));
				mots.append(mot);
			}
			corps.append(mots);
		}

		const zone = creer("div", "zone-proposition");
		// Acceptée ou refusée, l'action est traitée : on passe à la suivante.
		const traitee = () => { marquerFaite(true); montrerAction(actionCourante + 1); };
		const fait = FAITS_DU_PARCOURS[exigence.categorie];
		// Une expérience de domaine (« expérience en administratif », « 2 ans en comptabilité ») se nomme dans une
		// expérience qui en relève déjà : ses dates comptent alors pour la durée. Une durée seule (« 3 ans
		// d'expérience », sans terme), ou une analyse antérieure qui ne la distingue pas (duree absente), garde le lien.
		const domaine = exigence.categorie === "EXPERIENCE"
			&& (exigence.duree === false || exigence.duree === true && (exigence.termesOffre?.length ?? 0) > 0);
		const proposition = chiffres ? propositionChiffres(zone, traitee)
			: fait && !domaine ? faitDuParcours(fait, zone, traitee)
			: propositionPourAction(action, exigence, zone, traitee, () => {
				traitee();
				notifier("D'accord : on n'ajoute au CV que ce que vous avez vraiment fait.");
			}, domaine);
		li.addEventListener("affichee", () => { if (!estFaite()) proposition.preparer(); });
		revoir.addEventListener("click", () => { marquerFaite(false); proposition.preparer(); });

		corps.append(etatTraitee, zone);
		li.append(corps);
		return li;
	}));
	if (planOuvert) {
		montrerAction(actionCourante);
	} else { // fermé : le bouton, ou rien à faire
		$("[data-adapter]").parentElement.hidden = elements.length === 0;
		$("[data-sans-action]").hidden = elements.length > 0;
	}
}

// La proposition d'une action : d'abord la réécriture prête du rapport d'analyse (instantanée), sinon celle de l'IA,
// demandée une seule fois, quand l'action s'affiche. Refusée, on peut en demander une autre.
const propositionsIa = new Map(); // exigence (libellé) → proposition reçue, pour ne pas redemander en changeant d'action
// Lignes déjà prises pour cette offre : acceptées pendant la séance ou visées par la proposition d'une autre exigence.
// Elles passent après les autres, pour répartir les compétences dans tout le CV, mais restent proposées : l'IA en
// choisissait une quand même (refus du serveur), et une ligne déjà riche est parfois la seule qui convient. Les termes
// acceptés pendant la séance (« aGarder ») ne disparaissent pas d'une ligne réécrite : le serveur le vérifie. (L'écart
// avec le CV de base ne dit rien : « Améliorer le CV » réécrit souvent toutes les lignes.)
const lignesEnrichies = new Set();
const termesAjoutes = new Set();
function cheminsPour(exigence) {
	const prises = new Set([...lignesEnrichies,
		...[...propositionsIa].filter(([libelle]) => libelle !== exigence.libelle).map(([, p]) => p.chemin)]);
	// Seuls les termes exacts de l'offre comptent ici : une variante large (« données ») citerait presque toutes les lignes.
	const exacts = [exigence.libelle, ...(exigence.termesOffre ?? [])].map(normaliser).filter(t => t.length > 1);
	const citantes = new Set([...article.querySelectorAll("[data-chemin]")]
		.filter(champ => exacts.some(t => normaliser(champ.textContent).includes(t))).map(champ => champ.dataset.chemin));
	const toutes = destinations(exigence).map(d => d.chemin);
	const libres = toutes.filter(chemin => !prises.has(chemin) || citantes.has(chemin));
	return [...libres, ...toutes.filter(chemin => !libres.includes(chemin))].slice(0, 40);
}

// Les termes qu'une ligne réécrite ne doit pas perdre : ceux acceptés pendant la séance, et ceux qui prouvent déjà une
// autre exigence de l'offre (« gestion administrative » perdue en réécrivant la ligne pour « réglementation sociale »).
// Seuls ceux que le CV contient comptent ; le serveur vérifie ceux de la ligne choisie.
function termesAGarder(exigence) {
	const texteCv = normaliser(JSON.stringify(cv.contenu));
	const autres = (rapport.exigences ?? []).filter(e => e.libelle !== exigence.libelle)
		.flatMap(e => [...(e.termesOffre ?? []), ...(e.variantes ?? [])]);
	return [...new Set([...termesAjoutes, ...autres])]
		.filter(terme => terme && terme.length <= 100 && texteCv.includes(normaliser(terme))).slice(0, 40);
}

function reecriturePour(exigence) {
	const libelle = normaliser(exigence.libelle);
	return (rapport.reecritures ?? []).find(r => CHAMP_IA.test(r.chemin)
		&& (r.exigences ?? []).some(e => normaliser(e) === libelle) && texteActuel(r.chemin) === r.avant);
}

// Les phrases de l'offre qui citent l'un des termes : l'IA y lit à quoi sert le terme dans le poste.
function extraitOffre(termesCherches) {
	const cherches = termesCherches.map(normaliser).filter(Boolean);
	const phrases = (rapport.offre?.texte ?? "").split(/(?<=[.!?;])\s+|\n+/).map(p => p.trim()).filter(Boolean);
	let extrait = "";
	for (const phrase of phrases.filter(p => cherches.some(t => normaliser(p).includes(t)))) {
		const suite = extrait ? `${extrait} ${phrase}` : phrase.slice(0, 600); // le serveur accepte 600 caractères
		if (suite.length > 600) break;
		extrait = suite;
	}
	return extrait;
}

// Une expérience de domaine : seules les lignes déjà écrites d'une expérience peuvent la nommer.
const LIGNE_EXPERIENCE = /^experiences\.\d+\.(?:description|realisations\.\d+)$/;
const AUCUNE_EXPERIENCE_DU_DOMAINE = { etape: 2, texte: "Aucune de vos expériences ne relève de ce domaine. Si vous en avez une, ajoutez-la dans vos expériences ; sinon, misez sur vos autres atouts." };

function propositionPourAction(action, exigence, zone, quandAccepte, quandRefuse, domaine = false) {
	let enDemande = false;
	let affichee = null; // la proposition montrée, pour savoir si le CV a changé depuis
	const perimee = proposition => texteActuel(proposition.chemin) !== proposition.avant;
	const montrer = proposition => {
		affichee = proposition;
		zone.replaceChildren(carteProposition(proposition, {
			autre: () => { propositionsIa.delete(exigence.libelle); demanderIa(); },
			quandAccepte: () => {
				lignesEnrichies.add(proposition.chemin);
				[...(exigence.termesOffre ?? []), ...(exigence.variantes ?? [])] // les termes, pas le libellé
					.filter(terme => terme && terme.length <= 100 && normaliser(proposition.apres).includes(normaliser(terme)))
					.forEach(terme => termesAjoutes.add(terme));
				propositionsIa.delete(exigence.libelle);
				zone.replaceChildren();
				quandAccepte();
			},
			quandRefuse: () => { propositionsIa.delete(exigence.libelle); zone.replaceChildren(); quandRefuse(); },
		}));
	};

	async function demanderIa() {
		if (enDemande) return;
		enDemande = true;
		zone.replaceChildren(creer("p", "aide-attente", "✦ L'IA prépare une proposition à partir de votre CV… (quelques secondes)"));
		try {
			if (enAttente()) enregistrer();
			await enCours; // l'IA lit le CV enregistré
			const termes = (exigence.termesAbsents?.length ? exigence.termesAbsents : exigence.termesOffre ?? []).slice(0, 8);
			// Le domaine se nomme dans l'expérience qui en relève, même si une autre exigence a déjà enrichi ses lignes.
			const chemins = domaine ? destinations(exigence).map(d => d.chemin)
				.filter(chemin => LIGNE_EXPERIENCE.test(chemin) && texteActuel(chemin).trim()).slice(0, 40)
				: cheminsPour(exigence);
			const proposition = chemins.length ? await proposerPourExigence(cv.id, {
				libelle: exigence.libelle,
				termes: termes.length ? termes : [exigence.libelle],
				conseil: action.detail?.slice(0, 300),
				contexte: extraitOffre(termes.length ? termes : [exigence.libelle]),
				chemins,
				variantes: (exigence.variantes ?? []).slice(0, 8), // dont la traduction, pour un CV dans l'autre langue
				experienceDeDomaine: domaine,
				aGarder: termesAGarder(exigence),
			}) : undefined;
			if (!proposition) { // 204 : aucune expérience du CV ne relève de ce domaine
				faitDuParcours(AUCUNE_EXPERIENCE_DU_DOMAINE, zone, quandAccepte).preparer();
				return;
			}
			propositionsIa.set(exigence.libelle, proposition);
			montrer(proposition);
		} catch (probleme) {
			const reessayer = creer("button", "lien", "Réessayer");
			reessayer.type = "button";
			reessayer.addEventListener("click", () => demanderIa());
			zone.replaceChildren(creer("p", "erreur", probleme.message || "L'IA n'a pas pu proposer de texte."), reessayer);
		} finally {
			enDemande = false;
		}
	}

	return {
		// Une autre action a pu modifier la même ligne : une proposition périmée est redemandée, sans message d'erreur.
		preparer() {
			if (enDemande || (zone.childElementCount && !(affichee && perimee(affichee)))) return; // à jour, ou en cours
			affichee = null;
			zone.replaceChildren();
			const deja = propositionsIa.get(exigence.libelle);
			// La réécriture du rapport ne cite pas de preuve : pas pour une expérience de domaine.
			const prete = deja && !perimee(deja) ? deja : domaine ? null : reecriturePour(exigence);
			if (prete) montrer(prete);
			else demanderIa();
		},
	};
}

// Une durée d'expérience, un diplôme ou une langue sont des faits du parcours : aucune phrase ne les prouve, et l'IA
// en inventait (un secteur dans un poste qui n'y était pas, « mon parcours ne justifie pas encore… » dans le résumé).
// Pas de proposition : le lien vers la section de Mon CV qui porte ce fait (étapes de creer-cv.html). Une expérience
// de domaine, avec ou sans durée, passe par l'IA, limitée aux expériences qui en relèvent déjà (propositionPourAction).
const FAITS_DU_PARCOURS = {
	EXPERIENCE: { etape: 2, texte: "Une expérience se prouve par vos postes et leurs dates, pas par une phrase ajoutée. Si vous l'avez, vérifiez qu'elle figure dans vos expériences ; sinon, misez sur vos autres atouts." },
	FORMATION: { etape: 4, texte: "Un diplôme se prouve dans la section Formation : si vous l'avez, indiquez son intitulé exact." },
	LANGUE: { etape: 6, texte: "Une langue se prouve dans la section Langues : si vous la parlez, indiquez votre niveau (B2, C1…)." },
};

function faitDuParcours(fait, zone, quandTraitee) {
	return {
		preparer() {
			const lien = creer("a", "lien", "Corriger dans Mon CV");
			lien.href = `creer-cv.html?${new URLSearchParams({ id: cv.id, candidature: candidature.id, etape: fait.etape })}`;
			lien.dataset.monCv = ""; // enregistre d'abord (écouteur des liens qui quittent l'atelier)
			const noter = creer("button", "lien", "Marquer comme traitée");
			noter.type = "button";
			noter.addEventListener("click", quandTraitee);
			const liens = creer("div", "liens-action");
			liens.append(lien, noter);
			zone.replaceChildren(creer("p", "aide-info", fait.texte), liens);
		},
	};
}

// « Chiffrer vos résultats » : une réalisation (ou une description de projet) sans chiffre à la fois. L'IA propose une
// version avec [nombre] ; acceptée ou refusée, on passe à la suivante, jusqu'à la dernière.
// Un nombre isolé compte, sauf une année (« 2026 ») ou un niveau collé à des lettres (« M1 », « bac+5 »).
const chiffree = texte => [...texte.matchAll(/(?<![\p{L}\p{N}+])\p{N}+/gu)].some(([n]) => !/^(19[5-9]\d|20\d\d)$/.test(n));

function propositionChiffres(zone, quandTermine) {
	const vues = new Set(); // chemins déjà proposés pendant cette visite
	let enDemande = false;
	const restantes = () => [
		...cv.contenu.experiences.flatMap((e, i) => e.realisations.map((texte, j) => ({ chemin: `experiences.${i}.realisations.${j}`, texte }))),
		...cv.contenu.projets.map((p, i) => ({ chemin: `projets.${i}.description`, texte: p.description ?? "" })),
	].filter(r => r.texte.trim() && !chiffree(r.texte) && !vues.has(r.chemin));

	async function suivante() {
		const unite = restantes()[0];
		if (!unite) {
			zone.replaceChildren();
			return quandTermine();
		}
		enDemande = true;
		zone.replaceChildren(creer("p", "aide-attente", "✦ L'IA cherche le chiffre à mettre en avant… (quelques secondes)"));
		try {
			if (enAttente()) enregistrer();
			await enCours; // le serveur vérifie le texte actuel sur le CV enregistré
			const version = await reformulerProposition(cv.id, { chemin: unite.chemin, avant: unite.texte, apres: unite.texte }, "CHIFFRER");
			const passer = () => { vues.add(unite.chemin); suivante(); };
			// Texte rendu tel quel : rien ne se compte dans cette ligne (encaissement, réunion…), on passe sans rien demander.
			if (version.apres.trim() === unite.texte.trim()) return passer();
			// Où on en est : sans compteur, la suite des lignes (toujours « 10 / 10 ») ressemble à une boucle.
			const compteur = creer("p", "petit-texte", `Ligne ${vues.size + 1} sur ${vues.size + restantes().length} à chiffrer`);
			zone.replaceChildren(compteur, carteProposition({ chemin: unite.chemin, avant: unite.texte, apres: version.apres, raison: version.raison },
				{ quandAccepte: passer, quandRefuse: passer }));
		} catch (probleme) {
			const reessayer = creer("button", "lien", "Réessayer");
			reessayer.type = "button";
			reessayer.addEventListener("click", () => suivante());
			const passer = creer("button", "lien", "Passer à la suivante");
			passer.type = "button";
			passer.addEventListener("click", () => { vues.add(unite.chemin); suivante(); });
			zone.replaceChildren(creer("p", "erreur", probleme.message || "L'IA n'a pas pu proposer de chiffre."), reessayer, passer);
		} finally {
			enDemande = false;
		}
	}

	return {
		preparer() {
			if (zone.childElementCount || enDemande) return;
			suivante();
		},
	};
}

// Bloc « Améliorer le CV » : les conseils de qualité de Mon CV (mêmes règles), recalculés quand on quitte un champ.
function afficherQualite() {
	const zone = $("[data-qualite]");
	const monCv = etape => `creer-cv.html?${new URLSearchParams({ id: cv.id, candidature: candidature.id, etape })}`;
	const conseils = evaluerCv(cv.contenu).aCompleter.map(c => ({ texte: c.texte, href: monCv(c.etape) }));
	zone.replaceChildren(...conseils.map(conseil => {
		const li = creer("li", "qualite");
		const corps = creer("div", "action-corps");
		corps.append(creer("span", "pastille discrete", "Qualité du CV"), creer("p", "", conseil.texte));
		const liens = creer("div", "liens-action");
		if (conseil.href) {
			const lien = creer("a", "lien", "Corriger dans Mon CV");
			lien.href = conseil.href;
			lien.dataset.monCv = "";
			liens.append(lien);
		} else {
			const bouton = creer("button", "lien", "Changer de modèle");
			bouton.type = "button";
			// Le clic ne doit pas atteindre le document, qui fermerait aussitôt le menu.
			bouton.addEventListener("click", evenement => {
				evenement.stopPropagation();
				const menu = $(`[data-reglages] [data-menu="${conseil.menu}"]`);
				menu.scrollIntoView({ behavior: "smooth", block: "center" });
				basculerMenu(menu);
			});
			liens.append(bouton);
		}
		corps.append(liens);
		li.append(corps);
		return li;
	}));
	zone.hidden = !conseils.length;
}

// Où écrire : d'abord les lignes qui citent déjà l'exigence (on les renforce), puis une nouvelle réalisation
// dans chaque expérience, la description de chaque projet, le résumé.
function destinations(exigence) {
	if (exigence.chemins) return exigence.chemins.map(chemin => ({ chemin }));
	const court = texte => texte.length > 50 ? `${texte.slice(0, 50)}…` : texte;
	const options = citent(exigence).filter(champ => CHAMP_IA.test(champ.dataset.chemin) && champ.textContent.trim())
		.map(champ => ({ chemin: champ.dataset.chemin, libelle: `Renforcer « ${court(champ.textContent.trim())} »` }));
	// Puis toutes les lignes rédigées de chaque expérience et de chaque projet : l'IA choisit celle où le terme
	// s'intègre le mieux, pas seulement une description de projet.
	const c = cv.contenu;
	c.experiences.forEach((e, i) => {
		const nom = [e.poste, e.entreprise].filter(Boolean).join(" — ") || `expérience ${i + 1}`;
		if (e.description?.trim()) options.push({ chemin: `experiences.${i}.description`, libelle: `Description · ${nom}` });
		e.realisations.forEach((r, j) => { if (r.trim()) options.push({ chemin: `experiences.${i}.realisations.${j}`, libelle: `Réalisation · ${nom}` }); });
		options.push({ chemin: `experiences.${i}.realisations.${e.realisations.length}`, libelle: `Nouvelle réalisation · ${nom}` });
	});
	c.projets.forEach((p, i) => options.push({ chemin: `projets.${i}.description`, libelle: `Description du projet · ${p.titre || `projet ${i + 1}`}` }));
	options.push({ chemin: "profil", libelle: "Résumé du profil" });
	return options.filter((o, i) => options.findIndex(x => x.chemin === o.chemin) === i);
}

// L'IA peut citer un chemin du contenu (« experiences.0.realisations.2 ») : on le dit en mots.
function enMots(texte) {
	const c = cv.contenu;
	const nom = (liste, i, cle) => c[liste]?.[i]?.[cle] ? `« ${c[liste][i][cle]} »` : `n° ${Number(i) + 1}`;
	return (texte ?? "").replace(/\b(experiences|projets|formations)\.(\d+)\.(realisations|points|description|poste)(?:\.\d+)?(?:\.texte)?\b/g,
		(tout, liste, i, champ) => {
			if (liste === "experiences") return champ === "realisations" ? `une réalisation de l'expérience ${nom(liste, i, "poste")}`
				: `la description de l'expérience ${nom(liste, i, "poste")}`;
			if (liste === "projets") return `la description du projet ${nom(liste, i, "titre")}`;
			return `la formation ${nom(liste, i, "diplome")}`;
		});
}

// Une zone de saisie grandit avec son texte.
// ---------- Une proposition : avant / après, à accepter, modifier, reformuler ou refuser ----------

/**
 * proposition : { chemin, avant, apres, raison, preuve? } ; avant vide = nouvelle ligne ; preuve : le passage de
 * l'expérience qui relève déjà du domaine demandé.
 * autre : remplace « Reformuler » par « Autre proposition » (une exigence de l'offre : la reformulation générale
 * ne connaît pas le terme exact à garder).
 */
function carteProposition(proposition, { lieu, autre, quandAccepte = () => {}, quandRefuse = () => {} } = {}) {
	const { chemin, avant } = proposition;
	const nouvelle = avant === "";
	const carte = creer("article", "proposition");
	const enTete = creer("div", "lieu");
	enTete.append(creer("span", "", lieu ?? libelleChamp(chemin)));

	const actuel = creer("div", nouvelle ? "version avant vide" : "version avant");
	actuel.append(creer("small", "", nouvelle ? "Nouvelle ligne dans votre CV" : "Maintenant dans votre CV"),
		creer("p", "", nouvelle ? emplacement(chemin) : avant));
	const texteApres = creer("textarea");
	Object.assign(texteApres, { rows: 2, value: proposition.apres });
	texteApres.setAttribute("aria-label", "Proposition, modifiable");
	const calque = creer("div", "champ-apres-calque");
	calque.setAttribute("aria-hidden", "true");
	const champApres = creer("div", "champ-apres");
	champApres.append(calque, texteApres);
	const propose = creer("div", "version apres");
	propose.append(creer("small", "", "Proposition · modifiable"), champApres);

	const raison = creer("p", "raison", enMots(proposition.raison));
	raison.hidden = !proposition.raison;
	const aRemplir = creer("p", "consigne-trous", autre ? "Remplacez les passages surlignés en jaune par vos vrais chiffres, ou retirez-les."
		: "Remplacez les passages surlignés en jaune par vos vrais chiffres, ou choisissez Reformuler › Sans chiffre.");
	let sansChiffre = null; // option du menu, visible seulement s'il reste un [nombre]
	const message = creer("p", "erreur");
	message.hidden = true;
	// Accepter, Reformuler (menu Plus court / Autre version) ou Autre proposition, puis le lien Refuser au bord droit.
	const accepter = creer("button", "bouton bouton-vert", "Accepter");
	const refuser = creer("button", "lien lien-refuser", "Refuser");
	const reformuler = creer("button", "bouton bouton-reformuler");
	const libelleReformuler = () => { reformuler.innerHTML = autre ? "Autre proposition" : `Reformuler${CHEVRON}`; };
	libelleReformuler();
	for (const bouton of [accepter, refuser, reformuler]) bouton.type = "button";
	const choix = creer("div", "choix");
	if (autre) {
		reformuler.addEventListener("click", autre);
		choix.append(accepter, reformuler, refuser);
	} else {
		Object.assign(reformuler.dataset, { menu: "reformuler" });
		reformuler.setAttribute("aria-haspopup", "true");
		reformuler.setAttribute("aria-expanded", "false");
		reformuler.addEventListener("click", () => basculerMenu(reformuler));
		const menu = creer("div", "menu-reglage");
		menu.setAttribute("role", "menu");
		menu.setAttribute("aria-label", "Demander une autre version");
		menu.hidden = true;
		for (const [consigne, texte, aide] of [["PLUS_COURT", "Plus court", "Mêmes faits, en moins de mots."],
			["AUTRE_VERSION", "Autre version", "Une autre tournure, même sens."],
			["SANS_CHIFFRE", "Sans chiffre", "Si vous ne connaissez pas le chiffre."]]) {
			const option = creer("button", "", texte);
			option.type = "button";
			option.setAttribute("role", "menuitem");
			option.append(creer("span", "", aide));
			option.addEventListener("click", () => { fermerMenus(); demanderVersion(consigne); });
			menu.append(option);
			if (consigne === "SANS_CHIFFRE") sansChiffre = option;
		}
		const reglage = creer("div", "reglage reformuler");
		reglage.append(reformuler, menu);
		choix.append(accepter, reglage, refuser);
	}

	const verifier = () => {
		synchroniser(texteApres);
		const reste = resteARemplir(texteApres.value);
		aRemplir.hidden = !reste;
		if (sansChiffre) sansChiffre.hidden = !/\[nombre\]/i.test(texteApres.value);
		accepter.disabled = reste || !texteApres.value.trim();
	};
	texteApres.addEventListener("input", verifier);
	texteApres.addEventListener("scroll", () => { calque.scrollTop = texteApres.scrollTop; });

	accepter.addEventListener("click", () => {
		// Le CV a pu changer depuis la proposition : on n'écrase pas un texte modifié entre-temps.
		if (texteActuel(chemin) !== avant) {
			message.textContent = "Ce passage du CV a changé entre-temps : demandez une nouvelle proposition.";
			message.hidden = false;
			return;
		}
		ecrire(chemin, texteApres.value.trim());
		afficherFeuille();
		const champ = article.querySelector(`[data-chemin="${chemin}"]`);
		champ?.classList.add("cv-ajoute");
		champ?.scrollIntoView({ behavior: "smooth", block: "center" });
		planifier();
		notifier("Ajouté au CV. Relancez l'analyse pour mesurer le gain.");
		quandAccepte();
	});

	async function demanderVersion(consigne) {
		reformuler.disabled = true;
		reformuler.textContent = "L'IA reformule…";
		message.hidden = true;
		try {
			if (enAttente()) enregistrer();
			await enCours; // le serveur vérifie le texte actuel du champ sur le CV enregistré
			const nouvelleVersion = await reformulerProposition(cv.id, { chemin, avant, apres: texteApres.value }, consigne);
			texteApres.value = nouvelleVersion.apres;
			raison.textContent = enMots(nouvelleVersion.raison);
			raison.hidden = !nouvelleVersion.raison;
			verifier();
		} catch (probleme) {
			message.textContent = probleme.message || "L'IA n'a pas pu reformuler. Réessayez.";
			message.hidden = false;
		} finally {
			reformuler.disabled = false;
			libelleReformuler();
		}
	}
	refuser.addEventListener("click", quandRefuse);

	const preuve = creer("p", "raison", proposition.preuve ? `Votre expérience mentionne déjà : « ${proposition.preuve} »` : "");
	preuve.hidden = !proposition.preuve || normaliser(proposition.preuve) === normaliser(avant); // déjà sous « Maintenant »
	carte.append(enTete, actuel, propose, raison, preuve, aRemplir, message, choix);
	requestAnimationFrame(verifier); // la hauteur se calcule une fois la carte affichée
	verifier();
	return carte;
}

// Où ira une nouvelle ligne, en mots.
function emplacement(chemin) {
	const options = new Map(cv.contenu.experiences.map((e, i) => [`experiences.${i}.realisations.${e.realisations.length}`,
		`Nouvelle réalisation · ${[e.poste, e.entreprise].filter(Boolean).join(" — ")}`]));
	const texte = options.get(chemin) ?? (chemin === "profil" ? "Résumé du profil" : enMots(chemin));
	return texte.charAt(0).toUpperCase() + texte.slice(1);
}

// ---------- Bloc « Améliorer le CV » : la relecture de Mes CV, appliquée à la copie de la candidature ----------

const LIBELLES_CHAMPS = [[/^identite\.titre$/, "Poste visé"], [/^profil$/, "Résumé du profil"], [/^competences\./, "Compétences"],
	[/^savoirEtre\./, "Savoir-être"], [/^centresInteret\./, "Centres d'intérêt"], [/^certifications\./, "Certification"],
	[/^langues\./, "Langue"], [/^projets\.\d+\.titre$/, "Titre de projet"], [/^formations\.\d+\.(diplome|etablissement)$/, "Formation"]];

function libelleChamp(chemin) {
	const connu = LIBELLES_CHAMPS.find(([motif]) => motif.test(chemin));
	const texte = connu ? connu[1] : enMots(chemin);
	return texte.charAt(0).toUpperCase() + texte.slice(1);
}

// Une seule passe « en un clic » : l'IA relit chaque champ, sans limite de nombre. Une proposition à la fois, avec
// des flèches, comme « Adapter à l'offre ». Le candidat les accepte ou les refuse une par une ; le bouton
// « Améliorer le CV » revient quand il n'en reste plus.
let ameliorations = []; // blocs encore à traiter, dans l'ordre
let ameliorationCourante = 0;
let ameliorationsRecues = 0;

async function ameliorer() {
	const bouton = $("[data-ameliorer]");
	const zone = $("[data-ameliorations]");
	bouton.disabled = true;
	$("[data-amelioration-nav]").hidden = true;
	zone.replaceChildren(creer("p", "aide-attente", "✦ L'IA relit tout votre CV… (jusqu'à une minute)"));
	try {
		if (enAttente()) enregistrer();
		await enCours; // l'IA relit le CV enregistré
		const { propositions = [] } = await proposerAmeliorationsEnArrierePlan(cv.id, { enUnClic: true, chiffres: true });
		afficherAmeliorations(propositions);
	} catch (probleme) {
		zone.replaceChildren(creer("p", "erreur", probleme.message || "L'IA n'a pas pu relire le CV. Réessayez."));
	} finally {
		bouton.disabled = false;
	}
}
$("[data-ameliorer]").addEventListener("click", ameliorer);

// Le poste visé dépend de l'offre : « Adapter à l'offre » le propose (« Reprendre l'intitulé de l'offre »).
// La relecture générale, partagée avec « En un clic » de Mon CV, ne le propose donc pas ici.
const HORS_RELECTURE = new Set(["identite.titre"]);

function afficherAmeliorations(propositions) {
	ameliorations = propositions.filter(proposition => !HORS_RELECTURE.has(proposition.chemin)).map(proposition => {
		const bloc = carteProposition(proposition, { quandAccepte: () => retirerAmelioration(bloc), quandRefuse: () => retirerAmelioration(bloc) });
		bloc.proposition = proposition;
		return bloc;
	});
	ameliorationCourante = 0;
	ameliorationsRecues = ameliorations.length;
	$("[data-ameliorations]").replaceChildren(...ameliorations);
	montrerAmelioration(0);
}

function montrerAmelioration(position) {
	const total = ameliorations.length;
	ameliorationCourante = Math.max(0, Math.min(position, total - 1));
	ameliorations.forEach((bloc, i) => { bloc.hidden = i !== ameliorationCourante; });
	$("[data-ameliorations]").hidden = false;
	$("[data-fin-amelioration]").hidden = true;
	$("[data-terminer-amelioration]").hidden = total === 0;
	ameliorations[ameliorationCourante]?.querySelectorAll(".champ-apres textarea").forEach(synchroniser);
	$("[data-amelioration-nav]").hidden = total < 2;
	$("[data-amelioration-position]").textContent = `${ameliorationCourante + 1} / ${total}`;
	$("[data-amelioration-precedente]").disabled = ameliorationCourante === 0;
	$("[data-amelioration-suivante]").disabled = ameliorationCourante === total - 1;
	$("[data-ameliorer]").parentElement.hidden = total > 0;
	if (!total) {
		$("[data-ameliorations]").replaceChildren(creer("p", "aide-info", ameliorationsRecues
			? "C'est fait. Relancez l'analyse pour mesurer le gain."
			: "Rien à améliorer : votre CV est déjà bien rédigé."));
	}
}
$("[data-amelioration-precedente]").addEventListener("click", () => montrerAmelioration(ameliorationCourante - 1));
$("[data-amelioration-suivante]").addEventListener("click", () => montrerAmelioration(ameliorationCourante + 1));
// Les propositions restantes attendent : le bouton « Améliorer le CV » ne revient qu'une fois toutes traitées.
brancherTerminer("amelioration", ["[data-ameliorations]", "[data-amelioration-nav]"], () => montrerAmelioration(ameliorationCourante));

// Acceptée ou refusée : la proposition disparaît, la suivante prend sa place.
function retirerAmelioration(bloc) {
	ameliorations = ameliorations.filter(b => b !== bloc);
	bloc.remove();
	montrerAmelioration(ameliorationCourante);
}

// ---------- Avant / après : l'analyse du CV de base face à celle de la copie ----------

const signe = n => `${n > 0 ? "+" : n < 0 ? "−" : ""}${Math.abs(n)}`;
const comparable = () => reference !== null && rapport.cv.id === cv.id && reference.id !== rapport.id;
// Mêmes couleurs que le niveau du score : rouge, jaune, vert.
const STATUTS = {
	MANQUANTE: { libelle: "Manquante", classe: "retravailler" },
	PARTIELLE: { libelle: "Partielle", classe: "renforcer" },
	PROUVEE: { libelle: "Prouvée", classe: "pret" },
};
// Les rapports enregistrés avant le renommage gardent « Atouts » : le titre vient d'ici.
const TITRES_CRITERE = { ATOUTS: "Compétences souhaitées" };

function afficherComparaison() {
	const carte = $("[data-carte-comparaison]");
	carte.hidden = !reference;
	if (!reference) return;
	const zone = $("[data-comparaison]");
	if (!comparable()) {
		zone.replaceChildren(creer("p", "petit-texte", "Relancez l'analyse sur ce CV adapté : vous verrez ici ce qu'il gagne face à votre CV de base, critère par critère."));
		return;
	}
	const ecart = rapport.score - reference.score;
	const score = creer("div", "cmp-score", `${reference.score} → ${rapport.score}`);
	score.append(creer("small", ecart > 0 ? "plus" : ecart < 0 ? "moins" : "", `${signe(ecart)} point${Math.abs(ecart) > 1 ? "s" : ""}`));

	// Points par critère ; un critère sans rien à évaluer d'un côté compte pour 0.
	const table = creer("div", "cmp-table");
	table.append(creer("span", "t", "Critère"), creer("span", "t n", "Avant"), creer("span", "t n", "Après"), creer("span", "t n", "Écart"));
	const avant = new Map((reference.detailScore ?? []).map(c => [c.code, c]));
	for (const critere of rapport.detailScore ?? []) {
		const ancien = avant.get(critere.code)?.points ?? 0;
		if (!critere.poids && !ancien) continue;
		const difference = critere.points - ancien;
		table.append(creer("span", "", TITRES_CRITERE[critere.code] ?? critere.libelle), creer("span", "n", String(ancien)), creer("span", "n", String(critere.points)),
			creer("span", `n ${difference > 0 ? "plus" : difference < 0 ? "moins" : ""}`, difference ? signe(difference) : "="));
	}

	// Exigences dont le statut a changé (même offre : même grille, mêmes libellés).
	const statuts = new Map(reference.exigences.map(e => [normaliser(e.libelle), e.statut]));
	const changees = rapport.exigences.filter(e => statuts.has(normaliser(e.libelle)) && statuts.get(normaliser(e.libelle)) !== e.statut);
	const liste = creer("ul", "cmp-exigences");
	for (const e of changees) {
		const pastille = statut => creer("span", `pastille ${(STATUTS[statut] ?? STATUTS.MANQUANTE).classe}`, (STATUTS[statut] ?? STATUTS.MANQUANTE).libelle);
		const evolution = creer("span", "cmp-statuts");
		evolution.append(pastille(statuts.get(normaliser(e.libelle))), creer("span", "", "→"), pastille(e.statut));
		const li = creer("li");
		li.append(creer("strong", "", e.libelle), evolution);
		liste.append(li);
	}
	zone.replaceChildren(score, table,
		...(changees.length ? [creer("p", "petit-texte", "Exigences qui ont changé :"), liste] : [creer("p", "petit-texte", "Aucune exigence n'a changé de statut.")]));
}

function afficherOutils() {
	afficherComparaison();
	afficherScore();
	afficherPlan();
	$("[data-rapport]").href = `rapport-analyse.html?id=${encodeURIComponent(rapport.id)}`;
}

// La feuille A4 remplit la largeur de sa colonne (zoom garde la saisie et les clics justes),
// jusqu'à 125 % sur grand écran pour rester lisible sans devenir énorme.
const ZOOM_MAX = 1.25;
const zoneFeuille = $(".feuille-zone");
let largeurZone = 0;
function ajusterFeuille() {
	const style = getComputedStyle(zoneFeuille); // la fenêtre qui défile a une marge sur les côtés
	const largeur = zoneFeuille.clientWidth - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight);
	if (largeur <= 0 || largeur === largeurZone) return;
	largeurZone = largeur;
	$("[data-feuille]").style.zoom = Math.min(ZOOM_MAX, largeurZone / LARGEUR_PAGE);
	paginerFeuille();
}
new ResizeObserver(ajusterFeuille).observe(zoneFeuille);

// ---------- Démarrage ----------

function sansAtelier(titre, texte, lien) {
	const zone = $("[data-vide]");
	zone.replaceChildren(creer("h2", "", titre), creer("p", "petit-texte", texte));
	if (lien) {
		const a = creer("a", "bouton bouton-bleu", lien.libelle);
		a.href = lien.href;
		zone.append(a);
	}
	zone.hidden = false;
	$("main").removeAttribute("aria-busy");
}

// La plus récente analyse de la candidature : même offre, ou même intitulé et même entreprise (comme le dossier).
let analyses = []; // résumés des analyses de la candidature, de la plus récente à la plus ancienne

async function chargerRapport() {
	const toutes = (await lireJson("/api/v1/analyses")) ?? [];
	const c = candidature;
	analyses = toutes.filter(a => c.offreId ? a.offreId === c.offreId
		: normaliser(a.intitule) === normaliser(c.intitule) && normaliser(a.entreprise) === normaliser(c.entreprise));
	return analyses.length ? lireJson(`/api/v1/analyses/${analyses[0].id}`) : null;
}

// L'« avant » : la dernière analyse du CV de base, sinon la dernière d'un autre CV que la copie.
async function chargerAvant() {
	const resume = analyses.find(a => cv.cvOrigineId && a.cvId === cv.cvOrigineId) ?? analyses.find(a => a.cvId !== cv.id);
	reference = !resume ? null : resume.id === rapport.id ? rapport : await lireJson(`/api/v1/analyses/${resume.id}`);
	base = cv.cvOrigineId ? await lireJson(`/api/v1/cv/${cv.cvOrigineId}`) : null;
	if (base) base.contenu = normaliserContenu(base.contenu);
}

// La copie existante, sinon une copie du CV analysé.
async function chargerCopie() {
	const existante = await lireJson(`${apiCandidatures}/${id}/cv`);
	if (existante || !rapport.cv.id) return existante;
	const reponse = await appelerApi("PUT", `${apiCandidatures}/${id}/cv`, { cvId: rapport.cv.id });
	if (!reponse.ok) throw new Error(await messageErreur(reponse, "La copie du CV n'a pas pu être créée."));
	return reponse.json();
}

async function demarrer() {
	if (!/^\d+$/.test(id ?? "")) return erreurPage("Aucune candidature indiquée. Ouvrez l'atelier depuis le dossier de la candidature.");
	try {
		const reponse = await appelerApi("GET", `${apiCandidatures}/${id}`);
		if (reponse.status === 401) return;
		if (!reponse.ok) return erreurPage(await messageErreur(reponse, "Impossible de charger la candidature pour le moment."));
		candidature = await reponse.json();
		const dossier = `candidature.html?id=${encodeURIComponent(candidature.id)}`;
		$("[data-lien-dossier]").href = dossier;
		$("[data-lien-dossier]").textContent = `${candidature.intitule} · ${candidature.entreprise}`;
		$("[data-retour]").href = dossier;
		document.title = `Adapter mon CV · ${candidature.intitule} · Suivi Candidatures`;

		rapport = await chargerRapport();
		if (!rapport) {
			return sansAtelier("Analysez d'abord votre CV face à l'offre",
				"L'atelier part du rapport d'analyse : il dit ce qui manque, et votre CV est copié pour cette offre.",
				{ libelle: "Analyser mon CV", href: candidature.offreId ? `analyser-cv.html?offre=${encodeURIComponent(candidature.offreId)}` : "analyser-cv.html" });
		}
		cv = await chargerCopie();
		if (!cv) {
			return sansAtelier("Le CV analysé a été supprimé",
				"Analysez un autre CV face à cette offre : l'atelier en fera une copie à adapter.",
				{ libelle: "Analyser un CV", href: "analyser-cv.html" });
		}
		await chargerAvant();
	} catch (probleme) {
		return erreurPage(probleme.message || "Le serveur ne répond pas. Vérifiez que l'application est lancée.");
	}
	cv.contenu = normaliserContenu(cv.contenu);
	$("[data-barre-vue]").hidden = !base;
	$("[data-sous-titre]").textContent = cv.cvOrigineId
		? `Copie « ${cv.titre} » : votre CV de base ne change pas.`
		: `CV « ${cv.titre} ».`;
	$("[data-pdf]").href = `/api/v1/cv/${encodeURIComponent(cv.id)}/pdf`;
	$("[data-editeur-complet]").href = `creer-cv.html?id=${encodeURIComponent(cv.id)}&candidature=${encodeURIComponent(candidature.id)}`;
	afficherFeuille();
	afficherOutils();
	afficherReglages();
	etatSauvegarde("ok", "", new Date(cv.dateModification));
	document.querySelectorAll("[data-atelier]").forEach(e => { e.hidden = false; });
	ajusterFeuille(); // la feuille est enfin mesurable : mise à l'échelle et découpage en pages
	$("main").removeAttribute("aria-busy");
	// Arrivée depuis le rapport, qui vient de créer la candidature en coulisse : on le dit une fois.
	if (sessionStorage.getItem("candidature-creee") === id) {
		sessionStorage.removeItem("candidature-creee");
		notifier("Candidature créée : vous la retrouvez dans Mes candidatures.");
	}
}
demarrer();
