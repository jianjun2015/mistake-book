#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""根据 docs/DEPLOYMENT.md 生成 docs/DEPLOYMENT.html（单文件、无外部依赖、可离线打开）。

用法：
    python3 scripts/build_deploy_doc.py          # 生成 / 更新 docs/DEPLOYMENT.html
    python3 scripts/build_deploy_doc.py --check  # 仅校验 HTML 是否与 Markdown 同步（不同步时退出码 1）

约定：
    以后每次修改 docs/DEPLOYMENT.md 后，都要运行本脚本同步更新 docs/DEPLOYMENT.html。
    仅使用 Python 标准库，无需安装第三方包。
"""
import html
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MD_PATH = ROOT / "docs" / "DEPLOYMENT.md"
HTML_PATH = ROOT / "docs" / "DEPLOYMENT.html"

LIST_RE = re.compile(r"^(\s*)([-*+]|\d+\.)\s+(.*)$")
HEADING_RE = re.compile(r"^(#{1,6})\s+(.*)$")
FENCE_RE = re.compile(r"^\s*```(\S*)\s*$")
FENCE_END_RE = re.compile(r"^\s*```\s*$")
HR_RE = re.compile(r"^\s*([-*_])(\s*\1){2,}\s*$")


# ---------------------------------------------------------------------------
# 基础工具
# ---------------------------------------------------------------------------

def plain_text(s: str) -> str:
    """去掉行内 Markdown 标记，得到纯文本（用于标题锚点与 TOC）。"""
    s = re.sub(r"`([^`]*)`", r"\1", s)
    s = re.sub(r"\[([^\]]+)\]\([^)]+\)", r"\1", s)
    s = re.sub(r"\*\*([^*]+)\*\*", r"\1", s)
    s = re.sub(r"\*([^*]+)\*", r"\1", s)
    return s.strip()


def slugify(s: str) -> str:
    """GitHub 风格标题锚点（保留中文）。"""
    s = plain_text(s).strip().lower()
    s = re.sub(r"[^\w\s-]", "", s, flags=re.UNICODE)
    s = re.sub(r"\s+", "-", s)
    return s or "section"


def render_inline(text: str) -> str:
    """行内 Markdown：代码、链接、加粗、斜体。"""
    codes = []

    def stash(m):
        codes.append("<code>" + html.escape(m.group(1), quote=False) + "</code>")
        return "\x00C%d\x00" % (len(codes) - 1)

    text = re.sub(r"`([^`]+)`", stash, text)
    text = html.escape(text, quote=False)

    def link(m):
        label, href = m.group(1), m.group(2)
        if href.startswith("http://") or href.startswith("https://"):
            return '<a href="%s" target="_blank" rel="noopener noreferrer">%s</a>' % (href, label)
        return '<a href="%s">%s</a>' % (href, label)

    text = re.sub(r"\[([^\]]+)\]\(([^)\s]+)\)", link, text)
    text = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", text)
    text = re.sub(r"(?<!\*)\*([^*\n]+)\*(?!\*)", r"<em>\1</em>", text)

    for i, c in enumerate(codes):
        text = text.replace("\x00C%d\x00" % i, c)
    return text


def split_table_row(line: str):
    """按 | 拆表格行，忽略行内代码中的 |。"""
    line = line.strip()
    if line.startswith("|"):
        line = line[1:]
    if line.endswith("|"):
        line = line[:-1]
    cells, cur, in_code = [], [], False
    for ch in line:
        if ch == "`":
            in_code = not in_code
            cur.append(ch)
        elif ch == "|" and not in_code:
            cells.append("".join(cur).strip())
            cur = []
        else:
            cur.append(ch)
    cells.append("".join(cur).strip())
    return cells


def is_table_sep(line: str) -> bool:
    if "-" not in line:
        return False
    cells = split_table_row(line)
    return bool(cells) and all(re.fullmatch(r":?-+:?", c) for c in cells)


def match_list(line: str):
    m = LIST_RE.match(line)
    if not m:
        return None
    indent = len(m.group(1).replace("\t", "    "))
    marker = m.group(2)
    ordered = marker.endswith(".")
    start_num = int(marker[:-1]) if ordered else None
    return indent, ordered, m.group(3), start_num


# ---------------------------------------------------------------------------
# 块级渲染
# ---------------------------------------------------------------------------

class Renderer:
    def __init__(self, md: str):
        self.lines = md.splitlines()
        self.toc = []  # [(level, id, title), ...]
        self._slug_seen = {}

    def unique_slug(self, text: str) -> str:
        base = slugify(text)
        if base not in self._slug_seen:
            self._slug_seen[base] = 0
            return base
        self._slug_seen[base] += 1
        return "%s-%d" % (base, self._slug_seen[base])

    def render(self) -> str:
        return "\n".join(self.render_blocks(self.lines))

    def is_block_start(self, lines, idx: int) -> bool:
        line = lines[idx]
        if not line.strip():
            return True
        if FENCE_RE.match(line) or HEADING_RE.match(line) or HR_RE.match(line):
            return True
        if line.lstrip().startswith(">"):
            return True
        if match_list(line):
            return True
        if "|" in line and idx + 1 < len(lines) and is_table_sep(lines[idx + 1]):
            return True
        return False

    def render_blocks(self, lines):
        out, i, n = [], 0, len(lines)
        while i < n:
            line = lines[i]
            if not line.strip():
                i += 1
                continue

            # 代码块
            m = FENCE_RE.match(line)
            if m:
                lang = m.group(1)
                i += 1
                buf = []
                while i < n and not FENCE_END_RE.match(lines[i]):
                    buf.append(lines[i])
                    i += 1
                i += 1  # 跳过结束围栏
                out.append(self.render_code_block("\n".join(buf), lang))
                continue

            # 标题
            m = HEADING_RE.match(line)
            if m:
                level = len(m.group(1))
                raw = m.group(2).strip()
                sid = self.unique_slug(raw)
                title = plain_text(raw)
                if 2 <= level <= 3 and title != "目录":
                    self.toc.append((level, sid, title))
                anchor = '<a class="anchor" href="#%s" aria-label="链接到本节">#</a>' % sid
                out.append('<h%d id="%s">%s%s</h%d>' % (level, sid, render_inline(raw), anchor, level))
                i += 1
                continue

            # 分隔线
            if HR_RE.match(line):
                out.append("<hr>")
                i += 1
                continue

            # 引用块
            if line.lstrip().startswith(">"):
                bq = []
                while i < n and lines[i].lstrip().startswith(">"):
                    content = lines[i].lstrip()[1:]
                    if content.startswith(" "):
                        content = content[1:]
                    bq.append(content)
                    i += 1
                inner = "\n".join(self.render_blocks(bq))
                cls = "note warn" if "⚠️" in "".join(bq) else "note"
                out.append('<blockquote class="%s">%s</blockquote>' % (cls, inner))
                continue

            # 表格
            if "|" in line and i + 1 < n and is_table_sep(lines[i + 1]):
                header = split_table_row(line)
                sep = split_table_row(lines[i + 1])
                aligns = []
                for c in sep:
                    c = c.strip()
                    if c.startswith(":") and c.endswith(":"):
                        aligns.append("center")
                    elif c.endswith(":"):
                        aligns.append("right")
                    elif c.startswith(":"):
                        aligns.append("left")
                    else:
                        aligns.append("")
                i += 2
                rows = []
                while i < n and lines[i].strip() and "|" in lines[i]:
                    rows.append(split_table_row(lines[i]))
                    i += 1
                out.append(self.render_table(header, aligns, rows))
                continue

            # 列表
            if match_list(line):
                html_list, i = self.render_list(lines, i)
                out.append(html_list)
                continue

            # 段落
            para = [line.strip()]
            i += 1
            while i < n and not self.is_block_start(lines, i):
                para.append(lines[i].strip())
                i += 1
            out.append("<p>%s</p>" % "<br>".join(render_inline(x) for x in para))
        return out

    def render_code_block(self, code: str, lang: str) -> str:
        label = lang or "text"
        lang_cls = re.sub(r"[^\w-]", "", lang) if lang else "text"
        return (
            '<div class="code-block" data-lang="%s">'
            '<div class="code-head"><span class="code-lang">%s</span>'
            '<button class="copy-btn" type="button" aria-label="复制代码">复制</button></div>'
            '<pre><code class="language-%s">%s</code></pre></div>'
            % (html.escape(label), html.escape(label), lang_cls, html.escape(code, quote=False))
        )

    def render_table(self, header, aligns, rows) -> str:
        width = len(header)
        aligns = (aligns + [""] * width)[:width]

        def cell(tag, text, align):
            style = ' style="text-align:%s"' % align if align else ""
            return "<%s%s>%s</%s>" % (tag, style, render_inline(text), tag)

        thead = "<thead><tr>%s</tr></thead>" % "".join(
            cell("th", c, a) for c, a in zip(header, aligns)
        )
        body = []
        for r in rows:
            r = (r + [""] * width)[:width]
            body.append("<tr>%s</tr>" % "".join(cell("td", c, a) for c, a in zip(r, aligns)))
        return '<div class="table-wrap"><table>%s<tbody>%s</tbody></table></div>' % (
            thead,
            "".join(body),
        )

    def render_list(self, lines, i):
        first = match_list(lines[i])
        base_indent, ordered = first[0], first[1]
        start_num = first[3] if ordered else None
        n = len(lines)
        items = []
        while i < n:
            line = lines[i]
            if not line.strip():
                break
            lm = match_list(line)
            if not lm or lm[0] != base_indent or lm[1] != ordered:
                break
            content_lines = [lm[2]]
            i += 1
            nested = []
            while i < n and lines[i].strip():
                lm2 = match_list(lines[i])
                if lm2 and lm2[0] > base_indent:
                    sub, i = self.render_list(lines, i)
                    nested.append(sub)
                    continue
                if lm2 and lm2[0] <= base_indent:
                    break
                if self.is_block_start(lines, i):
                    break
                content_lines.append(lines[i].strip())
                i += 1
            items.append((content_lines, nested))

        is_task = False
        if not ordered:
            is_task = any(re.match(r"^\[[ xX]\]\s+", c[0]) for c, _ in items)

        tag = "ol" if ordered else "ul"
        attrs = ' class="task-list"' if is_task else ""
        if ordered and start_num not in (None, 1):
            attrs += ' start="%d"' % start_num

        parts = ["<%s%s>" % (tag, attrs)]
        for content_lines, nested in items:
            first_line = content_lines[0]
            if is_task:
                m = re.match(r"^\[([ xX])\]\s+(.*)$", first_line)
                if m:
                    checked = " checked" if m.group(1).lower() == "x" else ""
                    rest = [m.group(2)] + content_lines[1:]
                    inner = "<br>".join(render_inline(x) for x in rest)
                    parts.append(
                        '<li class="task"><input type="checkbox" disabled%s><span>%s</span>%s</li>'
                        % (checked, inner, "".join(nested))
                    )
                    continue
            inner = "<br>".join(render_inline(x) for x in content_lines)
            parts.append("<li>%s%s</li>" % (inner, "".join(nested)))
        parts.append("</%s>" % tag)
        return "\n".join(parts), i


# ---------------------------------------------------------------------------
# 页面模板
# ---------------------------------------------------------------------------

CSS = r"""
:root {
  --bg: #f3f5f9;
  --surface: #ffffff;
  --text: #1f2937;
  --text-soft: #5b6472;
  --border: #e3e8ef;
  --accent: #2f5fe3;
  --accent-soft: #eef3ff;
  --code-bg: #0f172a;
  --code-head: #17223b;
  --code-text: #e6edf7;
  --code-muted: #93a4c3;
  --warn-bg: #fff8e6;
  --warn-border: #e8a317;
  --radius: 10px;
  --sidebar-w: 276px;
  --mono: "JetBrains Mono", "SFMono-Regular", "SF Mono", Menlo, Consolas, "Liberation Mono", monospace;
}
* { box-sizing: border-box; }
html { scroll-behavior: smooth; }
body {
  margin: 0;
  background: var(--bg);
  color: var(--text);
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Hiragino Sans GB",
    "Microsoft YaHei", "Noto Sans CJK SC", "Source Han Sans SC", sans-serif;
  font-size: 15.5px;
  line-height: 1.75;
}
a { color: var(--accent); text-decoration: none; }
a:hover { text-decoration: underline; }

.topbar {
  position: sticky; top: 0; z-index: 40;
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding: 10px 22px;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--border);
}
.topbar-left { display: flex; align-items: center; gap: 10px; min-width: 0; }
.topbar-title { font-weight: 700; font-size: 15px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.badge {
  font-size: 11.5px; color: var(--text-soft); background: #eef1f6;
  border: 1px solid var(--border); border-radius: 999px; padding: 1px 10px; white-space: nowrap;
}
.topbar-actions { display: flex; align-items: center; gap: 8px; }
.btn {
  font: inherit; font-size: 13px; color: var(--text-soft);
  background: #fff; border: 1px solid var(--border); border-radius: 8px;
  padding: 4px 12px; cursor: pointer;
}
.btn:hover { color: var(--accent); border-color: #c7d5f7; background: var(--accent-soft); }

.layout { display: flex; max-width: 1440px; margin: 0 auto; }
.sidebar {
  position: sticky; top: 53px; align-self: flex-start;
  width: var(--sidebar-w); flex: 0 0 var(--sidebar-w);
  max-height: calc(100vh - 53px); overflow-y: auto;
  padding: 20px 12px 40px 18px;
  font-size: 13.5px;
}
.sidebar-title { font-size: 12px; font-weight: 700; letter-spacing: 0.08em; color: var(--text-soft); padding: 0 10px 8px; }
.sidebar ul { list-style: none; margin: 0; padding: 0; }
.sidebar li { margin: 1px 0; }
.sidebar a {
  display: block; color: var(--text-soft); padding: 3px 10px;
  border-left: 2px solid transparent; border-radius: 0 6px 6px 0;
  overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
}
.sidebar a:hover { color: var(--accent); background: var(--accent-soft); text-decoration: none; }
.sidebar a.active { color: var(--accent); border-left-color: var(--accent); background: var(--accent-soft); font-weight: 600; }
.sidebar a.lvl-3 { padding-left: 24px; font-size: 12.8px; }

main { flex: 1; min-width: 0; padding: 26px 30px 90px; }
article {
  background: var(--surface); border: 1px solid var(--border); border-radius: 14px;
  padding: 34px 46px 44px; box-shadow: 0 1px 3px rgba(15, 23, 42, 0.05);
}
.mobile-toc { display: none; margin: 0 0 20px; border: 1px solid var(--border); border-radius: 10px; background: #fafbfd; padding: 8px 14px; }
.mobile-toc summary { cursor: pointer; font-weight: 600; }
.mobile-toc a { display: block; padding: 2px 0; font-size: 13.5px; }
.mobile-toc a.lvl-3 { padding-left: 16px; }

h1, h2, h3, h4 { line-height: 1.4; scroll-margin-top: 70px; position: relative; }
h1 { font-size: 30px; margin: 0 0 18px; letter-spacing: -0.01em; }
h2 { font-size: 22px; margin: 40px 0 14px; padding-bottom: 8px; border-bottom: 1px solid var(--border); }
h3 { font-size: 17.5px; margin: 28px 0 10px; }
h4 { font-size: 15.5px; margin: 22px 0 8px; color: #334155; }
.anchor { margin-left: 8px; font-size: 0.75em; color: #b6c0d1; opacity: 0; font-weight: 400; }
h1:hover .anchor, h2:hover .anchor, h3:hover .anchor, h4:hover .anchor { opacity: 1; }
p { margin: 12px 0; }
hr { border: none; border-top: 1px solid var(--border); margin: 28px 0; }
ul, ol { margin: 10px 0; padding-left: 24px; }
li { margin: 4px 0; }
li > ul, li > ol { margin: 4px 0; }
strong { font-weight: 650; }

code {
  font-family: var(--mono); font-size: 0.88em;
  background: #eef1f6; color: #24324a; border-radius: 5px; padding: 1.5px 5px;
}
.code-block { margin: 16px 0; border-radius: var(--radius); overflow: hidden; background: var(--code-bg); }
.code-head {
  display: flex; align-items: center; justify-content: space-between;
  padding: 7px 14px; background: var(--code-head); color: var(--code-muted);
  font-size: 12px; font-family: var(--mono); letter-spacing: 0.04em;
}
.copy-btn {
  font: inherit; font-size: 12px; color: var(--code-muted);
  background: transparent; border: 1px solid #2b3b5c; border-radius: 6px;
  padding: 1px 9px; cursor: pointer;
}
.copy-btn:hover { color: #fff; border-color: #4a5f8c; }
.code-block pre { margin: 0; padding: 14px 16px; overflow-x: auto; }
.code-block pre code {
  background: none; padding: 0; color: var(--code-text);
  font-size: 13px; line-height: 1.62; white-space: pre;
}

blockquote {
  margin: 16px 0; padding: 10px 16px;
  background: var(--accent-soft); border-left: 4px solid var(--accent);
  border-radius: 0 8px 8px 0; color: #334155;
}
blockquote.warn { background: var(--warn-bg); border-left-color: var(--warn-border); }
blockquote p { margin: 4px 0; }
blockquote ul, blockquote ol { margin: 4px 0; }

.table-wrap { overflow-x: auto; margin: 16px 0; }
table { border-collapse: collapse; width: 100%; font-size: 14px; }
th, td { border: 1px solid var(--border); padding: 7px 12px; text-align: left; vertical-align: top; }
thead th { background: #f1f4f9; font-weight: 650; white-space: nowrap; }
tbody tr:nth-child(even) { background: #fafbfd; }

ul.task-list { list-style: none; padding-left: 2px; }
ul.task-list li.task { display: flex; gap: 8px; align-items: flex-start; margin: 5px 0; }
ul.task-list input[type="checkbox"] { margin-top: 7px; accent-color: var(--accent); }
ul.task-list li.task > span { flex: 1; }

#back-to-top {
  position: fixed; right: 22px; bottom: 22px; z-index: 50;
  width: 40px; height: 40px; border-radius: 50%;
  border: 1px solid var(--border); background: #fff; color: var(--text-soft);
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.12);
  font-size: 18px; cursor: pointer; opacity: 0; pointer-events: none;
  transition: opacity 0.2s ease;
}
#back-to-top.show { opacity: 1; pointer-events: auto; }
#back-to-top:hover { color: var(--accent); }

@media (max-width: 1080px) {
  .sidebar { display: none; }
  .mobile-toc { display: block; }
  main { padding: 14px 12px 70px; }
  article { padding: 22px 16px 30px; border-radius: 10px; }
  h1 { font-size: 24px; }
  h2 { font-size: 19px; }
}
@media print {
  body { background: #fff; font-size: 12pt; }
  .topbar, .sidebar, .mobile-toc, #back-to-top { display: none !important; }
  .layout { display: block; }
  main { padding: 0; }
  article { border: none; box-shadow: none; padding: 0; }
  .code-block, table, blockquote { break-inside: avoid; }
  .code-block { -webkit-print-color-adjust: exact; print-color-adjust: exact; }
  a { color: inherit; text-decoration: none; }
}
"""

JS = r"""
(function () {
  // 复制代码
  document.querySelectorAll('.copy-btn').forEach(function (btn) {
    btn.addEventListener('click', function () {
      var code = btn.closest('.code-block').querySelector('pre code');
      var text = code ? code.innerText : '';
      var done = function (ok) {
        btn.textContent = ok ? '已复制' : '复制失败';
        setTimeout(function () { btn.textContent = '复制'; }, 1500);
      };
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(function () { done(true); }, function () { done(false); });
      } else {
        var ta = document.createElement('textarea');
        ta.value = text; document.body.appendChild(ta); ta.select();
        var ok = false;
        try { ok = document.execCommand('copy'); } catch (e) {}
        document.body.removeChild(ta); done(ok);
      }
    });
  });

  // 侧边栏高亮当前章节
  var links = Array.prototype.slice.call(document.querySelectorAll('.sidebar a[href^="#"]'));
  var map = {};
  links.forEach(function (a) { map[a.getAttribute('href').slice(1)] = a; });
  var headings = Array.prototype.slice.call(document.querySelectorAll('article h2[id], article h3[id]'));
  if ('IntersectionObserver' in window && headings.length) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (!e.isIntersecting) return;
        links.forEach(function (l) { l.classList.remove('active'); });
        var a = map[e.target.id];
        if (a) a.classList.add('active');
      });
    }, { rootMargin: '-8% 0px -78% 0px' });
    headings.forEach(function (h) { io.observe(h); });
  }

  // 回到顶部
  var topBtn = document.getElementById('back-to-top');
  if (topBtn) {
    window.addEventListener('scroll', function () {
      topBtn.classList.toggle('show', window.scrollY > 600);
    }, { passive: true });
    topBtn.addEventListener('click', function () {
      window.scrollTo({ top: 0, behavior: 'smooth' });
    });
  }
})();
"""


def build_html(md: str) -> str:
    renderer = Renderer(md)
    body = renderer.render()

    title = "部署文档"
    for line in md.splitlines():
        m = HEADING_RE.match(line)
        if m and len(m.group(1)) == 1:
            title = plain_text(m.group(2))
            break

    # 侧边栏与移动端目录
    sidebar_items, mobile_items = [], []
    for level, sid, text in renderer.toc:
        cls = "lvl-%d" % level
        sidebar_items.append('<li><a class="%s" href="#%s">%s</a></li>' % (cls, sid, html.escape(text)))
        mobile_items.append('<a class="%s" href="#%s">%s</a>' % (cls, sid, html.escape(text)))
    sidebar = (
        '<nav class="sidebar" aria-label="目录"><div class="sidebar-title">目录</div><ul>%s</ul></nav>'
        % "".join(sidebar_items)
    )
    mobile_toc = (
        '<details class="mobile-toc"><summary>目录</summary>%s</details>' % "".join(mobile_items)
    )

    return """<!DOCTYPE html>
<!-- 本文件由 scripts/build_deploy_doc.py 根据 docs/DEPLOYMENT.md 自动生成，请勿手动编辑；
     修改 docs/DEPLOYMENT.md 后请运行 python3 scripts/build_deploy_doc.py 重新生成。 -->
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>%(title)s</title>
<style>%(css)s</style>
</head>
<body>
<header class="topbar">
  <div class="topbar-left">
    <span class="topbar-title">%(title)s</span>
    <span class="badge">由 docs/DEPLOYMENT.md 自动生成</span>
  </div>
  <div class="topbar-actions">
    <a class="btn" href="DEPLOYMENT.md">Markdown 源文件</a>
    <button class="btn" type="button" onclick="window.print()">打印 / 导出 PDF</button>
  </div>
</header>
<div class="layout">
  %(sidebar)s
  <main>
    <article>
      %(mobile_toc)s
      %(body)s
    </article>
  </main>
</div>
<button id="back-to-top" type="button" aria-label="回到顶部">↑</button>
<script>%(js)s</script>
</body>
</html>
""" % {
        "title": html.escape(title),
        "css": CSS,
        "sidebar": sidebar,
        "mobile_toc": mobile_toc,
        "body": body,
        "js": JS,
    }


def main(argv):
    if not MD_PATH.exists():
        print("未找到源文件: %s" % MD_PATH, file=sys.stderr)
        return 2
    md = MD_PATH.read_text(encoding="utf-8")
    out = build_html(md)

    if "--check" in argv:
        if not HTML_PATH.exists():
            print("HTML 不存在，请运行: python3 scripts/build_deploy_doc.py", file=sys.stderr)
            return 1
        current = HTML_PATH.read_text(encoding="utf-8")
        if current != out:
            print(
                "docs/DEPLOYMENT.html 与 docs/DEPLOYMENT.md 不同步，请运行: python3 scripts/build_deploy_doc.py",
                file=sys.stderr,
            )
            return 1
        print("docs/DEPLOYMENT.html 与 docs/DEPLOYMENT.md 已同步")
        return 0

    HTML_PATH.write_text(out, encoding="utf-8")
    print("已生成 %s（%d 字节）" % (HTML_PATH, len(out.encode("utf-8"))))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
