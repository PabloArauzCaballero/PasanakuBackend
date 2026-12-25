# REV-B6: variantes contra Kong REAL por socket crudo (llega exactamente lo escrito: '#', forma absoluta, HTTP/1.0,
# bytes de control). Upstreams = DOBLES (eco.py, cabecera X-Eco). Uso: ataque.py <archivo-de-casos> <token> <puertos...>
# Cada caso: "METODO<TAB>request-target[<TAB>version]". Columna "quien": kong | upstream=<doble> path=<lo que le llego>.
import socket, sys, json
casos = [l.rstrip("\n").split("\t") for l in open(sys.argv[1], encoding="utf-8") if l.strip() and not l.startswith("#")]
token, puertos = sys.argv[2], [int(p) for p in sys.argv[3:]]
def pedir(puerto, metodo, destino, version="HTTP/1.1", con_token=False, origen=None):
    cab = [f"{metodo} {destino} {version}"]
    if version != "HTTP/1.0": cab.append("Host: api.ejemplo.test")
    if con_token: cab.append(f"Authorization: Bearer {token}")
    if origen: cab += [f"Origin: {origen}", "Access-Control-Request-Method: POST"]
    if metodo in ("POST", "PUT", "PATCH"): cab += ["Content-Type: application/json", "Content-Length: 2"]
    cab.append("Connection: close")
    datos = ("\r\n".join(cab) + "\r\n\r\n" + ("{}" if metodo in ("POST", "PUT", "PATCH") else "")).encode("latin-1")
    s = socket.create_connection(("127.0.0.1", puerto), timeout=20); s.sendall(datos)
    r = b""
    while True:
        c = s.recv(65536)
        if not c: break
        r += c
    s.close()
    cabeza, _, cuerpo = r.partition(b"\r\n\r\n")
    lineas = cabeza.decode("latin-1").split("\r\n")
    estado = lineas[0].split(" ")[1] if lineas and len(lineas[0].split(" ")) > 1 else "???"
    h = {k.lower(): v for k, _, v in (l.partition(": ") for l in lineas[1:])}
    eco = h.get("x-eco")
    if eco:
        try: quien = "upstream=" + eco + " path=" + json.loads(cuerpo)["path"]
        except Exception: quien = f"upstream={eco} path=?"
    else:
        quien = "kong: " + cuerpo.decode("latin-1", "replace").replace("\n", " ")[:46]
    return estado, eco, quien, h
fallas = cinco = llegan = 0
for p in puertos:
    print(f"### :{p}")
    for caso in casos:
        metodo, destino = caso[0], caso[1]; version = caso[2] if len(caso) > 2 else "HTTP/1.1"
        if metodo == "PREFLIGHT":
            e, eco, q, h = pedir(p, "OPTIONS", destino, version, False, "https://web.ejemplo.test")
            print(f"PREFLIGHT {destino!r:72} {e} acao={h.get('access-control-allow-origin','-')} {q}")
            if e.startswith("5"): cinco += 1
            if eco: llegan += 1
            continue
        e1, eco1, q1, _ = pedir(p, metodo, destino, version, False)
        e2, eco2, q2, _ = pedir(p, metodo, destino, version, True)
        print(f"{metodo:7} {destino!r:72} {version[-3:]} sin={e1} con={e2} | sin: {q1[:60]} | con: {q2}")
        if e1.startswith("5") or e2.startswith("5"): cinco += 1; print("   5xx")
        if eco1 or eco2: llegan += 1
print(f"\nresumen: 5xx={cinco} llegan_a_un_upstream={llegan}")
