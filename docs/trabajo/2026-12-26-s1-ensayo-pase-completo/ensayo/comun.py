"""Piezas comunes de los recorridos de S1. Personas sinteticas con segundo factor real. Nunca imprime claves, tokens ni telefonos."""
import sys, os, json, time, uuid, base64, secrets
S = os.environ['S']; ARBOL = os.environ.get('ARBOL', S + '/pase/w-nuevo'); os.environ['D3_DIR'] = S + '/pase/d3'
sys.argv = ['x', ARBOL, 'p']
sys.path[:0] = [S + '/d1/docs/trabajo/2026-12-25-d1-pases/ensayo', ARBOL + '/despliegue/ensayos/integracion']
import lib, mundo, ejercicio as ej
MAL = 0
SEM = {}

def con_factor(uid):
    sem = base64.b32encode(secrets.token_bytes(20)).decode()
    lib.psql("UPDATE identidad.factor_mfa SET activo=FALSE, es_principal=FALSE WHERE usuario_id=%s", uid)
    lib.psql("INSERT INTO identidad.factor_mfa (usuario_id,tipo,secreto_cifrado,activo,es_principal,confirmado_en,version_llave) VALUES (%s,'TOTP',%s,TRUE,TRUE,now()-interval '30 days',%s)", uid, ej.cifrar(sem), ej.VERSION)
    return sem

def armar(*cuentas):
    """Siembra las personas con su rol y su segundo factor, y entra con cada una por el gateway."""
    lib.sembrar_usuarios(list(cuentas))
    for c in cuentas:
        entrar(c)
    return cuentas

def entrar(c):
    c.sem = con_factor(c.id)
    r = ej.sesion(c, c.sem)
    if r.estado != 200:
        raise SystemExit(f'MAL  no entra {c.rol}: {r.estado} {r.codigo}')
    c._token, c._vence = r.cuerpo['tokenAcceso'], time.time() + 800
    return c

def existente(uid, rol='PARTICIPANTE'):
    """Una persona que ya esta en la base: se le pone clave y factor nuevos y entra."""
    cod, tel = lib.psql("select codigo_publico,telefono_e164 from identidad.usuario where id=%s", uid)[0]
    c = lib.Cuenta(cod, rol, 'x', tel); c.id = uid
    lib.psql("INSERT INTO identidad.credencial_acceso (usuario_id,hash_contrasena,algoritmo,parametros_kdf,requiere_cambio,cambiada_en) VALUES (%s,%s,'argon2id','{\"m\":65536,\"t\":3,\"p\":4}'::jsonb,FALSE,now()) ON CONFLICT (usuario_id) DO UPDATE SET hash_contrasena=EXCLUDED.hash_contrasena, requiere_cambio=FALSE", uid, lib.hash_clave(c.clave))
    return entrar(c)

def totp_nuevo(c):
    """Un codigo que no se haya usado: espera la ventana siguiente."""
    time.sleep(30 - time.time() % 30 + 1)
    return ej.totp(c.sem)

def evidencia(c, **pedido):
    d = c.post('/sesiones/desafios', pedido)
    if d.estado != 201:
        return None, d
    v = c.post(f"/sesiones/desafios/{d.cuerpo['desafioId']}/verificacion", {'factor': {'tipo': 'TOTP', 'valor': totp_nuevo(c)}})
    return (v.cuerpo or {}).get('evidencia'), v

def ok(nombre, cond, detalle=''):
    global MAL
    MAL += not cond
    print(f"{'BIEN' if cond else 'MAL '} {nombre}{': ' + str(detalle)[:230] if detalle != '' else ''}", flush=True)
    return cond

def r_(r):
    m = r.cuerpo.get('mensaje', '') if isinstance(r.cuerpo, dict) else ''
    return f"HTTP {r.estado} {r.codigo or ''} {m[:110]}".strip()

def libro():
    ok('el libro cuadra', lib.suma_global_del_libro() == 0 and not lib.transacciones_descuadradas(),
       f"suma global {lib.suma_global_del_libro()}, transacciones descuadradas {len(lib.transacciones_descuadradas())}")
    d, h = lib.psql("select coalesce(sum(debe),0),coalesce(sum(haber),0) from nucleo_financiero.movimiento_contable")[0]
    n = lib.uno("select count(*) from (select asiento_id from nucleo_financiero.movimiento_contable group by 1 having sum(debe)<>sum(haber)) x")
    ok('el mayor cuadra', d == h and n == '0', f"debe {d}, haber {h}, asientos descuadrados {n}")

def fin(nombre):
    print(f'{nombre}: {MAL} mal'); sys.exit(1 if MAL else 0)
