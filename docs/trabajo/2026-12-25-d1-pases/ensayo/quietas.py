"""Estado de cada condicion de TEST contra GitHub: PR fusionado, choque con dev, y horas sin cambios.  python quietas.py [horas]
Lee los pares de tres-grupos.py. No decide si algo esta aprobado: eso lo dice la revisora. Solo lee GitHub."""
import re, sys, json, subprocess, datetime, pathlib
R = 'repos/pabloarauzcaballero/pasanakubackend'; TOPE = float(sys.argv[1]) if len(sys.argv) > 1 else 2
s = (pathlib.Path(__file__).parent / 'tres-grupos.py').read_text(); ahora = datetime.datetime.now(datetime.timezone.utc)
BASE = {'E1': 'e1-dinero-servidor', 'E2': 'e2-app-dinero', 'E3': 'e3-marketplace-servidor', 'E4': 'e4-app-marketplace', 'E5': 'e5-soporte', 'E6': 'e6-observabilidad-proveedores', 'E7': 'e7-kyp-proveedores',
        'E8': 'e8-push-anuncios', 'E9': 'e9-motor-links', 'E11': 'e11-libro-asientos', 'E12': 'e12-autenticador', 'E13': 'e13-roles-segregacion', 'E14': 'e14-erp-comercial', 'E15': 'e15-contabilidad-extracto',
        'E16': 'e16-motor-tableros', 'E17': 'e17-acceso-personas'}
cache = {}
def api(ruta):
    if ruta not in cache:
        r = subprocess.run(['gh', 'api', f'{R}/{ruta}'], capture_output=True, text=True)
        if r.returncode and not re.search('404|No commit found', r.stdout + r.stderr): sys.exit(f'GitHub no contesto {ruta}: no se puede afirmar nada')
        cache[ruta] = None if r.returncode else json.loads(r.stdout)
    return cache[ruta]
def horas(sha):
    f = api(f'commits/{sha}')['commit']['committer']['date']
    return (ahora - datetime.datetime.fromisoformat(f.replace('Z', '+00:00'))).total_seconds() / 3600
def ver(texto):
    for n in re.findall(r'#(\d+)', texto):
        p = api(f'pulls/{n}')
        if p['merged']: yield f'#{n} EN DEV', None
        else: yield f"#{n}{' (borrador)' if p['draft'] else ''}{' CHOCA' if p['mergeable_state'] == 'dirty' else ''}", horas(p['head']['sha'])
    texto = re.sub(r'\(trae [^)]*\)', '', texto)
    for e, h in re.findall(r'(E\d+) `(-h\d+)`', texto):
        rama = f'claude/{BASE[e]}-20261225{h}' if e in BASE else None; c = api(f'commits/{rama}') if rama else None
        yield (f'{e} {h}', horas(c['sha'])) if c else (f'{e} {h} NO ESTA EN GITHUB', None)
    for rama in re.findall(r'`(e\d+-[a-z0-9-]+)`', texto):
        c = api(f'commits/claude/{rama}'); yield (rama, horas(c['sha'])) if c else (f'{rama} NO ESTA EN GITHUB', None)
for g in ('APROBADA', 'ENVIADAS', 'USUARIO'):
    print(f'\n== {g}')
    for k, v in eval(re.search(rf'^{g} = (\{{.*?\}})\n', s, re.S | re.M)[1]).items():
        x = list(ver(v)); h = [a for _, a in x if a is not None]; todo = x and all('EN DEV' in t for t, _ in x)
        marca = 'CONFIRMAR' if todo else 'QUIETA' if h and min(h) > TOPE else ''
        print(f"{k:6} {marca:12} " + ' · '.join(t + (f' {a:.1f} h' if a is not None else '') for t, a in x) if x else f'{k:6} {"SIN ENLACE":12} {v}')
