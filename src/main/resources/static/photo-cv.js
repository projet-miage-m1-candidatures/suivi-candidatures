// Photo de l'en-tête avec photo, choisie d'un clic sur le rond de l'aperçu (Mon CV, atelier). Le navigateur la
// recadre avant l'envoi : un carré JPEG de 400 px (2,6 cm à près de 400 dpi) ; l'aperçu et le PDF l'arrondissent
// (border-radius, cv-modeles.css). Le serveur vérifie l'image (PhotoCv.java).
import { envoyerPhoto, retirerPhoto } from "./cv-api.js";

const COTE = 400;

/** Ouvre le choix d'un fichier ; renvoie la nouvelle adresse de la photo, ou null si l'on n'a rien choisi. */
export async function changerPhoto(cvId) {
	const fichier = await choisirFichier();
	if (!fichier) return null;
	return (await envoyerPhoto(cvId, await recadrer(fichier))).photo;
}

export async function supprimerPhoto(cvId) {
	await retirerPhoto(cvId);
}

function choisirFichier() {
	return new Promise(fin => {
		const champ = Object.assign(document.createElement("input"), { type: "file", accept: "image/jpeg,image/png,image/webp" });
		champ.addEventListener("change", () => fin(champ.files[0] ?? null));
		champ.addEventListener("cancel", () => fin(null));
		champ.click();
	});
}

// Le plus grand carré de l'image : centré en largeur ; en hauteur, plutôt vers le haut, où est le visage d'un portrait.
async function recadrer(fichier) {
	let image;
	try {
		image = await createImageBitmap(fichier, { imageOrientation: "from-image" });
	} catch {
		throw new Error("Cette image n'a pas pu être lue. Choisissez une photo JPEG ou PNG.");
	}
	const cote = Math.min(image.width, image.height);
	const toile = Object.assign(document.createElement("canvas"), { width: COTE, height: COTE });
	const dessin = toile.getContext("2d");
	dessin.fillStyle = "#fff"; // sous une image transparente (PNG), du blanc plutôt que du noir en JPEG
	dessin.fillRect(0, 0, COTE, COTE);
	dessin.imageSmoothingQuality = "high";
	dessin.drawImage(image, (image.width - cote) / 2, (image.height - cote) * 0.3, cote, cote, 0, 0, COTE, COTE);
	image.close();
	return new Promise((fin, echec) => toile.toBlob(
		jpeg => jpeg ? fin(jpeg) : echec(new Error("La photo n'a pas pu être préparée. Réessayez.")), "image/jpeg", 0.9));
}
