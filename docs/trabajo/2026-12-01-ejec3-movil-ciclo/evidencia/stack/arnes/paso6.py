# Paso 6 (EJEC-3x2), alrededor del registro HECHO POR LA UI: LIMITE real = la misma cuenta registrada otra vez (idempotente, esNueva=false)
# y la base (solo lectura): la fila de la cuenta, sin el numero en claro. Reusa scripts/ciclo_central_recorrido.py sin modificarlo.
import importlib.util, json, pathlib
spec = importlib.util.spec_from_file_location("cc", "/home/user/PasanakuBackend/scripts/ciclo_central_recorrido.py")
cc = importlib.util.module_from_spec(spec); spec.loader.exec_module(cc)
SEC = pathlib.Path("/tmp/claude-0/arnes/sec"); cc.B = cc.Bitacora(SEC / "bitacora-paso6.txt")
sec = json.loads((SEC / "persona.json").read_text()); prep = cc.preparar()
cta = json.loads((SEC / "cuenta.json").read_text())
tk, _ = cc.ingresar("+591" + sec["cel"], prep["clave"], prep["huella"], etiqueta="sesion organizadora")
c = {"tipoCuenta": "AHORRO", "entidadFinanciera": "Banco de prueba", "numeroCuenta": "10000048217",
     "titularNombre": (SEC / "nombre_org.txt").read_text().strip(), "titularDocumento": (SEC / "doc_org.txt").read_text().strip(), "moneda": "BOB"}
r = cc.http("POST", "/cuentas-bancarias", token=tk, idem=True, cuerpo=c, etiqueta="LIMITE la misma cuenta otra vez")
print(f"LIMITE misma cuenta otra vez: {r.estado} mismo cuentaId={r.get('cuentaId') == cta['cuentaId']} esNueva={r.get('esNueva')} estado={r.get('estado')}")
tk2, _ = cc.ingresar("+591" + sec["participantes"][0]["cel"], prep["clave"], prep["huella"], etiqueta="sesion otra integrante")
r2 = cc.http("GET", f"/cuentas-bancarias/{cta['cuentaId']}/disponibilidad", token=tk2, etiqueta="INVALIDO disponibilidad de la cuenta ajena")
print(f"INVALIDO otra persona lee la disponibilidad de esta cuenta: {r2.estado} {r2.get('codigo')}")
cols = [x[0] for x in cc.sql("SELECT column_name FROM information_schema.columns WHERE table_schema='entregas' AND table_name='cuenta_bancaria_beneficiario' ORDER BY ordinal_position")]
print("columnas entregas.cuenta_destino:", ", ".join(cols))
print("filas de la persona:", cc.sql(f"SELECT estado, left(numero_cuenta_enmascarado, 0) || right(numero_cuenta_enmascarado, 4), es_principal FROM entregas.cuenta_bancaria_beneficiario WHERE id = '{cta['cuentaId']}'"))
print("¿el numero en claro aparece en alguna columna de texto de la fila?:", cc.uno(f"SELECT count(*) FROM entregas.cuenta_bancaria_beneficiario t WHERE id = '{cta['cuentaId']}' AND t::text LIKE '%10000048217%'"))
