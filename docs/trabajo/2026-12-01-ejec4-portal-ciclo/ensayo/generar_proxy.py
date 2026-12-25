#!/usr/bin/env python3
"""Proxy de `ng serve` por prefijo → servicio (sin gateway ni NGINX), leído de cada OpenAPI. Escribe $ENSAYO_DIR/proxy.json.

    python3 generar_proxy.py && yarn workspace @aportaya/backoffice ng serve --port 4300 --host 127.0.0.1 --proxy-config $ENSAYO_DIR/proxy.json
Falla si dos servicios declaran el mismo prefijo: el proxy no podría elegir.
"""
import collections, json, re, sys
from lanzar import PUERTOS, RAIZ, SP

mapa = collections.defaultdict(set)
for svc in PUERTOS:
    y = RAIZ / f'servicios/{svc}/src/main/resources/openapi/{svc}.yaml'
    if y.exists():
        for m in re.finditer(r'^  (/[^/:\s]+)', y.read_text(), re.M):
            mapa[m.group(1)].add(svc)
choques = {p: s for p, s in mapa.items() if len(s) > 1}
if choques:
    sys.exit(f'prefijos compartidos: {choques}')
conf = {f'/api/v1{p}': {'target': f'http://127.0.0.1:{PUERTOS[next(iter(s))]}', 'secure': False, 'changeOrigin': True, 'pathRewrite': {'^/api/v1': ''}} for p, s in sorted(mapa.items())}
(SP / 'proxy.json').write_text(json.dumps(conf, indent=1))
print(f'{len(conf)} prefijos → {SP / "proxy.json"}')
