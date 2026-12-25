#!/usr/bin/env python3
"""T2 · ayudante de autenticador.cjs. `alta <TMP>` siembra el operador (JSON por salida); `buzon <TMP> <uid> <correo>` da el codigo del correo.

Precondicion SINTETICA por SQL: un operador con clave y correo verificado, sin autenticador. Doble del BUZON: el codigo del correo se saca de
su huella con la pimienta local (el correo no sale del servicio en local)."""
import json, pathlib, subprocess, sys
QUE, RESTO = sys.argv[1], sys.argv[3:]; sys.argv = [sys.argv[0], sys.argv[2], "nada"]
_f = pathlib.Path(__file__).with_name("recorridos_t2.py"); _t = _f.read_text(); _t = _t[:_t.index("\nPREP = ")]
exec(compile(_t.replace("__file__", repr(str(_f))), str(_f), "exec"), globals())
if QUE == "alta":
    n = secrets.randbelow(10**6); cod, tel, correo = f"T2N{n:06d}", f"+591000{n:06d}", f"nuevo{n}@ejemplo.invalid"; c.OPERADORES["nuevo"] = (cod, tel, "SOPORTE"); prep = c.preparar()
    c.sql(f"DELETE FROM identidad.factor_mfa WHERE usuario_id=(SELECT id FROM identidad.usuario WHERE codigo_publico='{cod}'); UPDATE identidad.usuario SET correo='{correo}', correo_verificado_en=now() WHERE codigo_publico='{cod}'; INSERT INTO identidad.usuario_interno(usuario_id,departamento,cargo) SELECT id,'SOPORTE','Sintetico T2' FROM identidad.usuario WHERE codigo_publico='{cod}'")
    print(json.dumps({"uid": c.uno(f"SELECT id FROM identidad.usuario WHERE codigo_publico='{cod}'"), "correo": correo, "clave": prep["clave"]}))
elif QUE == "buzon":
    import hmac  # misma cuenta que CodigosDeDesafioEnBase.huella, con la clave de desarrollo del contenedor (no se imprime)
    cl = subprocess.run(["docker", "exec", "aportaya-identidad", "printenv", "INVITACIONES_CLAVE"], capture_output=True, text=True).stdout.strip().encode()
    h = c.esperar(f"SELECT hash_token FROM identidad.token_verificacion WHERE usuario_id='{RESTO[0]}' AND estado IN ('EMITIDO','ENVIADO') ORDER BY emitido_en DESC LIMIT 1", lambda v: bool(v), 20); base = hmac.new(cl, f"desafio-factor:{RESTO[0]}:".encode(), hashlib.sha256)
    for n in range(10**6):
        m = base.copy(); m.update(f"{n:06d}".encode())
        if m.hexdigest() == h: print(f"{n:06d}"); break
elif QUE == "factores": print(c.sql(f"SELECT tipo, activo, confirmado_en IS NOT NULL FROM identidad.factor_mfa WHERE usuario_id='{RESTO[0]}'"))
