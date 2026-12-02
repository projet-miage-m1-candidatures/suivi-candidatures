const methodesAvecCsrf = new Set(["POST", "PUT", "PATCH", "DELETE"]);

// Serveur injoignable (redémarrage, réseau coupé) : le navigateur lève un TypeError « Failed to fetch », en anglais.
// On garde le type (les pages le testent) et on donne un message lisible.
async function envoyer(url, options) {
	try {
		return await fetch(url, options);
	} catch (cause) {
		if (cause?.name === "AbortError") throw cause;
		throw new TypeError("Connexion au serveur perdue. Réessayez dans un instant.", { cause });
	}
}

async function obtenirJetonCsrf() {
	const reponse = await envoyer("/api/v1/auth/csrf", { cache: "no-store" });
	if (!reponse.ok) {
		throw new Error("Le jeton CSRF est indisponible.");
	}

	const prefixe = "XSRF-TOKEN=";
	const cookie = document.cookie.split(";").map(valeur => valeur.trim())
		.find(valeur => valeur.startsWith(prefixe));
	const jeton = cookie?.slice(prefixe.length);
	if (!jeton) {
		throw new Error("Le cookie CSRF est absent.");
	}
	return jeton;
}

export async function appelerApi(methode, chemin, corps, { redirigerSur401 = true } = {}) {
	const origine = window.location.origin;
	const url = new URL(chemin, origine);
	if (url.origin !== origine) {
		throw new TypeError("appelerApi accepte uniquement les routes de l’application.");
	}

	const method = methode.toUpperCase();
	const headers = new Headers();
	let body = corps;
	// Formulaire encodé ou fichier (FormData) : le navigateur choisit lui-même le Content-Type.
	if (corps !== undefined && !(corps instanceof URLSearchParams) && !(corps instanceof FormData)) {
		headers.set("Content-Type", "application/json");
		body = JSON.stringify(corps);
	}
	if (methodesAvecCsrf.has(method)) {
		headers.set("X-XSRF-TOKEN", await obtenirJetonCsrf());
	}

	const reponse = await envoyer(url, { method, headers, body, cache: "no-store" });
	if (redirigerSur401 && reponse.status === 401) {
		window.location.replace("/connexion.html");
	}
	return reponse;
}

// Travail lancé en arrière-plan (un appel à l'IA peut dépasser les 30 s qu'accorde l'hébergeur à une requête) :
// lireEtat() est rappelé toutes les 2 s jusqu'à TERMINE (renvoie le résultat) ou ECHEC (erreur(statut, message)).
export async function suivreTravail(lireEtat, erreur) {
	for (;;) {
		await new Promise(fin => setTimeout(fin, 2000));
		const travail = await lireEtat();
		if (travail.etat === "TERMINE") return travail.resultat;
		if (travail.etat === "ECHEC") throw erreur(travail.statut, travail.detail);
	}
}
