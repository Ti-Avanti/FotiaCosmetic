"""菜单需求草稿的格式校验；此格式不直接覆盖插件配置。"""
import json
from pathlib import Path

PALETTE = json.loads((Path(__file__).parent / "public" / "palette.json").read_text(encoding="utf-8"))
TYPES = {item["type"] for group in PALETTE["groups"] for item in group["items"]}


def empty_layout():
    return {"title": "时装菜单", "rows": 6, "columns": 9, "cells": [None] * 54,
            "notes": "", "templates": []}


def text(value, field, limit, required=False):
    if not isinstance(value, str) or len(value) > limit or "\x00" in value:
        raise ValueError(field + "格式不正确或过长")
    if required and not value.strip():
        raise ValueError(field + "不能为空")
    return value


def item(value, ids=None):
    if not isinstance(value, dict) or value.get("type") not in TYPES:
        raise ValueError("未知按钮类型")
    result = {
        "type": value["type"],
        "label": text(value.get("label"), "按钮名称", 80, True),
        "symbol": text(value.get("symbol"), "按钮标记", 8),
        "binding": text(value.get("binding", ""), "对应内容", 160),
        "notes": text(value.get("notes", ""), "按钮备注", 2000),
    }
    identifier = text(value.get("id"), "按钮编号", 80, True)
    if ids is not None:
        if identifier in ids:
            raise ValueError("同一布局中的按钮实例编号不能重复")
        ids.add(identifier)
    result["id"] = identifier
    return result


def validate_layout(value):
    if not isinstance(value, dict):
        raise ValueError("布局必须为对象")
    rows = value.get("rows")
    if type(rows) is not int or not 1 <= rows <= 6 or value.get("columns") != 9:
        raise ValueError("菜单需要九列，一至六行")
    cells = value.get("cells")
    if not isinstance(cells, list) or len(cells) != rows * 9:
        raise ValueError("格子数量与菜单行数不一致")
    templates = value.get("templates", [])
    if not isinstance(templates, list) or len(templates) > 40:
        raise ValueError("自定义素材最多四十个")
    ids = set()
    template_ids = set()
    return {
        "title": text(value.get("title"), "菜单名称", 80, True),
        "rows": rows, "columns": 9,
        "cells": [None if cell is None else item(cell, ids) for cell in cells],
        "notes": text(value.get("notes", ""), "整体需求", 6000),
        "templates": [item(template, template_ids) for template in templates],
    }
