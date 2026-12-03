// Carte d'une proposition de l'IA, commune à Mon CV (relecture pas à pas) et à l'atelier CV : le texte proposé est
// modifiable, et les passages que seul le candidat peut remplir ([nombre], [à compléter : …]) sont surlignés.
// Un textarea ne colore pas une partie de son texte : un calque identique, placé dessous, porte le surlignage.

const PASSAGES = /(\[(?:nombre|à compléter[^\]]*)\])/giu; // capturés : split les garde aux indices impairs

export const resteARemplir = texte => /\[(?:nombre|à compléter[^\]]*)\]/iu.test(texte);

// Structure attendue : <div class="champ-apres"><div class="champ-apres-calque" aria-hidden="true"></div><textarea>.
export function synchroniser(champ) {
	const calque = champ.previousElementSibling;
	calque.replaceChildren(...champ.value.split(PASSAGES)
		.map((morceau, i) => i % 2 ? Object.assign(document.createElement("mark"), { textContent: morceau }) : document.createTextNode(morceau)),
	"\n");
	// Un champ caché (carrousel, panneau fermé) mesure 0 : il s'ajuste quand il s'affiche.
	if (champ.offsetParent) {
		champ.style.height = "auto";
		champ.style.height = `${champ.scrollHeight + 2}px`;
	}
	calque.scrollTop = champ.scrollTop;
}
