import { appelerApi } from "./api.js";

const API_ANALYSES = "/api/v1/analyses";
const API_OFFRES = "/api/v1/offres";

export class ErreurAnalyse extends Error {
	constructor(statut, message) {
		super(message);
		this.statut = statut;
	}
}

// demande : { cvId, offre: { offreId?, intitule, entreprise, lieu?, url?, texte } }. Renvoie le rapport complet.
export async function creerAnalyse(demande) {
	return requete("POST", API_ANALYSES, demande);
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
