let definitions = new Map();
export const copy = value => structuredClone(value);
export const uid = () => crypto.randomUUID();

export function configure(palette) {
  definitions = new Map(palette.groups.flatMap(group => group.items.map(item => [item.type, item])));
}
export function definition(type) { return definitions.get(type); }
export function createCell(template) {
  return { id: uid(), type: template.type, label: template.label, symbol: template.symbol,
    binding: template.binding || "", notes: template.notes || "" };
}
export function blank() {
  return { title: "时装菜单", rows: 6, columns: 9, cells: Array(54).fill(null), templates: [], notes: "" };
}
export function validate(value) {
  if (!value || !Number.isInteger(value.rows) || value.rows < 1 || value.rows > 6 || value.columns !== 9
      || !Array.isArray(value.cells) || value.cells.length !== value.rows * 9) throw Error("需要九列、一至六行的菜单布局");
  const string = (input, length, required = false) => {
    if (typeof input !== "string" || input.length > length || input.includes("\0")
        || (required && !input.trim())) throw Error("名称或备注格式不正确");
    return input;
  };
  const cleanItems = items => {
    const ids = new Set();
    return items.map(item => {
      if (item === null) return null;
      if (!item || !definition(item.type)) throw Error("包含未知按钮类型");
      const id = string(item.id, 80, true);
      if (ids.has(id)) throw Error("按钮编号重复");
      ids.add(id);
      return { id, type: item.type, label: string(item.label, 80, true), symbol: string(item.symbol, 8),
        binding: string(item.binding || "", 160), notes: string(item.notes || "", 2000) };
    });
  };
  if (!Array.isArray(value.templates) || value.templates.length > 40 || value.templates.includes(null)) {
    throw Error("自定义素材格式不正确");
  }
  return { title: string(value.title, 80, true), rows: value.rows, columns: 9,
    cells: cleanItems(value.cells), notes: string(value.notes || "", 6000), templates: cleanItems(value.templates) };
}
export function preset(palette, current) {
  const draft = blank();
  draft.title = current.title;
  draft.templates = copy(current.templates);
  draft.notes = current.notes;
  let category = 0;
  draft.cells = palette.preset.rows.join("").split("").map(character => {
    const type = palette.preset.roles[character];
    if (!type) return null;
    const cell = createCell({ ...definition(type), ...palette.preset.overrides?.[character] });
    if (character === "C") {
      cell.label = palette.preset.categories[category++];
      cell.binding = cell.label;
    }
    return cell;
  });
  return draft;
}

export class DocumentModel {
  constructor(draft) {
    this.value = validate(draft);
    this.undoStack = [];
    this.redoStack = [];
  }
  change(update) {
    const next = copy(this.value);
    update(next);
    return this.replace(next);
  }
  replace(value) {
    const next = validate(value);
    if (JSON.stringify(next) === JSON.stringify(this.value)) return false;
    this.undoStack.push(copy(this.value));
    if (this.undoStack.length > 100) this.undoStack.shift();
    this.redoStack.length = 0;
    this.value = next;
    return true;
  }
  travel(direction) {
    const from = direction === "undo" ? this.undoStack : this.redoStack;
    const to = direction === "undo" ? this.redoStack : this.undoStack;
    if (!from.length) return false;
    to.push(copy(this.value));
    this.value = from.pop();
    return true;
  }
  resize(rows) {
    if (this.value.cells.slice(rows * 9).some(Boolean)) throw Error("要收起的行里还有按钮，请先移走或删除");
    return this.change(draft => {
      draft.rows = rows;
      draft.cells = Array.from({ length: rows * 9 }, (_, index) => draft.cells[index] || null);
    });
  }
}
