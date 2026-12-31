#!/usr/bin/env python3
"""Precondicion por API: proveedor con cuenta confirmada y una factura APROBADA por otra persona. Datos sinteticos.
El pago en si se hace despues desde la pantalla (pagar_proveedor.cjs). Deja el numero de factura en $CICLO_SECRETOS."""
import datetime, json, uuid
from comun import c, ver, cierto, fin

ops = json.loads((c.SECRETOS / "cargos.json").read_text())


def tok(alias):
    o = ops[alias]
    return c.ingresar(o["telefono"], o["clave"], "huella-recorrido-" + alias, semilla=o["semilla"], etiqueta=alias)[0]


A, B = tok("CONTABILIDAD"), tok("CONTABILIDAD#2")
hoy = datetime.date.today()
n = uuid.uuid4().int % 10**6
prov = ver("alta del proveedor", c.http("POST", "/erp/terceros", A, {"tipo": "PROVEEDOR", "razonSocial": f"Proveedor Sintetico {n}",
           "numeroDocumento": str(7_000_000 + n)}, idem=True), 201)
pid = prov.get("terceroId") or prov.get("terceroComercialId")
numero = str(2_000_000_000 + n)
cta = ver("cuenta propuesta", c.http("POST", f"/erp/terceros/{pid}/cuentas", A, {"entidadFinanciera": "Banco Sintetico", "tipoCuenta": "AHORRO",
          "numeroCuenta": numero, "moneda": "BOB", "motivo": "Alta sintetica de la cuenta"}, idem=True), 201)
ver("la confirma otra persona escribiendo el numero", c.http("POST", f"/erp/terceros/{pid}/cuentas/{cta.get('cuentaId')}/resolucion", B,
    {"resultado": "CONFIRMADA", "numeroCuenta": numero}, idem=True), 204)
gasto = c.uno("SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo='5.2.01'")
centro = c.uno("SELECT id FROM erp.centro_costo WHERE codigo='CC-OPERACIONES'")
fac = ver("factura registrada", c.http("POST", "/erp/facturas-de-proveedor", A, {"terceroComercialId": pid, "centroCostoId": centro,
          "numeroFactura": f"REC-{n}", "fechaEmision": str(hoy), "fechaVencimiento": str(hoy + datetime.timedelta(days=30)),
          "monto": "150.00", "moneda": "BOB", "cuentaGastoId": gasto}, idem=True), 201)
fid = fac.get("facturaProveedorId") or fac.get("facturaId")
ver("la aprueba otra persona", c.http("POST", f"/erp/facturas-de-proveedor/{fid}/aprobacion", B, idem=True), 200)
(c.SECRETOS / "factura.json").write_text(json.dumps({"numero": f"REC-{n}", "id": fid}))
fin()
