#!/usr/bin/env python3
"""Converte o export do Notion (contexto/) em catalog/traits.json e catalog/arts.json.

Uso (da raiz do repo): python3 scripts/notion_seed.py
Só stdlib; determinístico e idempotente. Ver PLANO_FICHA_DIGITAL.md §12.4.
"""
import json
import re
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TRACOS = ROOT / "contexto/traco/TRAÇOS"
REMOVED_TRAITS = {"filho do sol", "fluxo de forca reversa", "arrasta-continentes"}  # retirados do site, mesmo que o export ainda traga
ARTES = ROOT / "contexto/artes marciais/ARTES MARCIAIS/Clássicas"
OUT = ROOT / "backend/src/main/resources/catalog"

RARITIES = [("Comum", "COMMON", 20), ("Raro", "RARE", 20), ("Épico", "EPIC", 20),
            ("Lendário", "LEGENDARY", 20), ("Divino", "DIVINE", 10)]
CATS = {"FISICO": "PHYSICAL", "MENTAL": "MENTAL", "HIBRIDO": "HYBRID", "ESPIRITUAL": "SPIRITUAL"}
ATTRS = {"forca": "STR", "destreza": "DEX", "constituicao": "CON", "inteligencia": "INT",
         "carisma": "CHA", "mental": "MEN", "talento": "TAL"}
ALL_ATTRS = ["STR", "DEX", "CON", "INT", "CHA", "MEN", "TAL"]
PHYS = ["STR", "DEX", "CON"]
GRADS = {"iniciante": "BEGINNER", "intermediario": "INTERMEDIATE", "mestre": "MASTER"}

unclassified = []  # reservado: blocos que não viraram base/técnica/passiva


# ---------- limpeza de texto ----------
def noacc(s):
    return "".join(c for c in unicodedata.normalize("NFD", s) if unicodedata.category(c) != "Mn").lower()


def light(line):
    """Remove só filler e <u>; mantém ** para detectar regras."""
    return re.sub(r"</?u>", "", line.replace("ㅤ", "")).strip()


def keep(line):
    """Como light(), mas preserva a indentação (aninhamento de bullets)."""
    return re.sub(r"</?u>", "", line.replace("ㅤ", "")).rstrip()


def clean(s):
    s = re.sub(r"<img[^>]*>", "", s)
    s = re.sub(r"</?(aside|u)>", "", s)
    s = re.sub(r"!?\[([^\]]*)\]\((?:[^()]|\([^()]*\))*\)", r"\1", s)
    s = s.replace("ㅤ", "").replace(" ", " ")
    s = re.sub(r"[*`]", "", s)
    return re.sub(r"[ \t]+", " ", s).strip()


SEP_CELL = re.compile(r"^:?-{3,}:?$")


def clean_line(ln):
    """Uma linha crua -> texto limpo preservando estrutura: bullets viram '- ' (2 espaços por nível,
    o Notion exporta 4) e linhas de tabela viram '| a | b |' (separador '|---|---|')."""
    ln = re.sub(r"^\s*>\s?", "", ln.replace("ㅤ", "").replace("\t", "    "))
    s = ln.strip()
    if s.startswith("|") and s.endswith("|") and len(s) > 1:
        cells = [c.strip() for c in s[1:-1].split("|")]
        if all(SEP_CELL.match(c) for c in cells):
            return "|" + "|".join("---" for _ in cells) + "|"
        return "| " + " | ".join(clean(c) for c in cells) + " |"
    m = re.match(r"^( *)[-*+]\s+(\S.*)$", ln)
    if m:
        return "  " * (len(m.group(1)) // 4) + "- " + clean(m.group(2))
    return clean(ln)


def clean_block(lines):
    """Linhas cruas -> texto limpo, sem '>' de citação, '---', e sem brancos repetidos."""
    out = []
    for ln in lines:
        if re.sub(r"^\s*>\s?", "", ln).strip() == "---":
            continue
        c = clean_line(ln)
        if not c and (not out or not out[-1]):
            continue
        out.append(c)
    while out and not out[-1]:
        out.pop()
    return "\n".join(out)


def nul(s):
    if s is None:
        return None
    s = s.strip()
    return None if re.fullmatch(r"[—\-–?\s]*", s) else s


def first_int(s):
    m = re.search(r"\d+", s or "")
    return int(m.group()) if m else None


def strip_hash(name):
    return re.sub(r"\s+[0-9a-f]{32}$", "", name)


def read(p):
    return p.read_text(encoding="utf-8")


def headings(text):
    """Divide em [(titulo_cru|None, [linhas])] por linhas que começam com #."""
    secs, cur = [], (None, [])
    for ln in text.splitlines():
        if re.match(r"^#{1,6}\s", ln):
            secs.append(cur)
            cur = (ln, [])
        else:
            cur[1].append(ln)
    secs.append(cur)
    return secs


def htitle(raw):
    return noacc(clean(re.sub(r"^#+\s*", "", raw or "")))


# ---------- traços ----------
def parse_index(rarity_dir_name):
    """-> {nome_norm: [ordem, categoria|None]} na ordem do índice."""
    f = next(TRACOS.glob(f"{rarity_dir_name} *.md"))
    order, cat, seen = 0, None, {}
    for ln in read(f).splitlines():
        if "<aside" in ln:
            cat = None
        m = re.match(r"^#+\s*\**➥\s*(\w+)", ln)
        if m:
            cat = CATS.get(noacc(m.group(1)).upper())
        for t in re.findall(r"\[([^\]]*)\]\(", ln):
            n = noacc(clean(t))
            if not n or "(old)" in n:
                continue
            if n not in seen:
                order += 1
                seen[n] = [order, cat]
            elif seen[n][1] is None and cat:
                seen[n][1] = cat  # categoria = primeira seção rotulada
    return seen


GAIN_RE = re.compile(r"^\+\s*(\d+)\s*(%?)\s*(.*)$")


def apply_gain(line, g):
    """Aplica uma linha '+N ...' em buildGains. True se 100% consumida."""
    m = GAIN_RE.match(line.strip())
    if not m or re.match(r"^,\d", m.group(3)):
        return False
    n, pct, rest = int(m.group(1)), bool(m.group(2)), noacc(m.group(3)).strip(" .;")
    if "limitador" in rest:
        if "fisic" in rest:
            for a in PHYS:
                g["limiters"][a] = g["limiters"].get(a, 0) + n
            return True
        alvo = re.sub(r"^.*limitador\s+(de\s+|do\s+)?", "", rest).strip()
        key = {"pq": "KP", "hp": "HP", "sp": "SP"}.get(alvo) or ATTRS.get(alvo)
        if key:
            g["limiters"][key] = g["limiters"].get(key, 0) + n
            return True
        return False
    rest = re.sub(r"^(pontos?\s+)?", "", rest)
    rest = re.sub(r"^(de valor de|do valor de|no valor de|em valor de|para o valor de|no valor|de|em)\s+", "", rest)
    if "(" in rest:
        return False
    ok = True
    for tok in re.split(r"\s*,\s*|\s+e\s+", rest):
        tok = re.sub(r"^(valor de|pontos? de|de|o)\s+", "", tok.strip())
        if tok in ATTRS:
            tgt = [ATTRS[tok]]
        elif tok in ("todos atributos", "todos os atributos"):
            tgt = ALL_ATTRS
        elif tok in ("todos atributos fisicos", "todos os atributos fisicos", "atributos fisicos"):
            tgt = PHYS
        elif not pct and tok in ("hp", "hpmax", "hp maximo", "vida"):
            g["maxHp"] += n
            continue
        elif not pct and tok in ("sp", "spmax", "sp maximo", "estamina", "stamina points"):
            g["maxSp"] += n
            continue
        elif not pct and tok in ("pq", "pq maximo"):
            g["maxKp"] += n
            continue
        else:
            ok = False
            continue
        key = "attributePercent" if pct else "attributeFlat"
        for a in tgt:
            g[key][a] = g[key].get(a, 0) + n
    return ok


TITLE_RE = re.compile(r"^([^:\n.\-|\s][^:\n.]{1,49}):\s+(\S.*)$")


PENALTY_RE = re.compile(r"^[−-]\s*(\d+)\s*(%?)\s*(?:de\s+)?(.*)$")


def apply_penalty(line, g):
    """Linha '−N[%] de <Atributo|SP máximo>' da seção Pontos -> buildGains negativo. O texto continua no efeito."""
    m = PENALTY_RE.match(line.strip())
    if not m:
        return
    n, pct, rest = int(m.group(1)), bool(m.group(2)), noacc(m.group(3)).strip(" .;")
    if rest in ATTRS:
        key = "attributePercent" if pct else "attributeFlat"
        g[key][ATTRS[rest]] = g[key].get(ATTRS[rest], 0) - n
    res = {"hp maximo": "HP", "sp maximo": "SP", "pq maximo": "KP"}.get(rest)
    if res and pct:
        g.setdefault("resourcePercent", {})[res] = -n


KEY_OVERRIDES = {}  # nome antigo -> chave, para renomeações no Notion
DIVINE_ONLY = {"fisico perfeito"}  # único Divino válido no sistema atual


def slug(name):
    return re.sub(r"[^A-Z0-9]+", "_", noacc(name).upper()).strip("_")


def split_unnamed(effects):
    """Efeitos sem nome (formato antigo): linhas 'Título: texto' viram efeitos nomeados."""
    out = []
    for n, t in effects:
        if n:
            out.append({"name": n, "text": t})
            continue
        cur = None
        for ln in t.split("\n"):
            m = TITLE_RE.match(ln)
            if m:
                cur = {"name": m.group(1).replace("**", "").strip(), "text": m.group(2)}
                out.append(cur)
            elif cur is not None:
                cur["text"] += "\n" + ln
            else:
                cur = {"name": None, "text": ln}
                out.append(cur)
    return out


def parse_trait(path, enum, variations, gains=True):
    name = strip_hash(path.stem)
    desc_l, gain_l, stat_l, pre = [], [], [], []
    mode = "pre"
    for raw, lines in headings(read(path)):
        t = htitle(raw)
        if raw and raw.startswith("# ") and t not in ("descricao", "ganhos", "estatisticas"):
            mode = "pre"  # título do traço
            continue
        if t == "descricao":
            mode = "d"
        elif t == "ganhos":
            mode = "g"
        elif t == "estatisticas":
            mode = "s"
        {"pre": pre, "d": desc_l, "g": gain_l, "s": stat_l}[mode].extend(lines)
    description = nul(clean_block(desc_l if desc_l else pre))

    g = {"attributeFlat": {}, "attributePercent": {}, "maxHp": 0, "maxSp": 0, "maxKp": 0,
         "limiters": {}, "freePoints": 0}
    effects = []
    # blocos "➥ Título"; linhas soltas (formato antigo) ficam em título None
    blocks, cur = [], (None, [])
    for ln in gain_l:
        lt = light(ln)
        if "➥" in lt[:6]:
            blocks.append(cur)
            cur = (clean(lt.split("➥", 1)[1]), [])
        else:
            cur[1].append(ln)
    blocks.append(cur)
    var_norm = {noacc(v) for v in variations}
    ag = apply_gain if gains else (lambda b, g: False)
    for title, lines in blocks:
        if title is None:
            for ln in lines:
                b = clean_line(ln)
                if not b or b == "---" or noacc(b) in var_norm or ag(b, g):
                    continue
                if b.lstrip().startswith("-") and effects:
                    effects[-1][1] += "\n" + b
                else:
                    effects.append([None, b])
            continue
        body = clean_block(lines)
        name_e = title.rstrip(": ").strip()
        if noacc(name_e) == "pontos":
            left = [b for b in body.splitlines() if b.strip() and not ag(b.strip(), g)]
            for b in left if gains else []:
                apply_penalty(re.sub(r"^- ", "", b.strip()), g)
            if left:
                effects.append(["Pontos", "\n".join(left)])
        else:
            effects.append([name_e, body])

    st = {}
    for ln in stat_l:
        m = re.match(r"^([^:]+):\s*(.*)$", clean(ln))
        if m:
            st[noacc(m.group(1))] = m.group(2).strip()
    yn = lambda v: bool(v) and noacc(v).startswith("sim")
    tipo = noacc(st.get("tipo", ""))
    act = "PASSIVE" if tipo.startswith("passiv") else "ACTIVE" if tipo.startswith("ativ") else None
    dev_req = next((nul(v) for k, v in st.items() if k.startswith("requisitos para")), None)
    return {
        "name": name, "rarity": enum, "category": None, "rollNumber": None,
        "description": description,
        "effects": split_unnamed(effects),
        "buildGains": g,
        "developable": yn(st.get("desenvolvivel")),
        "upgradable": yn(st.get("aprimoravel")),
        "activation": act,
        "requirements": nul(st.get("requisitos")),
        "developmentRequirements": dev_req,
    }


def build_traits():
    traits, stats = [], {}
    for rname, enum, maxroll in RARITIES:
        idx = parse_index(rname)
        d = TRACOS / rname
        # variações = .md diretos de subpastas, agrupados pelo nome da pasta; a pasta sem sufixo " 12ee-xxxx"
        # (versão nova do Notion) vence a pasta com sufixo (antiga)
        var = {}
        for sub in sorted(p for p in d.iterdir() if p.is_dir()):  # sem sufixo ordena antes do com sufixo
            key = noacc(re.sub(r"\s+[0-9a-f]{4}-[0-9a-f]{4}$", "", sub.name))
            var.setdefault(key, sorted(sub.glob("*.md")))
        # dedupe por nome (sem acento/caixa): vence o id Notion maior (mais novo); ignora "(Old)"
        best = {}
        for f in sorted(d.glob("*.md")):
            n = strip_hash(f.stem)
            if "(old)" in n.lower() or noacc(n) in REMOVED_TRAITS or (enum == "DIVINE" and noacc(n) not in DIVINE_ONLY):
                continue
            k = noacc(n)
            h = f.stem[-32:]
            if k not in best or h > best[k][0]:
                best[k] = (h, f)
        rows = []
        s = stats[rname] = {"n": 0, "noroll": [], "noidx": []}
        for k, (_, f) in sorted(best.items()):
            vfiles = var.get(k, [])
            vnames = [strip_hash(v.stem) for v in vfiles]
            t = parse_trait(f, enum, vnames)
            t["variations"] = sorted(
                ({"name": strip_hash(v.stem), "description": vt["description"], "effects": vt["effects"],
                  "requirements": vt["requirements"]}
                 for v in vfiles for vt in [parse_trait(v, enum, [], gains=False)]),
                key=lambda x: noacc(x["name"]))
            order, cat = idx.get(k, (None, None))
            t["category"] = cat or "HYBRID"
            t["key"] = KEY_OVERRIDES.get(t["name"]) or slug(t["name"])
            if k not in idx:
                s["noidx"].append(t["name"])
            rows.append(t)
        rows.sort(key=lambda t: noacc(t["name"]))  # numeração alfabética (§13.3)
        for n, t in enumerate(rows, 1):
            t["rollNumber"] = n if n <= maxroll else None
            if t["rollNumber"] is None:
                s["noroll"].append(t["name"])
        s["n"] = len(rows)
        traits.extend(rows)
    return traits, stats


# ---------- artes ----------
def split_list(s):
    s = nul(clean(s or ""))
    if not s:
        return []
    return [x.strip().rstrip(".") for x in re.split(r"\s*,\s*(?:e\s+)?|\s+e\s+", s) if x.strip()]


def titlecase(s):
    small = {"de", "da", "do", "das", "dos", "e"}
    return " ".join(x if (i and x in small) else x.capitalize() for i, x in enumerate(s.lower().split()))


STAT_RE = re.compile(r"^(?:-\s*)?(função|montagem|complexidade|pontos de treino|gasto de uso|alcance):\s*(.*)$", re.I)
RULE_RE = re.compile(r"^\*\*([^*]{1,80}?):\*\*\s*(.*)$")


def parse_block(title, lines, grad, group):
    """-> ('base'|'tech'|'passive', dict)"""
    desc, rules, stats = [], [], {}
    for ln in lines:
        lt = light(ln)
        if not lt:
            (rules[-1][1] if rules else desc).append("")
            continue
        sm = STAT_RE.match(clean(lt))
        if sm:
            k, v = sm.group(1).lower(), sm.group(2).strip()
            # ponytail: variantes aninhadas (várias linhas "Gasto de Uso") são concatenadas com " / "
            stats[k] = f"{stats[k]} / {v}" if k == "gasto de uso" and k in stats else v
            continue
        rm = RULE_RE.match(lt)
        if rm:
            rules.append((clean(rm.group(1)), [rm.group(2)]))
        elif rules:
            rules[-1][1].append(keep(ln))
        else:
            desc.append(keep(ln))
    description = nul(clean_block(desc))
    rl = [(n, clean_block(t)) for n, t in rules]
    plain, effect, restr, side = [], None, None, None
    for n, t in rl:
        k = noacc(n)
        if k == "efeito":
            effect = nul(t)
        elif k.startswith("restric"):
            restr = nul(t)
        elif k == "lado":
            side = nul(t)
        else:
            plain.append({"name": n, "text": t})
    title = re.sub(r"^Kihon\s*-\s*", "", title)
    grad = grad or "GENERIC"
    common = lambda: {"assembly": nul(clean(stats.get("montagem", ""))),
                      "complexity": first_int(stats.get("complexidade")),
                      "trainingPoints": first_int(stats.get("pontos de treino"))}
    if "função" in stats or (group == "Bases" and "pontos de treino" in stats):
        if side:  # "Lado" só é campo próprio em técnicas
            plain.append({"name": "Lado", "text": side})
        d = {"name": title, "graduation": grad, "description": description, "rules": plain,
             "effect": effect, "restrictions": restr, "function": nul(clean(stats.get("função", "")))}
        d.update(common())
        return "base", d
    if "gasto de uso" in stats or "alcance" in stats:
        sp = nul(re.sub(r"\s*pontos?\s+de\s+SP", "", stats.get("gasto de uso", ""), flags=re.I))
        sp = re.sub(r"\s+", " ", sp) if sp else None
        d = {"name": title, "graduation": grad, "group": group, "description": description, "rules": plain,
             "effect": effect, "restrictions": restr, "range": nul(clean(stats.get("alcance", ""))), "side": side}
        d.update(common())
        d.update({"spCost": sp, "spCostBase": first_int(sp)})
        return "tech", d
    if side:
        plain.append({"name": "Lado", "text": side})
    text = "\n".join(x for x in [description, effect and f"Efeito: {effect}", restr and f"Restrições: {restr}"]
                     + [f"{r['name']}: {r['text']}" for r in plain] if x)
    return "passive", {"name": title, "group": group, "description": nul(text)}


def parse_subpage(path, art):
    fgrad = next((v for k, v in GRADS.items() if k in noacc(path.stem)), None)
    group, grad, block, in_aside, expect_title = None, fgrad, None, False, False

    def flush():
        nonlocal block
        if block:
            kind, d = parse_block(*block)
            art[{"base": "bases", "tech": "techniques", "passive": "passives"}[kind]].append(d)
        block = None

    intro, outside = [], []

    def flush_intro():  # texto solto antes do 1º bloco do aside -> seção da arte
        text = clean_block(intro)
        if text:
            label = strip_hash(path.stem) + (f" ({group})" if group else "")
            art["sections"].append({"name": label, "text": text})
        intro.clear()

    for ln in read(path).splitlines():
        lt = light(ln)
        if "<aside>" in ln:
            flush_intro()
            flush()
            in_aside, group, grad, expect_title = True, None, fgrad, True
            continue
        if "</aside>" in ln:
            flush_intro()
            flush()
            in_aside = False
            continue
        if not in_aside:
            outside.append(ln)
            continue
        if expect_title:
            if not lt:
                continue
            expect_title = False
            if "<img" in ln:
                group = nul(clean(ln))
                continue
        if lt == "---":
            continue
        if re.match(r"^\**\s*➥", lt):
            flush_intro()
            flush()
            block = [clean(lt.split("➥", 1)[1]), [], grad, group]
            continue
        gm = re.fullmatch(r"\*+([^*]+)\*+", lt)
        if "<u>" in ln and gm and noacc(gm.group(1).strip()) in GRADS:
            flush_intro()
            flush()
            grad = GRADS[noacc(gm.group(1).strip())]
            continue
        if block:
            block[1].append(ln)
        else:
            intro.append(ln)
    flush_intro()
    # texto fora dos <aside> (ex.: Fundamentos/Floreios da Capoeira) -> seções, uma por "###"
    for raw, lines in headings("\n".join(outside)):
        text = clean_block(lines)
        if raw and not raw.startswith("# ") and text:
            art["sections"].append({"name": titlecase(clean(re.sub(r"^#+\s*", "", raw))), "text": text})


def build_art(index_path):
    name = strip_hash(index_path.stem)
    art = {"name": name, "category": "CLASSIC", "rank": None, "martialType": None,
           "attackSpecializations": [], "reactionSpecializations": [], "requirement": None,
           "description": None, "sections": [], "passives": [], "bases": [], "techniques": []}
    for raw, lines in headings(read(index_path)):
        if raw is None:
            continue
        t = htitle(raw)
        if t == "descricao":
            art["description"] = nul(clean_block(lines))
        elif t == noacc(name) or t.startswith("bases e tecnicas"):
            continue
        elif t == "estatisticas":
            for ln in lines:
                m = re.match(r"^([^:]+):\s*(.*)$", clean(ln))
                if not m:
                    continue
                k, v = noacc(m.group(1)), m.group(2)
                if k == "rank":
                    art["rank"] = nul(v)
                elif k in ("tipo", "tipo marcial"):
                    art["martialType"] = nul(v)
                elif k.startswith("especializacao de ataque"):
                    art["attackSpecializations"] = split_list(v)
                elif k.startswith("especializacao de reacao"):
                    art["reactionSpecializations"] = split_list(v)
                elif k.startswith("requisito"):
                    art["requirement"] = nul(v)
        else:
            art["sections"].append({"name": titlecase(clean(re.sub(r"^#+\s*", "", raw))),
                                    "text": clean_block(lines)})
    for sub in sorted((index_path.parent / name).glob("*.md"), key=lambda p: noacc(p.name)):
        parse_subpage(sub, art)
    return art


# ---------- montagem estruturada (F3a, PLANO §15) ----------
CORES = {"golpe": "STRIKE", "controle": "CONTROL", "reacao": "REACTION", "preparacao": "PREPARATION"}
MODULES = json.loads((OUT / "modules.json").read_text(encoding="utf-8"))
assembly_report = []  # itens sem módulo no catálogo e divergências de Complexidade


def split_top(s, sep=","):
    """Divide por `sep` fora de parênteses."""
    out, depth, cur = [], 0, ""
    for i, ch in enumerate(s):
        depth += ch == "("
        depth -= ch == ")"
        decimal = i > 0 and s[i - 1].isdigit() and s[i + 1:i + 2].isdigit()  # "+1,5 m"
        if ch == sep and depth == 0 and not decimal:
            out.append(cur)
            cur = ""
        else:
            cur += ch
    out.append(cur)
    return [x.strip() for x in out if x.strip()]


def parse_item(tok, applies, where):
    m = re.match(r"^(.*?)\s*\((.*)\)\s*$", tok)
    if not m:
        core = CORES.get(noacc(tok))
        if core:
            return "core", core
        assembly_report.append(f"{where}: item sem custo '{tok}'")
        return None, None
    label, inside = m.group(1).strip(), m.group(2)
    num = re.search(r"[−-]?\d+", inside)
    cost = int(num.group(0).replace("−", "-")) if num else 0
    head = noacc(inside.split(";")[0].split(":")[0])
    unique = any(w in head for w in ("unico", "unica", "bruta"))
    non_affine = "nao afim" in head
    qualifier = [w.strip() for w in inside.split(";")[0].split(",")
                 if w.strip() and not re.fullmatch(r"[−-]?\d+", w.strip())
                 and not any(f in noacc(w) for f in ("unico", "unica", "bruta", "nao afim"))]
    if qualifier and not unique:
        label = f"{label} ({qualifier[0]})"
    if noacc(label) == "romper guarda":  # o livro novo não separa armada/desarmada: o custo decide
        label = "Romper Guarda (armada)" if cost == 2 else "Romper Guarda (desarmada)"
    on_die = noacc(label).endswith(" no dado")
    item = {"module": None, "label": label, "qty": 1, "cost": cost,
            "kind": "LIMITATION" if cost < 0 else "UNIQUE" if unique else "MODULE",
            "nonAffine": non_affine, "onDie": on_die, "note": None}
    if not unique:
        key = "folego" if noacc(label).startswith("golpe no folego") else noacc(label)  # Golpe no Fôlego = módulo Fôlego
        cands = [mo for mo in MODULES if mo["appliesTo"] == applies and key.startswith(noacc(mo["name"]))]
        if cands:
            mo = max(cands, key=lambda x: len(x["name"]))
            item["module"] = mo["name"]
            if mo["kind"] == "EFFECT":
                item["kind"] = "EFFECT"
            if mo["perUnit"] and mo["cost"]:
                item["qty"] = max(1, abs(cost) // abs(mo["cost"]))
        else:
            assembly_report.append(f"{where}: sem módulo no catálogo '{label}'")
    return "item", item


def parse_items(text, applies, where):
    core, items = None, []
    for tok in split_top(text):
        kind, val = parse_item(tok, applies, where)
        if kind == "core":
            core = val
        elif kind == "item":
            items.append(val)
    return core, items


def final_of(items):
    raw = sum(i["cost"] for i in items if i["cost"] > 0)
    lim = sum(-i["cost"] for i in items if i["cost"] < 0)
    return raw - min(lim, raw // 2)


def structure_technique(t, where):
    text = t.get("assembly")
    t["variations"], t["extras"] = [], []
    if not text:
        return
    # "Reação (Esquiva), Reforço +2 (2)" -> "Reação, Reforço +2 em Esquiva (2)" (convenção das artes clássicas)
    text = re.sub(r"Reação\s*\(([^)\d]+)\),\s*Reforço\s*\+(\d+)", r"Reação, Reforço +\2 em \1", text)
    m = re.search(r"Variações:\s*(?:\d+|maior)\s*\+\s*\d+\.?\s*", text)
    if m:
        t["extras"] = parse_items(text[m.end():].rstrip(". "), "TECHNIQUE", where)[1]
        for seg in re.split(r"\.\s+", text[:m.start()].strip().rstrip(".")):
            name, _, rest = seg.partition(":")
            rest = re.sub(r"\s*=\s*\d+\s*$", "", rest)  # "... (única, 1) = 6": total conferido pela Complexidade
            core, items = parse_items(rest, "TECHNIQUE", where)
            t["variations"].append({"name": name.strip(), "core": core, "items": items})
        fin = max(final_of(v["items"]) for v in t["variations"]) + 1
    else:
        core, items = parse_items(text.rstrip(". "), "TECHNIQUE", where)
        t["variations"].append({"name": None, "core": core, "items": items})
        fin = final_of(items)
    fin += sum(i["cost"] for i in t["extras"] if i["cost"] > 0)
    if t.get("complexity") is not None and fin != t["complexity"]:
        assembly_report.append(f"{where}: Complexidade calculada {fin} ≠ livro {t['complexity']}")


def structure_base(b, where):
    text = b.get("assembly")
    b["items"] = parse_items(text.rstrip(". "), "BASE", where)[1] if text else []
    if text and b.get("complexity") is not None and final_of(b["items"]) != b["complexity"]:
        assembly_report.append(f"{where}: Complexidade calculada {final_of(b['items'])} ≠ livro {b['complexity']}")


def structure_arts(arts):
    for a in arts:
        for t in a["techniques"]:
            structure_technique(t, f"{a['name']} / {t['name']}")
        for b in a["bases"]:
            structure_base(b, f"{a['name']} / {b['name']}")


GRAD_BY_LABEL = {"iniciante": "BEGINNER", "intermediario": "INTERMEDIATE", "mestre": "MASTER", "generica": "GENERIC"}


def structure_borrowed(arts):
    """Tabela "Graduação | Emprestadas (Arte)" da seção Técnicas Emprestadas -> borrowed[{art, name, graduation}]."""
    by_name = {noacc(a["name"]).lower(): a for a in arts}
    for a in arts:
        a["borrowed"] = []
        sec = next((x for x in a["sections"] if "emprestad" in noacc(x["name"]).lower()), None)
        m = sec and re.search(r"\|\s*Gradua\S*\s*\|\s*Emprestadas\s*\(([^)]+)\)", sec["text"])
        if not m:
            continue
        source = by_name.get(noacc(m.group(1).strip()).lower())
        if not source:
            unclassified.append(f"{a['name']}: arte de origem das emprestadas não encontrada ({m.group(1)})")
            continue
        for row in sec["text"].splitlines():
            cells = [c.strip() for c in row.strip().strip("|").split("|")]
            grad = GRAD_BY_LABEL.get(noacc(cells[0]).lower()) if len(cells) == 2 else None
            if not grad:
                continue
            for short in [x.strip() for x in cells[1].split(",") if x.strip() and x.strip() != "—"]:
                t = next((t for t in source["techniques"]
                          if noacc(t["name"]).lower().startswith(noacc(short).lower())), None)
                if t is None:
                    unclassified.append(f"{a['name']}: técnica emprestada não encontrada em {source['name']}: {short}")
                    continue
                a["borrowed"].append({"art": source["name"], "name": t["name"], "graduation": grad})


# ---------- specs e conhecimentos ----------
SPECS = ROOT / "contexto/specs/SPECS"
CONHEC = ROOT / "contexto/conhecimentos/CONHECIMENTO"
SPEC_RARITIES = [("Genérico", "GENERIC"), ("Comum", "COMMON"), ("Raro", "RARE"), ("Épico", "EPIC"),
                 ("Lendário", "LEGENDARY"), ("Mítico", "MYTHIC"), ("Hereditário", "MYTHIC"), ("Divino", "DIVINE")]
ART_WEAPON = {"Morte Branca": "Facas", "Arte da Espada de Lâmina Cega": "Espadas"}  # classe de arma das técnicas
RESTRICTED = {"arte da guerra", "submundo do crime", "conspiracoes verdadeiras", "mundo perdido"}  # (R) do capítulo
LEVELS = {"basico": "BASIC", "intermediario": "INTERMEDIATE", "avancado": "ADVANCED", "especialista": "EXPERT"}


def link_free(s):
    return re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", s or "")


def spec_stats(path):
    """Seção Estatísticas de uma Spec: rank, tipo, evolui para, requisito de, requisitos."""
    st = {}
    for raw, lines in headings(read(path)):
        if htitle(raw) != "estatisticas":
            continue
        for ln in lines:
            m = re.match(r"^([^:]+):\s*(.*)$", clean(link_free(ln)))
            if m:
                st[noacc(m.group(1))] = m.group(2).strip()
    return st


def names(v):
    flat = re.sub(r"\s*\([^)]*\)", "", v or "")  # "Calejamento (Raro, níveis 4-5)" -> "Calejamento"
    out = []
    for x in re.split(r",| e ", flat):
        x = x.strip()
        if x and x != "—" and x not in out:
            out.append(x)
    return out


def build_specs():
    out, seen = [], set()
    for rname, enum in SPEC_RARITIES:
        d = SPECS / rname
        if not d.is_dir():
            continue
        best = {}
        for f in sorted(d.glob("*.md")):
            n = strip_hash(f.stem)
            if "(old)" in n.lower():
                continue
            k, h = noacc(n), f.stem[-32:]
            if k not in best or h > best[k][0]:
                best[k] = (h, f)
        for k, (_, f) in sorted(best.items()):
            t = parse_trait(f, enum, [], gains=False)
            st = spec_stats(f)
            tipo = noacc(st.get("tipo", ""))
            cat = ("PHYSICAL" if tipo.startswith("fisic") else "MENTAL" if tipo.startswith("mental")
                   else "HYBRID" if tipo.startswith("hibrid") else None)
            pas, ati = "passiv" in tipo, ("ativ" in tipo or "acao" in tipo)
            act = "BOTH" if pas and ati else "PASSIVE" if pas else "ACTIVE" if ati else None
            key = slug(t["name"])
            if key in seen:
                continue
            seen.add(key)
            req = st.get("requisitos", "—")
            out.append({"key": key, "name": t["name"], "rarity": enum, "category": cat, "activation": act,
                        "type": nul(st.get("tipo")), "description": t["description"], "effects": t["effects"],
                        "evolvesTo": names(st.get("evolui para")), "requirementOf": names(st.get("requisito de")),
                        "requirements": None if req in ("—", "") else req})
    return out


def build_knowledge():
    out = []
    for area in sorted(p for p in CONHEC.iterdir() if p.is_dir()):
        for f in sorted(area.glob("*.md")):
            name = strip_hash(f.stem)
            desc, levels, apps, system = [], {}, [], []
            for raw, lines in headings(read(f)):
                t = htitle(raw)
                if t == "descricao":
                    desc = lines
                elif t == "no sistema":
                    system = lines
                elif t in ("niveis", "aplicacoes", "geral"):
                    blocks, cur = [], None
                    for ln in lines:
                        lt = light(ln)
                        if "➥" in lt[:6]:
                            cur = [clean(lt.split("➥", 1)[1]), []]
                            blocks.append(cur)
                        elif cur is not None:
                            cur[1].append(ln)
                    if t == "niveis":
                        for head, ls in blocks:
                            levels[LEVELS.get(noacc(head), head)] = nul(clean_block(ls))
                    else:
                        for head, ls in blocks:
                            m = re.match(r"^(.*?)\s*\(([^)·]+)(?:·\s*([^)]+))?\)\s*$", head)
                            apps.append({"name": (m.group(1) if m else head).strip(),
                                         "level": LEVELS.get(noacc(m.group(2).strip())) if m else None,
                                         "scope": nul(m.group(3)) if m and m.group(3) else None,
                                         "text": nul(clean_block(ls))})
            text = read(f)
            m = re.search(r"\*\*Profiss[^*]*\*\*\.?\s*(.*)", text)
            jobs = nul(clean(link_free(m.group(1)))) if m else None
            m = re.search(r"\*\*Fontes:\*\*\s*(.*)", text)
            sources = nul(clean(link_free(m.group(1)))) if m else None
            out.append({"key": slug(name), "name": name, "area": area.name, "restricted": noacc(name) in RESTRICTED,
                        "description": nul(clean_block(desc)), "levels": levels, "applications": apps,
                        "system": nul(clean_block(system)) if system else None, "jobs": jobs, "sources": sources})
    return out


def dump(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def keep_missing(path, data):
    """O export do Notion às vezes vem sem páginas que já existiam: mantém o item do seed anterior e avisa.
    Para remover de verdade, apague-o do JSON depois de rodar."""
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else []
    have = {x["name"] for x in data}
    for i, x in enumerate(old):
        if x["name"] not in have:
            data.insert(min(i, len(data)), x)
            print(f"AVISO: {path.name}: '{x['name']}' não veio no export; mantido")
    return data


def main():
    traits, tstats = build_traits()
    arts = [build_art(f) for f in sorted(ARTES.glob("*.md"), key=lambda p: noacc(p.name))]
    for folder, cat in (("Criadas", "CREATED"), ("Artes Perdidas", "LOST")):
        for f in sorted((ARTES.parent / folder).glob("*.md"), key=lambda p: noacc(p.name)):
            nm = f.name.rsplit(" ", 1)[0]
            extra = build_art(f)
            extra["category"] = cat
            for tech in extra["techniques"]:
                if nm in ART_WEAPON:  # arte desarmada (ex.: Vale-Tudo Absoluto) não tem classe de arma
                    tech["weaponClass"] = ART_WEAPON[nm]
            arts.append(extra)
    dump(OUT / "traits.json", traits)
    structure_arts(arts)
    structure_borrowed(arts)
    dump(OUT / "arts.json", keep_missing(OUT / "arts.json", arts))
    specs, knowledge = build_specs(), build_knowledge()
    dump(OUT / "specs.json", keep_missing(OUT / "specs.json", specs))
    dump(OUT / "knowledge.json", knowledge)
    print(f"specs.json: {len(specs)} specs | knowledge.json: {len(knowledge)} conhecimentos")
    print(f"traits.json: {len(traits)} traços")
    for r, s in tstats.items():
        print(f"  {r}: {s['n']}"
              + (f" | sem rollNumber (excedem a faixa): {', '.join(s['noroll'])}" if s["noroll"] else "")
              + (f" | fora do índice (HYBRID, sem roll): {', '.join(s['noidx'])}" if s["noidx"] else ""))
    print(f"arts.json: {len(arts)} artes")
    for a in arts:
        print(f"  {a['name']}: bases={len(a['bases'])} técnicas={len(a['techniques'])} "
              f"passivas={len(a['passives'])} seções={len(a['sections'])} emprestadas={len(a['borrowed'])}")
    print(f"montagens: {len(assembly_report)} aviso(s)")
    for r in assembly_report:
        print("  -", r)
    print(f"textos soltos não classificados: {len(unclassified)}")
    for u in unclassified:
        print("  -", u)


if __name__ == "__main__":
    main()
