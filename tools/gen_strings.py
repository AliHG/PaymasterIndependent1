import sys, re, os, importlib.util
spec = importlib.util.spec_from_file_location("s", "tools/strings_source.py"); m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
res = sys.argv[1]
def esc(t):
    t = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "\\'").replace('"', '\\"')
    if t.startswith("@") or t.startswith("?"): t = "\\" + t
    return t
for lang, idx, folder in (("en", 0, "values"), ("ar", 1, "values-ar")):
    os.makedirs(f"{res}/{folder}", exist_ok=True)
    out = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>"]
    for k in sorted(m.S):
        v = m.S[k][idx]
        attrs = ' translatable="false"' if (k == "app_name" and lang == "en") else ""
        if lang == "ar" and k == "app_name": continue
        out.append(f'    <string name="{k}"{attrs}>{esc(v)}</string>')
    for k in sorted(m.P):
        out.append(f'    <plurals name="{k}">')
        for q, v in m.P[k][idx].items(): out.append(f'        <item quantity="{q}">{esc(v)}</item>')
        out.append("    </plurals>")
    out.append("</resources>")
    open(f"{res}/{folder}/strings.xml", "w", encoding="utf-8").write("\n".join(out) + "\n")
    # placeholders must match between languages
for k, (en, ar) in m.S.items():
    pe = sorted(re.findall(r"%\d\$[sd]", en)); pa = sorted(re.findall(r"%\d\$[sd]", ar))
    if pe != pa: print("PLACEHOLDER MISMATCH", k, pe, pa)
print(len(m.S), "strings,", len(m.P), "plurals")
