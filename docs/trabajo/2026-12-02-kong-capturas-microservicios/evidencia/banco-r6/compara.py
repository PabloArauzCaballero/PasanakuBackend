# REV-B6 punto 3: cada ruta legitima en produccion ACTUAL (:8002, imagen sin args) y en la de ANTES (:8003, 137e34591):
# sin token, con token y preflight CORS (origen permitido y ajeno). Tiene que dar LO MISMO en las dos, 401/200 segun
# token, el path intacto en el upstream (doble) y nunca 400/404 de Kong. Uso: compara.py <legitimas.txt> <token>
import http.client, json, sys
filas = [l.split() for l in open(sys.argv[1]) if l.strip() and not l.startswith("#")]
filas += [["EXTRA", "GET", "/qr/ordenes", "aportes"], ["EXTRA", "GET", "/qr/simuladores", "aportes"]]
tok = sys.argv[2]
def pedir(p, m, c, h):
    k = http.client.HTTPConnection("127.0.0.1", p, timeout=20)
    k.request(m, c, body=("{}" if m in ("POST", "PUT", "PATCH") else None), headers={"Content-Type": "application/json", **h})
    r = k.getresponse(); b = r.read(); k.close()
    eco = r.getheader("X-Eco"); camino = json.loads(b)["path"] if eco else None
    return r.status, eco, camino, r.getheader("Access-Control-Allow-Origin")
dif = malas = 0
for tipo, m, c, svc in filas:
    url = "/api/v1" + c; res = {}
    for p in (8002, 8003):
        res[p] = (pedir(p, m, url, {}), pedir(p, m, url, {"Authorization": "Bearer " + tok}),
                  pedir(p, "OPTIONS", url, {"Origin": "https://web.ejemplo.test", "Access-Control-Request-Method": m}),
                  pedir(p, "OPTIONS", url, {"Origin": "https://ajeno.ejemplo.test", "Access-Control-Request-Method": m}))
    sin, con, pre, ajeno = res[8002]
    igual = res[8002] == res[8003]
    ok = sin[0] == 401 and con[0] == 200 and con[1] is not None and con[2].split("?")[0] == c and pre[0] == 200 \
         and pre[3] == "https://web.ejemplo.test" and ajeno[3] is None and not con[1] == "kong"
    dif += not igual; malas += not ok
    print(f"{tipo:8} {m:5} {c[:66]:66} sin={sin[0]} con={con[0]} upstream={con[1]} intacto={con[2] and con[2].split('?')[0]==c} "
          f"preflight={pre[0]} acao={pre[3]} ajeno_acao={ajeno[3]} | antes==ahora: {igual}{'' if ok else '  <-- NO OK'}")
print(f"\nresumen: rutas={len(filas)} distintas_de_antes={dif} no_ok={malas}")
