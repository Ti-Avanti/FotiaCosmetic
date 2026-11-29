const MIME = "application/x-fotia-menu-button";

export function bindDrag({ palette, grid, getCell, drop }) {
  let active = null;
  const clear = () => grid.querySelectorAll(".drop-target").forEach(cell => cell.classList.remove("drop-target"));
  const begin = (event, payload, label) => {
    active = payload;
    event.dataTransfer.setData(MIME, JSON.stringify(payload));
    event.dataTransfer.setData("text/plain", label);
    event.dataTransfer.effectAllowed = payload.kind === "cell" ? "copyMove" : "copy";
  };
  palette.addEventListener("dragstart", event => {
    const button = event.target.closest("[data-template]");
    if (button) begin(event, { kind:"template", key:button.dataset.template }, button.textContent);
  });
  grid.addEventListener("dragstart", event => {
    const button = event.target.closest("[data-slot]");
    if (!button) return;
    const index = Number(button.dataset.slot), cell = getCell(index);
    if (!cell) return event.preventDefault();
    begin(event, { kind:"cell", index, id:cell.id }, cell.label);
  });
  grid.addEventListener("dragover", event => {
    const target = event.target.closest("[data-slot]");
    if (!target || (!active && !Array.from(event.dataTransfer.types).includes(MIME))) return;
    event.preventDefault();
    clear();
    target.classList.add("drop-target");
    event.dataTransfer.dropEffect = active?.kind === "cell" && !event.ctrlKey && !event.metaKey && !event.altKey ? "move" : "copy";
  });
  grid.addEventListener("dragleave", event => {
    if (!grid.contains(event.relatedTarget)) clear();
  });
  grid.addEventListener("drop", event => {
    const target = event.target.closest("[data-slot]");
    if (!target) return;
    event.preventDefault();
    let payload = active;
    try { payload = payload || JSON.parse(event.dataTransfer.getData(MIME)); } catch { clear(); return; }
    if (payload) drop(payload, Number(target.dataset.slot), event.ctrlKey || event.metaKey || event.altKey);
    active = null;
    clear();
  });
  document.addEventListener("dragend", () => { active = null; clear(); });
}
