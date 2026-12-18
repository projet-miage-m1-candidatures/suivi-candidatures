import assert from "node:assert/strict";
import { test } from "node:test";

import { ETAPES, TAILLES, adresseWeb, afficherCv, bilanEntrees, deplacerSection, evaluerCv, nomTaille, normaliserContenu, normaliserOrdre, periode, reglages, sectionRemplie, sectionsAvecEntreesIncompletes, sectionsEssentiellesManquantes, telephone, trierChronologiquement } from "../../main/resources/static/cv-rendu.js";

const SECTIONS = ETAPES.length - 1; // toutes les étapes sauf « Vérification »

const complet = () => ({
	identite: { prenom: "Alex", nom: "Moreau", titre: "Data engineer", email: "alex.moreau@exemple.fr" },
	profil: "Étudiant en M1 MIAGE, je conçois des pipelines de données.",
	competences: [{ groupe: "Langages", elements: ["SQL", "Python", "Java"] }],
	experiences: [{ poste: "Stagiaire data", entreprise: "Nordlys", realisations: ["Réduit de 40 % le temps de chargement", "Tests de qualité"] }],
	projets: [{ titre: "Pipeline de données" }],
	formations: [{ diplome: "M1 MIAGE" }],
	certifications: [{ nom: "Data Engineer" }],
	langues: [{ langue: "Anglais", niveau: "B2" }],
	disponibilite: { immediate: true },
});

// Chaque section vide (cercle vide dans la barre d'étapes) doit avoir au moins un conseil vers son étape.
function verifierCoherence(contenu) {
	const etapesConseillees = new Set(evaluerCv(contenu).aCompleter.map(conseil => conseil.etape));
	for (let etape = 0; etape < SECTIONS; etape += 1) {
		if (!sectionRemplie(contenu, etape)) {
			assert.ok(etapesConseillees.has(etape), `section « ${ETAPES[etape]} » vide sans conseil`);
		}
	}
}

test("un CV complet n'a aucun conseil et toutes ses sections sont remplies", () => {
	const contenu = complet();
	assert.deepEqual(evaluerCv(contenu).aCompleter, []);
	for (let etape = 0; etape < SECTIONS; etape += 1) assert.ok(sectionRemplie(contenu, etape), ETAPES[etape]);
});

test("un poste visé vide laisse le profil à compléter", () => {
	const contenu = complet();
	contenu.identite.titre = "   ";
	assert.equal(sectionRemplie(contenu, 0), false);
	assert.deepEqual(sectionsEssentiellesManquantes(contenu), [0]);
	assert.deepEqual(evaluerCv(contenu).aCompleter, [
		{ texte: "Complétez votre profil : le poste visé.", etape: 0, champ: "identite" },
	]);
});

test("le profil attend un e-mail valide pour être compté comme rempli", () => {
	const contenu = complet();
	for (const email of ["", "alex", "alex@exemple", "alex@-exemple.fr", "alex moreau@exemple.fr", "alex..moreau@exemple.fr"]) {
		contenu.identite.email = email;
		assert.equal(sectionRemplie(contenu, 0), false, email);
		assert.deepEqual(sectionsEssentiellesManquantes(contenu), [0], email);
		assert.match(evaluerCv(contenu).aCompleter[0].texte, /adresse e-mail valide/);
	}
	contenu.identite.email = "  alex.moreau+cv@Contact.Exemple.fr  ";
	assert.equal(sectionRemplie(contenu, 0), true);
	assert.deepEqual(sectionsEssentiellesManquantes(contenu), []);
	assert.deepEqual(evaluerCv(contenu).aCompleter, []);
});

test("chaque section vidée donne un conseil vers son étape", () => {
	const vider = {
		competences: c => { c.competences = []; },
		experiences: c => { c.experiences = []; },
		projets: c => { c.projets = []; },
		formations: c => { c.formations = []; },
		certifications: c => { c.certifications = []; },
		langues: c => { c.langues = []; },
	};
	for (const [section, retirer] of Object.entries(vider)) {
		const contenu = complet();
		retirer(contenu);
		verifierCoherence(contenu);
		assert.ok(evaluerCv(contenu).aCompleter.length > 0, section);
	}
});

test("un CV vide a un conseil pour chaque section", () => {
	verifierCoherence({});
	const etapes = new Set(evaluerCv({}).aCompleter.map(conseil => conseil.etape));
	assert.deepEqual([...etapes].sort(), [0, 1, 2, 3, 4, 5, 6]);
});

test("sans expérience, on ne demande pas aussi de la détailler", () => {
	const contenu = complet();
	contenu.experiences = [];
	const conseils = evaluerCv(contenu).aCompleter.filter(conseil => conseil.etape === 2);
	assert.equal(conseils.length, 1);
});

test("une langue sans niveau du cadre européen donne un conseil vers l'étape Langues", () => {
	const contenu = complet();
	contenu.langues = [{ langue: "Français", niveau: "Langue maternelle" }, { langue: "Anglais", niveau: "Courant" }, { langue: "Espagnol", niveau: "" }];
	const conseil = evaluerCv(contenu).aCompleter.find(c => c.etape === 6);
	assert.match(conseil.texte, /Anglais, Espagnol/);
	assert.doesNotMatch(conseil.texte, /Français/);
});

test("une langue sans niveau reconnu laisse la section Langues à compléter", () => {
	const contenu = complet();
	contenu.langues = [{ langue: "Français", niveau: "Langue maternelle" }, { langue: "Anglais", niveau: "Courant" }];
	assert.equal(sectionRemplie(contenu, 6), false);
	contenu.langues[1].niveau = "C1";
	assert.equal(sectionRemplie(contenu, 6), true);
	contenu.langues.push({ langue: "", niveau: "" });
	assert.equal(sectionRemplie(contenu, 6), true, "une ligne vide ne compte pas");
});

test("Projets et Certifications sont facultatives : vides, le CV reste complet", () => {
	const contenu = complet();
	contenu.projets = [];
	contenu.certifications = [];
	assert.deepEqual(sectionsEssentiellesManquantes(contenu), []);
	contenu.formations = [];
	contenu.langues = [];
	assert.deepEqual(sectionsEssentiellesManquantes(contenu), [4, 6]);
});

test("une réalisation qui commence par un nom ou un infinitif donne un conseil", () => {
	for (const realisation of ["Gestion de la stratégie de communication", "Organiser des événements", "Mise en place d'un entrepôt"]) {
		const contenu = complet();
		contenu.experiences[0].realisations = ["Réduit de 40 % le temps de chargement", realisation];
		assert.ok(evaluerCv(contenu).aCompleter.some(c => c.etape === 2 && c.texte.includes(realisation)), realisation);
	}
	for (const realisation of ["Géré la stratégie de communication", "Mis en place un entrepôt", "Built a data pipeline"]) {
		const contenu = complet();
		contenu.experiences[0].realisations = ["Réduit de 40 % le temps de chargement", realisation];
		assert.deepEqual(evaluerCv(contenu).aCompleter, [], realisation);
	}
});

test("les lignes commencées sont signalées et le bilan compte ce qui apparaît dans le CV", () => {
	const contenu = normaliserContenu(complet());
	contenu.experiences[0].entreprise = "";
	contenu.projets = [{ titre: "", description: "Projet commencé" }, { titre: "" }];
	assert.equal(sectionRemplie(contenu, 2), false);
	assert.deepEqual(sectionsEssentiellesManquantes(contenu), [2]);
	assert.deepEqual(sectionsAvecEntreesIncompletes(contenu), [2, 3]);
	assert.deepEqual(bilanEntrees(contenu, "projets"), { visibles: [], incompletes: [contenu.projets[0]] });
});

test("le tri chronologique garde les indices de saisie et accepte les dates historiques", () => {
	const ancien = { debut: "04/2024" };
	const recent = { debut: "2025-02" };
	const sansDate = {};
	const entrees = [sansDate, ancien, recent];
	assert.deepEqual(trierChronologiquement(entrees), [recent, ancien, sansDate]);
	assert.deepEqual(entrees, [sansDate, ancien, recent]);
});

test("le surlignage cible le champ par son indice avant le tri et le filtrage", () => {
	const article = { style: { setProperty() {} } };
	const cv = { contenu: {
		identite: { titre: "Master" },
		formations: [
			{ diplome: "Master", etablissement: "Nanterre", debut: "2023" },
			{ diplome: "Master", etablissement: "Paris", debut: "2025" },
		],
		projets: [{ titre: "" }, { titre: "Tests & données", lien: "example.test/projet" }],
	} };
	const marques = new Map([
		["formations.0.diplome", "ia-acceptee"],
		["projets.1.titre", "ia-attente"],
	]);

	afficherCv(article, cv, marques);
	const paris = '<p class="cv-ligne2">Paris</p>';
	const nanterre = '<strong><mark class="ia-acceptee">Master</mark></strong>';
	assert.ok(article.innerHTML.includes('<p class="cv-titre">Master</p>'));
	assert.ok(article.innerHTML.includes(paris));
	assert.ok(article.innerHTML.includes(nanterre));
	assert.ok(article.innerHTML.indexOf(paris) < article.innerHTML.indexOf(nanterre));
	assert.match(article.innerHTML, /href="https:\/\/example\.test\/projet"[^>]*><mark class="ia-attente">Tests &amp; données<\/mark><\/a>/);

	afficherCv(article, cv);
	assert.doesNotMatch(article.innerHTML, /<mark/);
});

test("un lien web exige un hôte et accepte les adresses saisies sans protocole", () => {
	assert.equal(adresseWeb("https://"), "");
	assert.equal(adresseWeb("https:///example.test"), "");
	assert.equal(adresseWeb("exemple invalide"), "");
	assert.equal(adresseWeb("example.test/%zz"), "");
	assert.equal(adresseWeb("example.test/projet"), "https://example.test/projet");
});

test("une fin mémorisée est ignorée quand la période est en cours", () => {
	assert.equal(periode({ debut: "", fin: "2024", enCours: true }), "");
	assert.equal(periode({ debut: "2023", fin: "2024", enCours: true }), "2023 – aujourd’hui");
	assert.equal(periode({ debut: "", fin: "2024", enCours: false }), "2024");
});

test("deux dates identiques n'en font qu'une, deux mois différents restent une période", () => {
	assert.equal(periode({ debut: "2026-04", fin: "2026-04" }), "avr. 2026");
	assert.equal(periode({ debut: "2026", fin: "2026" }), "2026");
	assert.equal(periode({ debut: "2026-04", fin: "2026-05" }), "avr. 2026 – mai 2026");
});

test("un numéro français est groupé par deux chiffres, un autre numéro reste tel quel", () => {
	assert.equal(telephone("0782967747"), "07 82 96 77 47");
	assert.equal(telephone(" 07.82.96.77.47 "), "07 82 96 77 47");
	assert.equal(telephone("+33782967747"), "+33 7 82 96 77 47");
	assert.equal(telephone("+380 44 123 4567"), "+380 44 123 4567");
	assert.equal(telephone("0012"), "0012");
	assert.equal(telephone(undefined), "");
});

test("le Classique (Harvard) met expériences et formations sur deux lignes, avec des « • » et les dates après le texte", () => {
	const article = { style: { setProperty() {} } };
	const contenu = {
		identite: { prenom: "Alex", nom: "Moreau", ville: "Paris", email: "alex@exemple.fr", telephone: "0600000000" },
		experiences: [{ poste: "Data engineer", entreprise: "Nordlys", lieu: "Lyon", debut: "2024-01", fin: "2025-06" }],
		formations: [{ diplome: "Master MIAGE", etablissement: "Université Paris Nanterre", lieu: "Nanterre", mention: "Très bien", debut: "2025" }],
		langues: [{ langue: "Anglais", niveau: "B2" }, { langue: "Espagnol", niveau: "A2" }],
	};
	afficherCv(article, { modele: "CLASSIQUE", contenu });
	const classique = article.innerHTML;
	// Chaque coordonnée dans sa balise, comme cv.html : le moteur PDF lit ainsi l'en-tête dans l'ordre.
	assert.ok(classique.includes('<p class="cv-contact"><span class="cv-coordonnee">Paris</span><span> • </span><span class="cv-coordonnee">alex@exemple.fr</span><span> • </span><span class="cv-coordonnee">06 00 00 00 00</span></p>'));
	// Harvard : la date (ou le lieu) suit le texte, comme dans sections.html : un ATS la lit juste après son intitulé.
	assert.ok(classique.includes('<p><strong>Data engineer</strong><span class="cv-date">janv. 2024 – juin 2025</span></p><p class="cv-ligne2">Nordlys<span class="cv-lieu">Lyon</span></p>'));
	assert.ok(classique.includes('<p><strong>Master MIAGE</strong> • Mention Très bien<span class="cv-date">2025</span></p><p class="cv-ligne2">Université Paris Nanterre<span class="cv-lieu">Nanterre</span></p>'));
	assert.ok(classique.includes("Anglais (B2) • Espagnol (A2)"));
	assert.ok(!classique.includes("Langues et centres"));

	afficherCv(article, { modele: "CLASSIQUE", contenu: { ...contenu, centresInteret: ["Natation", "Échecs"] } });
	assert.ok(article.innerHTML.includes("<h2><span>Langues et centres d’intérêt</span></h2>"));
	assert.ok(article.innerHTML.includes("<p><strong>Langues :</strong> Anglais (B2) • Espagnol (A2)</p><p><strong>Centres d’intérêt :</strong> Natation • Échecs</p>"));
	assert.ok(!article.innerHTML.includes("<h2><span>Langues</span></h2>"));
	assert.ok(!classique.includes(" · "));

	afficherCv(article, { modele: "CLASSIQUE", contenu: { ...contenu, identite: { ...contenu.identite, codePostal: " 75001 " } } });
	assert.ok(article.innerHTML.includes('<span class="cv-coordonnee">75001 Paris</span><span> • </span>'));

	// Les variantes : le même contenu que le Classique ; seules leurs classes changent les titres (cv-modeles.css).
	const variantes = { SOULIGNE: "filet-dessous", SEPARE: "filet-dessus", PROLONGE: "filet-ligne",
		CENTRE_SOULIGNE: "filet-dessous titres-centres", CENTRE_SEPARE: "filet-dessus titres-centres" };
	for (const [modele, classes] of Object.entries(variantes)) {
		afficherCv(article, { modele, contenu });
		assert.equal(article.className, `cv modele-classique ${classes}`);
		assert.equal(article.innerHTML, classique);
	}
	// Un ancien modèle, supprimé depuis, s'affiche en Classique.
	afficherCv(article, { modele: "MODERNE", contenu });
	assert.equal(article.className, "cv modele-classique");
	assert.equal(article.innerHTML, classique);
});

test("un lien sans libellé affiche son adresse courte, et garde l'adresse complète comme cible", () => {
	const article = { style: { setProperty() {} } };
	const identite = { nom: "Martin", email: "alex@exemple.fr", liens: [
		{ libelle: "", url: "https://www.linkedin.com/in/alex-martin/" },
		{ libelle: "GitHub", url: "github.com/alex" },
	] };
	afficherCv(article, { modele: "CLASSIQUE", contenu: { identite } });
	// Classique : les liens sur leur propre ligne, sous les coordonnées.
	assert.ok(article.innerHTML.includes('<p class="cv-contact"><span class="cv-coordonnee">alex@exemple.fr</span></p>'
		+ '<p class="cv-contact"><span class="cv-coordonnee"><a href="https://www.linkedin.com/in/alex-martin/" target="_blank" rel="noopener">linkedin.com/in/alex-martin</a></span>'
		+ '<span> • </span><span class="cv-coordonnee"><a href="https://github.com/alex" target="_blank" rel="noopener">GitHub</a></span></p>'));

});

test("les points clés d'une formation s'affichent sans puce, thème en gras, comme le PDF", () => {
	const article = { style: { setProperty() {} } };
	const formations = [{ diplome: "Master MIAGE", points: [
		{ theme: "Spécialisation", texte: "Ingénierie <des> données" }, { theme: " ", texte: "Cours suivis en anglais" },
		{ theme: "Thème sans contenu", texte: " " }] }];
	afficherCv(article, { modele: "CLASSIQUE", contenu: { formations } });
	assert.ok(article.innerHTML.includes("<p><strong>Spécialisation :</strong> Ingénierie &lt;des&gt; données</p><p>Cours suivis en anglais</p></div>"));
	assert.ok(!article.innerHTML.includes("Thème sans contenu") && !article.innerHTML.includes("<li>"));

	// Modifiable : le thème et le contenu sont deux champs, comme un groupe de compétences.
	afficherCv(article, { modele: "CLASSIQUE", contenu: { formations } }, null, { editable: true });
	assert.ok(article.innerHTML.includes('<strong><span class="cv-champ" data-chemin="formations.0.points.0.theme"'));
	assert.ok(article.innerHTML.includes('data-chemin="formations.0.points.0.texte"'));

	// Une formation enregistrée avant les points clés en reçoit une liste vide ; un point incomplet est complété.
	assert.deepEqual(normaliserContenu({ formations: [{ diplome: "Licence" }] }).formations[0].points, []);
	assert.deepEqual(normaliserContenu({ formations: [{ points: [{ texte: "SQL" }] }] }).formations[0].points, [{ theme: "", texte: "SQL" }]);
});

test("un projet affiche sa période comme une formation, et un ancien projet sans dates reste valide", () => {
	const article = { style: { setProperty() {} } };
	afficherCv(article, { contenu: { projets: [
		{ titre: "Pipeline YouTube", debut: "2025-05", fin: "2025-06" },
		{ titre: "Site perso", debut: "2024", enCours: true },
		{ titre: "Ancien projet" },
	] } });
	// Modèle par défaut : le Classique (Harvard), date après le titre.
	assert.ok(article.innerHTML.includes('<strong>Pipeline YouTube</strong><span class="cv-date">mai 2025 – juin 2025</span>'));
	assert.ok(article.innerHTML.includes('<strong>Site perso</strong><span class="cv-date">2024 – aujourd’hui</span>'));
	assert.ok(article.innerHTML.includes("<p><strong>Ancien projet</strong></p>"));
	assert.deepEqual(normaliserContenu({ projets: [{ titre: "Ancien projet" }] }).projets[0],
		{ titre: "Ancien projet", lien: "", debut: "", fin: "", enCours: false, description: "" });
});

test("l'ordre des sections est un réglage : profil en tête, flèches pour monter ou descendre dans l'aperçu de Mon CV", () => {
	assert.deepEqual(normaliserOrdre(["formations", "inconnue", "formations"]),
		["formations", "competences", "experiences", "projets", "certifications", "langues", "centresInteret"]);
	assert.deepEqual(deplacerSection(undefined, "formations", { avant: "experiences" }),
		["competences", "formations", "experiences", "projets", "certifications", "langues", "centresInteret"]);
	assert.deepEqual(deplacerSection(undefined, "competences", { apres: "projets" }),
		["experiences", "projets", "competences", "formations", "certifications", "langues", "centresInteret"]);

	const article = { style: { setProperty() {} } };
	const contenu = { profil: "Data engineer.", competences: [{ groupe: "", elements: ["SQL"] }],
		experiences: [{ poste: "Stage", entreprise: "Nordlys" }], formations: [{ diplome: "Master" }] };
	const sections = () => [...article.innerHTML.matchAll(/data-section="(\w+)"/g)].map(m => m[1]);
	afficherCv(article, { modele: "CLASSIQUE", ordreSections: ["formations"], contenu }, null, { editable: true, sections: true });
	assert.deepEqual(sections(), ["profil", "formations", "competences", "experiences"]);
	// Pas de flèches pour le profil ; la première section ne passe pas au-dessus, la dernière ne descend plus.
	assert.ok(!article.innerHTML.includes('data-deplacer="profil"'));
	assert.ok(article.innerHTML.includes('data-deplacer="formations" data-avant="" aria-label="Monter la section Formation" title="Monter la section" disabled'));
	assert.ok(article.innerHTML.includes('data-deplacer="formations" data-apres="competences"'));
	assert.ok(article.innerHTML.includes('data-deplacer="experiences" data-apres="" aria-label="Descendre la section Expériences" title="Descendre la section" disabled'));

	// Ailleurs (analyse, Mes CV, atelier), le même ordre, sans flèches.
	afficherCv(article, { modele: "SOULIGNE", ordreSections: ["formations"], contenu });
	assert.deepEqual(sections(), ["profil", "formations", "competences", "experiences"]);
	assert.ok(!article.innerHTML.includes("cv-deplacer"));
});

test("un titre de section choisi remplace celui de la langue ; il se modifie sur la feuille de Mon CV seulement", () => {
	const article = { style: { setProperty() {} } };
	const contenu = { profil: "Data engineer.", experiences: [{ poste: "Stage", entreprise: "Nordlys" }],
		titres: { experiences: " Expérience <pro> ", profil: "  " } };
	afficherCv(article, { modele: "CLASSIQUE", contenu });
	assert.ok(article.innerHTML.includes("<h2><span>Profil</span></h2>"));
	assert.ok(article.innerHTML.includes("<h2><span>Expérience &lt;pro&gt;</span></h2>"));

	// Atelier (editable seul) : le titre reste du texte. Mon CV (sections) : un champ, avec le titre par défaut s'il est vidé.
	afficherCv(article, { modele: "CLASSIQUE", contenu }, null, { editable: true });
	assert.ok(!article.innerHTML.includes('data-chemin="titres.'));
	afficherCv(article, { modele: "CLASSIQUE", contenu }, null, { editable: true, sections: true });
	assert.ok(article.innerHTML.includes('<h2><span class="cv-champ" data-chemin="titres.experiences" data-vide="Expériences" contenteditable="plaintext-only" spellcheck="true">Expérience &lt;pro&gt;</span></h2>'));
	assert.ok(article.innerHTML.includes('aria-label="Monter la section Expérience &lt;pro&gt;"'));
	assert.deepEqual(normaliserContenu({}).titres, {});
});

test("la taille de police est un nombre de points, de 9 à 12 par demi-point, posé sur l'article", () => {
	assert.deepEqual(TAILLES, [9, 9.5, 10, 10.5, 11, 11.5, 12]);
	assert.equal(nomTaille(10.5), "10,5 pt");
	assert.equal(reglages({ taille: 11.5 }).taille, 11.5);
	// Sans taille, ou avec une valeur hors liste (ancien « NORMALE »), le CV est en 10 pt.
	assert.equal(reglages({}).taille, 10);
	assert.equal(reglages({ taille: "NORMALE" }).taille, 10);
	assert.equal(reglages({ taille: 13 }).taille, 10);

	const article = { style: { setProperty() {} } };
	afficherCv(article, { taille: 10.5, interligne: "SERRE", contenu: {} });
	assert.equal(article.style.fontSize, "10.5pt");
	assert.equal(article.className, "cv modele-classique interligne-serre");
});

test("l'en-tête en deux parties ajoute sa classe, et un en-tête inconnu reste centré", () => {
	assert.equal(reglages({}).entete, "CENTRE");
	assert.equal(reglages({ entete: "GAUCHE" }).entete, "CENTRE");
	const article = { style: { setProperty() {} } };
	afficherCv(article, { modele: "SEPARE", entete: "DEUX_PARTIES", interligne: "SERRE", contenu: {} });
	assert.equal(article.className, "cv modele-classique filet-dessus entete-deux-parties interligne-serre");
	assert.ok(article.innerHTML.startsWith('<header class="cv-tete"><div class="cv-tete-texte"><div class="cv-tete-gauche"><h1 class="cv-nom">'));
});

test("l'en-tête avec photo met la photo du bon côté ; modifiable, un rond vide invite à en choisir une", () => {
	const article = { style: { setProperty() {} } };
	const photo = "/api/v1/cv/7/photo?v=12";
	afficherCv(article, { entete: "PHOTO_GAUCHE", photo, contenu: {} });
	assert.equal(article.className, "cv modele-classique entete-photo photo-gauche");
	assert.ok(article.innerHTML.startsWith(`<header class="cv-tete"><div class="cv-tete-photo"><img class="cv-photo" src="${photo}" alt=""></div><div class="cv-tete-texte">`));

	afficherCv(article, { entete: "PHOTO_DROITE", photo, contenu: {} });
	assert.match(article.innerHTML, /<\/div><\/div><div class="cv-tete-photo"><img class="cv-photo" src="[^"]+" alt=""><\/div><\/header>/);

	// Sans photo : rien à la lecture (miniatures, PDF), un rond vide cliquable dans l'aperçu modifiable.
	afficherCv(article, { entete: "PHOTO_DROITE", contenu: {} });
	assert.ok(!article.innerHTML.includes("cv-tete-photo"));
	afficherCv(article, { entete: "PHOTO_DROITE", contenu: {} }, null, { editable: true });
	assert.match(article.innerHTML, /<button type="button" class="cv-photo cv-photo-choix cv-photo-vide" data-photo aria-label="Ajouter une photo"/);
	assert.ok(!article.innerHTML.includes("data-retirer-photo"));
	afficherCv(article, { entete: "PHOTO_DROITE", photo, contenu: {} }, null, { editable: true });
	assert.match(article.innerHTML, /data-photo aria-label="Changer la photo"[^>]*><img class="cv-photo"/);
	assert.ok(article.innerHTML.includes("data-retirer-photo"));

	// Un autre en-tête ne montre pas la photo, même enregistrée.
	afficherCv(article, { entete: "CENTRE", photo, contenu: {} }, null, { editable: true });
	assert.ok(!article.innerHTML.includes("cv-photo"));
});
