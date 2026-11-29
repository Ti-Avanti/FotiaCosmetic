"""本地菜单布局编辑器：提供页面与原子保存接口，仅监听本机。"""
import argparse
import json
import os
import tempfile
import threading
from datetime import datetime, timezone
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit

from schema import empty_layout, validate_layout

ROOT = Path(__file__).resolve().parent
PUBLIC = ROOT / "public"
LOCK = threading.Lock()
MAX_BODY = 256 * 1024


def write_json(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    name = None
    try:
        with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", newline="\n",
                                         dir=path.parent, suffix=".tmp", delete=False) as stream:
            name = stream.name
            json.dump(content, stream, ensure_ascii=False, indent=2)
            stream.write("\n")
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(name, path)
    finally:
        if name and os.path.exists(name):
            os.unlink(name)


class EditorServer(ThreadingHTTPServer):
    daemon_threads = True

    def __init__(self, port, data):
        self.data = data
        self.current = data / "current-layout.json"
        super().__init__(("127.0.0.1", port), Handler)

    def read_layout(self):
        if not self.current.exists():
            return {"schemaVersion": 1, "revision": 0, "savedAt": None, "layout": empty_layout()}
        saved = json.loads(self.current.read_text(encoding="utf-8"))
        if saved.get("schemaVersion") != 1 or type(saved.get("revision")) is not int:
            raise ValueError("保存文件版本不正确")
        saved["layout"] = validate_layout(saved.get("layout"))
        return saved


class Handler(SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(PUBLIC), **kwargs)

    def end_headers(self):
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        super().end_headers()

    def reply(self, status, body):
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def allowed_host(self):
        expected = {f"127.0.0.1:{self.server.server_port}", f"localhost:{self.server.server_port}"}
        host = self.headers.get("Host", "")
        origin = self.headers.get("Origin")
        return host in expected and (not origin or origin in {"http://" + item for item in expected})

    def do_GET(self):
        if not self.allowed_host():
            return self.reply(403, {"error": "仅允许从本机编辑器访问"})
        path = urlsplit(self.path).path
        if path == "/api/layout":
            try:
                with LOCK:
                    saved = self.server.read_layout()
                return self.reply(200, saved)
            except (OSError, ValueError, KeyError):
                return self.reply(503, {"error": "无法读取已保存布局，原文件已保留"})
        if path == "/api/status":
            return self.reply(200, {"application": "fotia-menu-layout-editor", "ready": True,
                                   "savedFile": str(self.server.current)})
        if path.startswith("/api/"):
            return self.reply(404, {"error": "接口不存在"})
        return super().do_GET()

    def do_POST(self):
        if not self.allowed_host():
            return self.reply(403, {"error": "仅允许从本机编辑器保存"})
        if urlsplit(self.path).path != "/api/layout":
            return self.reply(404, {"error": "接口不存在"})
        if self.headers.get("Content-Type", "").split(";")[0] != "application/json":
            return self.reply(415, {"error": "需要 JSON 格式"})
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if not 0 < length <= MAX_BODY:
                return self.reply(413, {"error": "保存内容过大或为空"})
            body = json.loads(self.rfile.read(length).decode("utf-8"))
            if not isinstance(body, dict) or type(body.get("baseRevision")) is not int:
                raise ValueError("保存版本不正确")
            layout = validate_layout(body.get("layout"))
            with LOCK:
                previous = self.server.read_layout()
                if body["baseRevision"] != previous["revision"]:
                    return self.reply(409, {"error": "另一页面已修改布局，请重新读取后继续",
                                            "revision": previous["revision"]})
                saved = {"schemaVersion": 1, "revision": previous["revision"] + 1,
                         "savedAt": datetime.now(timezone.utc).isoformat(), "layout": layout}
                if body.get("commit") is True:
                    snapshot = self.server.data / "saved" / f"layout-r{saved['revision']:06d}.json"
                    write_json(snapshot, saved)
                write_json(self.server.current, saved)
            return self.reply(200, {"revision": saved["revision"], "savedAt": saved["savedAt"],
                                    "committed": body.get("commit") is True})
        except (ValueError, UnicodeError, KeyError) as error:
            return self.reply(400, {"error": str(error)})
        except OSError:
            return self.reply(503, {"error": "保存失败，请检查本机目录权限或磁盘空间"})


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=38115)
    parser.add_argument("--data", type=Path, default=ROOT / "data")
    options = parser.parse_args()
    with EditorServer(options.port, options.data.resolve()) as server:
        print(f"Fotia menu editor: http://127.0.0.1:{options.port}", flush=True)
        server.serve_forever()
