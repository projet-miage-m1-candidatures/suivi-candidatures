// Feuille de CV modifiable sur place (atelier CV, aperçu de Mon CV).
// afficherCv(…, { editable: true }) rend chaque texte comme un champ repéré par son chemin dans le contenu
// (« experiences.0.realisations.2 ») ; ce module lit et écrit ces chemins et gère la saisie au clavier.

// Listes dont chaque élément est une ligne de la feuille : Entrée en ajoute une, Effacer sur une ligne vide la retire.
export const LIGNE = /^(experiences\.\d+\.realisations|savoirEtre|centresInteret)\.(\d+)$/;
// Entrée dans un champ d'expérience ouvre une réalisation en tête de sa liste.
const CHAMP_EXPERIENCE = /^(experiences\.\d+)\.(poste|entreprise|lieu|description)$/;

function parent(contenu, chemin) {
	const cles = chemin.split(".");
	const cle = cles.pop();
	return [cles.reduce((objet, k) => objet?.[k], contenu), cle];
}

export function lireChemin(contenu, chemin) {
	const [objet, cle] = parent(contenu, chemin);
	return objet?.[cle];
}

/** Une liste de compétences s'écrit sur la feuille « SQL, Python » : elle redevient un tableau. */
export function ecrireChemin(contenu, chemin, texte) {
	const [objet, cle] = parent(contenu, chemin);
	objet[cle] = cle === "elements" ? texte.split(",").map(t => t.trim()).filter(Boolean) : texte;
}

/**
 * Branche la saisie sur la feuille.
 * - contenu() : le contenu du CV à modifier (lu à chaque frappe, il peut être remplacé entre-temps) ;
 * - saisie(champ) : après chaque frappe, une fois le texte écrit dans le contenu ;
 * - structure(focus) : une ligne a été ajoutée ou retirée, il faut redessiner la feuille et placer le curseur
 *   sur le chemin « focus » (ou nulle part).
 */
export function brancherFeuille(article, { contenu, saisie, structure }) {
	article.addEventListener("input", evenement => {
		const champ = evenement.target.closest("[data-chemin]");
		if (!champ) return;
		ecrireChemin(contenu(), champ.dataset.chemin, champ.innerText.replace(/\n+$/, ""));
		saisie(champ);
	});

	article.addEventListener("keydown", evenement => {
		const champ = evenement.target.closest("[data-chemin]");
		if (!champ) return;
		const chemin = champ.dataset.chemin;
		const ligne = chemin.match(LIGNE);
		if (evenement.key === "Enter") {
			evenement.preventDefault(); // un champ du CV tient sur une ligne
			const experience = chemin.match(CHAMP_EXPERIENCE);
			if (!ligne && !experience) return;
			const liste = ligne ? ligne[1] : `${experience[1]}.realisations`;
			const position = ligne ? Number(ligne[2]) + 1 : 0;
			lireChemin(contenu(), liste).splice(position, 0, "");
			structure(`${liste}.${position}`);
		} else if (evenement.key === "Backspace" && ligne && champ.textContent === "") {
			evenement.preventDefault();
			const position = Number(ligne[2]);
			lireChemin(contenu(), ligne[1]).splice(position, 1);
			structure(position > 0 ? `${ligne[1]}.${position - 1}` : null);
		}
	});

	// Collé depuis un autre logiciel : texte brut sur une ligne.
	article.addEventListener("paste", evenement => {
		if (!evenement.target.closest("[data-chemin]")) return;
		evenement.preventDefault();
		document.execCommand("insertText", false, evenement.clipboardData.getData("text/plain").replace(/\s*\n\s*/g, " "));
	});
}

/** Place le curseur à la fin du champ « chemin », après un nouveau rendu de la feuille. */
export function placerCurseur(article, chemin) {
	const champ = chemin && article.querySelector(`[data-chemin="${chemin}"]`);
	if (!champ) return;
	champ.focus();
	getSelection().selectAllChildren(champ);
	getSelection().collapseToEnd();
}
