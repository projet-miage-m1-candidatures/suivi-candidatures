// Affichage d'un CV avec son modèle, sa couleur, sa police et sa taille ; dates et complétude.
// Partagé par « Mes CV » (miniatures) et « Créer un CV » (aperçu).

// Chaque modèle a sa police et sa couleur par défaut ; « colonnes » : en-tête puis deux colonnes.
export const MODELES = {
	CLASSIQUE: { nom: "Classique", police: "SOURCE_SERIF_4", couleur: "NOIR" },
	MODERNE: { nom: "Moderne", police: "INTER", couleur: "BLEU" },
	COMPACT: { nom: "Compact", police: "IBM_PLEX_SANS", couleur: "NOIR" },
	ELEGANT: { nom: "Élégant", police: "EB_GARAMOND", couleur: "MARINE", colonnes: true },
	EPURE: { nom: "Épuré", police: "LATO", couleur: "ANTHRACITE" },
	CHRONOLOGIQUE: { nom: "Chronologique", police: "GELASIO", couleur: "BLEU" },
};

// Polices libres (licence OFL), intégrées au PDF. Carlito a les mêmes largeurs que Calibri, Gelasio que Georgia.
export const POLICES = {
	CARLITO: { nom: "Carlito (Calibri)", css: "'Carlito', Calibri, Arial, sans-serif" },
	INTER: { nom: "Inter", css: "'Inter', Arial, sans-serif" },
	IBM_PLEX_SANS: { nom: "IBM Plex Sans", css: "'IBM Plex Sans', Arial, sans-serif" },
	LATO: { nom: "Lato", css: "'Lato', Arial, sans-serif" },
	OPEN_SANS: { nom: "Open Sans", css: "'Open Sans', Arial, sans-serif" },
	ROBOTO: { nom: "Roboto", css: "'Roboto', Arial, sans-serif" },
	EB_GARAMOND: { nom: "EB Garamond", css: "'EB Garamond', Garamond, Georgia, serif" },
	GELASIO: { nom: "Gelasio (Georgia)", css: "'Gelasio', Georgia, serif" },
	LORA: { nom: "Lora", css: "'Lora', Georgia, serif" },
	SOURCE_SERIF_4: { nom: "Source Serif 4", css: "'Source Serif 4', Georgia, serif" },
};

// Thèmes de couleur : une couleur pour le nom et les titres, une pour le texte. Tons sobres uniquement.
export const COULEURS = {
	NOIR: { nom: "Noir", titres: "#1b1f24", texte: "#1b1f24" },
	MARINE: { nom: "Bleu marine", titres: "#1f2f4f", texte: "#1b1f24" },
	BLEU: { nom: "Bleu", titres: "#1d4fa8", texte: "#1b1f24" },
	BORDEAUX: { nom: "Bordeaux", titres: "#7a1f2b", texte: "#1b1f24" },
	SAPIN: { nom: "Vert sapin", titres: "#1f4d3a", texte: "#1b1f24" },
	ANTHRACITE: { nom: "Anthracite, texte gris", titres: "#2b2f36", texte: "#4a4f57" },
};

export const TAILLES = {
	PETITE: { nom: "Petite" },
	NORMALE: { nom: "Normale" },
	GRANDE: { nom: "Grande" },
};

// Espace entre les lignes : « Serré » aide à tenir sur une page.
export const INTERLIGNES = {
	SERRE: { nom: "Serré" },
	NORMAL: { nom: "Normal" },
	AERE: { nom: "Aéré" },
};

export const PERMIS = ["AM", "A1", "A2", "A", "B", "BE", "C1", "C1E", "C", "CE", "D1", "D1E", "D", "DE"];

const TEXTES = {
	FR: {
		profil: "Profil", experiences: "Expériences", formations: "Formation", projets: "Projets",
		competences: "Compétences", savoirEtre: "Savoir-être", langues: "Langues", certifications: "Certifications",
		centresInteret: "Centres d'intérêt", nom: "Votre nom", aujourdhui: "aujourd'hui", permis: "Permis",
		immediat: "Disponible immédiatement", aPartirDu: "Disponible à partir du", mention: "Mention", mobilite: "Mobilité :",
		mois: ["janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."],
		moisLongs: ["janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre"],
	},
	EN: {
		profil: "Profile", experiences: "Experience", formations: "Education", projets: "Projects",
		competences: "Skills", savoirEtre: "Soft skills", langues: "Languages", certifications: "Certifications",
		centresInteret: "Interests", nom: "Your name", aujourdhui: "Present", permis: "Driving licence",
		immediat: "Available immediately", aPartirDu: "Available from", mention: "Honours", mobilite: "Mobility:",
		mois: ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"],
		moisLongs: ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"],
	},
};

export function echapper(texte) {
	return String(texte ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
}

const rempli = valeur => typeof valeur === "string" ? valeur.trim() !== "" : Boolean(valeur);

// Complète un contenu (ancien format compris) pour que toutes les listes et tous les champs existent.
export function normaliserContenu(contenu = {}) {
	const ancien = contenu.identite ?? {};
	const identite = {
		prenom: "", nom: "", titre: "", ville: "", email: "", telephone: "", mobilite: "", permis: [], liens: [],
		...ancien,
	};
	if (!Array.isArray(identite.permis)) identite.permis = [];
	if (!Array.isArray(identite.liens)) identite.liens = [];
	if (rempli(ancien.lien) && identite.liens.length === 0) identite.liens = [{ libelle: "Lien", url: ancien.lien }];
	delete identite.lien;
	const profil = contenu.profil ?? ancien.profil ?? "";
	delete identite.profil;
	const liste = cle => Array.isArray(contenu[cle]) ? contenu[cle] : [];
	return {
		identite,
		profil,
		competences: liste("competences").map(g => ({ groupe: "", ...g, elements: Array.isArray(g.elements) ? g.elements : [] })),
		savoirEtre: liste("savoirEtre"),
		centresInteret: liste("centresInteret"),
		experiences: liste("experiences").map(e => ({ poste: "", entreprise: "", lieu: "", debut: "", fin: "", enCours: false, description: "", ...e, realisations: Array.isArray(e.realisations) ? e.realisations : [] })),
		formations: liste("formations").map(({ ecole, ...f }) => ({ diplome: "", etablissement: ecole ?? "", mention: "", debut: "", fin: "", enCours: false, description: "", ...f })),
		projets: liste("projets").map(p => ({ titre: "", lien: "", debut: "", fin: "", enCours: false, description: "", ...p })),
		langues: liste("langues").map(l => ({ langue: "", niveau: "", ...l })),
		certifications: liste("certifications").map(c => ({ nom: "", organisme: "", date: "", lien: "", ...c })),
		disponibilite: { immediate: false, date: "", ...(contenu.disponibilite ?? {}) },
	};
}

// Une date est enregistrée « AAAA » ou « AAAA-MM » ; tout autre texte (ancien format) est affiché tel quel.
export function formaterDate(valeur, langue = "FR") {
	const texte = String(valeur ?? "").trim();
	const m = texte.match(/^(\d{4})(?:-(\d{2}))?$/);
	if (!m) return texte;
	const mois = m[2] ? TEXTES[langue]?.mois[Number(m[2]) - 1] ?? TEXTES.FR.mois[Number(m[2]) - 1] : "";
	return mois ? `${mois} ${m[1]}` : m[1];
}

export function formaterJour(valeur, langue = "FR") {
	const m = String(valeur ?? "").match(/^(\d{4})-(\d{2})-(\d{2})$/);
	if (!m) return String(valeur ?? "");
	const t = TEXTES[langue] ?? TEXTES.FR;
	const jour = Number(m[3]);
	const mois = t.moisLongs[Number(m[2]) - 1];
	return langue === "EN" ? `${mois} ${jour}, ${m[1]}` : `${jour === 1 ? "1er" : jour} ${mois} ${m[1]}`;
}

// « ouverte » : une période avec seulement un début se termine « aujourd'hui » (expériences).
export function periode({ debut, fin, enCours }, langue = "FR", ouverte = false) {
	const t = TEXTES[langue] ?? TEXTES.FR;
	const d = formaterDate(debut, langue);
	const f = formaterDate(fin, langue);
	if (enCours) return d ? `${d} – ${t.aujourdhui}` : "";
	if (d && ouverte && !f) return `${d} – ${t.aujourdhui}`;
	return [d, f].filter(Boolean).join(" – ");
}

function cleChronologique({ debut, fin }) {
	for (const valeur of [debut, fin]) {
		const date = String(valeur ?? "").trim();
		if (/^(?!0000)\d{4}(?:-(0[1-9]|1[0-2]))?$/.test(date)) return date;
		const ancien = date.match(/^(0?[1-9]|1[0-2])\/((?!0000)\d{4})$/);
		if (ancien) return `${ancien[2]}-${ancien[1].padStart(2, "0")}`;
	}
	return "";
}

export function trierChronologiquement(entrees) {
	return [...entrees].sort((a, b) => cleChronologique(b).localeCompare(cleChronologique(a)));
}

// Lien cliquable : seules les adresses web sont acceptées ; « github.com/x » devient « https://github.com/x ».
// Un autre schéma (javascript:, mailto:…) ne donne pas de lien, comme dans le PDF (CvHtml.adresseWeb).
export function adresseWeb(valeur) {
	const texte = String(valeur ?? "").trim();
	if (!texte) return "";
	const url = /^https?:\/\//i.test(texte) ? texte : /^[a-z][a-z0-9+.-]*:/i.test(texte) ? "" : `https://${texte}`;
	if (!/^https?:\/\/[^/?#]+/i.test(url) || /[\s\\<>"{}|^\x60]|%(?![0-9a-f]{2})/i.test(url)) return "";
	try {
		return new URL(url).hostname ? url : "";
	} catch {
		return "";
	}
}

export function nomComplet(identite) {
	return [identite.prenom, identite.nom].map(v => (v ?? "").trim()).filter(Boolean).join(" ");
}

function rendreContenu(cv, marques, editable = false) {
	const c = normaliserContenu(cv.contenu);
	const id = c.identite;
	const langue = cv.langue === "EN" ? "EN" : "FR";
	const t = TEXTES[langue];
	const section = (titre, corps) => corps ? `<section class="cv-section"><h2><span>${titre}</span></h2><div class="cv-corps">${corps}</div></section>` : "";
	// Modifiable (atelier) : chaque texte devient un champ repéré par son chemin dans le contenu.
	// Une marque est une classe (toute la ligne) ou { html } : le texte avec ses mots surlignés, déjà échappé.
	const champ = (chemin, valeur) => {
		const marque = marques?.get(chemin);
		const classe = typeof marque === "string" ? marque : null;
		const texte = marque?.html ?? echapper(valeur);
		if (editable) {
			return `<span class="cv-champ${classe ? ` ${echapper(classe)}` : ""}" data-chemin="${chemin}" contenteditable="plaintext-only" spellcheck="true">${texte}</span>`;
		}
		return classe ? `<mark class="${echapper(classe)}">${texte}</mark>` : texte;
	};
	// Une ligne vide reste affichée dans l'atelier : c'est là qu'on écrit une nouvelle puce.
	const textesRenseignes = (liste, chemin) => liste.flatMap((texte, index) => rempli(texte) || editable ? [champ(`${chemin}.${index}`, texte)] : []);
	const puces = (liste, chemin) => {
		const lignes = textesRenseignes(liste.map(texte => String(texte).trim()), chemin);
		return lignes.length ? `<ul>${lignes.map(l => `<li>${l}</li>`).join("")}</ul>` : "";
	};
	const date = texte => texte ? `<span class="cv-date">${echapper(texte)}</span>` : "";
	const lien = (texte, url) => url && !editable ? `<a href="${echapper(url)}" target="_blank" rel="noopener">${texte}</a>` : texte;
	const description = (chemin, texte) => rempli(texte) ? `<p class="cv-description">${champ(`${chemin}.description`, texte)}</p>` : "";

	const contact = [
		...[id.ville, id.email, id.telephone].filter(rempli).map(echapper),
		...id.liens.flatMap(l => {
			const url = adresseWeb(l.url);
			return url ? [lien(echapper(l.libelle?.trim() || l.url.trim()), url)] : [];
		}),
	].join(" · ");
	const complements = [
		id.permis.length ? `${t.permis} ${id.permis.map(echapper).join(", ")}` : "",
		c.disponibilite.immediate ? t.immediat : rempli(c.disponibilite.date) ? `${t.aPartirDu} ${echapper(formaterJour(c.disponibilite.date, langue))}` : "",
		rempli(id.mobilite) ? `${t.mobilite} ${echapper(id.mobilite.trim())}` : "",
	].filter(Boolean).join(" · ");

	// Les chemins conservent l'indice du formulaire même si l'aperçu masque ou réordonne des entrées.
	const experiences = trierChronologiquement(bilanEntrees(c, "experiences").visibles).map(e => {
		const chemin = `experiences.${c.experiences.indexOf(e)}`;
		return `<div class="cv-item"><p>${date(periode(e, langue, true))}<strong>${champ(`${chemin}.poste`, e.poste)}</strong>${rempli(e.entreprise) ? " · " + champ(`${chemin}.entreprise`, e.entreprise) : ""}${rempli(e.lieu) ? `<span class="cv-sous"> · ${champ(`${chemin}.lieu`, e.lieu)}</span>` : ""}</p>${description(chemin, e.description)}${puces(e.realisations, `${chemin}.realisations`)}</div>`;
	}).join("");
	const formations = trierChronologiquement(bilanEntrees(c, "formations").visibles).map(f => {
		const chemin = `formations.${c.formations.indexOf(f)}`;
		return `<div class="cv-item"><p>${date(periode(f, langue))}<strong>${champ(`${chemin}.diplome`, f.diplome)}</strong>${rempli(f.etablissement) ? " · " + champ(`${chemin}.etablissement`, f.etablissement) : ""}</p>${rempli(f.mention) ? `<p class="cv-sous">${t.mention} ${champ(`${chemin}.mention`, f.mention)}</p>` : ""}${description(chemin, f.description)}</div>`;
	}).join("");
	const projets = bilanEntrees(c, "projets").visibles.map(p => {
		const chemin = `projets.${c.projets.indexOf(p)}`;
		return `<div class="cv-item"><p>${date(periode(p, langue))}<strong>${lien(champ(`${chemin}.titre`, p.titre), adresseWeb(p.lien))}</strong></p>${description(chemin, p.description)}</div>`;
	}).join("");
	const savoirEtre = textesRenseignes(c.savoirEtre, "savoirEtre");
	const competences = bilanEntrees(c, "competences").visibles.map(g => {
		const chemin = `competences.${c.competences.indexOf(g)}`;
		return `<p>${rempli(g.groupe) ? `<strong>${champ(`${chemin}.groupe`, g.groupe)} :</strong> ` : ""}${champ(`${chemin}.elements`, g.elements.join(", "))}</p>`;
	}).join("") + (savoirEtre.length ? `<p><strong>${t.savoirEtre} :</strong> ${savoirEtre.join(", ")}</p>` : "");
	const langues = bilanEntrees(c, "langues").visibles.map(l =>
		champ(`langues.${c.langues.indexOf(l)}.langue`, l.langue) + (rempli(l.niveau) ? ` (${echapper(l.niveau)})` : "")).join(" · ");
	const certifications = bilanEntrees(c, "certifications").visibles.map(x => {
		const chemin = `certifications.${c.certifications.indexOf(x)}`;
		return `<div class="cv-item"><p>${date(formaterDate(x.date, langue))}<strong>${lien(champ(`${chemin}.nom`, x.nom), adresseWeb(x.lien))}</strong>${rempli(x.organisme) ? " · " + champ(`${chemin}.organisme`, x.organisme) : ""}</p></div>`;
	}).join("");
	const interets = textesRenseignes(c.centresInteret, "centresInteret").join(" · ");

	const nom = nomComplet(id) ? echapper(nomComplet(id)) : `<span class="cv-vide">${t.nom}</span>`;
	return `<header class="cv-tete"><h1 class="cv-nom">${nom}</h1>${rempli(id.titre) ? `<p class="cv-titre">${champ("identite.titre", id.titre)}</p>` : ""}${contact ? `<p class="cv-contact">${contact}</p>` : ""}${complements ? `<p class="cv-contact">${complements}</p>` : ""}</header>`
		+ corps(cv, {
			profil: section(t.profil, rempli(c.profil) ? `<p>${champ("profil", c.profil)}</p>` : ""),
			competences: section(t.competences, competences),
			experiences: section(t.experiences, experiences),
			projets: section(t.projets, projets),
			formations: section(t.formations, formations),
			certifications: section(t.certifications, certifications),
			langues: section(t.langues, langues ? `<p>${langues}</p>` : ""),
			centresInteret: section(t.centresInteret, interets ? `<p>${interets}</p>` : ""),
		});
}

// Une colonne : ordre des étapes du formulaire (ETAPES).
// Deux colonnes : l'encadré (sections courtes) puis le parcours, pour garder un ordre de lecture logique.
const COTE = ["profil", "competences", "langues", "certifications", "centresInteret"];
const PRINCIPAL = ["experiences", "projets", "formations"];

function corps(cv, s) {
	if (!MODELES[cv.modele]?.colonnes) {
		return ["profil", "competences", "experiences", "projets", "formations", "certifications", "langues", "centresInteret"].map(cle => s[cle]).join("");
	}
	return `<div class="cv-colonnes"><div class="cv-cote">${COTE.map(cle => s[cle]).join("")}</div>`
		+ `<div class="cv-principal">${PRINCIPAL.map(cle => s[cle]).join("")}</div></div>`;
}

// Réglages d'affichage complétés (anciens CV sans couleur, taille ou interligne : valeurs par défaut).
export function reglages(cv) {
	const modele = MODELES[cv.modele] ? cv.modele : "CLASSIQUE";
	return {
		modele,
		police: POLICES[cv.police] ? cv.police : MODELES[modele].police,
		couleur: COULEURS[cv.couleur] ? cv.couleur : MODELES[modele].couleur,
		taille: TAILLES[cv.taille] ? cv.taille : "NORMALE",
		interligne: INTERLIGNES[cv.interligne] ? cv.interligne : "NORMAL",
	};
}

// Remplit un élément <article> avec le CV, dans son modèle, sa couleur, sa police, sa taille et son interligne.
export function afficherCv(article, cv, marques, { editable = false } = {}) {
	const r = reglages(cv);
	const taille = r.taille === "NORMALE" ? "" : ` taille-${r.taille.toLowerCase()}`;
	const interligne = r.interligne === "NORMAL" ? "" : ` interligne-${r.interligne.toLowerCase()}`;
	article.className = `cv modele-${r.modele.toLowerCase()}${taille}${interligne}`;
	article.style.setProperty("--cv-police", POLICES[r.police].css);
	article.style.setProperty("--cv-titres", COULEURS[r.couleur].titres);
	article.style.setProperty("--cv-texte", COULEURS[r.couleur].texte);
	article.lang = cv.langue === "EN" ? "en" : "fr";
	article.innerHTML = rendreContenu({ ...cv, modele: r.modele }, marques, editable);
}

// Étapes du formulaire, dans l'ordre des sections du CV (indices utilisés par evaluerCv et sectionRemplie).
// « Profil » regroupe l'en-tête du CV (identité, coordonnées, permis, disponibilité) et le résumé.
export const ETAPES = ["Profil", "Compétences", "Expériences", "Projets", "Formation", "Certifications", "Langues", "Vérification"];

// Une section est « remplie » dès qu'elle contient l'essentiel ; les conseils restent dans Vérification.
// Projets et Certifications enrichissent un CV, mais beaucoup de bons CV n'en ont pas : ces deux sections sont
// facultatives. Elles gardent leurs conseils, sans rendre le CV « à compléter ».
export const ETAPES_FACULTATIVES = new Set([3, 5]);

const SECTIONS_ENTREES = {
	competences: { etape: 1, requis: ["elements"] },
	experiences: { etape: 2, requis: ["poste", "entreprise"] },
	projets: { etape: 3, requis: ["titre"] },
	formations: { etape: 4, requis: ["diplome"] },
	certifications: { etape: 5, requis: ["nom"] },
	langues: { etape: 6, requis: ["langue", "niveau"] },
};

const valeurRenseignee = valeur => Array.isArray(valeur) ? valeur.some(rempli) : rempli(valeur);

export function bilanEntrees(contenu, cle) {
	const { requis } = SECTIONS_ENTREES[cle];
	const visibles = [], incompletes = [];
	for (const entree of contenu[cle]) {
		const renseigne = champ => valeurRenseignee(entree[champ]);
		if (cle === "experiences" ? requis.some(renseigne) : renseigne(requis[0])) visibles.push(entree);
		const complete = requis.every(renseigne)
			&& (cle !== "langues" || NIVEAUX_LANGUE.includes(entree.niveau.trim()));
		if (!complete && Object.values(entree).some(valeurRenseignee)) incompletes.push(entree);
	}
	return { visibles, incompletes };
}

export function sectionsAvecEntreesIncompletes(contenuBrut) {
	const contenu = normaliserContenu(contenuBrut);
	return Object.keys(SECTIONS_ENTREES).filter(cle => bilanEntrees(contenu, cle).incompletes.length)
		.map(cle => SECTIONS_ENTREES[cle].etape);
}

// Sections essentielles à compléter (numéros d'étape) : c'est ce qui décide de « CV complet ».
export function sectionsEssentiellesManquantes(contenuBrut) {
	return ETAPES.slice(0, -1).map((_, etape) => etape)
		.filter(etape => !ETAPES_FACULTATIVES.has(etape) && !sectionRemplie(contenuBrut, etape));
}

const SEGMENT_EMAIL = /^[a-z0-9!#$%&'*+/=?^_`{|}~-]+$/i;
const DOMAINE_EMAIL = /^[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+$/i;

function emailValide(email) {
	const [partieLocale, domaine = "", ...restes] = String(email ?? "").trim().split("@");
	return restes.length === 0 && DOMAINE_EMAIL.test(domaine)
		&& partieLocale.split(".").every(segment => SEGMENT_EMAIL.test(segment));
}

function champsProfilManquants({ prenom, nom, titre, email }) {
	return [
		!rempli(prenom) && "le prénom",
		!rempli(nom) && "le nom",
		!rempli(titre) && "le poste visé",
		!emailValide(email) && "une adresse e-mail valide",
	].filter(Boolean);
}

export function sectionRemplie(contenuBrut, etape) {
	const c = normaliserContenu(contenuBrut);
	if (etape === 0) return champsProfilManquants(c.identite).length === 0;
	const cle = Object.keys(SECTIONS_ENTREES).find(cle => SECTIONS_ENTREES[cle].etape === etape);
	if (!cle) return evaluerCv(contenuBrut).aCompleter.length === 0;
	const { visibles, incompletes } = bilanEntrees(c, cle);
	return !incompletes.length && (visibles.length > 0 || (cle === "competences" && c.savoirEtre.some(rempli)));
}

// Niveaux proposés dans le formulaire (cadre européen) : une autre valeur, par exemple importée (« Courant »), est à préciser.
export const NIVEAUX_LANGUE = ["Langue maternelle", "C2", "C1", "B2", "B1", "A2", "A1"];

// Une réalisation commence par un verbe d'action (« Géré », « Conçu »), pas par un nom (« Gestion », « Développement »)
// ni par un infinitif (« Gérer ») : on regarde la terminaison du premier mot.
const DEBUT_SANS_VERBE = /^[\p{L}'’-]*(tion|sion|ment|age|er|ir)$/iu;
const NOMS_SANS_VERBE = new Set(["mise", "veille", "aide", "appui", "responsable"]);
function sansVerbeAction(texte) {
	const mot = texte.trim().split(/\s+/)[0].replace(/[«"“(]/g, "");
	return DEBUT_SANS_VERBE.test(mot) || NOMS_SANS_VERBE.has(mot.toLowerCase());
}

// Conseils de Vérification : des règles simples, sans IA, dans l'ordre des étapes. Chaque conseil renvoie à son étape.
// Cohérence : toute section vide (cercle vide dans la barre d'étapes) a au moins un conseil (testé dans cv-rendu.test.mjs).
export function evaluerCv(contenuBrut) {
	const c = normaliserContenu(contenuBrut);
	const champsProfil = champsProfilManquants(c.identite);
	const experiences = c.experiences.filter(e => rempli(e.poste));
	const textes = experiences.flatMap(e => [e.description, ...e.realisations]).filter(rempli);
	const nbCompetences = c.competences.reduce((n, g) => n + g.elements.length, 0);
	// Une expérience est détaillée avec une description ou au moins deux réalisations.
	const peuDetaillee = experiences.find(e => !rempli(e.description) && e.realisations.filter(rempli).length < 2);
	const realisationsSansVerbe = experiences.flatMap(e => e.realisations).filter(r => rempli(r) && sansVerbeAction(r));
	const languesSansNiveau = c.langues.filter(l => rempli(l.langue) && !NIVEAUX_LANGUE.includes((l.niveau ?? "").trim())).map(l => l.langue.trim());

	const regles = [
		[champsProfil.length === 0, `Complétez votre profil : ${champsProfil.join(", ")}.`, 0, "identite"],
		[rempli(c.profil), "Ajoutez un résumé de deux ou trois lignes en haut du CV.", 0, "profil"], // l'IA peut le proposer
		[c.disponibilite.immediate || rempli(c.disponibilite.date), "Indiquez votre disponibilité.", 0, "disponibilite"],
		[nbCompetences >= 3, "Ajoutez au moins trois compétences techniques au total, tous thèmes confondus. Par exemple : « Langages : SQL, Python, Java ».", 1, "competences.ajout"],
		[experiences.length > 0, "Ajoutez au moins une expérience (stage, emploi, alternance).", 2],
		[experiences.length === 0 || !peuDetaillee, peuDetaillee
			? `Décrivez « ${peuDetaillee.poste.trim()} » : une description ou au moins deux réalisations.`
			: "Décrivez chaque expérience : une description ou au moins deux réalisations.", 2, "experiences.texte"],
		[experiences.length === 0 || textes.some(r => /\d/.test(r)), "Ajoutez un résultat chiffré (pourcentage, volume, durée) dans une expérience.", 2, "experiences.texte"],
		[realisationsSansVerbe.length === 0, `Commencez chaque réalisation par un verbe d'action (« Géré », « Conçu », « Organisé »…), pas par un nom ou un infinitif. À revoir : « ${realisationsSansVerbe[0]?.trim()} »${realisationsSansVerbe.length > 1 ? ` et ${realisationsSansVerbe.length - 1} autre${realisationsSansVerbe.length > 2 ? "s" : ""}` : ""}.`, 2, "experiences.texte"],
		[c.projets.some(p => rempli(p.titre)), "Ajoutez un projet (personnel, universitaire ou professionnel) : il montre concrètement ce que vous savez faire.", 3, "projets.ajout"],
		[c.formations.some(f => rempli(f.diplome)), "Ajoutez votre formation.", 4, "formations.ajout"],
		[c.certifications.some(x => rempli(x.nom)), "Ajoutez une certification si vous en avez une (cours en ligne certifiant, test de langue…).", 5, "certifications.ajout"],
		[c.langues.some(l => rempli(l.langue)), "Indiquez au moins une langue et son niveau.", 6],
		[languesSansNiveau.length === 0, `Indiquez le niveau de chaque langue (A1 à C2, ou langue maternelle) : ${languesSansNiveau.join(", ")}. Les recruteurs le regardent.`, 6, "langues.niveau"],
		[!bilanEntrees(c, "competences").incompletes.length, "Renseignez les compétences des groupes déjà nommés.", 1],
		[!bilanEntrees(c, "experiences").incompletes.length, "Renseignez le poste et l’entreprise de chaque expérience commencée.", 2],
		[!bilanEntrees(c, "projets").incompletes.length, "Donnez un titre à chaque projet commencé.", 3],
		[!bilanEntrees(c, "formations").incompletes.length, "Renseignez le diplôme de chaque formation commencée.", 4],
		[!bilanEntrees(c, "certifications").incompletes.length, "Donnez un nom à chaque certification commencée.", 5],
		[!c.langues.some(l => rempli(l.niveau) && !rempli(l.langue)), "Indiquez la langue qui correspond au niveau sélectionné.", 6],
	];
	return { aCompleter: regles.filter(([ok]) => !ok).map(([, texte, etape, champ]) => ({ texte, etape, ...(champ ? { champ } : {}) })) };
}
