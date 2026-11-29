import { configure, definition, createCell, copy, uid, validate, preset, DocumentModel } from "./model.js";
import { Persistence } from "./persistence.js";
import { bindDrag } from "./drag.js";
import { byId, renderPalette, renderGrid, renderInspector, setupInspector, renderChrome,
  notice, showStatus, confirmAction } from "./view.js";

let palette, model, brush = null, selected = null;
const persistence = new Persistence(showStatus);
const template = key => palette.groups.flatMap(group => group.items).find(item => item.type === key)
  || model.value.templates.find(item => item.id === key);

function render(placed = null) {
  if (selected >= model.value.cells.length) selected = null;
  renderPalette(palette, model.value, brush, byId("palette-search").value);
  renderGrid(model.value, selected, placed);
  renderInspector(model.value, selected);
  renderChrome(model, brush);
}
function update(action, placed = null) {
  try {
    if (action()) persistence.schedule(model.value);
    render(placed);
  } catch (error) { notice(error.message, true); render(); }
}
function place(source, index) {
  selected = index;
  update(() => model.change(draft => { draft.cells[index] = createCell(source); }), index);
}
function drop(payload, index, duplicate) {
  if (payload.kind === "template") {
    const source = template(payload.key);
    if (source) place(source, index);
  } else if (payload.kind === "cell") {
    const source = model.value.cells[payload.index];
    if (!source || source.id !== payload.id || payload.index === index) return;
    selected = index;
    update(() => model.change(draft => {
      if (duplicate) draft.cells[index] = createCell(source);
      else [draft.cells[index], draft.cells[payload.index]] = [draft.cells[payload.index], draft.cells[index]];
    }), index);
  }
}
function remove() {
  if (selected === null || !model.value.cells[selected]) return;
  update(() => model.change(draft => { draft.cells[selected] = null; }));
}
function duplicate() {
  const source = model.value.cells[selected];
  if (!source) return;
  const cells = model.value.cells;
  const targets = Array.from({ length:cells.length }, (_, i) => (selected + i + 1) % cells.length);
  const index = targets.find(candidate => !cells[candidate]);
  if (index === undefined) return notice("菜单已满，请先留出一个空格", true);
  place(source, index);
}
function changeCell(field, value) {
  if (selected === null || !model.value.cells[selected]) return;
  if (field === "label" && !value.trim()) return;
  update(() => model.change(draft => { draft.cells[selected][field] = value; }));
}
function exportLayout(layout = model.value) {
  const content = JSON.stringify({ schemaVersion:1, exportedAt:new Date().toISOString(), layout }, null, 2);
  const url = URL.createObjectURL(new Blob([content], { type:"application/json;charset=utf-8" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = (layout.title.replace(/[<>:"/\\|?*]/g, "_") || "menu-layout") + ".json";
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
function bindControls() {
  byId("palette").addEventListener("click", event => {
    const button = event.target.closest("[data-template]");
    if (!button) return;
    const key = button.dataset.template;
    brush = brush?.key === key ? null : { ...template(key), key };
    render();
  });
  byId("palette-search").addEventListener("input", () => renderPalette(palette, model.value, brush, byId("palette-search").value));
  byId("menu-grid").addEventListener("click", event => {
    const cell = event.target.closest("[data-slot]");
    if (!cell) return;
    selected = Number(cell.dataset.slot);
    if (brush) place(brush, selected); else render();
  });
  byId("cancel-brush").addEventListener("click", () => { brush = null; render(); });
  bindDrag({ palette:byId("palette"), grid:byId("menu-grid"), getCell:index => model.value.cells[index], drop });
  byId("menu-title").addEventListener("input", event => {
    if (event.target.value.trim()) update(() => model.change(draft => { draft.title = event.target.value; }));
  });
  byId("menu-title").addEventListener("blur", event => {
    if (!event.target.value.trim()) { event.target.value = model.value.title; notice("菜单名称不能为空", true); }
  });
  byId("menu-notes").addEventListener("input", event => update(() => model.change(draft => { draft.notes = event.target.value; })));
  byId("rows-select").addEventListener("change", event => {
    const rows = Number(event.target.value);
    update(() => model.resize(rows));
    event.target.value = model.value.rows;
  });
  for (const [id, field] of [["button-label","label"],["button-symbol","symbol"],["button-binding","binding"],["button-notes","notes"]]) {
    byId(id).addEventListener("input", event => changeCell(field, event.target.value));
  }
  byId("button-label").addEventListener("blur", event => {
    if (!event.target.value.trim()) { event.target.value = model.value.cells[selected]?.label || ""; notice("按钮名称不能为空", true); }
  });
  byId("button-type").addEventListener("change", event => update(() => model.change(draft => {
    const cell = draft.cells[selected], old = definition(cell.type), next = definition(event.target.value);
    if (cell.label === old.label) cell.label = next.label;
    if (cell.symbol === old.symbol) cell.symbol = next.symbol;
    if (cell.binding === old.binding) cell.binding = next.binding;
    cell.type = next.type;
  })));
  byId("inspector-form").addEventListener("submit", event => event.preventDefault());
  byId("delete-button").addEventListener("click", remove);
  byId("duplicate-button").addEventListener("click", duplicate);
  byId("template-button").addEventListener("click", () => {
    if (model.value.templates.length >= 40) return notice("自定义素材最多四十个", true);
    const source = model.value.cells[selected];
    if (!source) return;
    update(() => model.change(draft => draft.templates.push({ ...copy(source), id:"user_" + uid() })));
    notice("已加入「我的素材」，可以重复拖入");
  });
  byId("undo-button").addEventListener("click", () => update(() => model.travel("undo")));
  byId("redo-button").addEventListener("click", () => update(() => model.travel("redo")));
  byId("save-button").addEventListener("click", () => persistence.save());
  byId("export-button").addEventListener("click", () => exportLayout());
  byId("import-button").addEventListener("click", () => byId("import-file").click());
  byId("import-file").addEventListener("change", importFile);
  byId("preset-button").addEventListener("click", async () => {
    if (!await confirmAction("载入现有布局？", "使用当前插件的两行分类、21 个皮肤位置和底部操作栏。可以撤销。")) return;
    brush = null; selected = null;
    update(() => model.replace(preset(palette, model.value)));
  });
  byId("clear-button").addEventListener("click", async () => {
    if (!await confirmAction("清空菜单格子？", "保留菜单名称、整体需求和我的素材。清空后也可以撤销。")) return;
    brush = null; selected = null;
    update(() => model.change(draft => { draft.cells.fill(null); }));
  });
  byId("reload-button").addEventListener("click", async () => {
    if (!await confirmAction("重新读取保存版本？", "当前页面未同步的内容会先导出备份，然后载入最新保存的布局。")) return;
    exportLayout();
    persistence.clearBackup();
    persistence.pending = null;
    persistence.conflict = false;
    location.reload();
  });
  document.addEventListener("keydown", event => {
    const editing = event.target.matches("input,textarea,select");
    const key = event.key.toLowerCase(), modifier = event.ctrlKey || event.metaKey;
    if (modifier && key === "s") { event.preventDefault(); persistence.save(); return; }
    if (editing || byId("confirm-dialog").open) return;
    if (modifier && (key === "z" || key === "y")) {
      event.preventDefault();
      update(() => model.travel(key === "y" || event.shiftKey ? "redo" : "undo"));
    } else if (event.key === "Delete" || event.key === "Backspace") { event.preventDefault(); remove(); }
    else if (event.key === "Escape") { brush = null; render(); }
  });
  window.addEventListener("beforeunload", event => {
    if (persistence.unsaved) { event.preventDefault(); event.returnValue = ""; }
  });
}
async function importFile(event) {
  const file = event.target.files[0];
  if (!file) return;
  try {
    if (file.size > 256 * 1024) throw Error("布局文件不能超过 256 KB");
    const parsed = JSON.parse(await file.text());
    if (parsed.schemaVersion !== 1) throw Error("不支持这个布局文件的版本");
    const layout = validate(parsed.layout);
    if (!await confirmAction("导入「" + layout.title + "」？", "将替换当前布局，导入后可以撤销。")) return;
    selected = null; brush = null;
    update(() => model.replace(layout));
    notice("布局已导入");
  } catch (error) { notice("导入失败：" + error.message, true); }
  finally { event.target.value = ""; }
}
async function start() {
  try {
    const [catalogResponse, loaded] = await Promise.all([fetch("/palette.json"), persistence.load()]);
    if (!catalogResponse.ok) throw Error("按钮栏读取失败");
    palette = await catalogResponse.json();
    configure(palette);
    model = new DocumentModel(loaded.saved.layout);
    setupInspector(palette);
    bindControls();
    render();
    byId("workspace").setAttribute("aria-busy", "false");
    if (loaded.backup?.layout && JSON.stringify(loaded.backup.layout) !== JSON.stringify(model.value)) {
      const restore = await confirmAction("发现未同步的本机草稿", "是否恢复到这份草稿？恢复后仍可撤销返回已保存的版本。");
      if (restore) update(() => model.replace(loaded.backup.layout));
      else persistence.clearBackup();
    }
  } catch (error) {
    byId("fatal-error").textContent = "编辑器暂时无法打开：" + error.message + "。已保存的文件不会被覆盖，请刷新重试。";
    byId("fatal-error").hidden = false;
  }
}
start();
