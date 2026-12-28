"""Retiro a una cuenta sin verificar y a la cuenta de otra persona: se niega y el saldo no se mueve. Datos sinteticos.

    retiro_cuentas.py <TMP del stack>      (reusa los ayudantes de dinero_p1.py de T2, que se indica en T2_RECORRIDO)
"""
import os, pathlib, secrets, sys
_f = pathlib.Path(os.environ["T2_RECORRIDO"]) / "dinero_p1.py"; _t = _f.read_text(); _t = _t[:_t.index("\nC = {k.replace")]
exec(compile(_t.replace("__file__", repr(str(_f))), str(_f), "exec"), globals())


def cuenta_nueva(n):
    p = persona(n)
    return guardar_cuenta(n, {"tipoCuenta": "AHORRO", "entidadFinanciera": "Banco Sintetico", "numeroCuenta": str(10**9 + secrets.randbelow(10**8)),
                              "titularNombre": p["nombre"], "titularDocumento": p["doc"], "moneda": "BOB"})["cuentaId"]


def intentar(n, destino, m="50.00"):
    p = persona(n); k = nueva()
    q = http("POST", "/billetera/cotizaciones", tok(n), {"operacion": "RETIRO", "cuentaBilleteraId": p["cta"], "monto": bob(m)}, idem=k)
    cu = {"cuentaBilleteraId": p["cta"], "monto": bob(m), "instrumentoDestinoId": destino, "evidenciaMfa": evidencia(n, destino, m, k)}
    if q.get("cotizacionId"): cu["cotizacionId"] = q["cotizacionId"]
    return retirar(n, cu, k)


def filas():
    return c.uno("SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo LIKE 'RETIRO%'")


fondear("r1", "200.00"); fondear("r2", "200.00"); mal = 0
propia_sin_verificar = cuenta_nueva("r1")
ajena = cuenta_nueva("r2"); ok(http("POST", f"/cuentas-bancarias/{ajena}/verificacion-de-prueba", tok("r2"), idem=True), "verificar")
for que, destino in (("cuenta propia SIN verificar", propia_sin_verificar), ("cuenta verificada de OTRA persona", ajena)):
    a = saldo("r1"); n0 = filas(); r = intentar("r1", destino); b = saldo("r1")
    bien = 400 <= r.estado < 500 and a == b and filas() == n0; mal += not bien
    print(f"{'BIEN' if bien else 'MAL '} {que}: HTTP {r.estado} {r.get('codigo')}; saldo {a} -> {b}; transacciones de retiro {n0} -> {filas()}")
print(f"MAL: {mal}")
