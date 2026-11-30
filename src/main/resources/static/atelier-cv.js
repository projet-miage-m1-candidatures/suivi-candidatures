// Atelier « Adapter mon CV » : atelier-cv.html?candidature=ID.
// On travaille sur une copie du CV liée à la candidature (le CV de base ne change pas) : la feuille se modifie
// sur place et s'enregistre seule ; à droite, le score de la dernière analyse et son plan d'action.
import { appelerApi } from "/api.js";
import { apiCandidatures, messageErreur } from "/candidatures-outils.js";
import { afficherCv, normaliserContenu } from "/cv-rendu.js";
import { creerAnalyse, demandeDeRelance, NIVEAUX } from "/analyse-api.js";

const $ = selecteur => document.querySelector(selecteur);
const id = new URLSearchParams(location.search).get("candidature");
const article = $("[data-feuille] article");
const normaliser = texte => (texte ?? "").normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().trim();
const COULEURS_NIVEAU = { PRET: "#3a9a6a", A_RENFORCER: "#e09a12", A_RETRAVAILLER: "#c2364a" };
const PRIORITES = { HAUTE: "Priorité haute", MOYENNE: "Priorité moyenne", BASSE: "Priorité basse" };
// Listes dont chaque élément est une ligne de la feuille : Entrée en ajoute une, Effacer sur une ligne vide la retire.
const LIGNE = /^(experiences\.\d+\.realisations|savoirEtre|centresInteret)\.(\d+)$/;
const CHAMP_EXPERIENCE = /^(experiences\.\d+)\.(poste|entreprise|lieu|description)$/;

let candidature;
let rapport = null; // dernière analyse de la candidature
let cv = null;      // la copie adaptée
let scoreAvant = null; // score avant la dernière relance faite dans l'atelier
let cible = null;   // exigence repérée sur la feuille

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

const parent = chemin => {
	const cles = chemin.split(".");
	const cle = cles.pop();
	return [cles.reduce((objet, k) => objet[k], cv.contenu), cle];
};

function ecrire(chemin, texte) {
	const [objet, cle] = parent(chemin);
	objet[cle] = cle === "elements" ? texte.split(",").map(t => t.trim()).filter(Boolean) : texte;
}

// ---------- Feuille ----------

function afficherFeuille(focus) {
	afficherCv(article, cv, null, { editable: true });
	if (cible) reperer(cible, false);
	if (focus) {
		const champ = article.querySelector(`[data-chemin="${focus}"]`);
		if (champ) {
			champ.focus();
			getSelection().selectAllChildren(champ);
			getSelection().collapseToEnd();
		}
	}
}

article.addEventListener("input", evenement => {
	const champ = evenement.target.closest("[data-chemin]");
	if (!champ) return;
	ecrire(champ.dataset.chemin, champ.innerText.replace(/\n+$/, ""));
	planifier();
});

article.addEventListener("keydown", evenement => {
	const champ = evenement.target.closest("[data-chemin]");
	if (!champ) return;
	const chemin = champ.dataset.chemin;
	const ligne = chemin.match(LIGNE);
	if (evenement.key === "Enter") {
		evenement.preventDefault(); // un champ du CV tient sur une ligne
		const experience = chemin.match(CHAMP_EXPERIENCE);
		if (!ligne && !experience) return;
		const liste = ligne ? ligne[1] : `${experience[1]}.realisations`;
		const position = ligne ? Number(ligne[2]) + 1 : 0;
		parent(`${liste}.0`)[0].splice(position, 0, "");
		afficherFeuille(`${liste}.${position}`);
		planifier();
	} else if (evenement.key === "Backspace" && ligne && champ.textContent === "") {
		evenement.preventDefault();
		const position = Number(ligne[2]);
		parent(chemin)[0].splice(position, 1);
		afficherFeuille(position > 0 ? `${ligne[1]}.${position - 1}` : null);
		planifier();
	}
});

// Collé depuis un autre logiciel : texte brut sur une ligne.
article.addEventListener("paste", evenement => {
	if (!evenement.target.closest("[data-chemin]")) return;
	evenement.preventDefault();
	document.execCommand("insertText", false, evenement.clipboardData.getData("text/plain").replace(/\s*\n\s*/g, " "));
});

// ---------- Enregistrement automatique ----------

let minuterie = null;
let enCours = Promise.resolve();
const enAttente = () => minuterie !== null;

function etatSauvegarde(classe, texte) {
	const zone = $("[data-etat-sauvegarde]");
	zone.className = `etat-sauvegarde ${classe}`;
	zone.textContent = texte;
}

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
		const { titre, langue, modele, police, couleur, taille, interligne, contenu } = cv;
		try {
			const reponse = await appelerApi("PUT", `/api/v1/cv/${cv.id}`, { titre, langue, modele, police, couleur, taille, interligne, contenu });
			if (!reponse.ok) throw new Error(await messageErreur(reponse, "Le CV n'a pas pu être enregistré."));
			// Ce qui a été tapé entre-temps reste prioritaire sur le contenu renvoyé.
			cv = { ...(await reponse.json()), contenu: cv.contenu };
			if (!enAttente()) etatSauvegarde("ok", "✓ Enregistré");
		} catch (probleme) {
			etatSauvegarde("ko", probleme.message || "Le CV n'a pas pu être enregistré. Réessayez.");
		}
	});
	return enCours;
}

document.querySelectorAll("[data-retour], [data-pdf], [data-rapport], [data-editeur-complet]").forEach(lien => lien.addEventListener("click", async evenement => {
	if (!enAttente()) return;
	evenement.preventDefault();
	const adresse = evenement.currentTarget.href; // currentTarget n'existe plus après l'attente
	await enregistrer();
	location.href = adresse;
}));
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
	const ecart = scoreAvant === null ? 0 : rapport.score - scoreAvant;
	evolution.className = `evolution ${ecart > 0 ? "plus" : ecart < 0 ? "moins" : ""}`;
	evolution.textContent = scoreAvant === null ? "" : `${scoreAvant} → ${rapport.score} (${ecart > 0 ? "+" : ""}${ecart})`;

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
		const avant = rapport.score;
		rapport = await creerAnalyse({ ...demandeDeRelance(rapport), cvId: cv.id });
		scoreAvant = avant;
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

// Surligne les textes de la feuille qui citent l'exigence (ses termes ou leurs variantes).
function reperer(exigence, defiler = true) {
	article.querySelectorAll(".cv-cible").forEach(champ => champ.classList.remove("cv-cible"));
	const termes = [exigence.libelle, ...(exigence.termesOffre ?? []), ...(exigence.variantes ?? [])].map(normaliser).filter(t => t.length > 1);
	const trouves = [...article.querySelectorAll("[data-chemin]")].filter(champ => termes.some(t => normaliser(champ.textContent).includes(t)));
	trouves.forEach(champ => champ.classList.add("cv-cible"));
	if (defiler) {
		if (trouves.length) trouves[0].scrollIntoView({ behavior: "smooth", block: "center" });
		else notifier(`Votre CV ne cite pas encore « ${exigence.libelle} ».`);
	}
}

function afficherPlan() {
	const deja = faites();
	const exigences = new Map(rapport.exigences.map(e => [e.id, e]));
	const actions = rapport.actions.filter(a => exigences.has(a.exigenceId));
	$("[data-sans-action]").hidden = actions.length > 0;
	$("[data-actions]").replaceChildren(...actions.map(action => {
		const exigence = exigences.get(action.exigenceId);
		const faite = deja.has(exigence.id);
		const li = creer("li", faite ? "faite" : "");
		const coche = creer("input");
		Object.assign(coche, { type: "checkbox", checked: faite });
		coche.setAttribute("aria-label", `Fait : ${action.titre}`);
		coche.addEventListener("change", () => { basculer(exigence.id, coche.checked); li.classList.toggle("faite", coche.checked); });

		const corps = creer("div", "action-corps");
		const tete = creer("div", "action-tete");
		tete.append(creer("strong", "", action.titre));
		if (action.gain > 0) tete.append(creer("span", "gain", `+${action.gain} pt${action.gain > 1 ? "s" : ""}`));
		corps.append(tete, creer("span", `pastille priorite-${action.priorite}`, PRIORITES[action.priorite] ?? ""));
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
		const voir = creer("button", "lien reperer", "Repérer sur la feuille");
		voir.type = "button";
		voir.addEventListener("click", () => { cible = exigence; reperer(exigence); });
		corps.append(voir);
		li.append(coche, corps);
		return li;
	}));
}

function afficherOutils() {
	afficherScore();
	afficherPlan();
	$("[data-rapport]").href = `rapport-analyse.html?id=${encodeURIComponent(rapport.id)}`;
}

// Plus haute qu'une page A4 : le PDF passera sur une deuxième page.
new ResizeObserver(() => {
	$("[data-alerte-page]").hidden = article.offsetHeight <= 1123 + 1;
}).observe(article);

// La feuille garde la taille A4 et se réduit pour tenir dans la largeur (zoom garde la saisie et les clics justes).
const zoneFeuille = $(".feuille-zone");
new ResizeObserver(() => {
	$("[data-feuille]").style.zoom = Math.min(1, (zoneFeuille.clientWidth - 56) / 794);
}).observe(zoneFeuille);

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
async function chargerRapport() {
	const toutes = (await lireJson("/api/v1/analyses")) ?? [];
	const c = candidature;
	const derniere = toutes.find(a => c.offreId ? a.offreId === c.offreId
		: normaliser(a.intitule) === normaliser(c.intitule) && normaliser(a.entreprise) === normaliser(c.entreprise));
	return derniere ? lireJson(`/api/v1/analyses/${derniere.id}`) : null;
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
	} catch (probleme) {
		return erreurPage(probleme.message || "Le serveur ne répond pas. Vérifiez que l'application est lancée.");
	}
	cv.contenu = normaliserContenu(cv.contenu);
	$("[data-sous-titre]").textContent = cv.cvOrigineId
		? `Copie « ${cv.titre} » : votre CV de base ne change pas.`
		: `CV « ${cv.titre} ».`;
	$("[data-pdf]").href = `/api/v1/cv/${encodeURIComponent(cv.id)}/pdf`;
	$("[data-editeur-complet]").href = `creer-cv.html?id=${encodeURIComponent(cv.id)}&candidature=${encodeURIComponent(candidature.id)}`;
	afficherFeuille();
	afficherOutils();
	etatSauvegarde("ok", "✓ Enregistré");
	document.querySelectorAll("[data-atelier]").forEach(e => { e.hidden = false; });
	$("main").removeAttribute("aria-busy");
}
demarrer();
