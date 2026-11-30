// Attente d'une réponse de l'IA : la durée réelle est inconnue, la barre avance vite puis ralentit
// et n'atteint 100 % qu'à la réponse. Chaque étape s'allume quand le pourcentage passe son seuil.
// Les étapes sont dessinées une seule fois : on ne change ensuite que leurs classes,
// sinon le cercle « en cours » recommencerait son animation à chaque tour et paraîtrait figé.

const PLAFOND = 95;
const RYTHME = 9; // secondes : 63 % du plafond est atteint au bout de ce temps

// etapes : [{ texte, seuil }], seuils croissants, le premier à 0.
export function progression(zone, { libelle, etapes }) {
	zone.innerHTML = `<div class="suivi-barre" role="progressbar" aria-label="${libelle}" aria-valuemin="0" aria-valuemax="100" aria-valuenow="0"><span></span></div>
<p class="suivi-pourcentage">0 %</p>
<ol class="suivi-etapes">${etapes.map(({ texte }) => `<li>${texte}</li>`).join("")}</ol>`;
	const barre = zone.querySelector(".suivi-barre");
	const pourcentage = zone.querySelector(".suivi-pourcentage");
	const lignes = [...zone.querySelectorAll("li")];
	let minuteur = null;

	const afficher = pourcent => {
		barre.firstElementChild.style.width = `${pourcent}%`;
		barre.setAttribute("aria-valuenow", String(pourcent));
		pourcentage.textContent = `${pourcent} %`;
		const courante = pourcent >= 100 ? lignes.length : etapes.findLastIndex(({ seuil }) => pourcent >= seuil);
		lignes.forEach((li, i) => { li.className = i < courante ? "faite" : i === courante ? "en-cours" : ""; });
	};
	const arreter = () => clearInterval(minuteur);

	return {
		// « debut » : reprendre une attente déjà commencée (zone redessinée) sans repartir de 0 %.
		demarrer(debut = performance.now()) {
			arreter();
			afficher(0);
			minuteur = setInterval(() => {
				const secondes = (performance.now() - debut) / 1000;
				afficher(Math.round(PLAFOND * (1 - Math.exp(-secondes / RYTHME))));
			}, 200);
		},
		terminer() {
			arreter();
			afficher(100);
		},
		arreter,
	};
}
