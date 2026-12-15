#!/usr/bin/env python3
"""Minimal Markdown -> PDF renderer (Cyrillic, tables, code blocks) for HIKI docs."""
import re
import sys
from fpdf import FPDF

FONT_DIR = "/data/data/com.termux/files/usr/share/fonts/TTF"
SANS = f"{FONT_DIR}/DejaVuSans.ttf"
SANS_B = f"{FONT_DIR}/DejaVuSans-Bold.ttf"
MONO = f"{FONT_DIR}/DejaVuSansMono.ttf"

INK = (28, 35, 44)
MUTED = (95, 106, 120)
ACCENT = (36, 92, 214)
RULE = (210, 215, 222)
CODE_BG = (244, 246, 249)
HEAD_BG = (233, 238, 245)

BODY_SIZE = 9.4
BODY_LH = 5.1
CELL_SIZE = 7.7
CELL_LH = 3.7
CODE_SIZE = 7.2
CODE_LH = 3.9


def plain(text: str) -> str:
    return clean_inline(text).replace("**", "")


def clean_inline(text: str) -> str:
    text = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r"\1 (\2)", text)
    text = text.replace("`", "")
    if text.count("**") % 2:
        text = text.replace("**", "")
    return text


class Doc(FPDF):
    def __init__(self):
        super().__init__(format="A4")
        self.set_margins(15, 16, 15)
        self.set_auto_page_break(True, margin=16)
        self.add_font("DejaVu", "", SANS)
        self.add_font("DejaVu", "B", SANS_B)
        self.add_font("Mono", "", MONO)
        self.doc_title = "HIKI VPN — техническое исследование и архитектура"

    def header(self):
        if self.page_no() == 1:
            return
        self.set_font("DejaVu", "", 7.4)
        self.set_text_color(*MUTED)
        self.set_y(8)
        self.cell(0, 4, self.doc_title, align="L")
        self.set_draw_color(*RULE)
        self.set_line_width(0.2)
        self.line(self.l_margin, 13, self.w - self.r_margin, 13)
        self.set_y(16)

    def footer(self):
        self.set_y(-11)
        self.set_font("DejaVu", "", 7.4)
        self.set_text_color(*MUTED)
        self.cell(0, 4, f"HIKI VPN · стр. {self.page_no()}", align="C")


def text_block(pdf: Doc, text: str, size=BODY_SIZE, lh=BODY_LH, indent=0.0,
               color=INK, style="", markdown=True, align="J"):
    pdf.set_font("DejaVu", style, size)
    pdf.set_text_color(*color)
    if indent:
        pdf.set_left_margin(pdf.l_margin + indent)
    pdf.set_x(pdf.l_margin + indent)
    pdf.multi_cell(0, lh, text=text, align=align, markdown=markdown)
    if indent:
        pdf.set_left_margin(15)


def heading(pdf: Doc, level: int, text: str):
    text = plain(text)
    if level == 1:
        pdf.ln(2)
        pdf.set_font("DejaVu", "B", 18)
        pdf.set_text_color(*INK)
        pdf.multi_cell(0, 8.4, text=text)
        pdf.set_draw_color(*ACCENT)
        pdf.set_line_width(0.7)
        y = pdf.get_y() + 2
        pdf.line(pdf.l_margin, y, pdf.l_margin + 26, y)
        pdf.ln(5)
    elif level == 2:
        if pdf.get_y() > pdf.h - 55:
            pdf.add_page()
        pdf.ln(4)
        pdf.set_font("DejaVu", "B", 13.4)
        pdf.set_text_color(*INK)
        pdf.multi_cell(0, 6.6, text=text)
        pdf.ln(1.5)
    else:
        if pdf.get_y() > pdf.h - 45:
            pdf.add_page()
        pdf.ln(2.5)
        pdf.set_font("DejaVu", "B", 10.8)
        pdf.set_text_color(*ACCENT)
        pdf.multi_cell(0, 5.6, text=text)
        pdf.ln(1)


def code_block(pdf: Doc, lines):
    body = "\n".join(lines) if lines else " "
    pdf.ln(1.5)
    pdf.set_font("Mono", "", CODE_SIZE)
    pdf.set_fill_color(*CODE_BG)
    pdf.set_text_color(35, 45, 58)
    pdf.set_left_margin(pdf.l_margin + 1.6)
    pdf.multi_cell(0, CODE_LH, text=body, fill=True, wrapmode="CHAR")
    pdf.set_left_margin(15)
    pdf.ln(2.5)


def draw_table(pdf: Doc, rows):
    rows = [[plain(c) for c in r] for r in rows]
    ncol = max(len(r) for r in rows)
    rows = [r + [""] * (ncol - len(r)) for r in rows]
    avail = pdf.w - pdf.l_margin - pdf.r_margin
    pad = 1.6
    # Minimum width: longest unbreakable token (header in bold).
    need = []
    for i in range(ncol):
        w = 8.0
        for ri, r in enumerate(rows):
            pdf.set_font("DejaVu", "B" if ri == 0 else "", CELL_SIZE)
            for tok in (r[i] or " ").split():
                w = max(w, pdf.get_string_width(tok) + 2 * pad + 0.8)
        need.append(min(w, avail / ncol * 2.2))
    weights = [min(max(len(r[i]) for r in rows), 70) for i in range(ncol)]
    if sum(need) >= avail:
        widths = [avail * w / sum(need) for w in need]
    else:
        extra = avail - sum(need)
        total = sum(weights)
        widths = [n + extra * wt / total for n, wt in zip(need, weights)]
    pdf.set_line_width(0.15)

    def row_h(cells):
        pdf.set_font("DejaVu", "", CELL_SIZE)
        hmax = 1
        for txt, w in zip(cells, widths):
            n = len(pdf.multi_cell(w - 2 * pad, CELL_LH, text=txt or " ",
                                   split_only=True, wrapmode="WORD"))
            hmax = max(hmax, n)
        return hmax * CELL_LH + 2 * pad

    def draw_row(cells, header=False):
        h = row_h(cells)
        if pdf.get_y() + h > pdf.h - 18:
            pdf.add_page()
            draw_row(rows[0], header=True)
        x0 = pdf.l_margin
        y0 = pdf.get_y()
        pdf.set_draw_color(*RULE)
        for txt, w, x in zip(cells, widths, _cols(widths)):
            if header:
                pdf.set_fill_color(*HEAD_BG)
                pdf.rect(x, y0, w, h, style="DF")
            else:
                pdf.rect(x, y0, w, h, style="D")
            pdf.set_xy(x + pad, y0 + pad)
            pdf.set_font("DejaVu", "B" if header else "", CELL_SIZE)
            pdf.set_text_color(*INK)
            pdf.multi_cell(w - 2 * pad, CELL_LH, text=txt or " ", wrapmode="WORD")
        pdf.set_xy(x0, y0 + h)

    draw_row(rows[0], header=True)
    for r in rows[1:]:
        draw_row(r)
    pdf.ln(3)


def _cols(widths):
    xs = []
    x = 15.0
    for w in widths:
        xs.append(x)
        x += w
    return xs


def rule(pdf: Doc):
    pdf.ln(2)
    pdf.set_draw_color(*RULE)
    pdf.set_line_width(0.25)
    y = pdf.get_y()
    pdf.line(pdf.l_margin, y, pdf.w - pdf.r_margin, y)
    pdf.ln(4)


def render(md_path: str, out_path: str):
    lines = open(md_path, encoding="utf-8").read().split("\n")
    pdf = Doc()
    pdf.add_page()

    # Title page header
    pdf.set_font("DejaVu", "B", 27)
    pdf.set_text_color(*INK)
    pdf.cell(0, 12, "HIKI VPN", new_x="LMARGIN", new_y="NEXT")
    pdf.set_font("DejaVu", "", 11.5)
    pdf.set_text_color(*MUTED)
    pdf.multi_cell(0, 6, "Техническое исследование и архитектура · этап 0")
    pdf.set_draw_color(*ACCENT)
    pdf.set_line_width(0.9)
    pdf.line(pdf.l_margin, pdf.get_y() + 2.5, pdf.l_margin + 42, pdf.get_y() + 2.5)
    pdf.ln(8)
    pdf.set_font("DejaVu", "", 8.6)
    pdf.set_text_color(*MUTED)
    pdf.multi_cell(0, 4.6, "Документ подготовлен для проекта HIKI VPN.\n"
                          "Проверено: sing-box v1.14.9, Android SDK 36, Termux (aarch64), декабрь 2026.")
    pdf.ln(3)

    i = 0
    seen_h1 = False
    in_code = False
    code_buf = []
    table_buf = []

    def flush_table():
        nonlocal table_buf
        if table_buf:
            rows = []
            for raw in table_buf:
                cells = [c.strip() for c in raw.strip().strip("|").split("|")]
                if all(re.fullmatch(r":?-{2,}:?", c) for c in cells if c):
                    continue
                rows.append(cells)
            if rows:
                draw_table(pdf, rows)
            table_buf = []

    while i < len(lines):
        line = lines[i]
        stripped = line.strip()

        if in_code:
            if stripped.startswith("```"):
                in_code = False
                code_block(pdf, code_buf)
                code_buf = []
            else:
                code_buf.append(line)
            i += 1
            continue

        if stripped.startswith("```"):
            flush_table()
            in_code = True
            code_buf = []
            i += 1
            continue

        if stripped.startswith("|") and "|" in stripped[1:]:
            table_buf.append(stripped)
            i += 1
            continue
        else:
            flush_table()

        if not stripped:
            pdf.ln(1.6)
            i += 1
            continue

        if stripped in ("---", "***", "___"):
            rule(pdf)
            i += 1
            continue

        m = re.match(r"^(#{1,6})\s+(.*)$", stripped)
        if m:
            if not (len(m.group(1)) == 1 and not seen_h1):
                heading(pdf, len(m.group(1)), m.group(2))
            seen_h1 = True
            i += 1
            continue

        if stripped.startswith("> "):
            text_block(pdf, clean_inline(stripped[2:]), size=9.0,
                       color=MUTED, indent=4, align="L")
            pdf.ln(0.8)
            i += 1
            continue

        m = re.match(r"^[-*]\s+(.*)$", stripped)
        if m:
            pdf.set_font("DejaVu", "", BODY_SIZE)
            pdf.set_text_color(*INK)
            pdf.set_left_margin(pdf.l_margin + 4.2)
            pdf.set_x(pdf.l_margin)
            pdf.cell(4.2, BODY_LH, "•", new_x="RIGHT", new_y="TOP")
            pdf.multi_cell(0, BODY_LH, text=clean_inline(m.group(1)),
                           align="J", markdown=True)
            pdf.set_left_margin(15)
            i += 1
            continue

        m = re.match(r"^(\d+)\.\s+(.*)$", stripped)
        if m:
            pdf.set_font("DejaVu", "", BODY_SIZE)
            pdf.set_text_color(*INK)
            pdf.set_left_margin(pdf.l_margin + 6.0)
            pdf.set_x(pdf.l_margin)
            pdf.multi_cell(0, BODY_LH, text=clean_inline(stripped),
                           align="J", markdown=True)
            pdf.set_left_margin(15)
            i += 1
            continue

        text_block(pdf, clean_inline(stripped), markdown=True)
        i += 1

    flush_table()
    pdf.output(out_path)
    return pdf.pages_count


if __name__ == "__main__":
    src = sys.argv[1]
    dst = sys.argv[2]
    pages = render(src, dst)
    print(f"OK: {dst} ({pages} pages)")
