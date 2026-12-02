import { appelerApi } from "./api.js";

const API_ANALYSES = "/api/v1/analyses";
const API_OFFRES = "/api/v1/offres";

export class ErreurAnalyse extends Error {
	constructor(statut, message) {
		super(message);
		this.statut = statut;
	}
}

const SUIVI_MS = 2000;
const pause = ms => new Promise(fin => setTimeout(fin, ms));

// demande : { cvId, offre: { offreId?, intitule, entreprise, lieu?, url?, texte } }. Renvoie le rapport complet.
// L'analyse tourne en arrière-plan (elle peut dépasser les 30 s qu'accorde l'hébergeur à une requête) :
// on la lance, puis on demande toutes les 2 s si elle est terminée.
export async function creerAnalyse(demande) {
	const { id } = await requete("POST", `${API_ANALYSES}/travaux`, demande);
	for (;;) {
		await pause(SUIVI_MS);
		const travail = await requete("GET", `${API_ANALYSES}/travaux/${encodeURIComponent(id)}`).catch(erreur => {
			// Travail perdu (serveur redémarré) : pas un 404, qui veut dire « CV introuvable » pour les pages.
			throw erreur.statut === 404 ? new ErreurAnalyse(503, erreur.message) : erreur;
		});
		if (travail.etat === "TERMINE") return lireAnalyse(travail.analyseId);
		if (travail.etat === "ECHEC") throw new ErreurAnalyse(travail.statut, travail.detail);
	}
}

// Résumés du plus récent au plus ancien : { id, dateCreation, score, niveau, cvTitre, intitule, entreprise }.
export async function listerAnalyses() {
	return requete("GET", API_ANALYSES);
}

export async function lireAnalyse(id) {
	return requete("GET", `${API_ANALYSES}/${encodeURIComponent(id)}`);
}

export async function supprimerAnalyse(id) {
	return requete("DELETE", `${API_ANALYSES}/${encodeURIComponent(id)}`);
}

// Import d'une offre par son lien (recherche d'offres) : sert à pré-remplir le formulaire de l'offre.
export async function importerOffre(url) {
	return requete("POST", `${API_OFFRES}/import`, { url });
}

export async function lireOffre(id) {
	return requete("GET", `${API_OFFRES}/${encodeURIComponent(id)}`);
}

export async function listerOffresGardees() {
	return requete("GET", `${API_OFFRES}?choix=GARDEE`);
}

// Copie créée par « Garder cette version » depuis un rapport : le navigateur la retient, pour que le rapport la retrouve
// même si l'on y revient par le menu ou par le bouton « précédent ». Stockage local : absent en navigation privée.
const cleCopie = rapportId => `copie-du-rapport-${rapportId}`;

export function retenirCopie(rapportId, cvId) {
	try { localStorage.setItem(cleCopie(rapportId), String(cvId)); } catch { /* stockage indisponible : on s'en passe */ }
}

export function copieRetenue(rapportId) {
	try {
		const cvId = Number(localStorage.getItem(cleCopie(rapportId)));
		return Number.isSafeInteger(cvId) && cvId > 0 ? cvId : null;
	} catch {
		return null;
	}
}

export function oublierCopie(rapportId) {
	try { localStorage.removeItem(cleCopie(rapportId)); } catch { /* rien à oublier */ }
}

// Même CV (dans sa version actuelle) et même copie de l'offre que le rapport. Les champs vides ne sont pas envoyés.
export function demandeDeRelance(rapport) {
	const offre = {};
	for (const nom of ["offreId", "intitule", "entreprise", "lieu", "url", "texte"]) {
		if (rapport.offre[nom]) offre[nom] = rapport.offre[nom];
	}
	return { cvId: rapport.cv.id, offre };
}

export const NIVEAUX = {
	PRET: { libelle: "Prêt à envoyer", classe: "pret" },
	A_RENFORCER: { libelle: "À renforcer", classe: "renforcer" },
	A_RETRAVAILLER: { libelle: "À retravailler", classe: "retravailler" },
};

async function requete(methode, chemin, corps) {
	const reponse = await appelerApi(methode, chemin, corps);
	if (!reponse.ok) {
		const probleme = await reponse.json().catch(() => null);
		throw new ErreurAnalyse(reponse.status, probleme?.detail ?? `La requête a échoué (${reponse.status}).`);
	}
	if (reponse.status !== 204) return reponse.json();
}
