// Lecture d'un code avec l'appareil photo. Seuls certains navigateurs savent le faire (Chrome sur Android, surtout).

export const scanPossible = () => "BarcodeDetector" in window && Boolean(navigator.mediaDevices?.getUserMedia);

/** Ouvre le viseur ; renvoie le texte lu, ou null si on le ferme. Lève une erreur si l'appareil photo est refusé. */
export async function scanner(viseur, video) {
  const lecteur = new BarcodeDetector({ formats: await BarcodeDetector.getSupportedFormats() });
  const flux = await navigator.mediaDevices.getUserMedia({
    video: { facingMode: "environment", width: { ideal: 1280 }, height: { ideal: 960 } },
  });
  try {
    video.srcObject = flux;
    viseur.showModal();
    await video.play();
    while (viseur.open) {
      const [code] = await lecteur.detect(video);
      if (code) return code.rawValue;
      await new Promise((r) => setTimeout(r, 150));
    }
    return null;
  } finally {
    flux.getTracks().forEach((piste) => piste.stop());
    video.srcObject = null;
    viseur.close();
  }
}
