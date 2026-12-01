// Choix de l'offre dans une fenêtre : coller le lien, coller le texte, ou prendre une offre gardée,
// puis une fiche qu'on peut modifier. Commun à « Analyser un CV » et « Mes candidatures ».
// La page fournit la fenêtre (<dialog> dont les vues portent data-vue) et la zone où poser le bloc ;
// le module ajoute ses vues (offre complète, modification, offres gardées) à la fenêtre.
import { adresseWeb, echapper } from "./cv-rendu.js";
import { importerOffre, lireOffre, listerOffresGardees } from "./analyse-api.js";

const TEXTE_MAX = 10000;
const LIMITES = { intitule: 200, entreprise: 200, lieu: 200, url: 1000, texte: TEXTE_MAX };
const LIBELLES = { intitule: "l'intitulé du poste", entreprise: "l'entreprise", texte: "le texte de l'annonce" };
const formatDateCourte = new Intl.DateTimeFormat("fr-FR", { day: "numeric", month: "short" });
const formatNombre = new Intl.NumberFormat("fr-FR");
const COCHE = `<svg viewBox="0 0 16 16" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M3.5 8.5l3 3 6-7"/></svg>`;

// « a », « a et b », « a, b et c »
export const enumerer = elements => elements.length < 2 ? elements.join("") : `${elements.slice(0, -1).join(", ")} et ${elements.at(-1)}`;
const lienValide = texte => /^https?:\/\//i.test(texte) && Boolean(adresseWeb(texte));
const site = url => { try { return new URL(url).hostname.replace(/^www\./, ""); } catch { return ""; } };

function meta(offre) {
	const date = offre.date ? `publiée le ${formatDateCourte.format(new Date(offre.date))}` : "";
	return [offre.entreprise || "Entreprise non renseignée", offre.lieu, date].filter(Boolean).join(" · ");
}

// Offre lue par l'API (import, offres gardées, identifiant) : les textes trop longs sont raccourcis aux limites.
function depuisApi(offre, lien = "") {
	const valeurs = { intitule: offre.titre, entreprise: offre.entreprise, lieu: offre.lieu, texte: offre.description };
	const resultat = { offreId: offre.id };
	for (const [nom, brut] of Object.entries(valeurs)) {
		const texte = brut?.trim() ?? "";
		resultat[nom] = texte.length <= LIMITES[nom] ? texte : texte.slice(0, LIMITES[nom]).replace(/[\uD800-\uDBFF]$/u, "").trimEnd();
	}
	const url = (offre.url ?? lien).trim();
	resultat.url = url.length <= LIMITES.url && lienValide(url) ? url : "";
	const contrat = offre.typeContrat?.trim();
	resultat.contrat = contrat && contrat !== "OTHER" ? contrat : "";
	resultat.date = offre.datePublication ?? "";
	return resultat;
}

const marque = (nom, obligatoires) => obligatoires.includes(nom)
	? ` <span class="obligatoire" aria-hidden="true">*</span>` : ` <span class="facultatif">(facultatif)</span>`;

/**
 * @param fenetre        le <dialog>
 * @param zone           l'élément où poser le bloc « L'offre »
 * @param vuePrincipale  la vue où revenir (data-vue)
 * @param texteObligatoire  l'analyse a besoin du texte de l'annonce ; une candidature, non
 * @param introGardees   phrase sous « Mes offres gardées »
 * @param offresGardees  liste des offres gardées proposées (par défaut : toutes)
 * @param surChangement  appelé à chaque changement de l'offre
 */
export function choixOffre({ fenetre, zone, vuePrincipale = "nouvelle", texteObligatoire = true,
		introGardees = "Les offres que vous avez gardées dans « Offres ».", offresGardees = listerOffresGardees,
		surChangement = () => {} }) {
	const obligatoires = texteObligatoire ? ["intitule", "entreprise", "texte"] : ["intitule", "entreprise"];
	const manquants = offre => obligatoires.filter(nom => !offre?.[nom]);
	let offre = null; // { offreId?, intitule, entreprise, lieu, url, texte, contrat, date }

	zone.innerHTML = `<form class="ligne" data-form-lien novalidate>
<label for="lien-offre" class="sr-only">Lien de l'annonce</label>
<input class="champ" id="lien-offre" type="url" inputmode="url" maxlength="1000" autocomplete="off" placeholder="Collez le lien de l'annonce : France Travail, Indeed, Welcome to the Jungle…" data-lien>
<button type="submit" class="bouton bouton-bleu" data-recuperer>Récupérer</button>
</form>
<p class="aide" data-aide-offre>${texteObligatoire ? "Pas de lien ou site protégé ?" : "Pas de lien ?"} <button type="button" class="lien" data-saisir>${texteObligatoire ? "Coller le texte de l'annonce" : "Saisir l'offre à la main"}</button> · <button type="button" class="lien" data-gardees>Choisir dans mes offres gardées</button></p>
<p class="erreur" role="alert" data-erreur-offre hidden></p>
<p class="aide" role="status" data-chargement-offre hidden>Chargement de l'offre…</p>
<div data-fiche hidden></div>`;

	fenetre.insertAdjacentHTML("beforeend", `<div class="vue" data-vue="offre" hidden>
<div class="vue-tete"><button type="button" class="lien" data-retour>← Retour</button><button type="button" class="fermer" aria-label="Fermer" data-fermer>✕</button></div>
<div class="complete-tete"><div style="min-width:0"><h2 data-complete-titre></h2><p class="fiche-meta" data-complete-meta></p></div></div>
<div class="vue-corps offre-complete" tabindex="0" role="region" aria-label="Texte de l'annonce" data-complete-texte></div>
<div class="vue-pied"><span data-complete-lien></span><div class="actions"><button type="button" class="bouton bouton-petit" data-modifier>✎ Modifier</button></div></div>
</div>
<form class="vue" data-vue="modifier" novalidate hidden>
<div class="vue-tete"><h2 data-titre-modifier>Modifier l'offre</h2><button type="button" class="fermer" aria-label="Fermer" data-fermer>✕</button></div>
<div class="vue-corps">
<p class="aide" data-aide-modifier></p>
<div class="champs">
<label><span>Intitulé du poste${marque("intitule", obligatoires)}</span><input class="champ" name="intitule" maxlength="200" placeholder="Ex. : Data engineer junior"></label>
<label><span>Entreprise${marque("entreprise", obligatoires)}</span><input class="champ" name="entreprise" maxlength="200" placeholder="Ex. : Nova Logistique"></label>
<label><span>Lieu${marque("lieu", obligatoires)}</span><input class="champ" name="lieu" maxlength="200" placeholder="Ex. : Lyon"></label>
<label><span>Lien de l'annonce${marque("url", obligatoires)}</span><input class="champ" name="url" type="url" inputmode="url" maxlength="1000" placeholder="https://…"></label>
</div>
<label class="zone-texte"><span>Texte de l'annonce${marque("texte", obligatoires)}</span>
<textarea class="champ" name="texte" placeholder="Collez l'annonce : missions, profil recherché, compétences…"></textarea>
<span class="compteur" aria-live="polite" data-compteur></span></label>
<p class="erreur" role="alert" data-erreur-modifier hidden></p>
</div>
<div class="vue-pied"><span class="aide"><span class="obligatoire" aria-hidden="true">*</span> Champs obligatoires</span><div class="actions"><button type="button" class="lien" data-retour>Annuler</button><button type="submit" class="bouton bouton-bleu">Enregistrer</button></div></div>
</form>
<div class="vue" data-vue="gardees" hidden>
<div class="vue-tete"><button type="button" class="lien" data-retour>← Retour</button><button type="button" class="fermer" aria-label="Fermer" data-fermer>✕</button></div>
<div class="vue-corps">
<h2 style="margin:0;font-family:'Instrument Serif',Georgia,serif;font-weight:400;font-size:32px">Mes offres gardées</h2>
<p class="vue-intro">${echapper(introGardees)}</p>
<p class="aide" role="status" data-statut-gardees></p>
<ul class="choix-liste sans-image" data-liste-gardees></ul>
</div>
</div>`);

	const $ = selecteur => fenetre.querySelector(selecteur);
	const formModifier = $("[data-vue=modifier]");
	const vues = ["offre", "modifier", "gardees"].map(nom => $(`[data-vue=${nom}]`));

	const afficherVue = nom => fenetre.querySelectorAll("[data-vue]").forEach(vue => { vue.hidden = vue.dataset.vue !== nom; });
	vues.forEach(vue => vue.addEventListener("click", evenement => {
		if (evenement.target.closest("[data-retour]")) afficherVue(vuePrincipale);
	}));

	function choisir(nouvelle) {
		offre = nouvelle;
		$("[data-erreur-offre]").hidden = true;
		afficherVue(vuePrincipale);
		afficher();
	}

	function afficher() {
		const fiche = $("[data-fiche]");
		$("[data-form-lien]").hidden = Boolean(offre);
		$("[data-aide-offre]").hidden = Boolean(offre);
		fiche.hidden = !offre;
		if (offre) {
			const vides = manquants(offre);
			const lien = adresseWeb(offre.url);
			const pastilles = [offre.contrat, site(offre.url)].filter(Boolean).map(texte => `<span class="pastille">${echapper(texte)}</span>`).join("");
			fiche.innerHTML = `${vides.length ? `<div class="alerte" style="margin-bottom:12px"><span>Il manque une information : ${enumerer(vides.map(nom => LIBELLES[nom]))}.</span>
<button type="button" class="bouton bouton-petit bouton-principal" data-modifier>Compléter</button></div>` : ""}
<article class="fiche" aria-label="Offre visée">
<div class="fiche-infos">
<span class="etat${vides.length ? " incomplet" : ""}">${vides.length ? "Offre incomplète" : "✓ Offre prête"}</span>
<div class="fiche-titre">
<div style="min-width:0"><h4>${echapper(offre.intitule || "Intitulé non renseigné")}</h4><span class="fiche-meta">${echapper(meta(offre))}</span></div></div>
${pastilles ? `<div class="fiche-pastilles">${pastilles}</div>` : ""}
${lien ? `<a class="lien" style="align-self:flex-start" href="${echapper(lien)}" target="_blank" rel="noopener noreferrer">Voir l'annonce ↗</a>` : ""}
<div class="fiche-actions"><button type="button" class="bouton bouton-petit" data-modifier>✎ Modifier</button><button type="button" class="lien" data-changer>Changer d'offre</button></div>
</div>
<div class="fiche-texte"><small>Description</small>
${offre.texte ? `<p>${echapper(offre.texte)}</p><button type="button" class="lien" style="align-self:flex-start" data-voir>Voir l'offre complète</button>` : `<p>Pas de description.</p>`}
</div></article>`;
		}
		surChangement(offre);
	}

	$("[data-fiche]").addEventListener("click", evenement => {
		if (evenement.target.closest("[data-changer]")) {
			offre = null;
			$("[data-lien]").value = "";
			afficher();
			$("[data-lien]").focus();
		}
		if (evenement.target.closest("[data-voir]")) voir();
	});
	[$("[data-fiche]"), vues[0]].forEach(element => element.addEventListener("click", evenement => {
		if (evenement.target.closest("[data-modifier]")) modifier();
	}));

	$("[data-form-lien]").addEventListener("submit", async evenement => {
		evenement.preventDefault();
		const lien = $("[data-lien]").value.trim();
		const erreur = $("[data-erreur-offre]");
		$("[data-lien]").setAttribute("aria-invalid", String(!lienValide(lien)));
		if (!lienValide(lien)) {
			erreur.textContent = "Collez le lien complet de l'annonce, qui commence par https://.";
			erreur.hidden = false;
			return;
		}
		const bouton = $("[data-recuperer]");
		bouton.disabled = true;
		bouton.textContent = "Lecture…";
		erreur.hidden = true;
		try {
			const lue = depuisApi(await importerOffre(lien), lien);
			// Sans description, l'analyse est impossible : on demande le texte de l'annonce.
			if (texteObligatoire && !lue.texte) modifier(lue, "Nous avons trouvé l'annonce, mais pas sa description. Collez le texte de l'annonce.");
			else choisir(lue);
		} catch (probleme) {
			modifier({ url: lien }, `${probleme.message} ${texteObligatoire ? "Collez le texte de l'annonce ci-dessous." : "Complétez l'offre ci-dessous."}`);
		} finally {
			bouton.disabled = false;
			bouton.textContent = "Récupérer";
		}
	});

	$("[data-saisir]").addEventListener("click", () => modifier({}, texteObligatoire
		? "Collez le texte de l'annonce et indiquez le poste et l'entreprise."
		: "Indiquez le poste et l'entreprise. Le reste est facultatif."));

	// ----- Vue « Voir l'offre complète » -----

	function voir() {
		$("[data-complete-titre]").textContent = offre.intitule || "Intitulé non renseigné";
		$("[data-complete-meta]").textContent = [meta(offre), offre.contrat].filter(Boolean).join(" · ");
		$("[data-complete-texte]").textContent = offre.texte;
		const lien = adresseWeb(offre.url);
		$("[data-complete-lien]").innerHTML = lien ? `<a class="lien" href="${echapper(lien)}" target="_blank" rel="noopener noreferrer">Ouvrir l'annonce d'origine ↗</a>` : "";
		afficherVue("offre");
		$("[data-complete-texte]").scrollTop = 0;
		$("[data-complete-texte]").focus();
	}

	// ----- Vue « Modifier » (sert aussi à saisir l'offre à la main) -----

	function actualiserCompteur() {
		const longueur = formModifier.elements.texte.value.length;
		const compteur = $("[data-compteur]");
		compteur.textContent = `${formatNombre.format(longueur)} / ${formatNombre.format(TEXTE_MAX)} caractères`;
		compteur.classList.toggle("trop", longueur > TEXTE_MAX);
	}
	formModifier.elements.texte.addEventListener("input", actualiserCompteur);

	function modifier(depart = offre, aide = "") {
		const valeurs = depart ?? {};
		formModifier.dataset.offreId = valeurs.offreId ?? "";
		formModifier.dataset.contrat = valeurs.contrat ?? "";
		formModifier.dataset.date = valeurs.date ?? "";
		for (const nom of Object.keys(LIMITES)) {
			const saisie = formModifier.elements[nom];
			saisie.value = valeurs[nom] ?? "";
			saisie.classList.toggle("a-completer", obligatoires.includes(nom) && Boolean(offre || valeurs.offreId) && !saisie.value);
			saisie.removeAttribute("aria-invalid");
		}
		$("[data-titre-modifier]").textContent = offre && depart === offre ? "Modifier l'offre" : "Saisir l'offre";
		$("[data-aide-modifier]").textContent = aide || "Corrigez ce qui a été mal lu.";
		$("[data-erreur-modifier]").hidden = true;
		actualiserCompteur();
		afficherVue("modifier");
		const premier = manquants(valeurs)[0];
		(premier ? formModifier.elements[premier] : formModifier.elements.intitule).focus();
	}

	formModifier.addEventListener("submit", evenement => {
		evenement.preventDefault();
		const valeurs = {};
		for (const nom of Object.keys(LIMITES)) valeurs[nom] = formModifier.elements[nom].value.trim();
		const vides = manquants(valeurs);
		let probleme = vides.length ? `Indiquez ${enumerer(vides.map(nom => LIBELLES[nom]))}.` : "";
		if (!probleme && valeurs.texte.length > TEXTE_MAX) probleme = `Le texte dépasse ${formatNombre.format(TEXTE_MAX)} caractères : gardez les missions et le profil recherché.`;
		if (!probleme && valeurs.url && !lienValide(valeurs.url)) probleme = "Le lien de l'annonce doit commencer par https://.";
		if (probleme) {
			$("[data-erreur-modifier]").textContent = probleme;
			$("[data-erreur-modifier]").hidden = false;
			vides.forEach(nom => formModifier.elements[nom].setAttribute("aria-invalid", "true"));
			return;
		}
		const offreId = Number(formModifier.dataset.offreId) || undefined;
		choisir({ ...valeurs, offreId, contrat: formModifier.dataset.contrat, date: formModifier.dataset.date });
	});

	// ----- Vue « Mes offres gardées » -----

	$("[data-gardees]").addEventListener("click", async () => {
		const liste = $("[data-liste-gardees]");
		const statut = $("[data-statut-gardees]");
		liste.replaceChildren();
		statut.textContent = "Chargement de vos offres gardées…";
		afficherVue("gardees");
		try {
			const offres = await offresGardees();
			statut.textContent = offres.length ? "" : "Aucune offre gardée à proposer. Gardez une offre dans « Offres » en la glissant à droite.";
			liste.innerHTML = offres.map((gardee, index) => {
				const contrat = gardee.typeContrat && gardee.typeContrat !== "OTHER" ? `<span class="pastille">${echapper(gardee.typeContrat)}</span>` : "";
				const choisie = gardee.id === offre?.offreId;
				return `<li><button type="button" data-index="${index}" aria-current="${choisie}">
<span><strong>${echapper(gardee.titre)}</strong><span class="detail">${echapper([gardee.entreprise, gardee.lieu].filter(Boolean).join(" · "))}${contrat}</span></span>
<span class="fleche" aria-hidden="true">${choisie ? COCHE : "›"}</span></button></li>`;
			}).join("");
			liste.onclick = evenement => {
				const bouton = evenement.target.closest("[data-index]");
				if (bouton) choisir(depuisApi(offres[Number(bouton.dataset.index)]));
			};
		} catch {
			statut.textContent = "Impossible de charger vos offres gardées. Réessayez.";
		}
	});

	return {
		get offre() { return offre; },
		/** Ce qu'il manque à l'offre, en toutes lettres (vide si elle est prête). */
		manque: () => offre ? enumerer(manquants(offre).map(nom => LIBELLES[nom])) : "",
		prete: () => Boolean(offre) && !manquants(offre).length,
		/** Repart de zéro : le champ du lien, sans offre. */
		vider() {
			offre = null;
			$("[data-lien]").value = "";
			$("[data-lien]").removeAttribute("aria-invalid");
			$("[data-erreur-offre]").hidden = true;
			afficher();
		},
		afficher,
		/** Les champs remplis, pour l'API (offreId, intitule, entreprise, lieu, url, texte). */
		champs() {
			const demande = {};
			for (const nom of ["offreId", ...Object.keys(LIMITES)]) if (offre?.[nom]) demande[nom] = offre[nom];
			return demande;
		},
		/** Ouvre avec une offre enregistrée (lien « ?offre= » d'une autre page). */
		async charger(offreId) {
			$("[data-form-lien]").hidden = true;
			$("[data-aide-offre]").hidden = true;
			$("[data-chargement-offre]").hidden = false;
			try {
				choisir(depuisApi(await lireOffre(offreId)));
			} catch {
				$("[data-erreur-offre]").textContent = "Cette offre est introuvable. Collez son lien ou le texte de l'annonce.";
				$("[data-erreur-offre]").hidden = false;
				afficher();
			} finally {
				$("[data-chargement-offre]").hidden = true;
			}
		},
	};
}
