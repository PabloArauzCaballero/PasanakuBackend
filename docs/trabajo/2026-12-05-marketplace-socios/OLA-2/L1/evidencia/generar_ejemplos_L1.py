"""Genera los ejemplos del simulado de las operaciones /socios de L1 desde publicidad.yaml y los valida (jsonschema)."""
import json, re, sys, uuid, copy, pathlib
import yaml, jsonschema
R = pathlib.Path('/home/user/PasanakuBackend')
Y = yaml.safe_load((R/'servicios/publicidad/src/main/resources/openapi/publicidad.yaml').read_text())
TXT = (R/'servicios/publicidad/src/main/resources/openapi/publicidad.yaml').read_text()
LISTA = [l.strip() for l in (R/'docs/trabajo/2026-12-05-marketplace-socios/OLA-2/LOTES-OLA-2.md').read_text().split('```archivos L1')[1].split('```')[0].splitlines() if 'simulado/ejemplos/publicidad/' in l]
OPS = [pathlib.Path(l).stem for l in LISTA]

def ref(o):
    while isinstance(o, dict) and '$ref' in o:
        o = Y
        for p in o_ref(o) if False else []: pass
    return o
def resolve(o):
    if isinstance(o, dict) and '$ref' in o:
        node = Y
        for p in o['$ref'][2:].split('/'):
            node = node[p.replace('~1','/')]
        return resolve(node)
    return o

def uid(semilla):
    return str(uuid.uuid5(uuid.NAMESPACE_URL, 'aportaya-simulado-socios/' + semilla))

ESPECIALES = {'monto': '45.00', 'promedio': '4.0', 'promedioEstrellas': '4.0', 'precio': '45.00', 'nit': '1234567',
              'huellaSha256': 'a'*64, 'enmascarado': '****4321', 'emailContacto': 'contacto@ejemplo.invalid',
              'telefonoContacto': '+59170000000', 'razonSocial': 'Socio de demostración · Portal',
              'nombre': 'Persona S.', 'comprador': 'Cliente de AportaYa', 'autor': 'Cliente de AportaYa',
              'titulo': 'Taza de demostración', 'texto': 'Texto sintético de demostración', 'mensaje': 'Ejemplo sintético',
              'termino': 'excelente', 'proximoCursor': None, 'motivoRechazo': None, 'correoEnmascarado': None,
              'logoUrl': None, 'imagenUrl': None, 'respuestaSocio': None, 'respondidaEn': None, 'confirmadaEn': None,
              'resueltoEn': None, 'motivoDecision': None, 'vigenteHasta': None, 'entregadaEn': None, 'publicacionId': None}

def muestra(s, nombre='x', vacio=False, prof=0):
    s = resolve(s)
    if 'allOf' in s:
        r = {}
        for p in s['allOf']: r.update(muestra(p, nombre, vacio, prof))
        return r
    if 'oneOf' in s or 'anyOf' in s:
        return muestra((s.get('oneOf') or s.get('anyOf'))[0], nombre, vacio, prof)
    t = s.get('type')
    if isinstance(t, list):
        t = [x for x in t if x != 'null'][0]
    if 'enum' in s:
        return [e for e in s['enum'] if e is not None][0]
    if nombre in ESPECIALES and t in ('string', None) and 'pattern' not in s or (nombre in ESPECIALES and ESPECIALES[nombre] is None and 'null' in (s.get('type') or [])):
        v = ESPECIALES[nombre]
        if v is None and 'null' not in (s.get('type') if isinstance(s.get('type'), list) else []):
            pass
        else:
            return v
    if t == 'object' or 'properties' in s:
        r = {}
        req = set(s.get('required', []))
        for k, v in (s.get('properties') or {}).items():
            if k in req or prof < 3:
                val = muestra(v, k, vacio, prof + 1)
                if val is None and k not in req:
                    continue
                r[k] = val
        return r
    if t == 'array':
        if vacio and nombre in ('items', 'filas', 'tendencia', 'terminosFrecuentes', 'documentos', 'faltantes', 'errores'):
            return []
        mn = s.get('minItems', 1)
        return [muestra(s['items'], nombre, vacio, prof + 1) for _ in range(max(1, mn))]
    if t == 'integer':
        return max(s.get('minimum', 0), 1 if nombre not in ('stockReservado',) else 0) if not vacio else s.get('minimum', 0)
    if t == 'number':
        return s.get('minimum', 1)
    if t == 'boolean':
        return False
    if t == 'string':
        f = s.get('format')
        if f == 'uuid': return uid(nombre)
        if f == 'date-time': return '2026-12-05T12:00:00Z'
        if f == 'date': return '2026-12-05' if nombre != 'semana' else '2026-11-30'
        if f == 'uri': return 'https://imagenes.ejemplo.invalid/demo.png'
        if f == 'email': return 'demo@ejemplo.invalid'
        p = s.get('pattern')
        if p == r'^[1-5]\.\d$': return '4.0'
        if p and 'd{2}' in p: return '45.00'
        if p and '[A-Z]' in p: return 'HOGAR'
        if nombre in ESPECIALES and ESPECIALES[nombre]: return ESPECIALES[nombre]
        return 'Ejemplo sintético'
    return None

def coherente(o, vacio):
    # Una CalificacionDetallada que cuadra: 2 resenas (4 y 5) → 4.5; vacia: 0 y sin promedio.
    if isinstance(o, dict):
        if set(o.keys()) >= {'cantidad', 'distribucion'}:
            if vacio:
                o['cantidad'] = 0; o['distribucion'] = {k: 0 for k in '12345'}; o.pop('promedio', None)
            else:
                o['cantidad'] = 2; o['distribucion'] = {'1': 0, '2': 0, '3': 0, '4': 1, '5': 1}; o['promedio'] = '4.5'
        if set(o.keys()) >= {'semana', 'resenas'}:
            o['resenas'] = 0 if vacio else 2
            o['positivas'] = 0 if vacio else 1
            o['negativas'] = 0
            if vacio: o.pop('promedio', None)
            else: o['promedio'] = '4.5'
        if set(o.keys()) >= {'recibidas', 'sinLeer'}:
            o['recibidas'] = 0 if vacio else 1; o['sinLeer'] = 0 if vacio else 1
            if vacio: o.pop('promedioEstrellas', None)
        if set(o.keys()) >= {'filasTotal', 'filasValidas', 'filasConError'}:
            n = len(o.get('filas', []))
            o['filasTotal'] = n; o['filasConError'] = sum(1 for f in o.get('filas', []) if f.get('estado') == 'CON_ERROR'); o['filasValidas'] = n - o['filasConError']
        for v in o.values(): coherente(v, vacio)
    elif isinstance(o, list):
        for v in o: coherente(v, vacio)
    return o

def estado_de(op, cod, errores):
    i = TXT.index('operationId: ' + op)
    fin = re.search(r'\n(  /|components:|    (get|post|put|patch|delete):)', TXT[i:])
    j = i + fin.start() if fin else -1
    bloque = TXT[i: j if j > 0 else None]
    partes = re.split(r"\n\s+'(\d{3})':", bloque)
    for k in range(1, len(partes) - 1, 2):
        if cod in partes[k + 1]:
            return int(partes[k])
    return None

def operacion(op):
    for ruta, metodos in Y['paths'].items():
        for m, o in metodos.items():
            if isinstance(o, dict) and o.get('operationId') == op:
                return ruta, m, o
    raise SystemExit('sin operacion ' + op)

def codigos(op):
    i = TXT.index('operationId: ' + op)
    fin = re.search(r'\n(  /|components:|    (get|post|put|patch|delete):)', TXT[i:])
    j = i + fin.start() if fin else -1
    return re.findall(r'AP-[A-Z0-9]+-\d{2}', TXT[i: j if j > 0 else None])

fallas = []
for op in OPS:
    ruta, metodo, o = operacion(op)
    esc = {}
    oks = [c for c in o['responses'] if c.startswith('2')]
    ok = oks[0]
    resp = resolve(o['responses'][ok])
    medio = (resp.get('content') or {})
    jsonm = next((m for m in medio if m.endswith('json')), None)
    if jsonm:
        esquema = medio[jsonm]['schema']
        cuerpo = coherente(muestra(esquema), False)
        esc['ok'] = {'estado': int(ok), 'cuerpo': cuerpo}
        vacio = coherente(muestra(esquema, vacio=True), True)
        if vacio != cuerpo:
            esc['vacio'] = {'estado': int(ok), 'cuerpo': vacio}
        for nombre_e, e in esc.items():
            try:
                full = copy.deepcopy(resolve(esquema)); full['components'] = Y['components']
                jsonschema.validate(e['cuerpo'], {**resolve(esquema), '$defs': {}} if False else _ if False else None) if False else None
                jsonschema.Draft202012Validator(esquema, resolver=jsonschema.RefResolver.from_schema(Y)).validate(e['cuerpo'])
            except jsonschema.ValidationError as x:
                fallas.append(f'{op}/{nombre_e}: {x.message} en {list(x.path)}')
    else:
        esc['ok'] = {'estado': int(ok), 'cuerpo': None}
    cods = [c for c in codigos(op) if re.match(r'AP-(CU14[3-9]|CU150|CU141|VAL)', c)]
    errores = [c for c in o['responses'] if c[0] in '45' and c != '401']
    if cods:
        cod = cods[0]
        estado = estado_de(op, cod, errores)
        if estado is None:
            estado = 422 if '422' in errores else (409 if '409' in errores else int(errores[0]))
        esc['rechazo'] = {'estado': estado, 'cuerpo': {'codigo': cod, 'mensaje': 'Ejemplo sintético del rechazo', 'detalle': {}, 'trazaId': f'traza-{op}-rechazo'}}
    elif '404' in errores:
        esc['rechazo'] = {'estado': 404, 'cuerpo': {'codigo': 'AP-VAL-05', 'mensaje': 'No encontramos lo que buscas.', 'detalle': {}, 'trazaId': f'traza-{op}-rechazo'}}
    esc['intermitente'] = {'estado': 503, 'cuerpo': {'codigo': 'AP-GW-503', 'mensaje': 'El servicio no respondió', 'trazaId': 'traza-intermitente'}}
    archivo = R / 'packages/simulado/ejemplos/publicidad' / f'{op}.json'
    archivo.write_text(json.dumps({'servicio': 'publicidad', 'operacion': op, 'metodo': metodo, 'ruta': ruta, 'escenarios': esc}, ensure_ascii=False, indent=2) + '\n')
print('operaciones:', len(OPS), 'fallas:', len(fallas))
for f in fallas: print(' -', f)
sys.exit(1 if fallas else 0)
