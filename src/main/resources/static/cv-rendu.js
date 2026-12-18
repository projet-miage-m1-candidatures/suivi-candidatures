// Affichage d'un CV avec son modèle, sa couleur, sa police et sa taille ; dates et complétude.
// Partagé par « Mes CV » (miniatures) et « Créer un CV » (aperçu).

// Tous de la famille Harvard : expériences et formations sur deux lignes (intitulé et dates, puis organisme et lieu),
// dates après le texte, liens sur leur propre ligne, séparateur « • », langues et centres d’intérêt regroupés.
// Ils ne diffèrent que par leurs titres de section (« classes », cv-modeles.css). Police et couleur : celles d'un nouveau CV
// de ce modèle. Mêmes modèles côté PDF : ModeleCv.
export const MODELES = {
	CLASSIQUE: { nom: "Classique Harvard", police: "TINOS", couleur: "NOIR", classes: "modele-classique" },
	SOULIGNE: { nom: "Harvard Souligné", police: "TINOS", couleur: "BLEU", classes: "modele-classique filet-dessous" },
	SEPARE: { nom: "Harvard Séparé", police: "TINOS", couleur: "BLEU", classes: "modele-classique filet-dessus" },
	PROLONGE: { nom: "Harvard Prolongé", police: "TINOS", couleur: "BLEU", classes: "modele-classique filet-ligne" },
	CENTRE_SOULIGNE: { nom: "Harvard Centré souligné", police: "TINOS", couleur: "BLEU", classes: "modele-classique filet-dessous titres-centres" },
	CENTRE_SEPARE: { nom: "Harvard Centré séparé", police: "TINOS", couleur: "BLEU", classes: "modele-classique filet-dessus titres-centres" },
};
const SEPARATEUR = " • ";

// Polices libres (licence OFL), intégrées au PDF. Carlito a les mêmes largeurs que Calibri, Gelasio que Georgia,
// Tinos que Times New Roman.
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
	TINOS: { nom: "Tinos (Times New Roman)", css: "'Tinos', 'Times New Roman', serif" },
};

// Thèmes de couleur : une couleur pour le nom et les titres, une pour le texte. Tons sobres uniquement.
export const COULEURS = {
	NOIR: { nom: "Noir", titres: "#1b1f24", texte: "#1b1f24" },
	MARINE: { nom: "Bleu marine", titres: "#1f2f4f", texte: "#1b1f24" },
	BLEU_FONCE: { nom: "Bleu foncé", titres: "#173a78", texte: "#1b1f24" },
	BLEU: { nom: "Bleu", titres: "#1d4fa8", texte: "#1b1f24" },
	BLEU_CLAIR: { nom: "Bleu clair", titres: "#2f6fc6", texte: "#1b1f24" },
	BORDEAUX: { nom: "Bordeaux", titres: "#7a1f2b", texte: "#1b1f24" },
	SAPIN: { nom: "Vert sapin", titres: "#1f4d3a", texte: "#1b1f24" },
	ANTHRACITE: { nom: "Anthracite, texte gris", titres: "#2b2f36", texte: "#4a4f57" },
	GRIS_FONCE: { nom: "Gris foncé", titres: "#3e444d", texte: "#1b1f24" },
	GRIS_ARDOISE: { nom: "Gris ardoise", titres: "#4a5568", texte: "#1b1f24" },
	GRIS_MOYEN: { nom: "Gris moyen", titres: "#6b717b", texte: "#1b1f24" },
};

// Tailles de police en points, comme dans un traitement de texte (TailleCv) : tout le CV en découle (em).
export const TAILLES = [9, 9.5, 10, 10.5, 11, 11.5, 12];
export const TAILLE_CV = 10;
export const TAILLE_LETTRE = 11;
export const nomTaille = taille => `${String(taille).replace(".", ",")} pt`;

// Espace entre les lignes : « Serré » aide à tenir sur une page.
export const INTERLIGNES = {
	SERRE: { nom: "Serré" },
	NORMAL: { nom: "Normal" },
	AERE: { nom: "Aéré" },
};

// En-tête : centré ; en deux parties (le nom et le poste à gauche, les coordonnées à droite) ; ou complet, aligné à
// gauche, à côté de la photo du CV (« photo »). EnteteCv.
export const ENTETES = {
	CENTRE: { nom: "Centré", classe: "" },
	DEUX_PARTIES: { nom: "En deux parties", classe: " entete-deux-parties" },
	PHOTO_GAUCHE: { nom: "Photo à gauche", classe: " entete-photo photo-gauche", photo: true },
	PHOTO_DROITE: { nom: "Photo à droite", classe: " entete-photo photo-droite", photo: true },
};

export const PERMIS = ["AM", "A1", "A2", "A", "B", "BE", "C1", "C1E", "C", "CE", "D1", "D1E", "D", "DE"];

const TEXTES = {
	FR: {
		profil: "Profil", experiences: "Expériences", formations: "Formation", projets: "Projets",
		competences: "Compétences", savoirEtre: "Savoir-être", langues: "Langues", certifications: "Certifications",
		centresInteret: "Centres d’intérêt", nom: "Votre nom", aujourdhui: "aujourd’hui", permis: "Permis",
		languesEtInterets: "Langues et centres d’intérêt", libelleLangues: "Langues :", libelleInterets: "Centres d’intérêt :",
		immediat: "Disponible immédiatement", aPartirDu: "Disponible à partir du", mention: "Mention", mobilite: "Mobilité :",
		mois: ["janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."],
		moisLongs: ["janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre"],
	},
	EN: {
		profil: "Profile", experiences: "Experience", formations: "Education", projets: "Projects",
		competences: "Skills", savoirEtre: "Soft skills", langues: "Languages", certifications: "Certifications",
		centresInteret: "Interests", nom: "Your name", aujourdhui: "Present", permis: "Driving licence",
		languesEtInterets: "Languages and interests", libelleLangues: "Languages:", libelleInterets: "Interests:",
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
		prenom: "", nom: "", titre: "", ville: "", codePostal: "", email: "", telephone: "", mobilite: "", permis: [], liens: [],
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
		formations: liste("formations").map(({ ecole, ...f }) => ({ diplome: "", etablissement: ecole ?? "", lieu: "", mention: "", debut: "", fin: "", enCours: false, description: "", ...f, points: Array.isArray(f.points) ? f.points.map(p => ({ theme: "", texte: "", ...p })) : [] })),
		projets: liste("projets").map(p => ({ titre: "", lien: "", debut: "", fin: "", enCours: false, description: "", ...p })),
		langues: liste("langues").map(l => ({ langue: "", niveau: "", ...l })),
		certifications: liste("certifications").map(c => ({ nom: "", organisme: "", date: "", lien: "", ...c })),
		disponibilite: { immediate: false, date: "", ...(contenu.disponibilite ?? {}) },
		// Titres choisis sur la feuille (« experiences » : « Expérience professionnelle ») ; absent : titre de la langue du CV.
		titres: contenu.titres && typeof contenu.titres === "object" && !Array.isArray(contenu.titres) ? { ...contenu.titres } : {},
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

// « ouverte » : une période avec seulement un début se termine « aujourd’hui » (expériences).
export function periode({ debut, fin, enCours }, langue = "FR", ouverte = false) {
	const t = TEXTES[langue] ?? TEXTES.FR;
	const d = formaterDate(debut, langue);
	const f = formaterDate(fin, langue);
	if (enCours) return d ? `${d} – ${t.aujourdhui}` : "";
	if (d && ouverte && !f) return `${d} – ${t.aujourdhui}`;
	// « avr. 2026 – avr. 2026 » : un seul mois, une seule date (comme DatesCv.periode).
	if (d && d === f) return d;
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

// Lien sans libellé : « https://www.linkedin.com/in/x/ » → « linkedin.com/in/x », lisible imprimé et par un ATS
// (comme CvHtml.adresseCourte). Le lien garde l'adresse complète.
const adresseCourte = url => url.replace(/^https?:\/\/(?:www\.)?|\/$/gi, "");

// « 0782967747 » → « 07 82 96 77 47 », « +33782967747 » → « +33 7 82 96 77 47 » (comme CvHtml.telephone).
// Un autre numéro reste tel quel.
export function telephone(numero) {
	const texte = String(numero ?? "").trim();
	const m = texte.replace(/[\s.-]/g, "").match(/^(0|\+33)([1-9])(\d{2})(\d{2})(\d{2})(\d{2})$/);
	if (!m) return texte;
	return [m[1] === "0" ? `0${m[2]}` : `+33 ${m[2]}`, m[3], m[4], m[5], m[6]].join(" ");
}

export function nomComplet(identite) {
	return [identite.prenom, identite.nom].map(v => (v ?? "").trim()).filter(Boolean).join(" ");
}

function rendreContenu(cv, marques, editable = false, sections = false) {
	const c = normaliserContenu(cv.contenu);
	const id = c.identite;
	const langue = cv.langue === "EN" ? "EN" : "FR";
	const t = TEXTES[langue];
	const sep = SEPARATEUR;
	// Modifiable (atelier) : chaque texte devient un champ repéré par son chemin dans le contenu.
	// Une marque est une classe (toute la ligne) ou { html } : le texte avec ses mots surlignés, déjà échappé.
	// « vide » : texte affiché en grisé quand le champ est vidé (feuille-modifiable.css).
	const champ = (chemin, valeur, vide) => {
		const marque = marques?.get(chemin);
		const classe = typeof marque === "string" ? marque : null;
		const texte = marque?.html ?? echapper(valeur);
		if (editable) {
			return `<span class="cv-champ${classe ? ` ${echapper(classe)}` : ""}" data-chemin="${chemin}"${vide ? ` data-vide="${echapper(vide)}"` : ""} contenteditable="plaintext-only" spellcheck="true">${texte}</span>`;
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
	// La date (ou le lieu) vient après le texte, dans une ligne en tableau (cv-modeles.css) : un ATS la lit juste
	// après son intitulé. Comme sections.html.
	const lien = (texte, url) => url && !editable ? `<a href="${echapper(url)}" target="_blank" rel="noopener">${texte}</a>` : texte;
	const description = (chemin, texte) => rempli(texte) ? `<p class="cv-description">${champ(`${chemin}.description`, texte)}</p>` : "";

	const texte = valeur => rempli(valeur) ? [echapper(valeur)] : [];
	// Code postal puis ville, comme sur une adresse (ContenuCv.Identite.localite) : « 92800 Puteaux ».
	const localite = [id.codePostal, id.ville].map(v => String(v ?? "").trim()).filter(Boolean).join(" ");
	const [ville, email, tel] = [localite, id.email, telephone(id.telephone)].map(texte);
	const liens = id.liens.flatMap(l => {
		const url = adresseWeb(l.url);
		return url ? [lien(echapper(l.libelle?.trim() || adresseCourte(url)), url)] : [];
	});
	// Comme CvHtml.contact : les coordonnées, puis les liens sur leur propre ligne.
	const contact = [[...ville, ...email, ...tel], liens]
		.filter(ligne => ligne.length)
		.map(ligne => `<p class="cv-contact">${ligne.map(item => `<span class="cv-coordonnee">${item}</span>`).join(`<span>${sep}</span>`)}</p>`).join("");
	const complements = [
		id.permis.length ? `${t.permis} ${id.permis.map(echapper).join(", ")}` : "",
		c.disponibilite.immediate ? t.immediat : rempli(c.disponibilite.date) ? `${t.aPartirDu} ${echapper(formaterJour(c.disponibilite.date, langue))}` : "",
		rempli(id.mobilite) ? `${t.mobilite} ${echapper(id.mobilite.trim())}` : "",
	].filter(Boolean).join(sep);

	// Les chemins conservent l'indice du formulaire même si l'aperçu masque ou réordonne des entrées.
	const experiences = trierChronologiquement(bilanEntrees(c, "experiences").visibles).map(e => {
		const chemin = `experiences.${c.experiences.indexOf(e)}`;
		const dates = date(periode(e, langue, true));
		const poste = `<strong>${champ(`${chemin}.poste`, e.poste)}</strong>`;
		const entreprise = rempli(e.entreprise) ? champ(`${chemin}.entreprise`, e.entreprise) : "";
		const lieu = rempli(e.lieu) ? champ(`${chemin}.lieu`, e.lieu) : "";
		const tete = `<p>${poste}${dates}</p>${entreprise || lieu ? `<p class="cv-ligne2">${entreprise}${lieu ? `<span class="cv-lieu">${lieu}</span>` : ""}</p>` : ""}`;
		return `<div class="cv-item">${tete}${description(chemin, e.description)}${puces(e.realisations, `${chemin}.realisations`)}</div>`;
	}).join("");
	const formations = trierChronologiquement(bilanEntrees(c, "formations").visibles).map(f => {
		const chemin = `formations.${c.formations.indexOf(f)}`;
		const dates = date(periode(f, langue));
		const diplome = `<strong>${champ(`${chemin}.diplome`, f.diplome)}</strong>`;
		const etablissement = rempli(f.etablissement) ? champ(`${chemin}.etablissement`, f.etablissement) : "";
		const lieu = rempli(f.lieu) ? champ(`${chemin}.lieu`, f.lieu) : "";
		const mention = rempli(f.mention) ? `${t.mention} ${champ(`${chemin}.mention`, f.mention)}` : "";
		const tete = `<p>${diplome}${mention ? sep + mention : ""}${dates}</p>${etablissement || lieu ? `<p class="cv-ligne2">${etablissement}${lieu ? `<span class="cv-lieu">${lieu}</span>` : ""}</p>` : ""}`;
		// Points clés : une ligne chacun, sans puce, écrits comme un groupe de compétences (sections.html).
		const points = f.points.map((p, j) => rempli(p.texte)
			? `<p>${rempli(p.theme) ? `<strong>${champ(`${chemin}.points.${j}.theme`, p.theme.trim())} :</strong> ` : ""}${champ(`${chemin}.points.${j}.texte`, p.texte.trim())}</p>`
			: "").join("");
		return `<div class="cv-item">${tete}${description(chemin, f.description)}${points}</div>`;
	}).join("");
	const projets = bilanEntrees(c, "projets").visibles.map(p => {
		const chemin = `projets.${c.projets.indexOf(p)}`;
		return `<div class="cv-item"><p><strong>${lien(champ(`${chemin}.titre`, p.titre), adresseWeb(p.lien))}</strong>${date(periode(p, langue))}</p>${description(chemin, p.description)}</div>`;
	}).join("");
	const savoirEtre = textesRenseignes(c.savoirEtre, "savoirEtre");
	const competences = bilanEntrees(c, "competences").visibles.map(g => {
		const chemin = `competences.${c.competences.indexOf(g)}`;
		return `<p>${rempli(g.groupe) ? `<strong>${champ(`${chemin}.groupe`, g.groupe)} :</strong> ` : ""}${champ(`${chemin}.elements`, g.elements.join(", "))}</p>`;
	}).join("") + (savoirEtre.length ? `<p><strong>${t.savoirEtre} :</strong> ${savoirEtre.join(", ")}</p>` : "");
	const langues = bilanEntrees(c, "langues").visibles.map(l =>
		champ(`langues.${c.langues.indexOf(l)}.langue`, l.langue) + (rempli(l.niveau) ? ` (${echapper(l.niveau)})` : "")).join(sep);
	const certifications = bilanEntrees(c, "certifications").visibles.map(x => {
		const chemin = `certifications.${c.certifications.indexOf(x)}`;
		const intitule = `<strong>${lien(champ(`${chemin}.nom`, x.nom), adresseWeb(x.lien))}</strong>${rempli(x.organisme) ? sep + champ(`${chemin}.organisme`, x.organisme) : ""}`;
		return `<div class="cv-item cv-item-ligne"><p>${intitule}${date(formaterDate(x.date, langue))}</p></div>`;
	}).join("");
	const interets = textesRenseignes(c.centresInteret, "centresInteret").join(sep);
	// Une seule section finale quand les deux sont remplies (comme CvHtml).
	const grouper = langues && interets;

	const nom = nomComplet(id) ? echapper(nomComplet(id)) : `<span class="cv-vide">${t.nom}</span>`;
	const titre = rempli(id.titre) ? `<p class="cv-titre">${champ("identite.titre", id.titre)}</p>` : "";
	const disponibilite = complements ? `<p class="cv-contact">${complements}</p>` : "";
	// Titre d'une section : celui choisi pour ce CV, sinon celui de sa langue. Dans l'aperçu de Mon CV (« sections »),
	// il se modifie sur la feuille ; vidé, il montre en grisé le titre par défaut, qu'il reprendra.
	const section = (cle, corpsSection) => {
		const libelle = rempli(c.titres[cle]) ? c.titres[cle].trim() : t[cle];
		return [libelle, editable && sections ? champ(`titres.${cle}`, libelle, t[cle]) : `<span>${echapper(libelle)}</span>`, corpsSection];
	};
	const photo = photoEnTete(cv, editable);
	const aDroite = cv.entete === "PHOTO_DROITE";
	return `<header class="cv-tete">${aDroite ? "" : photo}<div class="cv-tete-texte"><div class="cv-tete-gauche"><h1 class="cv-nom">${nom}</h1>${titre}</div><div class="cv-tete-droite">${contact}${disponibilite}</div></div>${aDroite ? photo : ""}</header>`
		+ corps(cv, {
			profil: section("profil", rempli(c.profil) ? `<p>${champ("profil", c.profil)}</p>` : ""),
			competences: section("competences", competences),
			experiences: section("experiences", experiences),
			projets: section("projets", projets),
			formations: section("formations", formations),
			certifications: section("certifications", certifications),
			langues: grouper
				? section("languesEtInterets", `<p><strong>${t.libelleLangues}</strong> ${langues}</p><p><strong>${t.libelleInterets}</strong> ${interets}</p>`)
				: section("langues", langues ? `<p>${langues}</p>` : ""),
			centresInteret: section("centresInteret", grouper || !interets ? "" : `<p>${interets}</p>`),
		}, sections);

}

// Photo d'un en-tête avec photo (comme cv.html). Modifiable (Mon CV, atelier) : on clique sur la photo pour la changer,
// sur la croix pour la retirer ; sans photo, un rond vide pour en choisir une (photo-cv.js), que le PDF n'a pas.
function photoEnTete(cv, editable) {
	if (!ENTETES[cv.entete]?.photo || !(cv.photo || editable)) return "";
	const image = cv.photo ? `<img class="cv-photo" src="${echapper(cv.photo)}" alt="">` : "";
	if (!editable) return `<div class="cv-tete-photo">${image}</div>`;
	const libelle = cv.photo ? "Changer la photo" : "Ajouter une photo";
	const retirer = cv.photo ? `<button type="button" class="cv-photo-retirer" data-retirer-photo aria-label="Retirer la photo" title="Retirer la photo">×</button>` : "";
	return `<div class="cv-tete-photo" contenteditable="false"><div class="cv-photo-cadre"><button type="button" class="cv-photo cv-photo-choix${cv.photo ? "" : " cv-photo-vide"}" data-photo aria-label="${libelle}" title="${libelle}">${image || "<span>Ajouter une photo</span>"}</button>${retirer}</div></div>`;
}

// Ordre des sections après le profil, toujours en tête : un réglage du CV (« ordreSections »), comme OrdreSections.java.
// Par défaut, l'ordre des étapes du formulaire (ETAPES).
export const ORDRE_SECTIONS = ["competences", "experiences", "projets", "formations", "certifications", "langues", "centresInteret"];

/** Ordre enregistré complété : sections inconnues ou en double retirées, sections manquantes ajoutées à la fin. */
export function normaliserOrdre(ordre) {
	return [...new Set([...(Array.isArray(ordre) ? ordre : []).filter(cle => ORDRE_SECTIONS.includes(cle)), ...ORDRE_SECTIONS])];
}

/** Place « cle » juste avant la section « avant », ou juste après la section « apres » ; renvoie le nouvel ordre. */
export function deplacerSection(ordre, cle, { avant, apres }) {
	const reste = normaliserOrdre(ordre).filter(c => c !== cle);
	reste.splice(avant ? reste.indexOf(avant) : reste.indexOf(apres) + 1, 0, cle);
	return reste;
}

// Une section vide n'est pas affichée. « reglables » (aperçu de Mon CV) : flèches pour la monter ou la descendre
// d'un cran, parmi les sections affichées ; le profil, toujours en tête, n'en a pas.
function corps(cv, sections, reglables) {
	const ordre = reglages(cv).ordreSections;
	const rendre = cles => {
		const visibles = cles.filter(cle => sections[cle][2]);
		return visibles.map((cle, i) => {
			const [titre, enTete, contenu] = sections[cle];
			const nom = echapper(titre);
			const avant = visibles[i - 1] === "profil" ? undefined : visibles[i - 1];
			const fleches = reglables && cle !== "profil" ? `<span class="cv-deplacer" contenteditable="false">`
				+ `<button type="button" data-deplacer="${cle}" data-avant="${avant ?? ""}" aria-label="Monter la section ${nom}" title="Monter la section"${avant ? "" : " disabled"}>↑</button>`
				+ `<button type="button" data-deplacer="${cle}" data-apres="${visibles[i + 1] ?? ""}" aria-label="Descendre la section ${nom}" title="Descendre la section"${visibles[i + 1] ? "" : " disabled"}>↓</button></span>` : "";
			return `<section class="cv-section" data-section="${cle}">${fleches}<h2>${enTete}</h2><div class="cv-corps">${contenu}</div></section>`;
		}).join("");
	};
	return rendre(["profil", ...ordre]);
}

// Réglages d'affichage complétés (anciens CV sans couleur, taille ou interligne : valeurs par défaut).
export function reglages(cv) {
	const modele = MODELES[cv.modele] ? cv.modele : "CLASSIQUE";
	return {
		modele,
		police: POLICES[cv.police] ? cv.police : MODELES[modele].police,
		couleur: COULEURS[cv.couleur] ? cv.couleur : MODELES[modele].couleur,
		taille: TAILLES.includes(cv.taille) ? cv.taille : TAILLE_CV,
		interligne: INTERLIGNES[cv.interligne] ? cv.interligne : "NORMAL",
		entete: ENTETES[cv.entete] ? cv.entete : "CENTRE",
		ordreSections: normaliserOrdre(cv.ordreSections),
	};
}

// Remplit un élément <article> avec le CV, dans son modèle, son en-tête, sa couleur, sa police, sa taille et son interligne.
// « sections » (aperçu de Mon CV, avec editable) : flèches pour déplacer les sections et titres modifiables.
export function afficherCv(article, cv, marques, { editable = false, sections = false } = {}) {
	const r = reglages(cv);
	const interligne = r.interligne === "NORMAL" ? "" : ` interligne-${r.interligne.toLowerCase()}`;
	article.className = `cv ${MODELES[r.modele].classes}${ENTETES[r.entete].classe}${interligne}`;
	article.style.fontSize = `${r.taille}pt`;
	article.style.setProperty("--cv-police", POLICES[r.police].css);
	article.style.setProperty("--cv-titres", COULEURS[r.couleur].titres);
	article.style.setProperty("--cv-texte", COULEURS[r.couleur].texte);
	article.lang = cv.langue === "EN" ? "en" : "fr";
	article.innerHTML = rendreContenu({ ...cv, modele: r.modele, entete: r.entete }, marques, editable, sections);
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
