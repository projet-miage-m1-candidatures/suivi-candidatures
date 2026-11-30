// Page « Mes candidatures » : une ligne par candidature (son dossier : candidature.html?id=),
// statut modifiable depuis sa pastille, corbeille, fiche d'entretien dépliable et fenêtre « Ajouter une candidature ».
import { appelerApi } from "./api.js";
import {
	afficherMarkdown, apiCandidatures, formaterDate, lienSur, lireDate, messageErreur, statuts,
} from "./candidatures-outils.js";

const etat = { filtre: "", candidatures: [], ouverte: null, menuOuvert: null, aSupprimer: null };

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
		const bouton = creer("button", { type: "button", class: "mc-bouton mc-contour", texte: "Préparer mon entretien" });
		bouton.addEventListener("click", () => ouvrirDossier(c.id, { genererFiche: true }));
		return bouton;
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
	if (etat.ouverte === c.id) li.append(dossier(c));
	return li;
}

function afficherListe() {
	fermerMenu();
	liste.replaceChildren(...etat.candidatures.map(ligne));
	liste.hidden = etat.candidatures.length === 0;
	listeVide.hidden = etat.candidatures.length > 0;
}

// ---------- Dossier (déplié sous la ligne) ----------

function dossier(c) {
	const zone = creer("div", { class: "mc-dossier", "aria-label": `Dossier : ${c.intitule}` });
	const lien = lienSur(c.urlOffre);
	if (lien) zone.append(creer("a", { href: lien, target: "_blank", rel: "noopener noreferrer", class: "mc-lien", style: "align-self:flex-start" }, "Voir l'annonce"));
	zone.append(creer("p", { style: "margin:0;font-size:14px;color:#35476b;white-space:pre-line;max-height:9.5em;overflow:auto",
		texte: c.descriptionOffre || "Pas de description enregistrée pour cette offre." }));

	if (c.statut === "ENTRETIEN") zone.append(blocEntretien(c));

	const erreur = creer("p", { role: "alert", hidden: "", style: "margin:0;color:#a02738;font-size:13.5px" });
	const supprimer = creer("button", { type: "button", class: "mc-bouton", style: "border:1.5px solid #f0b4ac;background:#fff;color:#8a2a22;font-weight:600",
		texte: "Supprimer, je ne suis plus intéressé(e)" });
	const confirmer = creer("button", { type: "button", class: "mc-bouton", hidden: "", style: "border:0;background:#a02738;color:#fff", texte: "Confirmer la suppression" });
	const annuler = creer("button", { type: "button", class: "mc-lien", hidden: "", style: "color:#4a5f86;font-weight:600", texte: "Annuler" });
	const montrer = visible => { supprimer.hidden = visible; confirmer.hidden = !visible; annuler.hidden = !visible; };
	supprimer.addEventListener("click", () => { montrer(true); confirmer.focus(); });
	annuler.addEventListener("click", () => montrer(false));
	confirmer.addEventListener("click", () => supprimerCandidature(c, confirmer, erreur));
	zone.append(creer("div", { style: "display:flex;flex-wrap:wrap;align-items:center;gap:10px;padding-top:12px;border-top:1px solid #dbe6f6" },
		supprimer, confirmer, annuler, erreur));
	return zone;
}

function blocEntretien(c) {
	const bloc = creer("div", { "data-entretien": "", style: "display:flex;flex-direction:column;gap:10px;padding:16px;border-radius:16px;background:#fff" });
	const etatTexte = creer("p", { role: "status", "aria-live": "polite", style: "margin:0;font-size:13.5px;color:#14573f" });
	const erreur = creer("p", { role: "alert", hidden: "", style: "margin:0;color:#a02738;font-size:13.5px" });
	const fiche = creer("div", { hidden: "", style: "display:flex;flex-direction:column;gap:10px" });
	const generer = creer("button", { type: "button", class: "mc-bouton", style: "border:0;background:#14573f;color:#fff", texte: "Générer ma fiche d'entretien" });
	const regenerer = creer("button", { type: "button", class: "mc-bouton mc-contour", hidden: "", texte: "Régénérer" });

	async function preparer(nouvelle) {
		generer.disabled = regenerer.disabled = true;
		afficherMessage(erreur, "");
		etatTexte.textContent = "Génération en cours… cela peut prendre jusqu'à une minute.";
		try {
			const reponse = await appelerApi("GET", `${apiCandidatures}/${c.id}/preparation-entretien${nouvelle ? "?regenerer=true" : ""}`);
			if (reponse.status === 401) return;
			if (!reponse.ok) throw new Error(await messageErreur(reponse));
			const preparation = await reponse.json();
			const contenu = creer("div", { style: "font-size:15px;line-height:1.6;overflow-wrap:anywhere" });
			afficherMarkdown(preparation.contenuMarkdown, contenu);
			const quand = new Date(preparation.genereeLe).toLocaleString("fr-FR", { dateStyle: "long", timeStyle: "short" });
			fiche.replaceChildren(
				creer("p", { style: "margin:0;padding:10px 14px;border-radius:14px;background:#fff4d6;color:#6b4a00;font-size:13.5px", texte: preparation.avertissement }),
				contenu,
				creer("p", { style: "margin:0;font-size:12.5px;color:#4a5f86", texte: `Générée le ${quand} · modèle ${preparation.modele}` }));
			fiche.hidden = false;
			generer.hidden = true;
			regenerer.hidden = false;
			etatTexte.textContent = "";
		} catch (e) {
			etatTexte.textContent = "";
			afficherMessage(erreur, e.message);
		} finally {
			generer.disabled = regenerer.disabled = false;
		}
	}
	generer.addEventListener("click", () => preparer(false));
	regenerer.addEventListener("click", () => preparer(true));
	bloc.preparer = preparer;
	bloc.append(creer("strong", { style: "font-size:15px;color:#14573f", texte: "Préparation d'entretien par l'IA" }),
		creer("div", { style: "display:flex;flex-wrap:wrap;gap:10px" }, generer, regenerer), etatTexte, erreur, fiche);
	return bloc;
}

function ouvrirDossier(id, { genererFiche = false } = {}) {
	etat.ouverte = id;
	history.replaceState(null, "", id ? `#candidature-${id}` : location.pathname);
	afficherListe();
	if (!id) return;
	const li = document.getElementById(`candidature-${id}`);
	li?.scrollIntoView({ behavior: "smooth", block: "nearest" });
	if (genererFiche) {
		const bloc = li?.querySelector("[data-entretien]");
		bloc?.preparer?.(false);
	}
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
		if (misAJour.statut === "ENTRETIEN") etat.ouverte = misAJour.id;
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
		etat.ouverte = null;
		etat.aSupprimer = null;
		history.replaceState(null, "", location.pathname);
		afficherMessage(messagePage, `« ${c.intitule} » a été supprimée.`);
		await chargerListe();
	} catch (erreur) {
		afficherMessage(zoneErreur, erreur.message);
	} finally {
		bouton.disabled = false;
	}
}

// ---------- Fenêtre « Ajouter une candidature » ----------

const ajout = {
	dialogue: $("[data-fenetre-ajout]"),
	formulaire: $("[data-formulaire-ajout]"),
	blocInteressantes: $("[data-bloc-interessantes]"),
	interessantes: $("#offre-interessante"),
	lien: $("#lien-annonce"),
	remplir: $("[data-remplir]"),
	messageRemplir: $("[data-message-remplir]"),
	intitule: $("#champ-intitule"),
	entreprise: $("#champ-entreprise"),
	lieu: $("#champ-lieu"),
	url: $("#champ-url"),
	description: $("#champ-description"),
	compteur: $("[data-compteur-description]"),
	erreur: $("[data-erreur-ajout]"),
	valider: $("[data-valider-ajout]"),
	offres: [],
	offreId: null,
};

function majCompteur() {
	ajout.compteur.textContent = `${ajout.description.value.length.toLocaleString("fr-FR")} / 10 000 caractères`;
}
ajout.description.addEventListener("input", majCompteur);
ajout.entreprise.addEventListener("input", () => ajout.entreprise.classList.remove("a-completer"));

function messageRemplir(texte, succes) {
	ajout.messageRemplir.textContent = texte;
	ajout.messageRemplir.hidden = !texte;
	ajout.messageRemplir.style.background = succes ? "#ddf3ea" : "#fde3e0";
	ajout.messageRemplir.style.color = succes ? "#14573f" : "#8a2a22";
}

function remplirAvec(offre) {
	ajout.offreId = offre.id ?? null;
	ajout.intitule.value = (offre.titre ?? "").slice(0, 200);
	ajout.entreprise.value = (offre.entreprise ?? "").slice(0, 200);
	ajout.lieu.value = (offre.lieu ?? "").slice(0, 200);
	ajout.url.value = lienSur(offre.url) ?? "";
	ajout.description.value = (offre.description ?? "").slice(0, 10000);
	ajout.entreprise.classList.toggle("a-completer", !ajout.entreprise.value);
	ajout.entreprise.placeholder = ajout.entreprise.value ? "" : "À compléter";
	majCompteur();
}

async function ouvrirAjout() {
	ajout.formulaire.reset();
	ajout.offreId = null;
	ajout.entreprise.classList.remove("a-completer");
	ajout.entreprise.placeholder = "";
	messageRemplir("", true);
	afficherMessage(ajout.erreur, "");
	majCompteur();
	ajout.blocInteressantes.hidden = true;
	ajout.dialogue.showModal();
	ajout.lien.focus();
	try {
		// Offres qui intéressent le candidat (glissées à droite ou importées) et pas encore utilisées
		const [reponseOffres, reponseCandidatures] = await Promise.all([
			appelerApi("GET", "/api/v1/offres?choix=GARDEE"),
			appelerApi("GET", apiCandidatures),
		]);
		if (!reponseOffres.ok || !reponseCandidatures.ok) return;
		const dejaUtilisees = new Set((await reponseCandidatures.json()).map(c => c.offreId).filter(Boolean));
		ajout.offres = (await reponseOffres.json()).filter(o => !dejaUtilisees.has(o.id));
		if (!ajout.offres.length) return;
		ajout.interessantes.replaceChildren(new Option("— Choisir une offre —", ""),
			...ajout.offres.map(o => new Option([o.titre, o.entreprise].filter(Boolean).join(" · "), String(o.id))));
		ajout.blocInteressantes.hidden = false;
	} catch {
		// la liste des offres intéressantes est un raccourci : la fenêtre reste utilisable sans elle
	}
}

ajout.interessantes.addEventListener("change", () => {
	const offre = ajout.offres.find(o => String(o.id) === ajout.interessantes.value);
	if (!offre) return;
	remplirAvec(offre);
	messageRemplir(ajout.entreprise.value ? "Formulaire rempli avec l'offre choisie."
		: "Formulaire rempli avec l'offre choisie. Elle ne précisait pas l'entreprise : complétez ce champ.", true);
});

ajout.remplir.addEventListener("click", async () => {
	const lien = ajout.lien.value.trim();
	if (!lienSur(lien)) {
		messageRemplir("Collez un lien complet, commençant par https://", false);
		ajout.lien.focus();
		return;
	}
	ajout.remplir.disabled = true;
	messageRemplir("Lecture de l'annonce…", true);
	try {
		// Import de l'offre (fonctionnalité Offres) : elle est enregistrée et gardée pour le candidat
		const reponse = await appelerApi("POST", "/api/v1/offres/import", { url: lien });
		if (reponse.status === 401) return;
		if (!reponse.ok) throw new Error(await messageErreur(reponse, "Impossible de lire cette annonce. Remplissez le formulaire à la main."));
		remplirAvec(await reponse.json());
		if (!ajout.url.value) ajout.url.value = lien;
		messageRemplir(ajout.entreprise.value ? "Formulaire rempli avec l'annonce."
			: "Formulaire rempli avec l'annonce. Elle ne précisait pas l'entreprise : complétez ce champ.", true);
		(ajout.entreprise.value ? ajout.valider : ajout.entreprise).focus();
	} catch (erreur) {
		messageRemplir(erreur.message, false);
	} finally {
		ajout.remplir.disabled = false;
	}
});

ajout.lien.addEventListener("keydown", evenement => {
	if (evenement.key === "Enter") {
		evenement.preventDefault();
		ajout.remplir.click();
	}
});

$("[data-ouvrir-ajout]").addEventListener("click", ouvrirAjout);
$("[data-fermer-ajout]").addEventListener("click", () => ajout.dialogue.close());

ajout.formulaire.addEventListener("submit", async evenement => {
	evenement.preventDefault();
	afficherMessage(ajout.erreur, "");
	if (!ajout.intitule.value.trim() || !ajout.entreprise.value.trim()) {
		afficherMessage(ajout.erreur, "L'intitulé du poste et l'entreprise sont obligatoires.");
		(ajout.intitule.value.trim() ? ajout.entreprise : ajout.intitule).focus();
		return;
	}
	const url = ajout.url.value.trim();
	if (url && !lienSur(url)) {
		afficherMessage(ajout.erreur, "Le lien de l'annonce doit commencer par https://");
		ajout.url.focus();
		return;
	}
	if (ajout.valider.disabled) return;
	ajout.valider.disabled = true;
	try {
		const reponse = await appelerApi("POST", apiCandidatures, {
			offreId: ajout.offreId ?? undefined,
			intitule: ajout.intitule.value.trim(),
			entreprise: ajout.entreprise.value.trim(),
			lieu: ajout.lieu.value.trim() || undefined,
			urlOffre: url || undefined,
			descriptionOffre: ajout.description.value.trim() || undefined,
		});
		if (reponse.status === 401) return;
		if (!reponse.ok) throw new Error(await messageErreur(reponse));
		const creee = await reponse.json();
		window.location.assign(lienDossier(creee));
	} catch (erreur) {
		afficherMessage(ajout.erreur, erreur.message);
	} finally {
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
	const idDansAdresse = Number(location.hash.match(/^#candidature-(\d+)$/)?.[1]);
	if (idDansAdresse) etat.ouverte = idDansAdresse;
	await chargerListe();
	if (idDansAdresse) document.getElementById(`candidature-${idDansAdresse}`)?.scrollIntoView({ block: "center" });
}
demarrer();

// Retour arrière vers une page gardée en mémoire : on recharge la liste et les compteurs.
window.addEventListener("pageshow", evenement => {
	if (evenement.persisted) chargerListe();
});
