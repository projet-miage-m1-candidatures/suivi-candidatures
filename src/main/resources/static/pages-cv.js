// Découpage d'un CV en feuilles A4, comme le PDF (aperçu de Mon CV, feuille de l'atelier).
// La feuille contient un calque « .fonds » (les pages blanches) et l'article du CV, dessiné par-dessus sans fond.

export const LARGEUR_PAGE = 794;
export const HAUTEUR_PAGE = 1123;
export const ECART_PAGES = 32; // espace entre deux feuilles, avant mise à l'échelle

// Mêmes règles que le PDF : un bloc qui dépasse en bas d'une page passe en haut de la suivante,
// et une section qui commence en bas de page passe entière (filet, titre, premier bloc). Renvoie le nombre de pages.
// Les sauts sont des blocs vides insérés entre les éléments du CV : la saisie dans les champs n'est pas touchée.
function paginer(article) {
	article.querySelectorAll(".cv-saut").forEach(saut => saut.remove());
	const style = getComputedStyle(article);
	const margeHaut = parseFloat(style.paddingTop) || 0;
	const margeBas = parseFloat(style.paddingBottom) || 0;
	const pas = HAUTEUR_PAGE + ECART_PAGES;
	const echelle = article.getBoundingClientRect().width / article.offsetWidth || 1;
	const haut = element => (element.getBoundingClientRect().top - article.getBoundingClientRect().top) / echelle;
	const bas = element => (element.getBoundingClientRect().bottom - article.getBoundingClientRect().top) / echelle;

	for (const bloc of article.querySelectorAll(".cv-section > h2, .cv-item, .cv-corps > p")) {
		const debut = haut(bloc);
		const finContenu = Math.floor(debut / pas) * pas + HAUTEUR_PAGE - margeBas;
		const tropGrand = bas(bloc) - debut > HAUTEUR_PAGE - margeHaut - margeBas;
		if (bas(bloc) <= finContenu || tropGrand) continue;
		const section = bloc.closest(".cv-section");
		const debutSection = bloc.matches(".cv-section > h2") || section?.querySelector(".cv-corps > *") === bloc;
		const cible = debutSection ? section : bloc;
		const destination = (Math.floor(haut(cible) / pas) + 1) * pas + margeHaut;
		const saut = document.createElement("div");
		saut.className = "cv-saut";
		cible.before(saut);
		// Deux passes : la première hauteur ignore les marges qui fusionnent autour de l'espace ajouté.
		for (let passe = 0, hauteur = 0; passe < 2; passe += 1) {
			hauteur = Math.max(0, hauteur + destination - haut(cible));
			saut.style.height = `${hauteur}px`;
		}
	}
	const finTexte = article.getBoundingClientRect().height / echelle - margeBas;
	return Math.max(1, Math.floor(Math.max(0, finTexte - 1) / pas) + 1);
}

/** Pagine l'article de « feuille » et dessine une page blanche par feuille A4. Renvoie le nombre de pages. */
export function dessinerPages(feuille) {
	const pages = paginer(feuille.querySelector("article"));
	const pas = HAUTEUR_PAGE + ECART_PAGES;
	feuille.style.minHeight = `${pages * pas - ECART_PAGES}px`;
	feuille.querySelector(".fonds").innerHTML = Array.from({ length: pages },
		(_, i) => `<div class="fond-page" style="top:${i * pas}px"></div>`).join("");
	return pages;
}
