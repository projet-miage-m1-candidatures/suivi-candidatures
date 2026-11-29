// Page « Mes candidatures » : préparer une candidature à partir d'une offre qui intéresse le candidat,
// filtres, « J'ai postulé », changement de statut, suppression et préparation d'entretien par l'IA.
import { appelerApi } from "./api.js";
import {
	afficherMarkdown, apiCandidatures, creerBadge, formaterDate, lienSur, messageErreur, statuts,
} from "./candidatures-outils.js";

const etat = { filtre: "", candidatures: [], selection: null };

const $ = selecteur => document.querySelector(selecteur);
const liste = $("[data-liste-candidatures]");
const listeVide = $("[data-liste-vide]");
const erreurPage = $("[data-erreur-page]");
const boutonsFiltre = [...document.querySelectorAll("[data-filtre]")];

function afficherMessage(zone, message) {
	zone.textContent = message;
	zone.hidden = !message;
}

// ---------- Filtres et compteurs ----------

function styliserFiltres() {
	for (const bouton of boutonsFiltre) {
		const actif = bouton.dataset.filtre === etat.filtre;
		bouton.setAttribute("aria-pressed", String(actif));
		bouton.style.cssText = "min-height:44px;padding:0 18px;border-radius:999px;font-size:14.5px;font-weight:600;"
			+ "cursor:pointer;border:1.5px solid " + (actif ? "#0f2a5c;background:#0f2a5c;color:#fff"
				: "#bcd3f5;background:#fff;color:#0f2a5c");
	}
}

async function chargerCompteurs() {
	const reponse = await appelerApi("GET", `${apiCandidatures}/compteurs`);
	if (!reponse.ok) return;
	const compteurs = await reponse.json();
	const total = Object.values(compteurs).reduce((somme, n) => somme + n, 0);
	for (const bouton of boutonsFiltre) {
		const code = bouton.dataset.filtre;
		const libelle = code ? statuts[code].libelle : "Toutes";
		bouton.textContent = `${libelle} (${code ? compteurs[code] ?? 0 : total})`;
	}
}

// ---------- Liste ----------

function afficherListe() {
	liste.replaceChildren();
	listeVide.hidden = etat.candidatures.length > 0;
	etat.candidatures.forEach((candidature, index) => {
		const choisie = candidature.id === etat.selection?.id;
		const item = document.createElement("li");
		const bouton = document.createElement("button");
		bouton.type = "button";
		bouton.setAttribute("aria-current", String(choisie));
		bouton.style.cssText = "display:flex;flex-wrap:wrap;align-items:center;gap:8px 14px;width:100%;padding:14px 24px;"
			+ "border:0;text-align:left;cursor:pointer;color:#0f2a5c;font-family:inherit;"
			+ (index ? "border-top:1px solid #e3edfc;" : "")
			+ (choisie ? "background:#eaf2fe;box-shadow:inset 4px 0 0 #2a64cc" : "background:#fff");

		const texte = document.createElement("div");
		texte.style.cssText = "flex:1 1 200px;min-width:0";
		const titre = document.createElement("div");
		titre.style.cssText = "font-size:15.5px;font-weight:700;overflow-wrap:anywhere";
		titre.textContent = candidature.intitule;
		const sousTitre = document.createElement("div");
		sousTitre.style.cssText = "font-size:13.5px;color:#4a5f86;overflow-wrap:anywhere";
		sousTitre.textContent = [candidature.entreprise, candidature.lieu].filter(Boolean).join(" · ");
		texte.append(titre, sousTitre);

		const date = document.createElement("span");
		date.style.cssText = "width:62px;font-size:13.5px;color:#4a5f86";
		date.textContent = formaterDate(candidature.dateCandidature);

		bouton.append(texte, creerBadge(candidature.statut), date);
		bouton.addEventListener("click", () => selectionner(candidature));
		item.append(bouton);
		liste.append(item);
	});
}

async function chargerListe() {
	afficherMessage(erreurPage, "");
	const parametre = etat.filtre ? `?statut=${etat.filtre}` : "";
	try {
		const [reponse] = await Promise.all([appelerApi("GET", apiCandidatures + parametre), chargerCompteurs()]);
		if (reponse.status === 401) return;
		if (!reponse.ok) throw new Error(await messageErreur(reponse));
		etat.candidatures = await reponse.json();
		const selection = etat.candidatures.find(c => c.id === etat.selection?.id) ?? null;
		afficherListe();
		afficherDetail(selection);
	} catch (erreur) {
		afficherMessage(erreurPage, erreur.message || "Impossible de charger vos candidatures.");
	}
}

// ---------- Détail ----------

const detail = {
	vide: $("[data-detail-vide]"),
	contenu: $("[data-detail-contenu]"),
	statut: $("[data-detail-statut]"),
	intitule: $("[data-detail-intitule]"),
	entreprise: $("[data-detail-entreprise]"),
	dates: $("[data-detail-dates]"),
	lien: $("[data-detail-lien]"),
	aPreparer: $("[data-bloc-a-preparer]"),
	lienAnalyser: $("[data-lien-analyser]"),
	jaiPostule: $("[data-jai-postule]"),
	erreurAPreparer: $("[data-erreur-a-preparer]"),
	formulaire: $("[data-formulaire-statut]"),
	select: $("#nouveau-statut"),
	champDate: $("[data-champ-date-entretien]"),
	date: $("#date-entretien"),
	erreurStatut: $("[data-erreur-statut]"),
	final: $("[data-statut-final]"),
	preparation: $("[data-bloc-preparation]"),
	generer: $("[data-generer-preparation]"),
	regenerer: $("[data-regenerer-preparation]"),
	etatPreparation: $("[data-etat-preparation]"),
	erreurPreparation: $("[data-erreur-preparation]"),
	supprimer: $("[data-supprimer]"),
	confirmer: $("[data-confirmer-suppression]"),
	annulerSuppression: $("[data-annuler-suppression]"),
	erreurSuppression: $("[data-erreur-suppression]"),
};
const fiche = {
	section: $("[data-fiche]"),
	titre: $("[data-fiche-titre]"),
	avertissement: $("[data-fiche-avertissement]"),
	contenu: $("[data-fiche-contenu]"),
	meta: $("[data-fiche-meta]"),
};

function selectionner(candidature) {
	if (etat.selection?.id !== candidature.id) fiche.section.hidden = true;
	history.replaceState(null, "", `#candidature-${candidature.id}`);
	afficherDetail(candidature);
	afficherListe();
}

function texteDates(candidature) {
	if (candidature.statut === "A_PREPARER") {
		return `Ajoutée le ${formaterDate(candidature.dateCandidature, "long")} · pas encore envoyée`;
	}
	return `Candidature du ${formaterDate(candidature.dateCandidature, "long")}`
		+ (candidature.dateEntretien ? ` · Entretien le ${formaterDate(candidature.dateEntretien, "jour")}` : "");
}

function afficherDetail(candidature) {
	etat.selection = candidature;
	detail.vide.hidden = Boolean(candidature);
	detail.contenu.hidden = !candidature;
	montrerConfirmation(false);
	if (!candidature) {
		fiche.section.hidden = true;
		return;
	}

	const style = statuts[candidature.statut];
	detail.statut.textContent = candidature.statutLibelle;
	detail.statut.style.background = style?.fond ?? "#e4e9f1";
	detail.statut.style.color = style?.texte ?? "#35476b";
	detail.intitule.textContent = candidature.intitule;
	detail.entreprise.textContent = [candidature.entreprise, candidature.lieu].filter(Boolean).join(" · ");
	detail.dates.textContent = texteDates(candidature);
	const lien = lienSur(candidature.urlOffre);
	detail.lien.hidden = !lien;
	if (lien) detail.lien.href = lien;

	// « À préparer » : un seul geste possible, « J'ai postulé » (le menu de statuts est réservé à la suite)
	const aPreparer = candidature.statut === "A_PREPARER";
	detail.aPreparer.hidden = !aPreparer;
	afficherMessage(detail.erreurAPreparer, "");
	detail.lienAnalyser.href = candidature.offreId
		? `analyser-offre.html?offre=${encodeURIComponent(candidature.offreId)}`
		: "analyser-offre.html";

	const transitions = aPreparer ? [] : candidature.transitionsPossibles ?? [];
	detail.formulaire.hidden = transitions.length === 0;
	detail.final.hidden = aPreparer || transitions.length > 0;
	detail.select.replaceChildren(...transitions.map(code => new Option(statuts[code]?.libelle ?? code, code)));
	detail.date.value = "";
	majChampDate();
	afficherMessage(detail.erreurStatut, "");

	const entretien = candidature.statut === "ENTRETIEN";
	detail.preparation.hidden = !entretien;
	afficherMessage(detail.erreurPreparation, "");
	detail.etatPreparation.textContent = "";
	detail.regenerer.hidden = fiche.section.hidden;
}

function majChampDate() {
	detail.champDate.hidden = detail.select.value !== "ENTRETIEN";
}
detail.select.addEventListener("change", majChampDate);

async function changerStatut(corps, bouton, zoneErreur) {
	if (!etat.selection || bouton.disabled) return;
	bouton.disabled = true;
	afficherMessage(zoneErreur, "");
	try {
		const reponse = await appelerApi("PATCH", `${apiCandidatures}/${etat.selection.id}/statut`, corps);
		if (reponse.status === 401) return;
		if (!reponse.ok) throw new Error(await messageErreur(reponse));
		etat.selection = await reponse.json();
		// La candidature reste visible : si son nouveau statut sort du filtre actif, on revient sur « Toutes »
		if (etat.filtre && etat.filtre !== etat.selection.statut) {
			etat.filtre = "";
			styliserFiltres();
		}
		fiche.section.hidden = true;
		await chargerListe();
	} catch (erreur) {
		afficherMessage(zoneErreur, erreur.message);
	} finally {
		bouton.disabled = false;
	}
}

detail.formulaire.addEventListener("submit", evenement => {
	evenement.preventDefault();
	const corps = { statut: detail.select.value };
	if (corps.statut === "ENTRETIEN" && detail.date.value) corps.dateEntretien = detail.date.value;
	changerStatut(corps, detail.formulaire.querySelector("button[type=submit]"), detail.erreurStatut);
});

detail.jaiPostule.addEventListener("click", () => {
	changerStatut({ statut: "EN_ATTENTE" }, detail.jaiPostule, detail.erreurAPreparer);
});

// ---------- Suppression (« je ne suis plus intéressé(e) ») ----------

function montrerConfirmation(visible) {
	detail.supprimer.hidden = visible;
	detail.confirmer.hidden = !visible;
	detail.annulerSuppression.hidden = !visible;
	afficherMessage(detail.erreurSuppression, "");
}

detail.supprimer.addEventListener("click", () => {
	montrerConfirmation(true);
	detail.confirmer.focus();
});
detail.annulerSuppression.addEventListener("click", () => montrerConfirmation(false));

detail.confirmer.addEventListener("click", async () => {
	const candidature = etat.selection;
	if (!candidature || detail.confirmer.disabled) return;
	detail.confirmer.disabled = true;
	try {
		const reponse = await appelerApi("DELETE", `${apiCandidatures}/${candidature.id}`);
		if (reponse.status === 401) return;
		if (!reponse.ok && reponse.status !== 404) throw new Error(await messageErreur(reponse));
		// L'offre n'intéresse plus le candidat : elle quitte aussi ses offres gardées
		if (candidature.offreId) {
			await appelerApi("DELETE", `/api/v1/offres/${encodeURIComponent(candidature.offreId)}/tri`);
		}
		etat.selection = null;
		fiche.section.hidden = true;
		history.replaceState(null, "", location.pathname);
		await chargerListe();
		afficherMessage(erreurPage, "");
	} catch (erreur) {
		afficherMessage(detail.erreurSuppression, erreur.message);
	} finally {
		detail.confirmer.disabled = false;
	}
});

// ---------- Préparation d'entretien ----------

async function preparer(regenerer) {
	if (!etat.selection) return;
	const candidature = etat.selection;
	detail.generer.disabled = detail.regenerer.disabled = true;
	afficherMessage(detail.erreurPreparation, "");
	detail.etatPreparation.textContent = "Génération en cours… cela peut prendre jusqu'à une minute.";
	try {
		const chemin = `${apiCandidatures}/${candidature.id}/preparation-entretien${regenerer ? "?regenerer=true" : ""}`;
		const reponse = await appelerApi("GET", chemin);
		if (reponse.status === 401) return;
		if (!reponse.ok) throw new Error(await messageErreur(reponse));
		const preparation = await reponse.json();
		if (etat.selection?.id !== candidature.id) return;
		fiche.titre.textContent = `Préparer l'entretien chez ${preparation.entreprise}`;
		fiche.avertissement.textContent = preparation.avertissement;
		afficherMarkdown(preparation.contenuMarkdown, fiche.contenu);
		const quand = new Date(preparation.genereeLe).toLocaleString("fr-FR", { dateStyle: "long", timeStyle: "short" });
		fiche.meta.textContent = `Générée le ${quand} · modèle ${preparation.modele}`;
		fiche.section.hidden = false;
		detail.regenerer.hidden = false;
		detail.etatPreparation.textContent = "Fiche prête, elle s'affiche sous la liste.";
		fiche.section.scrollIntoView({ behavior: "smooth", block: "start" });
	} catch (erreur) {
		detail.etatPreparation.textContent = "";
		afficherMessage(detail.erreurPreparation, erreur.message);
	} finally {
		detail.generer.disabled = detail.regenerer.disabled = false;
	}
}
detail.generer.addEventListener("click", () => preparer(false));
detail.regenerer.addEventListener("click", () => preparer(true));

// ---------- Fenêtre « Préparer ma candidature » ----------

const fenetre = {
	dialogue: $("[data-fenetre-preparation]"),
	formulaire: $("[data-formulaire-preparation]"),
	champPoste: $("[data-champ-poste]"),
	poste: $("#poste"),
	resume: $("[data-resume-offre]"),
	resumeTitre: $("[data-resume-titre]"),
	resumeEntreprise: $("[data-resume-entreprise]"),
	resumeDescription: $("[data-resume-description]"),
	aucuneOffre: $("[data-aucune-offre]"),
	erreur: $("[data-erreur-preparer]"),
	creer: $("[data-creer-candidature]"),
	offres: [],
};

function offreChoisie() {
	return fenetre.offres.find(o => String(o.id) === fenetre.poste.value) ?? null;
}

function majResume() {
	const offre = offreChoisie();
	fenetre.resume.hidden = !offre;
	if (!offre) return;
	fenetre.resumeTitre.textContent = offre.titre;
	fenetre.resumeEntreprise.textContent = [offre.entreprise, offre.lieu].filter(Boolean).join(" · ");
	fenetre.resumeDescription.textContent = offre.description ?? "";
}
fenetre.poste.addEventListener("change", majResume);

async function ouvrirFenetre() {
	afficherMessage(fenetre.erreur, "");
	fenetre.poste.replaceChildren(new Option("Chargement de vos offres…", ""));
	fenetre.champPoste.hidden = false;
	fenetre.aucuneOffre.hidden = true;
	fenetre.resume.hidden = true;
	fenetre.creer.disabled = true;
	fenetre.dialogue.showModal();
	try {
		// Offres qui intéressent le candidat (glissées à droite ou importées), et ses candidatures existantes
		const [reponseOffres, reponseCandidatures] = await Promise.all([
			appelerApi("GET", "/api/v1/offres?choix=GARDEE"),
			appelerApi("GET", apiCandidatures),
		]);
		if (reponseOffres.status === 401 || reponseCandidatures.status === 401) return;
		if (!reponseOffres.ok) throw new Error(await messageErreur(reponseOffres, "Impossible de charger vos offres."));
		if (!reponseCandidatures.ok) throw new Error(await messageErreur(reponseCandidatures));
		const dejaUtilisees = new Set((await reponseCandidatures.json()).map(c => c.offreId).filter(Boolean));
		fenetre.offres = (await reponseOffres.json()).filter(o => !dejaUtilisees.has(o.id));

		if (!fenetre.offres.length) {
			fenetre.champPoste.hidden = true;
			fenetre.aucuneOffre.hidden = false;
			return;
		}
		fenetre.poste.replaceChildren(
			new Option("Choisissez une offre qui vous intéresse", ""),
			...fenetre.offres.map(o => new Option([o.titre, o.entreprise].filter(Boolean).join(" · "), String(o.id))));
		fenetre.creer.disabled = false;
		fenetre.poste.focus();
	} catch (erreur) {
		fenetre.poste.replaceChildren(new Option("—", ""));
		afficherMessage(fenetre.erreur, erreur.message);
	}
}

$("[data-ouvrir-preparation]").addEventListener("click", ouvrirFenetre);
$("[data-fermer-preparation]").addEventListener("click", () => fenetre.dialogue.close());

fenetre.formulaire.addEventListener("submit", async evenement => {
	evenement.preventDefault();
	const offre = offreChoisie();
	if (!offre) {
		afficherMessage(fenetre.erreur, "Choisissez le poste pour lequel vous voulez candidater.");
		return;
	}
	if (fenetre.creer.disabled) return;
	fenetre.creer.disabled = true;
	afficherMessage(fenetre.erreur, "");
	try {
		const reponse = await appelerApi("POST", apiCandidatures, {
			offreId: offre.id,
			intitule: offre.titre.slice(0, 200),
			// une offre importée par lien peut ne pas indiquer l'entreprise
			entreprise: (offre.entreprise || "Entreprise non précisée").slice(0, 200),
			lieu: offre.lieu?.slice(0, 200),
			urlOffre: lienSur(offre.url) ?? undefined,
			descriptionOffre: offre.description?.slice(0, 10000),
		});
		if (reponse.status === 401) return;
		if (!reponse.ok) throw new Error(await messageErreur(reponse));
		const creee = await reponse.json();
		fenetre.dialogue.close();
		etat.filtre = "A_PREPARER";
		etat.selection = creee;
		styliserFiltres();
		await chargerListe();
	} catch (erreur) {
		afficherMessage(fenetre.erreur, erreur.message);
	} finally {
		fenetre.creer.disabled = false;
	}
});

// ---------- Démarrage ----------

for (const bouton of boutonsFiltre) {
	bouton.addEventListener("click", () => {
		etat.filtre = bouton.dataset.filtre;
		styliserFiltres();
		chargerListe();
	});
}

async function demarrer() {
	styliserFiltres();
	const idDansAdresse = Number(location.hash.match(/^#candidature-(\d+)$/)?.[1]);
	if (idDansAdresse) etat.selection = { id: idDansAdresse };
	await chargerListe();
}
demarrer();

// Retour arrière vers une page gardée en mémoire : on recharge la liste et les compteurs.
window.addEventListener("pageshow", evenement => {
	if (evenement.persisted) chargerListe();
});
