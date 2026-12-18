// Barre de réglages de l'aperçu PDF, partagée par Mon CV, l'atelier CV et la lettre :
// un bouton par réglage (modèle, en-tête, couleur, police, taille, interligne, langue), chacun avec son menu.
import { MODELES, ENTETES, POLICES, COULEURS, TAILLES, INTERLIGNES, nomTaille } from "/cv-rendu.js";

export const CHEVRON = `<svg aria-hidden="true" viewBox="0 0 12 8" width="11" height="8" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M1 1.5l5 5 5-5"/></svg>`;

const LANGUES = { FR: { nom: "Français" }, EN: { nom: "Anglais" } };
const SERIF = ["EB_GARAMOND", "GELASIO", "LORA", "SOURCE_SERIF_4", "TINOS"];
const LIBELLES = { modele: "Modèle", entete: "En-tête", couleur: "Couleur", police: "Police", taille: "Taille de police", interligne: "Interligne" };

function options(cle, valeurs) {
	const option = (valeur, contenu) => `<button type="button" role="menuitemradio" aria-checked="${valeur === valeurs[cle]}" data-reglage="${cle}" data-valeur="${valeur}">${contenu}</button>`;
	switch (cle) {
		case "couleur":
			return Object.entries(COULEURS).map(([v, x]) => option(v, `<span class="nuancier" style="background:${x.titres}" aria-hidden="true"></span>${x.nom}`)).join("");
		case "police": {
			const groupe = (titre, filtre) => `<p class="menu-titre">${titre}</p>` + Object.entries(POLICES).filter(([v]) => filtre(v))
				.map(([v, x]) => option(v, `<span style="font-family:${x.css}">${x.nom}</span>`)).join("");
			return groupe("Sans empattement", v => !SERIF.includes(v)) + groupe("Avec empattement", v => SERIF.includes(v));
		}
		case "taille":
			return TAILLES.map(t => option(t, nomTaille(t))).join("");
		default: {
			const liste = { modele: MODELES, entete: ENTETES, interligne: INTERLIGNES, langue: LANGUES }[cle];
			return Object.entries(liste).map(([v, x]) => option(v, x.nom)).join("");
		}
	}
}

/** HTML de la barre. La langue s'affiche par sa valeur (FR, EN), les autres réglages par leur nom. */
export function barreReglages(cles, valeurs) {
	return cles.map(cle => {
		const libelle = cle === "langue" ? valeurs.langue : LIBELLES[cle];
		return `<div class="reglage">
<button type="button" class="choix-reglage" data-menu="${cle}" aria-haspopup="true" aria-expanded="false">${libelle}${CHEVRON}</button>
<div class="menu-reglage" role="menu" aria-label="${libelle}" hidden>${options(cle, valeurs)}</div></div>`;
	}).join("");
}

/** Valeur d'un choix de menu : la taille est un nombre de points, les autres réglages un nom. */
export const valeurReglage = bouton => bouton.dataset.reglage === "taille" ? Number(bouton.dataset.valeur) : bouton.dataset.valeur;

/** Ferme les menus ouverts, sauf celui du bouton donné. */
export function fermerMenus(sauf) {
	document.querySelectorAll("[data-menu]").forEach(bouton => {
		if (bouton === sauf) return;
		bouton.setAttribute("aria-expanded", "false");
		bouton.nextElementSibling.hidden = true;
	});
}

/** Ouvre ou ferme le menu d'un bouton [data-menu], et place le focus sur le choix actuel. */
export function basculerMenu(bouton) {
	const ouvrir = bouton.getAttribute("aria-expanded") !== "true";
	fermerMenus(bouton);
	bouton.setAttribute("aria-expanded", String(ouvrir));
	bouton.nextElementSibling.hidden = !ouvrir;
	if (ouvrir) (bouton.nextElementSibling.querySelector("[aria-checked=true]") ?? bouton.nextElementSibling.querySelector("button"))?.focus();
}

/**
 * Pour une page qui n'a pas ses propres menus : clic sur un réglage, clic ailleurs et Échap.
 * choisir(cle, valeur) applique le choix ; la page redessine ensuite la barre avec barreReglages.
 */
export function brancherReglages(zone, choisir) {
	zone.addEventListener("click", evenement => {
		const bouton = evenement.target.closest("button");
		if (bouton?.dataset.menu) basculerMenu(bouton);
		else if (bouton?.dataset.reglage) {
			fermerMenus();
			choisir(bouton.dataset.reglage, valeurReglage(bouton));
			zone.querySelector(`[data-menu="${bouton.dataset.reglage}"]`)?.focus();
		}
	});
	document.addEventListener("click", evenement => {
		if (!evenement.target.closest(".reglage")) fermerMenus();
	});
	document.addEventListener("keydown", evenement => {
		if (evenement.key !== "Escape") return;
		const ouvert = document.querySelector("[data-menu][aria-expanded=true]");
		fermerMenus();
		ouvert?.focus();
	});
}
