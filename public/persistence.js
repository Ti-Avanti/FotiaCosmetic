const LOCAL_KEY = "fotia.menu-layout-editor.backup.v1";
const clone = value => structuredClone(value);

export class Persistence {
  constructor(onStatus) {
    this.revision = 0;
    this.latest = null;
    this.pending = null;
    this.writing = null;
    this.timer = null;
    this.commit = false;
    this.conflict = false;
    this.onStatus = onStatus;
  }
  async load() {
    const response = await fetch("/api/layout");
    const saved = await response.json();
    if (!response.ok) throw Error(saved.error || "布局读取失败");
    this.revision = saved.revision;
    this.latest = clone(saved.layout);
    this.onStatus({ state: "saved", savedAt: saved.savedAt });
    let backup = null;
    try { backup = JSON.parse(localStorage.getItem(LOCAL_KEY)); } catch { /* 本地缓存损坏时保留服务器布局。 */ }
    return { saved, backup };
  }
  schedule(layout) {
    this.latest = clone(layout);
    this.pending = clone(layout);
    this.backup();
    clearTimeout(this.timer);
    if (!this.conflict) {
      this.onStatus({ state: "pending" });
      this.timer = setTimeout(() => this.flush(), 550);
    }
  }
  backup() {
    try {
      localStorage.setItem(LOCAL_KEY, JSON.stringify({ layout: this.pending || this.latest, revision: this.revision }));
    } catch { /* 后端保存仍可继续；浏览器可能禁止本地缓存。 */ }
  }
  clearBackup() { try { localStorage.removeItem(LOCAL_KEY); } catch { /* 无持久缓存可清除。 */ } }
  async save() {
    if (this.conflict) return this.onStatus({ state: "error", conflict: true, message: "请先重新读取其他页面保存的版本" });
    this.commit = true;
    this.pending = clone(this.latest);
    return this.flush();
  }
  async flush() {
    clearTimeout(this.timer);
    if (this.writing || this.conflict) return this.writing;
    this.writing = this.drain();
    try { await this.writing; } finally { this.writing = null; }
  }
  async drain() {
    while (this.pending && !this.conflict) {
      const layout = this.pending;
      const commit = this.commit;
      this.pending = null;
      this.commit = false;
      this.onStatus({ state: "saving" });
      try {
        const response = await fetch("/api/layout", { method: "POST", headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ layout, commit, baseRevision: this.revision }) });
        const result = await response.json();
        if (!response.ok) {
          this.conflict = response.status === 409;
          throw Error(result.error || "保存失败");
        }
        this.revision = result.revision;
        if (this.pending) this.backup(); else this.clearBackup();
        this.onStatus({ state: "saved", savedAt: result.savedAt, committed: result.committed });
      } catch (error) {
        this.pending = this.pending || layout;
        this.commit = this.commit || commit;
        this.backup();
        this.onStatus({ state: "error", message: error.message, conflict: this.conflict });
        break;
      }
    }
  }
  get unsaved() { return Boolean(this.pending || this.writing); }
}
