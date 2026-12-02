import assert from "node:assert/strict";
import { test } from "node:test";

import { proposerPourExigence } from "../../main/resources/static/cv-api.js";

// Navigateur simulé : on garde le corps JSON réellement envoyé, celui que lit le serveur.
function simuler(t) {
	const envois = [];
	globalThis.document = { cookie: "XSRF-TOKEN=jeton-de-test" };
	globalThis.window = { location: { origin: "https://suivi.example.test", replace: () => {} } };
	t.after(() => {
		delete globalThis.document;
		delete globalThis.window;
	});
	t.mock.method(globalThis, "fetch", async (url, options) => {
		const chemin = new URL(url, "https://suivi.example.test").pathname;
		if (chemin === "/api/v1/auth/csrf") return new Response(null, { status: 204 });
		envois.push({ chemin, methode: options.method, corps: JSON.parse(options.body) });
		return new Response(JSON.stringify({ chemin: "profil", avant: "", apres: "Texte" }),
			{ status: 200, headers: { "Content-Type": "application/json" } });
	});
	return envois;
}

test("une proposition pour une exigence envoie toute la demande, termes à garder compris", async t => {
	const envois = simuler(t);
	const demande = { libelle: "Réglementation sociale", termes: ["réglementation sociale"], conseil: "Montrez-la.",
		contexte: "Vous appliquez la réglementation sociale.", chemins: ["experiences.1.realisations.0"],
		variantes: ["droit social"], experienceDeDomaine: false, aGarder: ["gestion administrative"] };

	await proposerPourExigence(7, demande);
	assert.deepEqual(envois, [{ chemin: "/api/v1/cv/7/ameliorations/exigence", methode: "POST", corps: demande }]);
});

test("sans variantes ni termes à garder, la demande envoie des listes vides", async t => {
	const envois = simuler(t);
	await proposerPourExigence(7, { libelle: "SQL", termes: ["SQL"], chemins: ["profil"] });
	assert.deepEqual(envois[0].corps, { libelle: "SQL", termes: ["SQL"], chemins: ["profil"], variantes: [],
		experienceDeDomaine: false, aGarder: [] });
});
