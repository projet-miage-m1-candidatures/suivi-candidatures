import { appelerApi } from "./api.js";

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
		police: "SOURCE_SERIF_4",
		couleur: "NOIR",
		taille: "NORMALE",
		interligne: "NORMAL",
		contenu: {
			identite: { prenom: "", nom: "", titre: "", ville: "", email: "", telephone: "", mobilite: "", permis: [], liens: [] },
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

// Relecture par l'IA : propositions { chemin, avant, apres, raison } sur le CV enregistré. Rien n'est modifié côté serveur.
// analyseId : adapter le CV à l'offre de ce rapport d'analyse (« Adapter mon CV avec l'IA »).
export async function proposerAmeliorations(id, enUnClic = false, analyseId = null) {
	const parametres = new URLSearchParams();
	if (enUnClic) parametres.set("enUnClic", "true");
	if (analyseId) parametres.set("analyse", analyseId);
	return requeteCv("POST", `/${encodeURIComponent(id)}/ameliorations${parametres.size ? `?${parametres}` : ""}`);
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
