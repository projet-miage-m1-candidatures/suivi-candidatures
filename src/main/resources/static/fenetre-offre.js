// Fenêtre « L'annonce complète », la même partout (Offres, Mes offres gardées, rapport d'analyse, dossier de candidature).
// Elle est créée au premier appel ; ses styles sont dans analyse.css (.fenetre-offre).
import { adresseWeb } from "/cv-rendu.js";

let fenetre = null;

function creerFenetre() {
	fenetre = document.createElement("dialog");
	fenetre.className = "fenetre-analyse fenetre-offre";
	fenetre.setAttribute("aria-labelledby", "titre-fenetre-offre");
	fenetre.innerHTML = `<div class="vue-tete">
<div><h2 id="titre-fenetre-offre" data-offre-titre></h2><p class="offre-meta" data-offre-meta hidden></p></div>
<form method="dialog"><button type="submit" class="fermer" aria-label="Fermer" autofocus>✕</button></form>
</div>
<div class="vue-corps offre-complete" tabindex="0" role="region" aria-label="Texte de l'annonce" data-offre-texte></div>
<div class="vue-pied" data-offre-source hidden><a class="lien" target="_blank" rel="noopener noreferrer">Ouvrir l'annonce d'origine ↗</a></div>`;
	document.body.append(fenetre);
}

/** Ouvre la fenêtre. Le texte vient de l'offre : il est affiché comme du texte, jamais comme du HTML. */
export function ouvrirOffre({ titre, entreprise, lieu, texte, url }) {
	if (!fenetre) creerFenetre();
	const meta = fenetre.querySelector("[data-offre-meta]");
	const corps = fenetre.querySelector("[data-offre-texte]");
	const source = fenetre.querySelector("[data-offre-source]");
	const lien = adresseWeb(url);

	fenetre.querySelector("[data-offre-titre]").textContent = titre ?? "";
	meta.textContent = [entreprise, lieu].filter(Boolean).join(" · ");
	meta.hidden = !meta.textContent;
	corps.textContent = texte?.trim() ? texte : "La description de cette offre n'est pas disponible.";
	source.hidden = !lien;
	if (lien) source.querySelector("a").href = lien;
	else source.querySelector("a").removeAttribute("href");

	fenetre.showModal();
	corps.scrollTop = 0;
}
