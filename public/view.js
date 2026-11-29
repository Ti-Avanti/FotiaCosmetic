import { definition } from "./model.js";
export const byId = id => document.getElementById(id);
const make = (tag, className, text) => {
  const element = document.createElement(tag);
  if (className) element.className = className;
  if (text !== undefined) element.textContent = text;
  return element;
};
function setValue(id, value) {
  const element = byId(id);
  if (document.activeElement !== element) element.value = value;
}

export function renderPalette(palette, draft, brush, search) {
  const container = byId("palette");
  container.replaceChildren();
  const groups = palette.groups.map(group => ({ ...group, items: group.items.map(item => ({ ...item, key: item.type })) }));
  if (draft.templates.length) groups.push({ label:"我的素材", items:draft.templates.map(item => ({ ...item, key:item.id })) });
  let matches = 0;
  for (const group of groups) {
    const items = group.items.filter(item => (item.label + item.binding).toLowerCase().includes(search.toLowerCase()));
    if (!items.length) continue;
    const section = make("section", "palette-group");
    section.append(make("h3", "", group.label));
    for (const item of items) {
      const button = make("button", "palette-item" + (brush?.key === item.key ? " armed" : ""));
      button.type = "button";
      button.draggable = true;
      button.dataset.template = item.key;
      button.setAttribute("aria-label", "放置" + item.label);
      button.setAttribute("aria-pressed", String(brush?.key === item.key));
      button.title = item.label + " · 可重复拖入";
      button.append(make("span", "symbol", item.symbol), make("span", "palette-name", item.label),
        make("span", "drag-handle", "⠿"));
      section.append(button);
      matches++;
    }
    container.append(section);
  }
  if (!matches) container.append(make("p", "palette-empty", "没有匹配的按钮"));
}

export function renderGrid(draft, selected, placed = null) {
  const grid = byId("menu-grid");
  const fragment = document.createDocumentFragment();
  draft.cells.forEach((cell, index) => {
    const button = make("button", "cell" + (!cell ? " empty" : "") + (selected === index ? " selected" : "")
      + (placed === index ? " just-placed" : ""));
    button.type = "button";
    button.dataset.slot = String(index);
    button.draggable = Boolean(cell);
    button.setAttribute("aria-pressed", String(selected === index));
    const position = "第 " + (Math.floor(index / 9) + 1) + " 行，第 " + (index % 9 + 1) + " 格";
    button.setAttribute("aria-label", position + "，" + (cell?.label || "空格") + "，槽位 " + index);
    button.title = position + " · " + (cell?.label || "空格");
    button.append(make("span", "slot-index", String(index).padStart(2, "0")));
    if (cell) {
      button.dataset.type = cell.type;
      button.append(make("span", "cell-symbol", cell.symbol), make("span", "cell-label", cell.label));
    } else button.append(make("span", "empty-slot-mark", "+"));
    fragment.append(button);
  });
  grid.replaceChildren(fragment);
  byId("cell-count").textContent = draft.cells.filter(Boolean).length + " / " + draft.cells.length + " 格已使用";
}

export function setupInspector(palette) {
  const select = byId("button-type");
  for (const group of palette.groups) {
    const optgroup = make("optgroup");
    optgroup.label = group.label;
    for (const item of group.items) {
      const option = make("option", "", item.label);
      option.value = item.type;
      optgroup.append(option);
    }
    select.append(optgroup);
  }
}

export function renderInspector(draft, selected) {
  const cell = selected === null ? null : draft.cells[selected];
  byId("inspector-empty").hidden = Boolean(cell);
  byId("inspector-form").hidden = !cell;
  byId("selected-position").textContent = selected === null ? "未选择"
    : (Math.floor(selected / 9) + 1) + " 行 · " + (selected % 9 + 1) + " 格";
  if (!cell) return;
  byId("selected-symbol").textContent = cell.symbol;
  byId("selected-label").textContent = cell.label;
  byId("selected-role").textContent = definition(cell.type).role + " · 槽位 " + selected;
  setValue("button-label", cell.label);
  setValue("button-symbol", cell.symbol);
  setValue("button-type", cell.type);
  setValue("button-binding", cell.binding);
  setValue("button-notes", cell.notes);
}

export function renderChrome(model, brush) {
  const draft = model.value;
  setValue("menu-title", draft.title);
  setValue("menu-notes", draft.notes);
  setValue("rows-select", draft.rows);
  byId("undo-button").disabled = !model.undoStack.length;
  byId("redo-button").disabled = !model.redoStack.length;
  byId("placement-hint").textContent = brush ? "连续放置：" + brush.label + "，点击格子或继续拖动"
    : "从左侧拖入按钮，拖动已有按钮可交换位置";
  byId("cancel-brush").hidden = !brush;
}

let noticeTimer;
export function notice(message, error = false) {
  clearTimeout(noticeTimer);
  const element = byId("notification");
  element.textContent = message;
  element.classList.toggle("error", error);
  element.hidden = false;
  noticeTimer = setTimeout(() => { element.hidden = true; }, error ? 6500 : 3300);
}
export function showStatus(status) {
  byId("save-status").dataset.state = status.state;
  byId("reload-button").hidden = !status.conflict;
  const time = status.savedAt ? new Date(status.savedAt).toLocaleTimeString("zh-CN", { hour:"2-digit", minute:"2-digit", second:"2-digit" }) : "";
  const labels = { saved:time ? "已保存 " + time : "尚未编辑", pending:"等待保存", saving:"正在保存", error:"保存未完成" };
  byId("save-text").textContent = labels[status.state] || "";
  if (status.message) notice(status.message, true);
  if (status.committed) notice("方案已保存。回到对话后，我可以读取这份布局。");
}
export function confirmAction(title, message) {
  const dialog = byId("confirm-dialog");
  byId("confirm-title").textContent = title;
  byId("confirm-message").textContent = message;
  dialog.returnValue = "cancel";
  return new Promise(resolve => {
    dialog.addEventListener("close", () => resolve(dialog.returnValue === "confirm"), { once:true });
    dialog.showModal();
  });
}
