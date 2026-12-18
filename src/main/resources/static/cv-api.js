import { appelerApi, suivreTravail } from "./api.js";

const API_CV = "/api/v1/cv";

export class ErreurCv extends Error {
	constructor(statut, message) {
		super(message);
		this.statut = statut;
	}
}

export function nouveauCv() {
	return {
		titre: "",
		langue: "FR",
		modele: "CLASSIQUE",
		police: "TINOS",
		couleur: "NOIR",
		taille: 10,
		interligne: "NORMAL",
		entete: "CENTRE",
		contenu: {
			identite: { prenom: "", nom: "", titre: "", ville: "", codePostal: "", email: "", telephone: "", mobilite: "", permis: [], liens: [] },
			profil: "",
			competences: [],
			savoirEtre: [],
			centresInteret: [],
			experiences: [],
			formations: [],
			projets: [],
			langues: [],
			certifications: [],
			disponibilite: { immediate: false, date: "" },
		},
	};
}

export async function listerCv() {
	return requeteCv("GET", "");
}

export async function lireCv(id) {
	return requeteCv("GET", `/${encodeURIComponent(id)}`);
}

export async function creerCv(cv) {
	return requeteCv("POST", "", cv);
}

export async function enregistrerCv(cv) {
	return requeteCv("PUT", `/${encodeURIComponent(cv.id)}`, cv);
}

export async function supprimerCv(id) {
	return requeteCv("DELETE", `/${encodeURIComponent(id)}`);
}

export async function dupliquerCv(id) {
	return requeteCv("POST", `/${encodeURIComponent(id)}/copie`);
}

// Analyse un fichier (PDF, DOCX, TXT, PNG, JPG) avec l'IA. Rien n'est enregistré : renvoie { langue, contenu }.
export async function importerCv(fichier) {
	const donnees = new FormData();
	donnees.append("fichier", fichier);
	return requeteCv("POST", "/import", donnees);
}

// Relecture par l'IA sur le CV enregistré, en arrière-plan (sur un CV complet, l'IA peut dépasser 30 s) : renvoie
// { propositions, conseils }, des propositions { chemin, avant, apres, raison }. Rien n'est modifié côté serveur.
// chiffres : les versions en un clic peuvent contenir [nombre], que le candidat remplace avant d'accepter.
export async function proposerAmeliorationsEnArrierePlan(id, { enUnClic = false, chiffres = false } = {}) {
	const parametres = new URLSearchParams({ ...(enUnClic && { enUnClic: "true" }), ...(chiffres && { chiffres: "true" }) });
	const { id: travail } = await requeteCv("POST", `/${encodeURIComponent(id)}/ameliorations/travaux${parametres.size ? `?${parametres}` : ""}`);
	return suivreTravail(() => requeteCv("GET", `/ameliorations/travaux/${encodeURIComponent(travail)}`),
		(statut, message) => new ErreurCv(statut, message));
}

// Nouvelle version d'une proposition. consigne : PLUS_COURT, AUTRE_VERSION ou SANS_CHIFFRE.
// Une proposition née d'une réponse du candidat renvoie sa question et sa réponse : l'IA garde ces faits.
export async function reformulerProposition(id, { chemin, avant, apres, source }, consigne) {
	const corps = { chemin, avant, apres, consigne };
	if (source) Object.assign(corps, { question: source.question, reponse: source.reponse });
	return requeteCv("POST", `/${encodeURIComponent(id)}/ameliorations/reformuler`, corps);
}

// Réponse du candidat à un conseil de l'IA : l'IA propose une nouvelle version du champ qui l'intègre.
export async function integrerReponse(id, { chemin, avant, question, reponse }) {
	return requeteCv("POST", `/${encodeURIComponent(id)}/ameliorations/integrer`, { chemin, avant, question, reponse });
}

// Atelier CV : une proposition { chemin, avant, apres, raison } pour une exigence de l'offre. L'IA choisit la ligne
// parmi « chemins », reprend l'un des « termes » exacts (ou sa traduction parmi « variantes » si le CV est dans
// l'autre langue) et rédige une phrase complète ; « contexte » cite l'offre.
// Sans réponse (204) : aucune expérience du CV ne relève du domaine demandé.
// aGarder : les termes que la ligne réécrite doit garder (atelier-cv.js, termesAGarder), vérifiés par le serveur.
export async function proposerPourExigence(id, { libelle, termes, conseil, contexte, chemins, variantes = [], experienceDeDomaine = false, aGarder = [] }) {
	return requeteCv("POST", `/${encodeURIComponent(id)}/ameliorations/exigence`,
		{ libelle, termes, conseil, contexte, chemins, variantes, experienceDeDomaine, aGarder });
}

// Photo du CV (JPEG déjà recadré, photo-cv.js) : renvoie le CV, dont « photo », l'adresse de la nouvelle photo.
export async function envoyerPhoto(id, image) {
	const donnees = new FormData();
	donnees.append("photo", image, "photo.jpg");
	return requeteCv("POST", `/${encodeURIComponent(id)}/photo`, donnees);
}

export async function retirerPhoto(id) {
	return requeteCv("DELETE", `/${encodeURIComponent(id)}/photo`);
}

export async function telechargerPdf(id) {
	const reponse = await appelerCv("GET", `/${encodeURIComponent(id)}/pdf`);
	const disposition = reponse.headers.get("Content-Disposition");
	const nom = disposition?.match(/filename="([^"]+)"/i)?.[1] ?? "CV.pdf";
	const url = URL.createObjectURL(await reponse.blob());
	const lien = document.createElement("a");
	lien.href = url;
	lien.download = nom;
	document.body.append(lien);
	lien.click();
	lien.remove();
	setTimeout(() => URL.revokeObjectURL(url), 1000);
}

async function requeteCv(methode, chemin, corps) {
	const reponse = await appelerCv(methode, chemin, corps);
	if (reponse.status !== 204) {
		return reponse.json();
	}
}

async function appelerCv(methode, chemin, corps) {
	const reponse = await appelerApi(methode, `${API_CV}${chemin}`, corps);
	if (!reponse.ok) {
		const probleme = await reponse.json().catch(() => null);
		throw new ErreurCv(reponse.status, probleme?.detail ?? `La requête sur les CV a échoué (${reponse.status}).`);
	}
	return reponse;
}
