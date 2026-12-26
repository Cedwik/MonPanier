// Liste déroulante sous un champ. Le texte tapé reste toujours accepté, même hors de la liste.

/**
 * @param chercher texte tapé -> lignes { produit, marque }
 * @param choisir appelée avec la ligne retenue
 */
export function listeDeroulante(champ, chercher, choisir) {
  const liste = document.getElementById(champ.getAttribute("aria-controls"));
  let lignes = [];
  let actif = -1;

  function fermer() {
    liste.hidden = true;
    actif = -1;
    champ.setAttribute("aria-expanded", "false");
    champ.removeAttribute("aria-activedescendant");
  }

  function activer(n) {
    actif = n;
    [...liste.children].forEach((li, i) => li.setAttribute("aria-selected", String(i === n)));
    champ.setAttribute("aria-activedescendant", liste.children[n].id);
    liste.children[n].scrollIntoView({ block: "nearest" });
  }

  function retenir(n) {
    choisir(lignes[n]);
    fermer();
  }

  champ.addEventListener("input", () => {
    lignes = chercher(champ.value);
    fermer();
    if (!lignes.length) return;
    liste.replaceChildren(...lignes.map((l, i) => {
      const li = document.createElement("li");
      li.id = `${liste.id}-${i}`;
      li.setAttribute("role", "option");
      li.setAttribute("aria-selected", "false");
      li.append(l.produit);
      if (l.marque) li.append(Object.assign(document.createElement("span"), { textContent: l.marque }));
      li.onclick = () => retenir(i);
      return li;
    }));
    liste.scrollTop = 0;
    liste.hidden = false;
    champ.setAttribute("aria-expanded", "true");
  });

  champ.addEventListener("keydown", (e) => {
    if (liste.hidden) return;
    if (e.key === "ArrowDown") activer((actif + 1) % lignes.length);
    else if (e.key === "ArrowUp") activer(actif <= 0 ? lignes.length - 1 : actif - 1);
    else if (e.key === "Enter" && actif >= 0) retenir(actif);
    else if (e.key === "Escape") fermer();
    else return;
    e.preventDefault();
  });
  // Sans cela, toucher une ligne retirerait le curseur du champ et fermerait la liste avant le choix.
  liste.addEventListener("mousedown", (e) => e.preventDefault());
  champ.addEventListener("blur", fermer);
  champ.form.addEventListener("submit", fermer);
}
