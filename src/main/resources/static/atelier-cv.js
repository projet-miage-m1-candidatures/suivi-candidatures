// Atelier « Adapter mon CV » : atelier-cv.html?candidature=ID.
// On travaille sur une copie du CV liée à la candidature (le CV de base ne change pas) : la feuille se modifie
// sur place et s'enregistre seule ; à droite, le score de la dernière analyse et son plan d'action.
import { appelerApi } from "/api.js";
import { apiCandidatures, messageErreur } from "/candidatures-outils.js";
import { afficherCv, echapper, evaluerCv, MODELES, normaliserContenu, reglages } from "/cv-rendu.js";
import { barreReglages, basculerMenu, brancherReglages } from "/reglages-apercu.js";
import { creerAnalyse, demandeDeRelance, NIVEAUX } from "/analyse-api.js";
import { integrerReponse } from "/cv-api.js";

const $ = selecteur => document.querySelector(selecteur);
const id = new URLSearchParams(location.search).get("candidature");
const article = $("[data-feuille] article");
const normaliser = texte => (texte ?? "").normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().trim();
const COULEURS_NIVEAU = { PRET: "#3a9a6a", A_RENFORCER: "#e09a12", A_RETRAVAILLER: "#c2364a" };
const PRIORITES = { HAUTE: "Priorité haute", MOYENNE: "Priorité moyenne", BASSE: "Priorité basse" };
// Listes dont chaque élément est une ligne de la feuille : Entrée en ajoute une, Effacer sur une ligne vide la retire.
const LIGNE = /^(experiences\.\d+\.realisations|savoirEtre|centresInteret)\.(\d+)$/;
const CHAMP_EXPERIENCE = /^(experiences\.\d+)\.(poste|entreprise|lieu|description)$/;
// Champs que l'IA sait rédiger à partir d'une réponse (AmeliorationsCv.Champ) : seules destinations proposées.
const CHAMP_IA = /^(profil|experiences\.\d+\.(description|realisations\.\d+)|projets\.\d+\.description)$/;

let candidature;
let rapport = null; // dernière analyse de la candidature
let cv = null;      // la copie adaptée
let reference = null; // analyse du CV de base : l'« avant » de la comparaison (null s'il n'y en a pas)
let base = null;      // CV de base dans son état actuel (null s'il a été supprimé)
let vue = "adapte";   // feuille affichée : « adapte » (modifiable) ou « base » (lecture seule)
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

const valeur = chemin => {
	const [objet, cle] = parent(chemin);
	return objet?.[cle];
};

function ecrire(chemin, texte) {
	const [objet, cle] = parent(chemin);
	objet[cle] = cle === "elements" ? texte.split(",").map(t => t.trim()).filter(Boolean) : texte;
}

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
		return;
	}
	afficherCv(article, cv, montrer ? differences(cv.contenu, base.contenu, "cv-modifie") : null, { editable: true });
	article.setAttribute("aria-label", "CV adapté à l'offre, modifiable");
	resumerChangements();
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
	if (base) {
		// Pendant la saisie, la feuille n'est pas redessinée (le curseur reste en place) :
		// les mots surlignés du champ sont recalculés quand on le quitte.
		resumerChangements();
	}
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
	$("[data-reglages]").innerHTML = barreReglages(["modele", "couleur", "police", "taille", "interligne", "langue"], valeurs);
}

// Changer de modèle remet sa police et sa couleur par défaut, comme dans Mon CV.
brancherReglages($("[data-reglages]"), (cle, valeur) => {
	if (cle === "modele") Object.assign(cv, { modele: valeur, police: MODELES[valeur].police, couleur: MODELES[valeur].couleur });
	else cv[cle] = valeur;
	afficherReglages();
	afficherFeuille();
	planifier();
	if (cle === "modele") afficherQualite();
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
		const { titre, langue, modele, police, couleur, taille, interligne, contenu } = cv;
		try {
			const reponse = await appelerApi("PUT", `/api/v1/cv/${cv.id}`, { titre, langue, modele, police, couleur, taille, interligne, contenu });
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

// Surligne les textes de la feuille qui citent l'exigence (ses termes ou leurs variantes).
function reperer(exigence, defiler = true) {
	article.querySelectorAll(".cv-cible").forEach(champ => champ.classList.remove("cv-cible"));
	const trouves = citent(exigence);
	trouves.forEach(champ => champ.classList.add("cv-cible"));
	if (defiler) {
		if (trouves.length) trouves[0].scrollIntoView({ behavior: "smooth", block: "center" });
		else notifier(`Votre CV ne cite pas encore « ${exigence.libelle} ».`);
	}
}

// Une action à la fois ; la position reste la même quand le plan est redessiné (après une relance, par exemple).
let actionCourante = 0;

function montrerAction(position) {
	const lignes = [...$("[data-actions]").children];
	actionCourante = Math.max(0, Math.min(position, lignes.length - 1));
	lignes.forEach((li, i) => { li.hidden = i !== actionCourante; });
	$("[data-sans-action]").hidden = lignes.length > 0;
	$("[data-plan-nav]").hidden = lignes.length < 2;
	$("[data-plan-position]").textContent = `${actionCourante + 1} / ${lignes.length}`;
	$("[data-plan-precedente]").disabled = actionCourante === 0;
	$("[data-plan-suivante]").disabled = actionCourante === lignes.length - 1;
}
$("[data-plan-precedente]").addEventListener("click", () => montrerAction(actionCourante - 1));
$("[data-plan-suivante]").addEventListener("click", () => montrerAction(actionCourante + 1));

function afficherPlan() {
	const deja = faites();
	const exigences = new Map(rapport.exigences.map(e => [e.id, e]));
	const actions = rapport.actions.filter(a => exigences.has(a.exigenceId));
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
		const liens = creer("div", "liens-action");
		const voir = creer("button", "lien", "Repérer sur la feuille");
		voir.type = "button";
		voir.addEventListener("click", () => { cible = exigence; reperer(exigence); });
		const aider = creer("button", "lien", "✦ M'aider avec l'IA");
		aider.type = "button";
		aider.setAttribute("aria-expanded", "false");
		const panneau = aideIa(exigence, () => {
			coche.checked = true;
			basculer(exigence.id, true);
			li.classList.add("faite");
		});
		panneau.hidden = true;
		aider.addEventListener("click", () => {
			panneau.hidden = !panneau.hidden;
			aider.setAttribute("aria-expanded", String(!panneau.hidden));
			if (!panneau.hidden) {
				panneau.dispatchEvent(new Event("ouvrir"));
				panneau.querySelector("textarea").focus();
			}
		});
		liens.append(voir, aider);
		corps.append(liens, panneau);
		li.append(coche, corps);
		return li;
	}));
	afficherQualite();
}

// Après les actions face à l'offre : les conseils de qualité de Mon CV (mêmes règles), recalculés quand on quitte un champ.
function afficherQualite() {
	const zone = $("[data-actions]");
	zone.querySelectorAll(".qualite").forEach(li => li.remove());
	const monCv = etape => `creer-cv.html?${new URLSearchParams({ id: cv.id, candidature: candidature.id, etape })}`;
	const conseils = evaluerCv(cv.contenu).aCompleter.map(c => ({ texte: c.texte, href: monCv(c.etape) }));
	if (MODELES[reglages(cv).modele].colonnes) {
		conseils.push({ texte: "Votre CV est présenté sur deux colonnes : certains logiciels de recrutement (ATS) les lisent mal. Pour une candidature en ligne, préférez un modèle à une colonne.", menu: "modele" });
	}
	zone.append(...conseils.map(conseil => {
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
	montrerAction(actionCourante);
}

// ---------- Aide de l'IA : une question, la réponse du candidat, une proposition avant / après ----------

// Question du rapport pour cette exigence, sinon une question qui fait dire ce qui a été fait (jamais un oui seul).
function questionPour(exigence) {
	const duRapport = rapport.questions?.find(q => q.exigenceId === exigence.id)?.questions?.join(" ");
	const outil = ["OUTIL", "COMPETENCE", "METHODE"].includes(exigence.categorie);
	const question = duRapport || (outil
		? `Avez-vous utilisé « ${exigence.libelle} » ? Si oui, pour quoi faire, et avec quel résultat ?`
		: `Avez-vous une expérience de « ${exigence.libelle} » ? Si oui, où, et avec quel résultat ?`);
	return question.slice(0, 300);
}

// Où écrire : d'abord les lignes qui citent déjà l'exigence (on les renforce), puis une nouvelle réalisation
// dans chaque expérience, la description de chaque projet, le résumé.
function destinations(exigence) {
	const court = texte => texte.length > 50 ? `${texte.slice(0, 50)}…` : texte;
	const options = citent(exigence).filter(champ => CHAMP_IA.test(champ.dataset.chemin) && champ.textContent.trim())
		.map(champ => ({ chemin: champ.dataset.chemin, libelle: `Renforcer « ${court(champ.textContent.trim())} »` }));
	const c = cv.contenu;
	c.experiences.forEach((e, i) => options.push({ chemin: `experiences.${i}.realisations.${e.realisations.length}`,
		libelle: `Nouvelle réalisation · ${[e.poste, e.entreprise].filter(Boolean).join(" — ") || `expérience ${i + 1}`}` }));
	c.projets.forEach((p, i) => options.push({ chemin: `projets.${i}.description`, libelle: `Description du projet · ${p.titre || `projet ${i + 1}`}` }));
	options.push({ chemin: "profil", libelle: "Résumé du profil" });
	return options.filter((o, i) => options.findIndex(x => x.chemin === o.chemin) === i);
}

// L'IA peut citer un chemin du contenu (« experiences.0.realisations.2 ») : on le dit en mots.
function enMots(texte) {
	const c = cv.contenu;
	const nom = (liste, i, cle) => c[liste]?.[i]?.[cle] ? `« ${c[liste][i][cle]} »` : `n° ${Number(i) + 1}`;
	return (texte ?? "").replace(/\b(experiences|projets|formations)\.(\d+)\.(realisations|description|poste)(?:\.\d+)?\b/g,
		(tout, liste, i, champ) => {
			if (liste === "experiences") return champ === "realisations" ? `une réalisation de l'expérience ${nom(liste, i, "poste")}`
				: `la description de l'expérience ${nom(liste, i, "poste")}`;
			if (liste === "projets") return `la description du projet ${nom(liste, i, "titre")}`;
			return `la formation ${nom(liste, i, "diplome")}`;
		});
}

// Une zone de saisie grandit avec son texte.
function ajuster(zone) {
	zone.style.height = "auto";
	zone.style.height = `${zone.scrollHeight + 2}px`;
}

function aideIa(exigence, quandAjoute) {
	const panneau = creer("div", "aide-ia");
	const question = questionPour(exigence);
	const reponse = creer("textarea");
	Object.assign(reponse, { rows: 3, maxLength: 500, placeholder: "Ce que vous avez vraiment fait : où, avec quoi, pour quel résultat (avec un chiffre si vous l'avez)." });
	reponse.setAttribute("aria-label", "Votre réponse");
	reponse.addEventListener("input", () => ajuster(reponse));
	const ou = creer("select");
	ou.setAttribute("aria-label", "Où l'écrire dans le CV");
	const proposer = creer("button", "bouton bouton-bleu petit", "Proposer une formulation");
	proposer.type = "button";
	const pasFait = creer("button", "lien", "Je ne l'ai pas fait");
	pasFait.type = "button";
	const resultat = creer("div", "aide-resultat");
	const boutons = creer("div", "aide-boutons");
	boutons.append(proposer, pasFait);
	const etiquette = creer("label", "aide-ou", "Où l'écrire");
	etiquette.append(ou);
	panneau.append(creer("p", "aide-question", question), reponse, etiquette, boutons, resultat);

	// Les destinations suivent la feuille (une réalisation ajoutée décale l'indice de la suivante).
	const remplir = () => ou.replaceChildren(...destinations(exigence).map(d => new Option(d.libelle, d.chemin)));
	panneau.addEventListener("ouvrir", remplir);
	remplir();

	pasFait.addEventListener("click", () => {
		panneau.hidden = true;
		notifier("D'accord : on n'ajoute au CV que ce que vous avez vraiment fait.");
	});

	proposer.addEventListener("click", async () => {
		const texte = reponse.value.trim();
		if (!texte) return reponse.focus();
		const chemin = ou.value;
		proposer.disabled = true;
		proposer.textContent = "L'IA rédige… (quelques secondes)";
		resultat.replaceChildren();
		try {
			if (enAttente()) enregistrer();
			await enCours; // l'IA vérifie le texte actuel du champ sur le CV enregistré
			const avant = valeur(chemin) ?? "";
			const proposition = await integrerReponse(cv.id, { chemin, avant, question, reponse: texte });
			montrer(proposition, chemin, avant);
		} catch (probleme) {
			resultat.replaceChildren(creer("p", "erreur", probleme.message || "L'IA n'a pas pu répondre. Réessayez."));
		} finally {
			proposer.disabled = false;
			proposer.textContent = "Proposer une formulation";
		}
	});

	function montrer({ apres, raison }, chemin, avant) {
		if (apres === avant) {
			resultat.replaceChildren(creer("p", "aide-info", enMots(raison) || "Rien à ajouter avec cette réponse : précisez ce que vous avez fait."));
			return;
		}
		const nouvelle = avant === "";
		const texteApres = creer("textarea", "aide-apres");
		Object.assign(texteApres, { rows: 3, value: apres });
		texteApres.setAttribute("aria-label", "Proposition, modifiable");
		const nombre = creer("p", "aide-info", "Remplacez [nombre] par votre vrai chiffre, ou retirez-le.");
		const accepter = creer("button", "bouton bouton-bleu petit", nouvelle ? "Ajouter au CV" : "Remplacer dans le CV");
		accepter.type = "button";
		const refuser = creer("button", "lien", "Refuser");
		refuser.type = "button";
		texteApres.addEventListener("input", () => ajuster(texteApres));
		const verifier = () => {
			const marque = texteApres.value.includes("[nombre]");
			nombre.hidden = !marque;
			accepter.disabled = marque || !texteApres.value.trim();
		};
		texteApres.addEventListener("input", verifier);
		verifier();

		accepter.addEventListener("click", () => {
			// Le CV a pu changer pendant la rédaction : on n'écrase pas un texte modifié entre-temps.
			if ((valeur(chemin) ?? "") !== avant) {
				resultat.replaceChildren(creer("p", "erreur", "Ce passage du CV a changé entre-temps : proposez à nouveau."));
				return;
			}
			ecrire(chemin, texteApres.value.trim());
			afficherFeuille();
			article.querySelector(`[data-chemin="${chemin}"]`)?.classList.add("cv-ajoute");
			article.querySelector(`[data-chemin="${chemin}"]`)?.scrollIntoView({ behavior: "smooth", block: "center" });
			planifier();
			quandAjoute();
			reponse.value = "";
			resultat.replaceChildren();
			remplir();
			panneau.hidden = true;
			notifier("Ajouté au CV. Relancez l'analyse pour mesurer le gain.");
		});
		refuser.addEventListener("click", () => resultat.replaceChildren());

		const comparaison = creer("div", "aide-comparaison");
		comparaison.append(creer("span", "aide-etiquette", "Avant"), creer("p", nouvelle ? "aide-avant nouvelle" : "aide-avant", nouvelle ? "Nouvelle ligne dans le CV" : avant),
			creer("span", "aide-etiquette", "Après"), texteApres);
		const actions = creer("div", "aide-boutons");
		actions.append(accepter, refuser);
		resultat.replaceChildren(comparaison, ...(raison ? [creer("p", "aide-info", enMots(raison))] : []), nombre, actions);
		ajuster(texteApres);
	}

	return panneau;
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

// Plus haute qu'une page A4 : le PDF passera sur une deuxième page.
new ResizeObserver(() => {
	$("[data-alerte-page]").hidden = article.offsetHeight <= 1123 + 1;
}).observe(article);

// La feuille A4 remplit la largeur de sa colonne (zoom garde la saisie et les clics justes),
// jusqu'à 125 % sur grand écran pour rester lisible sans devenir énorme.
const ZOOM_MAX = 1.25;
const zoneFeuille = $(".feuille-zone");
new ResizeObserver(() => {
	$("[data-feuille]").style.zoom = Math.min(ZOOM_MAX, zoneFeuille.clientWidth / 794);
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
	$("main").removeAttribute("aria-busy");
	// Arrivée depuis le rapport, qui vient de créer la candidature en coulisse : on le dit une fois.
	if (sessionStorage.getItem("candidature-creee") === id) {
		sessionStorage.removeItem("candidature-creee");
		notifier("Candidature créée : vous la retrouvez dans Mes candidatures.");
	}
}
demarrer();
