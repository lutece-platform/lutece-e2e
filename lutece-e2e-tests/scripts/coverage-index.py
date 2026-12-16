#!/usr/bin/env python3
"""Index de couverture des tests macro : quels ecrans Lutece chaque brique, scenario et suite traverse.

Lit les sources Java de lutece-e2e-core et lutece-e2e-tests sans les compiler et ecrit un index JSON :
- pour chaque classe (brique, scenario, suite, support), les ecrans qu'elle touche, directement ou par
  les methodes qu'elle appelle ;
- pour chaque test executable (Classe#methode), les ecrans et les briques qu'il traverse ;
- pour chaque ecran, les briques et les tests qui le traversent.

Un ecran est designe par une cle `<plugin>:<element>` :
  forms:ManageControls.jsp          une JSP d'administration (plugin lu dans le chemin jsp/admin/plugins/<p>/)
  forms:view=modifyConditionControl une vue MVC (parametre view=, ou bouton name="view_<vue>")
  forms:action=modifyControl        une action MVC (parametre action=, ou bouton name="action_<action>")
  forms:page=forms                  une XPage front-office (Portal.jsp?page=<id>)
  core:AdminMenu.jsp                une JSP du core (jsp/admin/ hors plugins)

Les ecrans d'une brique sont ceux de son pilotage (run et ses aides), pas ceux de son @Test autonome qui
prepare le contexte ; ceux d'un test executable comprennent tout ce qu'il traverse, preparation et
@BeforeEach compris. Deux rattachements sont deduits plutot que lus, et listes dans `implicit` : une brique
front-office qui agit sur la page deja ouverte, sans url, est rattachee a l'XPage de son plugin ; une brique
nommee d'apres une action (DuplicateQuestionMacroTest, ExportResponsesMacroTest) porte les cles
action=duplicateQuestion et action=doDuplicateQuestion, car elle declenche souvent l'action par un bouton sans
nom (un libelle, un form=) que l'analyse ne peut pas relier a l'action.

L'analyse est lexicale : chaines litterales, constantes String resolues, concatenations, appels
Classe.methode(...), appels internes et `new Classe(...)`. Un ecran construit a l'execution (url lue
dans la page) n'est pas vu ; il apparait comme une brique sans ecran dans les statistiques.

Usage :
  coverage-index.py [--root <depot>] [--out <fichier>]   ecrit l'index (defaut : lutece-e2e-tests/target/coverage-index.json)
  coverage-index.py --stats                               resume de ce que l'index rattache et de ce qu'il manque
  coverage-index.py --match <cle> [<cle>...]              tests executables qui traversent ces ecrans
                                                          (<plugin>:* = tout ecran du plugin)
"""
import argparse
import json
import os
import re
import subprocess
import sys

SOURCE_DIRS = ("lutece-e2e-core/src", "lutece-e2e-tests/src")
KEYWORDS = {"if", "for", "while", "switch", "catch", "synchronized", "return", "new", "throw", "else", "do",
            "try", "finally", "super", "this", "assert", "case", "default"}
TEST_ANNOTATIONS = {"Test", "ParameterizedTest", "RepeatedTest", "TestFactory", "TestTemplate"}
LIFECYCLE_ANNOTATIONS = {"BeforeEach", "BeforeAll", "AfterEach", "AfterAll"}
JSP_RE = re.compile(r"((?:/?[\w.-]+/)*)([A-Za-z]\w*\.jsp)")
PARAM_RE = re.compile(r"(?:^|[?&'\"\s])(view|action|page)=([A-Za-z]\w*)")
SUBMIT_RE = re.compile(r"(?<![\w-])(view|action)_([a-z]\w*)")
PLUGIN_DIR_RE = re.compile(r"plugins/(\w+)/")


def tokenize(src):
    """Decoupe une source Java en jetons (type, valeur), sans commentaires ; les chaines sont decodees."""
    toks, i, n = [], 0, len(src)
    while i < n:
        c = src[i]
        if c.isspace():
            i += 1
        elif src.startswith("//", i):
            j = src.find("\n", i)
            i = n if j < 0 else j
        elif src.startswith("/*", i):
            j = src.find("*/", i + 2)
            i = n if j < 0 else j + 2
        elif src.startswith('"""', i):
            j = src.find('"""', i + 3)
            j = n if j < 0 else j
            toks.append(("str", src[i + 3:j]))
            i = j + 3
        elif c == '"' or c == "'":
            j, buf = i + 1, []
            while j < n and src[j] != c:
                if src[j] == "\\" and j + 1 < n:
                    buf.append(src[j + 1] if src[j + 1] in "\"'\\" else src[j:j + 2])
                    j += 2
                else:
                    buf.append(src[j])
                    j += 1
            toks.append(("str" if c == '"' else "chr", "".join(buf)))
            i = j + 1
        elif c.isalpha() or c in "_$":
            j = i + 1
            while j < n and (src[j].isalnum() or src[j] in "_$"):
                j += 1
            toks.append(("id", src[i:j]))
            i = j
        elif c.isdigit():
            j = i + 1
            while j < n and (src[j].isalnum() or src[j] in "._"):
                j += 1
            toks.append(("num", src[i:j]))
            i = j
        elif src.startswith("::", i):
            toks.append(("op", "::"))
            i += 2
        else:
            toks.append(("op", c))
            i += 1
    return toks


def matching(toks, i, open_, close):
    """Indice du jeton fermant qui correspond au jeton ouvrant toks[i]."""
    depth = 0
    for j in range(i, len(toks)):
        if toks[j] == ("op", open_):
            depth += 1
        elif toks[j] == ("op", close):
            depth -= 1
            if depth == 0:
                return j
    return len(toks) - 1


def matching_back(toks, i, open_, close):
    """Indice du jeton ouvrant qui correspond au jeton fermant toks[i]."""
    depth = 0
    for j in range(i, -1, -1):
        if toks[j] == ("op", close):
            depth += 1
        elif toks[j] == ("op", open_):
            depth -= 1
            if depth == 0:
                return j
    return 0


class JavaClass:
    """Une classe de premier niveau : ses tags, sa superclasse, ses constantes et ses methodes."""

    def __init__(self, name, path, toks):
        self.name, self.path, self.toks = name, path, toks
        self.package = ""
        self.imports, self.wildcards = {}, []
        self.tags, self.extends, self.extends_id = [], None, None
        self.constants = {}
        self.methods = {}
        self.tests, self.lifecycle = set(), set()
        self.ordered, self.selects = False, []
        self.parse()

    def parse(self):
        """Repere le paquet, les annotations de classe, la superclasse et les corps de methodes."""
        t = self.toks
        start = 0
        for i, (k, v) in enumerate(t):
            if (k, v) == ("id", "package"):
                j = i + 1
                parts = []
                while t[j] != ("op", ";"):
                    parts.append(t[j][1])
                    j += 1
                self.package = "".join(parts)
            if (k, v) == ("id", "import"):
                j = i + 1
                parts = []
                while t[j] != ("op", ";"):
                    parts.append(t[j][1])
                    j += 1
                path = "".join(parts)
                if path.endswith(".*"):
                    self.wildcards.append(path[:-2])
                elif not path.startswith("static"):
                    self.imports[path.rsplit(".", 1)[-1]] = path
            if k == "id" and v in ("class", "interface", "enum", "record") and t[i + 1] == ("id", self.name):
                self.tags = annotation_values(t[:i], "Tag")
                self.ordered = any(t[j] == ("op", "@") and t[j + 1] == ("id", "TestMethodOrder") for j in range(i - 1))
                self.selects = [t[j - 2][1] for j in range(2, i) if t[j] == ("id", "class") and t[j - 1] == ("op", ".")
                                and any(t[k] == ("id", "SelectClasses") for k in range(i))]
                j = i + 2
                while t[j] != ("op", "{"):
                    if t[j] == ("id", "extends"):
                        self.extends = t[j + 1][1]
                    j += 1
                start = j
                break
        end = matching(t, start, "{", "}")
        self.collect_constants()
        fields, pending, stmt, i = [], [], 0, start + 1
        while i < end:
            k, v = t[i]
            if (k, v) == ("op", "@"):
                pending.append(t[i + 1][1])
                i += 2
                if i < end and t[i] == ("op", "("):
                    i = matching(t, i, "(", ")") + 1
                continue
            if (k, v) == ("op", "{"):
                close = matching(t, i, "{", "}")
                name = self.method_name(i)
                if name:
                    del fields[stmt:]
                    self.methods.setdefault(name, []).extend(t[i:close + 1])
                    if TEST_ANNOTATIONS & set(pending):
                        self.tests.add(name)
                    if LIFECYCLE_ANNOTATIONS & set(pending):
                        self.lifecycle.add(name)
                else:
                    fields.extend(t[i:close + 1])
                pending = []
                i = close + 1
                stmt = len(fields)
                continue
            fields.append(t[i])
            if (k, v) == ("op", ";"):
                pending = []
                stmt = len(fields)
            i += 1
        self.methods.setdefault("<fields>", []).extend(fields)

    def method_name(self, brace):
        """Nom de la methode dont le corps s'ouvre en toks[brace], ou None (bloc, classe interne)."""
        t, j = self.toks, brace - 1
        while j > 0 and (t[j][0] == "id" or t[j] in (("op", "."), ("op", ","))):
            if t[j] == ("id", "throws"):
                j -= 1
                break
            j -= 1
        if t[j] != ("op", ")"):
            return None
        k = matching_back(t, j, "(", ")")
        if k > 0 and t[k - 1][0] == "id" and t[k - 1][1] not in KEYWORDS:
            return t[k - 1][1]
        return None

    def collect_constants(self):
        """Releve les declarations `final String NOM = expression;` de la classe."""
        t = self.toks
        for i in range(len(t) - 3):
            if t[i] == ("id", "String") and t[i + 1][0] == "id" and t[i + 2] == ("op", "="):
                if ("id", "final") not in t[max(0, i - 4):i]:
                    continue
                j = i + 3
                while j < len(t) and t[j] != ("op", ";"):
                    j += 1
                self.constants[t[i + 1][1]] = t[i + 3:j]


def annotation_values(toks, name):
    """Valeurs chaine des annotations @name(...) d'une suite de jetons."""
    out = []
    for i in range(len(toks) - 3):
        if toks[i] == ("op", "@") and toks[i + 1] == ("id", name) and toks[i + 2] == ("op", "("):
            close = matching(toks, i + 2, "(", ")")
            out.extend(v for k, v in toks[i + 3:close] if k == "str")
    return out


class Index:
    """Graphe des appels entre methodes et ecrans touches par chacune, sur toutes les classes lues."""

    def __init__(self, root):
        self.root = root
        self.classes, loaded = {}, []
        for d in SOURCE_DIRS:
            for base, _, files in os.walk(os.path.join(root, d)):
                for f in sorted(files):
                    if f.endswith(".java"):
                        path = os.path.join(base, f)
                        with open(path, encoding="utf-8", errors="replace") as fh:
                            toks = tokenize(fh.read())
                        loaded.append(JavaClass(f[:-5], os.path.relpath(path, root), toks))
        self.simple = {}
        for c in loaded:
            self.simple.setdefault(c.name, []).append(c)
        for c in loaded:
            c.id = c.name if len(self.simple[c.name]) == 1 else "%s.%s" % (c.package, c.name)
            self.classes.setdefault(c.id, c)
        for c in loaded:
            c.extends_id = self.resolve(c.extends, c) if c.extends else None
        self.plugins = {m.group(1) for c in self.classes.values()
                        for m in [re.search(r"\.macro\.(\w+)$", c.package)] if m} - {"data", "scenarios", "system"}
        self.var_types = {c.id: self.declared_types(c) for c in self.classes.values()}
        self.values = {}
        self.resolve_constants()
        self.direct, self.calls = {}, {}
        for c in self.classes.values():
            for m, body in c.methods.items():
                self.direct[(c.id, m)] = self.touches(c, body)
                self.calls[(c.id, m)] = self.callees(c, body)
        self.attribute_unknown()
        self.memo = {}

    def resolve(self, simple, c):
        """Identifiant de la classe que le nom simple designe depuis c : import explicite, meme paquet, import *."""
        cands = self.simple.get(simple, [])
        if len(cands) <= 1:
            return cands[0].id if cands else None
        fq = c.imports.get(simple)
        for k in cands:
            if "%s.%s" % (k.package, k.name) == fq or (fq is None and k.package == c.package):
                return k.id
        for k in cands:
            if k.package in c.wildcards:
                return k.id
        return cands[0].id

    def plugin_of(self, c):
        """Plugin d'une classe : paquet macro.<plugin>, prefixe du nom (FormsContext), tag ; None sinon."""
        m = re.search(r"\.macro\.(\w+)$", c.package)
        if m and m.group(1) in self.plugins:
            return m.group(1)
        for p in sorted(self.plugins):
            if c.name.lower().startswith(p):
                return p
        return next((t for t in c.tags if t in self.plugins), None)

    def declared_types(self, c):
        """Variables et champs dont le type declare est une classe lue : nom -> type."""
        t, out = c.toks, {}
        for i in range(len(t) - 2):
            if t[i][0] == "id" and t[i][1] in self.simple and t[i + 1][0] == "id" \
                    and t[i + 2] in (("op", "="), ("op", ";"), ("op", ","), ("op", ")")):
                out[t[i + 1][1]] = self.resolve(t[i][1], c)
        return out

    def attribute_unknown(self):
        """Rattache une cle de plugin inconnu (?:X) au seul plugin ou le meme element apparait ailleurs."""
        owners = {}
        for keys in self.direct.values():
            for k in keys:
                p, e = k.split(":", 1)
                if p != "?":
                    owners.setdefault(e, set()).add(p)
        for key, keys in self.direct.items():
            fixed = set()
            for k in keys:
                p, e = k.split(":", 1)
                fixed.add("%s:%s" % (next(iter(owners[e])), e) if p == "?" and len(owners.get(e, ())) == 1 else k)
            self.direct[key] = fixed

    def resolve_constants(self):
        """Evalue les constantes String par point fixe ; une partie inconnue devient {}."""
        for _ in range(6):
            for c in self.classes.values():
                for name, expr in c.constants.items():
                    self.values[(c.id, name)] = self.evaluate(c, expr)

    def evaluate(self, c, expr):
        """Valeur d'une concatenation de chaines et de constantes."""
        out, i = [], 0
        while i < len(expr):
            k, v = expr[i]
            if k == "str":
                out.append(v)
            elif k == "id":
                ref, i = self.reference(c, expr, i)
                out.append(ref if ref is not None else "{}")
                continue
            elif (k, v) == ("op", "("):
                i = matching(expr, i, "(", ")")
            i += 1
        return "".join(out)

    def reference(self, c, toks, i):
        """Valeur de la constante citee en toks[i] (NOM ou Classe.NOM) et indice du jeton suivant."""
        k, v = toks[i]
        if i + 2 < len(toks) and toks[i + 1] == ("op", ".") and toks[i + 2][0] == "id" and v in self.simple:
            if i + 3 < len(toks) and toks[i + 3] == ("op", "("):
                return None, matching(toks, i + 3, "(", ")") + 1
            return self.constant(self.resolve(v, c), toks[i + 2][1]), i + 3
        if i + 1 < len(toks) and toks[i + 1] == ("op", "("):
            return None, matching(toks, i + 1, "(", ")") + 1
        j = i
        while j + 2 < len(toks) and toks[j + 1] == ("op", ".") and toks[j + 2][0] == "id":
            j += 2
        if j > i:
            return None, j + 1
        return self.constant(c.id, v), i + 1

    def constant(self, cls, name):
        """Valeur d'une constante de cls ou de ses superclasses, None si inconnue."""
        seen = set()
        while cls in self.classes and cls not in seen:
            seen.add(cls)
            if (cls, name) in self.values:
                return self.values[(cls, name)]
            if name in self.classes[cls].constants:
                return "{}"
            cls = self.classes[cls].extends_id
        return None

    def strings(self, c, body):
        """Chaines construites dans un corps : chaque concatenation contenant un litteral, evaluee."""
        out, i, n = [], 0, len(body)
        while i < n:
            if body[i][0] != "str":
                i += 1
                continue
            lo = i
            while lo >= 2 and body[lo - 1] == ("op", "+"):
                j = lo - 2
                if body[j][0] == "str":
                    lo = j
                elif body[j][0] == "id":
                    while j >= 2 and body[j - 1] == ("op", ".") and body[j - 2][0] == "id":
                        j -= 2
                    lo = j
                else:
                    break
            hi = i + 1
            while hi + 1 < n and body[hi] == ("op", "+") and body[hi + 1][0] in ("str", "id", "num"):
                hi += 2
                while hi + 1 < n and body[hi] == ("op", ".") and body[hi + 1][0] == "id":
                    hi += 2
                if hi < n and body[hi] == ("op", "("):
                    hi = matching(body, hi, "(", ")") + 1
            out.append(self.evaluate(c, body[lo:hi]))
            i = hi
        for j in range(n):
            if body[j][0] == "id" and (j == 0 or body[j - 1] != ("op", ".")):
                if j + 1 < n and body[j + 1] in (("op", "("), ("op", "=")):
                    continue
                ref, _ = self.reference(c, body, j)
                if ref and ref != "{}":
                    out.append(ref)
        return out

    def touches(self, c, body):
        """Cles d'ecran des chaines d'un corps de methode."""
        own = self.plugin_of(c)
        keys = set()
        for s in self.strings(c, body):
            jsp_plugin = None
            if JSP_RE.search(s) is None and own is None and keys:
                last = [k.split(":")[0] for k in keys if k.split(":")[0] not in ("?", "core")]
                own = last[-1] if last else None
            for m in JSP_RE.finditer(s):
                path, jsp = m.group(1), m.group(2)
                p = PLUGIN_DIR_RE.search(path)
                if p:
                    jsp_plugin = p.group(1)
                elif "jsp/admin/" in path or jsp.startswith("Admin"):
                    jsp_plugin = "core"
                elif jsp == "Portal.jsp":
                    jsp_plugin = None
                    continue
                else:
                    jsp_plugin = own or "?"
                keys.add("%s:%s" % (jsp_plugin, jsp))
            params = PARAM_RE.findall(s)
            xpage = next((v for k, v in params if k == "page"), None)
            target = xpage or jsp_plugin or own or "?"
            if xpage:
                keys.add("%s:page=%s" % (xpage, xpage))
            for k, v in params:
                if k != "page":
                    keys.add("%s:%s=%s" % (target, k, v))
            for k, v in SUBMIT_RE.findall(s):
                keys.add("%s:%s=%s" % (jsp_plugin or own or "?", k, v))
        return keys

    def callees(self, c, body):
        """Methodes appelees par un corps : Classe.methode(, Classe::methode, methode( interne, new Classe(."""
        out, n = set(), len(body)
        types = dict(self.var_types.get(c.id, {}))
        sup, seen = c.extends_id, set()
        while sup in self.classes and sup not in seen:
            seen.add(sup)
            for var, typ in self.var_types.get(sup, {}).items():
                types.setdefault(var, typ)
            sup = self.classes[sup].extends_id
        for j in range(n):
            k, v = body[j]
            if k != "id":
                continue
            if v in types and (j == 0 or body[j - 1] != ("op", ".")) and j + 3 < n \
                    and body[j + 1] == ("op", ".") and body[j + 2][0] == "id" and body[j + 3] == ("op", "("):
                typ, m, par = types[v], body[j + 2][1], j + 3
                while True:
                    out.add((typ, m))
                    close = matching(body, par, "(", ")")
                    if close + 3 < n and body[close + 1] == ("op", ".") and body[close + 2][0] == "id" \
                            and body[close + 3] == ("op", "("):
                        m, par = body[close + 2][1], close + 3
                    else:
                        break
            elif v in self.simple and j + 2 < n and body[j + 1] in (("op", "."), ("op", "::")) and body[j + 2][0] == "id":
                out.add((self.resolve(v, c), body[j + 2][1]))
            elif v in self.simple and j > 0 and body[j - 1] == ("id", "new") and j + 1 < n and body[j + 1] == ("op", "("):
                r = self.resolve(v, c)
                out.add((r, v))
                close = matching(body, j + 1, "(", ")")
                while close + 3 < n and body[close + 1] == ("op", ".") and body[close + 2][0] == "id" \
                        and body[close + 3] == ("op", "("):
                    out.add((r, body[close + 2][1]))
                    close = matching(body, close + 3, "(", ")")
            elif j + 1 < n and body[j + 1] == ("op", "(") and (j == 0 or body[j - 1] not in (("op", "."), ("id", "new"))):
                owner = self.owner(c.id, v)
                if owner:
                    out.add((owner, v))
        return out

    def owner(self, cls, method):
        """Classe qui definit `method` en remontant les superclasses depuis cls."""
        seen = set()
        while cls in self.classes and cls not in seen:
            seen.add(cls)
            if method in self.classes[cls].methods:
                return cls
            cls = self.classes[cls].extends_id
        return None

    @staticmethod
    def is_cleanup(key):
        """Methode de nettoyage : nom cleanup* ou classe *Cleanup."""
        cls, m = key
        return m.lower().startswith("cleanup") or cls.endswith("Cleanup")

    def closure(self, key):
        """Ecrans touches, methodes atteintes et ecrans du seul nettoyage, depuis une methode.
        Un appel de nettoyage n'est pas suivi pour les ecrans : il traverse un ecran pour faire le menage,
        il ne le pilote pas ; ses ecrans sont rendus a part."""
        if key in self.memo:
            return self.memo[key]
        seen, stack, screens, cleanups = {key}, [key], set(), set()
        while stack:
            cur = stack.pop()
            cls, m = cur
            target = self.owner(cls, m)
            if target and target != cls:
                cur = (target, m)
            screens |= self.direct.get(cur, set())
            for nxt in self.calls.get(cur, set()):
                if self.is_cleanup(nxt) and not self.is_cleanup(key):
                    cleanups.add(nxt)
                elif nxt not in seen:
                    seen.add(nxt)
                    stack.append(nxt)
        cleanup_screens = set()
        for c in cleanups:
            cleanup_screens |= self.closure(c)[0]
        self.memo[key] = (screens, seen, cleanup_screens - screens)
        return self.memo[key]

    def union(self, keys):
        """Fermeture d'un ensemble de methodes."""
        screens, reached, cleanup = set(), set(), set()
        for k in keys:
            s, r, c = self.closure(k)
            screens |= s
            reached |= r
            cleanup |= c
        return screens, reached, cleanup - screens

    def class_closure(self, name):
        """Ce que la classe fait elle-meme : fermeture de ses methodes hors tests et cycle de vie
        (le @Test autonome d'une brique prepare son contexte, il ne dit pas ce que la brique pilote)."""
        c = self.classes[name]
        return self.union((name, m) for m in c.methods if m not in c.tests and m not in c.lifecycle)

    def test_closure(self, name, method):
        """Ce qu'un test executable traverse : sa methode et les @BeforeEach/@BeforeAll... de sa hierarchie."""
        keys, cls, seen = [(name, method)], name, set()
        while cls in self.classes and cls not in seen:
            seen.add(cls)
            keys.extend((cls, m) for m in self.classes[cls].lifecycle)
            cls = self.classes[cls].extends_id
        return self.union(keys)

    def kind(self, c):
        """brique, scenario, suite, test ou support."""
        if "brick" in c.tags or (c.name.endswith("MacroTest") and c.name != "MacroTest"):
            return "brick"
        if c.name.endswith("Scenario"):
            return "scenario"
        if c.tests and ("suite" in c.tags or c.name.endswith("Suite")):
            return "suite"
        if c.tests:
            return "test"
        return "support"

    def build(self):
        """Index complet : classes, tests executables et ecrans."""
        classes, runnable, screens = {}, {}, {}
        chained = {}
        for c in self.classes.values():
            for sel in c.selects:
                chained.setdefault(sel, []).append("%s.%s" % (c.package, c.name))
        for name in sorted(self.classes):
            c = self.classes[name]
            kind = self.kind(c)
            if kind == "support" and "/test/" not in c.path.replace(os.sep, "/") and not c.path.startswith("lutece-e2e-core"):
                continue
            touched, reached, _ = self.class_closure(name)
            bricks = sorted({cls for cls, _ in reached if cls != name and self.kind(self.classes[cls]) == "brick"})
            plugin = self.plugin_of(c)
            implicit = []
            if kind == "brick" and plugin and "FO" in name and not any(s.startswith(plugin + ":") for s in touched):
                implicit.append("%s:page=%s" % (plugin, plugin))
            if kind == "brick" and plugin:
                action = re.sub(r"(FO|BO)?MacroTest$", "", c.name)
                implicit.append("%s:action=%s" % (plugin, action[:1].lower() + action[1:]))
                implicit.append("%s:action=do%s" % (plugin, action))
            implicit = [k for k in implicit if k not in touched]
            touched = touched | set(implicit)
            classes[name] = {"kind": kind, "file": c.path, "tags": sorted(set(c.tags)), "plugin": plugin,
                             "screens": sorted(touched), "implicit": implicit, "bricks": bricks}
            if kind == "brick":
                for s in touched:
                    screens.setdefault(s, {"bricks": [], "tests": []})["bricks"].append(name)
            for m in sorted(c.tests):
                t_screens, t_reached, t_cleanup = self.test_closure(name, m)
                t_bricks = sorted({cls for cls, _ in t_reached if self.kind(self.classes[cls]) == "brick"})
                rid = "%s#%s" % (name, m)
                runnable[rid] = {"class": name, "fqcn": "%s.%s" % (c.package, c.name), "kind": kind,
                                 "ordered": c.ordered, "suites": sorted(chained.get(c.name, [])) if c.ordered else [],
                                 "tags": sorted(set(c.tags)), "screens": sorted(t_screens),
                                 "bricks": t_bricks,
                                 "cleanup_screens": sorted(t_cleanup)}
        for rid, t in runnable.items():
            extra = {k for b in t["bricks"] if b in classes for k in classes[b]["implicit"]}
            t["screens"] = sorted(set(t["screens"]) | extra)
            for s in t["screens"]:
                screens.setdefault(s, {"bricks": [], "tests": []})["tests"].append(rid)
        return {"schema": 1, "generator": "lutece-e2e-tests/scripts/coverage-index.py", "commit": git_head(self.root),
                "classes": classes, "tests": runnable, "screens": dict(sorted(screens.items()))}


def git_head(root):
    """Commit courant du depot, None hors git."""
    try:
        return subprocess.run(["git", "-C", root, "rev-parse", "HEAD"], capture_output=True, text=True,
                              check=True).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return None


def stats(index):
    """Resume lisible : couverture des briques et des tests par des ecrans rattaches."""
    cls = index["classes"]
    bricks = {n: c for n, c in cls.items() if c["kind"] == "brick"}
    empty = sorted(n for n, c in bricks.items() if not c["screens"])
    own = sorted(n for n, c in bricks.items() if c["plugin"] and not any(s.startswith(c["plugin"] + ":") for s in c["screens"]))
    tests = index["tests"]
    lines = ["commit %s" % index["commit"],
             "briques : %d, avec au moins un ecran : %d, sans ecran : %d" % (len(bricks), len(bricks) - len(empty), len(empty)),
             "briques sans ecran de leur propre plugin : %d" % len(own),
             "tests executables : %d (dont suites %d), sans ecran : %d" % (
                 len(tests), sum(1 for t in tests.values() if t["kind"] == "suite"),
                 sum(1 for t in tests.values() if not t["screens"])),
             "ecrans distincts : %d" % len(index["screens"])]
    by_plugin = {}
    for s in index["screens"]:
        by_plugin[s.split(":")[0]] = by_plugin.get(s.split(":")[0], 0) + 1
    lines.append("ecrans par plugin : " + ", ".join("%s %d" % kv for kv in sorted(by_plugin.items(), key=lambda kv: -kv[1])))
    if empty:
        lines.append("briques sans ecran : " + ", ".join(empty))
    if own:
        lines.append("briques sans ecran de leur plugin : " + ", ".join(own))
    return "\n".join(lines)


def match(index, keys):
    """Tests executables qui traversent au moins un des ecrans demandes, avec les ecrans trouves."""
    out = {}
    for rid, t in index["tests"].items():
        hit = sorted(s for s in t["screens"] for k in keys
                     if s == k or (k.endswith(":*") and s.startswith(k[:-1])))
        if hit:
            out[rid] = sorted(set(hit))
    return out


def main():
    """Point d'entree : ecrit l'index, ou affiche ses statistiques, ou les tests correspondant a des ecrans."""
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--root", default=os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")))
    ap.add_argument("--out")
    ap.add_argument("--stats", action="store_true")
    ap.add_argument("--match", nargs="+")
    a = ap.parse_args()
    index = Index(a.root).build()
    if a.match:
        for rid, hit in sorted(match(index, a.match).items()):
            print("%s\t%s" % (rid, " ".join(hit)))
        return 0
    if a.stats:
        print(stats(index))
        return 0
    out = a.out or os.path.join(a.root, "lutece-e2e-tests", "target", "coverage-index.json")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as fh:
        json.dump(index, fh, indent=1, ensure_ascii=False)
        fh.write("\n")
    print("%s : %d classes, %d tests, %d ecrans" % (out, len(index["classes"]), len(index["tests"]), len(index["screens"])))
    return 0


if __name__ == "__main__":
    sys.exit(main())
