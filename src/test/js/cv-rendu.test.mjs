import assert from "node:assert/strict";
import { test } from "node:test";

import { ETAPES, adresseWeb, afficherCv, bilanEntrees, evaluerCv, normaliserContenu, periode, sectionRemplie, sectionsAvecEntreesIncompletes, sectionsEssentiellesManquantes, trierChronologiquement } from "../../main/resources/static/cv-rendu.js";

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
	const paris = "<strong>Master</strong> · Paris";
	const nanterre = '<strong><mark class="ia-acceptee">Master</mark></strong> · Nanterre';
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
	assert.equal(periode({ debut: "2023", fin: "2024", enCours: true }), "2023 – aujourd'hui");
	assert.equal(periode({ debut: "", fin: "2024", enCours: false }), "2024");
});

test("un projet affiche sa période comme une formation, et un ancien projet sans dates reste valide", () => {
	const article = { style: { setProperty() {} } };
	afficherCv(article, { contenu: { projets: [
		{ titre: "Pipeline YouTube", debut: "2025-05", fin: "2025-06" },
		{ titre: "Site perso", debut: "2024", enCours: true },
		{ titre: "Ancien projet" },
	] } });
	assert.ok(article.innerHTML.includes('<span class="cv-date">mai 2025 – juin 2025</span><strong>Pipeline YouTube</strong>'));
	assert.ok(article.innerHTML.includes('<span class="cv-date">2024 – aujourd&#39;hui</span><strong>Site perso</strong>'));
	assert.ok(article.innerHTML.includes("<p><strong>Ancien projet</strong></p>"));
	assert.deepEqual(normaliserContenu({ projets: [{ titre: "Ancien projet" }] }).projets[0],
		{ titre: "Ancien projet", lien: "", debut: "", fin: "", enCours: false, description: "" });
});
