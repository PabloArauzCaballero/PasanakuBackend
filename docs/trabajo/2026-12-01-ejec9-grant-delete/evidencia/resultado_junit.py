"""Resume un XML de JUnit: suite, conteos y cada caso con su veredicto y la primera línea del fallo."""
import html, re, sys
x = open(sys.argv[1], encoding="utf-8").read()
s = re.search(r'<testsuite name="([^"]+)" tests="(\d+)" skipped="(\d+)" failures="(\d+)" errors="(\d+)"', x)
print(f"suite {s.group(1)}: tests={s.group(2)} skipped={s.group(3)} failures={s.group(4)} errors={s.group(5)}")
for m in re.finditer(r'<testcase name="([^"]+)"[^>]*?(/>|>(.*?)</testcase>)', x, re.S):
    cuerpo = m.group(3) or ""
    f = re.search(r'<(failure|error) message="([^"]*)"', cuerpo)
    veredicto = "FAILED" if f else ("SKIPPED" if "<skipped" in cuerpo else "PASSED")
    print(f"  {veredicto:7} {html.unescape(m.group(1))}")
    if f:
        msg = html.unescape(f.group(2))
        err = re.search(r"ERROR: [^\n]*", msg)
        lineas = [l.strip() for l in msg.splitlines() if l.strip()]
        print("          " + (err.group(0) if err else " / ".join(lineas[:4]))[:300])
