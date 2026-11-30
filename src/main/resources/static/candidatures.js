// Page « Mes candidatures » : une ligne par candidature (son dossier : candidature.html?id=),
// statut modifiable depuis sa pastille, corbeille et fenêtre « Nouvelle candidature ».
import { appelerApi } from "./api.js";
import { listerOffresGardees } from "./analyse-api.js";
import { choixOffre } from "./choix-offre.js";
import {
	apiCandidatures, formaterDate, lireDate, messageErreur, statuts,
} from "./candidatures-outils.js";

const etat = { filtre: "", candidatures: [], menuOuvert: null, aSupprimer: null };

const lienDossier = c => `candidature.html?id=${encodeURIComponent(c.id)}`;
const ICONE_CORBEILLE = `<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V4h6v3"/></svg>`;

const $ = selecteur => document.querySelector(selecteur);
const liste = $("[data-liste-candidatures]");
const listeVide = $("[data-liste-vide]");
const erreurPage = $("[data-erreur-page]");
const messagePage = $("[data-message-page]");
const boutonsFiltre = [...document.querySelectorAll("[data-filtre]")];

function afficherMessage(zone, message) {
	zone.textContent = message;
	zone.hidden = !message;
}

function creer(balise, options = {}, ...enfants) {
	const el = document.createElement(balise);
	for (const [cle, valeur] of Object.entries(options)) {
		if (cle === "class") el.className = valeur;
		else if (cle === "texte") el.textContent = valeur;
		else if (cle === "style") el.style.cssText = valeur;
		else el.setAttribute(cle, valeur);
	}
	el.append(...enfants.filter(e => e !== null && e !== undefined && e !== ""));
	return el;
}

function joursDepuis(dateTexte) {
	const date = lireDate(dateTexte);
	return date ? Math.max(0, Math.floor((Date.now() - date) / 86_400_000)) : 0;
}

// ---------- Filtres et compteurs ----------

function styliserFiltres() {
	for (const bouton of boutonsFiltre) bouton.setAttribute("aria-pressed", String(bouton.dataset.filtre === etat.filtre));
}

async function chargerCompteurs() {
	const reponse = await appelerApi("GET", `${apiCandidatures}/compteurs`);
	if (!reponse.ok) return;
	const compteurs = await reponse.json();
	const total = Object.values(compteurs).reduce((somme, n) => somme + n, 0);
	for (const bouton of boutonsFiltre) {
		const code = bouton.dataset.filtre;
		bouton.textContent = `${code ? statuts[code].court : "Toutes"} · ${code ? compteurs[code] ?? 0 : total}`;
	}
}

async function chargerListe() {
	afficherMessage(erreurPage, "");
	const parametre = etat.filtre ? `?statut=${etat.filtre}` : "";
	try {
		const [reponse] = await Promise.all([appelerApi("GET", apiCandidatures + parametre), chargerCompteurs()]);
		if (reponse.status === 401) return;
		if (!reponse.ok) throw new Error(await messageErreur(reponse));
		etat.candidatures = await reponse.json();
		afficherListe();
	} catch (erreur) {
		afficherMessage(erreurPage, erreur.message || "Impossible de charger vos candidatures.");
	}
}

// ---------- Une ligne ----------

function lignesTexte(c) {
	const lieu = [c.entreprise, c.lieu].filter(Boolean).join(" · ");
	switch (c.statut) {
		case "A_PREPARER":
			return [`${lieu} · ajoutée le ${formaterDate(c.dateCandidature)}`,
				"Pas encore envoyée : adaptez votre CV, postulez sur le site de l'offre, puis indiquez « J'ai postulé »."];
		case "ENTRETIEN":
			return [`${lieu} · envoyée le ${formaterDate(c.dateCandidature)}`,
				c.dateEntretien ? `Entretien le ${formaterDate(c.dateEntretien, "jour")}` : "Date d'entretien à préciser"];
		default:
			return [`${lieu} · envoyée le ${formaterDate(c.dateCandidature)}`, null];
	}
}

function sousStatut(c) {
	if (c.statut === "EN_ATTENTE") {
		const jours = joursDepuis(c.dateCandidature);
		return jours === 0 ? "depuis aujourd'hui" : `depuis ${jours} jour${jours > 1 ? "s" : ""}`;
	}
	if (c.statut === "ENTRETIEN" && c.dateEntretien) return `le ${formaterDate(c.dateEntretien)}`;
	return null;
}

const OPTIONS_STATUT = {
	EN_ATTENTE: { titre: "J'ai postulé", aide: "Votre candidature est envoyée : elle passe « En attente »." },
	ENTRETIEN: { titre: "Entretien obtenu", aide: "Ajoutez la date : « Préparer mon entretien » apparaît." },
	REFUSEE: { titre: "Refusée", aide: "La candidature est classée." },
};

function pastilleStatut(c) {
	const style = statuts[c.statut];
	const transitions = c.transitionsPossibles ?? [];
	const zone = creer("div", { class: "mc-statut" });
	const pastille = creer("button", {
		type: "button", class: "mc-pastille", "aria-haspopup": "menu", "aria-expanded": "false",
		"aria-label": `Statut : ${style.libelle}${transitions.length ? ". Changer le statut" : ""}`,
		style: `background:${style.fond};color:${style.texte}`,
	}, style.court, transitions.length ? creer("span", { "aria-hidden": "true", texte: "▾" }) : null);
	pastille.disabled = transitions.length === 0;
	zone.append(pastille);
	const sous = sousStatut(c);
	if (sous) zone.append(creer("span", { class: "mc-sous-statut", texte: sous }));

	const menu = creer("div", { class: "mc-menu", role: "menu", hidden: "" },
		creer("div", { class: "mc-menu-titre", texte: "Changer le statut" }));
	for (const code of transitions) {
		const option = OPTIONS_STATUT[code];
		const bouton = creer("button", { type: "button", class: "mc-option", role: "menuitem" },
			creer("strong", { texte: option.titre }), creer("span", { texte: option.aide }));
		bouton.addEventListener("click", () => {
			if (code === "ENTRETIEN") demanderDateEntretien(menu, c);
			else changerStatut(c, { statut: code });
		});
		menu.append(bouton);
	}
	// Un clic dans le menu ne doit pas le refermer (son contenu peut changer, ex. le champ de date)
	menu.addEventListener("click", evenement => evenement.stopPropagation());
	zone.append(menu);
	pastille.addEventListener("click", evenement => {
		evenement.stopPropagation();
		basculerMenu(menu, pastille);
	});
	return zone;
}

function demanderDateEntretien(menu, c) {
	const champ = creer("input", { type: "date", class: "mc-saisie", "aria-label": "Date de l'entretien" });
	const valider = creer("button", { type: "button", class: "mc-bouton mc-jaune", texte: "Valider", style: "min-height:40px" });
	valider.addEventListener("click", () => changerStatut(c, { statut: "ENTRETIEN", ...(champ.value && { dateEntretien: champ.value }) }));
	menu.replaceChildren(
		creer("div", { class: "mc-menu-titre", texte: "Entretien obtenu" }),
		creer("label", { class: "mc-champ", style: "padding:0 6px 8px;font-size:13px" }, "Date de l'entretien (facultative)", champ),
		creer("div", { style: "padding:0 6px" }, valider));
	champ.focus();
}

function basculerMenu(menu, pastille) {
	const ouvrir = menu.hidden;
	fermerMenu();
	if (!ouvrir) return;
	menu.hidden = false;
	pastille.setAttribute("aria-expanded", "true");
	etat.menuOuvert = { menu, pastille };
	menu.querySelector("button")?.focus();
}

function fermerMenu() {
	if (!etat.menuOuvert) return;
	etat.menuOuvert.menu.hidden = true;
	etat.menuOuvert.pastille.setAttribute("aria-expanded", "false");
	etat.menuOuvert = null;
}
document.addEventListener("click", evenement => {
	if (etat.menuOuvert && !etat.menuOuvert.menu.contains(evenement.target)) fermerMenu();
});
document.addEventListener("keydown", evenement => {
	if (evenement.key === "Escape" && etat.menuOuvert) {
		const { pastille } = etat.menuOuvert;
		fermerMenu();
		pastille.focus();
	}
});

function actionLigne(c) {
	if (c.statut === "A_PREPARER") {
		return creer("a", {
			class: "mc-bouton mc-jaune",
			href: c.offreId ? `analyser-cv.html?offre=${encodeURIComponent(c.offreId)}` : "analyser-cv.html",
		}, "Préparer ma candidature →");
	}
	if (c.statut === "ENTRETIEN") {
		return creer("a", { class: "mc-bouton mc-contour", href: `${lienDossier(c)}#entretien` }, "Préparer mon entretien");
	}
	return creer("a", { class: "mc-lien", href: lienDossier(c) }, "Voir le dossier");
}

// Suppression en deux clics : la corbeille, puis « Supprimer » (comme dans « Analyser un CV »).
function corbeille(c) {
	const bouton = creer("button", { type: "button", class: "mc-corbeille", title: "Supprimer", "aria-label": `Supprimer la candidature ${c.intitule}` });
	bouton.innerHTML = ICONE_CORBEILLE;
	bouton.addEventListener("click", () => {
		etat.aSupprimer = c.id;
		afficherListe();
		liste.querySelector("[data-confirmer-suppression]")?.focus();
	});
	return bouton;
}

function confirmationSuppression(c) {
	const confirmer = creer("button", { type: "button", class: "mc-danger", "data-confirmer-suppression": "", texte: "Supprimer" });
	const annuler = creer("button", { type: "button", class: "mc-lien", texte: "Annuler" });
	confirmer.addEventListener("click", () => supprimerCandidature(c, confirmer, erreurPage));
	annuler.addEventListener("click", () => { etat.aSupprimer = null; afficherListe(); });
	return creer("div", { class: "mc-confirmer" }, creer("span", { texte: "Supprimer cette candidature ?" }), confirmer, annuler);
}

function ligne(c) {
	const [meta, info] = lignesTexte(c);
	const classe = "mc-ligne" + (c.statut === "A_PREPARER" ? " a-preparer" : "") + (c.statut === "REFUSEE" ? " refusee" : "");
	const titre = creer("a", { class: "mc-titre mc-lien", style: "text-decoration:none;color:inherit;font-size:17px", href: lienDossier(c) }, c.intitule);
	const fin = etat.aSupprimer === c.id
		? [confirmationSuppression(c)]
		: [pastilleStatut(c), creer("div", { class: "mc-action" }, actionLigne(c)), corbeille(c)];
	const li = creer("li", { class: classe, id: `candidature-${c.id}` },
		creer("div", { class: "mc-rang" },
			creer("div", { class: "mc-texte" }, titre,
				creer("div", { class: "mc-meta", texte: meta }),
				info ? creer("div", { class: "mc-info", texte: info }) : null),
			...fin));
	return li;
}

function afficherListe() {
	fermerMenu();
	liste.replaceChildren(...etat.candidatures.map(ligne));
	// Aucune candidature du tout : le parcours en trois étapes, avec un seul bouton et sans filtres.
	const aucune = !etat.filtre && etat.candidatures.length === 0;
	liste.hidden = etat.candidatures.length === 0;
	listeVide.hidden = etat.candidatures.length > 0 || aucune;
	$("[data-accueil]").hidden = !aucune;
	$("[data-ajout-tete]").hidden = aucune;
	$("[data-filtres]").hidden = aucune;
}

// ---------- Actions ----------

async function changerStatut(c, corps) {
	fermerMenu();
	afficherMessage(erreurPage, "");
	try {
		const reponse = await appelerApi("PATCH", `${apiCandidatures}/${c.id}/statut`, corps);
		if (reponse.status === 401) return;
		if (!reponse.ok) throw new Error(await messageErreur(reponse));
		const misAJour = await reponse.json();
		// La candidature reste visible : si son nouveau statut sort du filtre actif, on revient sur « Toutes »
		if (etat.filtre && etat.filtre !== misAJour.statut) {
			etat.filtre = "";
			styliserFiltres();
		}
		afficherMessage(messagePage, `« ${misAJour.intitule} » : ${statuts[misAJour.statut].libelle.toLowerCase()}.`);
		await chargerListe();
	} catch (erreur) {
		afficherMessage(erreurPage, erreur.message);
	}
}

async function supprimerCandidature(c, bouton, zoneErreur) {
	if (bouton.disabled) return;
	bouton.disabled = true;
	try {
		const reponse = await appelerApi("DELETE", `${apiCandidatures}/${c.id}`);
		if (reponse.status === 401) return;
		if (!reponse.ok && reponse.status !== 404) throw new Error(await messageErreur(reponse));
		// L'offre n'intéresse plus le candidat : elle quitte aussi ses offres gardées
		if (c.offreId) await appelerApi("DELETE", `/api/v1/offres/${encodeURIComponent(c.offreId)}/tri`);
		etat.aSupprimer = null;
		afficherMessage(messagePage, `« ${c.intitule} » a été supprimée.`);
		await chargerListe();
	} catch (erreur) {
		afficherMessage(zoneErreur, erreur.message);
	} finally {
		bouton.disabled = false;
	}
}

// ---------- Fenêtre « Nouvelle candidature » ----------
// La même que celle d'« Analyser un CV » (choix-offre.js) : un lien, un texte ou une offre gardée, puis une fiche.
// Une candidature n'a besoin que du poste et de l'entreprise ; le texte de l'annonce est facultatif.

const ajout = {
	dialogue: $("[data-fenetre-ajout]"),
	manque: $("[data-manque-ajout]"),
	erreur: $("[data-erreur-ajout]"),
	valider: $("[data-valider-ajout]"),
};

// Offres gardées pas encore suivies dans une candidature.
async function offresSansCandidature() {
	const [offres, reponse] = await Promise.all([listerOffresGardees(), appelerApi("GET", apiCandidatures)]);
	if (!reponse.ok) return offres;
	const suivies = new Set((await reponse.json()).map(c => c.offreId).filter(Boolean));
	return offres.filter(o => !suivies.has(o.id));
}

const offre = choixOffre({
	fenetre: ajout.dialogue,
	zone: $("[data-choix-offre]"),
	texteObligatoire: false,
	introGardees: "Les offres que vous avez gardées dans « Offres » et pas encore suivies ici.",
	offresGardees: offresSansCandidature,
	surChangement: () => {
		afficherMessage(ajout.erreur, "");
		ajout.manque.textContent = !offre.offre ? "Ajoutez l'offre à laquelle vous postulez."
			: offre.prete() ? "La candidature sera créée avec le statut « À préparer »." : `Complétez ${offre.manque()}.`;
		ajout.valider.disabled = !offre.prete();
	},
});

function ouvrirAjout() {
	offre.vider();
	ajout.dialogue.querySelectorAll("[data-vue]").forEach(vue => { vue.hidden = vue.dataset.vue !== "nouvelle"; });
	ajout.dialogue.showModal();
	$("[data-lien]").focus();
}

document.querySelectorAll("[data-ouvrir-ajout]").forEach(bouton => bouton.addEventListener("click", ouvrirAjout));
ajout.dialogue.addEventListener("click", evenement => {
	if (evenement.target.closest("[data-fermer]")) ajout.dialogue.close();
});

ajout.valider.addEventListener("click", async () => {
	if (!offre.prete() || ajout.valider.disabled) return;
	const { offreId, intitule, entreprise, lieu, url, texte } = offre.champs();
	ajout.valider.disabled = true;
	try {
		const reponse = await appelerApi("POST", apiCandidatures, {
			offreId, intitule, entreprise, lieu, urlOffre: url, descriptionOffre: texte,
		});
		if (reponse.status === 401) return;
		if (!reponse.ok) throw new Error(await messageErreur(reponse));
		window.location.assign(lienDossier(await reponse.json()));
	} catch (erreur) {
		afficherMessage(ajout.erreur, erreur.message);
		ajout.valider.disabled = false;
	}
});

// ---------- Démarrage ----------

for (const bouton of boutonsFiltre) {
	bouton.addEventListener("click", () => {
		etat.filtre = bouton.dataset.filtre;
		styliserFiltres();
		afficherMessage(messagePage, "");
		chargerListe();
	});
}

async function demarrer() {
	styliserFiltres();
	await chargerListe();
}
demarrer();

// Retour arrière vers une page gardée en mémoire : on recharge la liste et les compteurs.
window.addEventListener("pageshow", evenement => {
	if (evenement.persisted) chargerListe();
});
