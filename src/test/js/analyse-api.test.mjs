import assert from "node:assert/strict";
import { test } from "node:test";

import { creerAnalyse, ErreurAnalyse } from "../../main/resources/static/analyse-api.js";

// Navigateur simulé : chaque appel reçoit la réponse prévue pour son chemin, les pauses sont immédiates.
function simuler(t, reponses) {
	const chemins = [];
	const pauses = [];
	globalThis.document = { cookie: "XSRF-TOKEN=jeton-de-test" };
	globalThis.window = { location: { origin: "https://suivi.example.test", replace: () => {} } };
	t.after(() => {
		delete globalThis.document;
		delete globalThis.window;
	});
	t.mock.method(globalThis, "setTimeout", (suite, ms) => {
		pauses.push(ms);
		suite();
		return 0;
	});
	t.mock.method(globalThis, "fetch", async (url, options) => {
		const chemin = `${options?.method ?? "GET"} ${new URL(url, "https://suivi.example.test").pathname}`;
		chemins.push(chemin);
		if (chemin === "GET /api/v1/auth/csrf") return new Response(null, { status: 204 });
		const [statut, corps] = reponses[chemin].shift();
		return new Response(JSON.stringify(corps), { status: statut, headers: { "Content-Type": "application/json" } });
	});
	return { chemins, pauses };
}

const DEMANDE = { cvId: 3, offre: { intitule: "Data engineer", entreprise: "Nova", texte: "Spark" } };

test("lance l'analyse, redemande toutes les 2 s, puis renvoie le rapport", async t => {
	const { chemins, pauses } = simuler(t, {
		"POST /api/v1/analyses/travaux": [[202, { id: "a1" }]],
		"GET /api/v1/analyses/travaux/a1": [[200, { etat: "EN_COURS" }], [200, { etat: "TERMINE", analyseId: 17 }]],
		"GET /api/v1/analyses/17": [[200, { id: 17, score: 64 }]],
	});

	assert.deepEqual(await creerAnalyse(DEMANDE), { id: 17, score: 64 });
	assert.deepEqual(pauses, [2000, 2000]);
	assert.deepEqual(chemins.filter(c => !c.endsWith("/csrf")), ["POST /api/v1/analyses/travaux",
		"GET /api/v1/analyses/travaux/a1", "GET /api/v1/analyses/travaux/a1", "GET /api/v1/analyses/17"]);
});

test("un échec du travail donne le statut et le message de l'analyse", async t => {
	simuler(t, {
		"POST /api/v1/analyses/travaux": [[202, { id: "a1" }]],
		"GET /api/v1/analyses/travaux/a1": [[200, { etat: "ECHEC", statut: 404, detail: "CV introuvable." }]],
	});

	await assert.rejects(creerAnalyse(DEMANDE), erreur =>
		erreur instanceof ErreurAnalyse && erreur.statut === 404 && erreur.message === "CV introuvable.");
});

test("un travail perdu (serveur redémarré) n'est pas confondu avec un CV introuvable", async t => {
	simuler(t, {
		"POST /api/v1/analyses/travaux": [[202, { id: "a1" }]],
		"GET /api/v1/analyses/travaux/a1": [[404, { detail: "Cette analyse n'existe plus. Relancez-la." }]],
	});

	await assert.rejects(creerAnalyse(DEMANDE), erreur =>
		erreur.statut === 503 && erreur.message === "Cette analyse n'existe plus. Relancez-la.");
});
