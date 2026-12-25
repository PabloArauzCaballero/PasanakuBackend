"""R8-22 · prueba sin stack de espejo_exacto() del guion: el chequeo de la reversa acepta SOLO el espejo exacto.

`sql` se reemplaza por un doble que devuelve las lineas (asiento, cuenta, moneda, debe, haber) de cada glosa. Los casos
salen de v4-reversa-mayor.txt (REV-8, cuarta pasada): el espejo real, y lo que el chequeo viejo (cualquier asiento que
cuadre) dejaba pasar."""
import importlib.util, pathlib, sys
spec = importlib.util.spec_from_file_location("recorrido", pathlib.Path("scripts/ciclo_central_recorrido.py"))
r = importlib.util.module_from_spec(spec); spec.loader.exec_module(r)

ORIG = [["a26", "2.1.01", "BOB", "100.00", "0.00"], ["a26", "2.1.02", "BOB", "0.00", "100.00"]]
CASOS = {
    "correcto: espejo exacto (v4)": ([["a32", "2.1.01", "BOB", "0.00", "100.00"], ["a32", "2.1.02", "BOB", "100.00", "0.00"]], True),
    "invalido: cuadra pero otro importe": ([["a32", "2.1.01", "BOB", "0.00", "90.00"], ["a32", "2.1.02", "BOB", "90.00", "0.00"]], False),
    "invalido: cuadra pero otras cuentas": ([["a32", "1.1.01", "BOB", "0.00", "100.00"], ["a32", "2.1.02", "BOB", "100.00", "0.00"]], False),
    "invalido: cuadra pero mismo sentido (duplica)": ([["a32", "2.1.01", "BOB", "100.00", "0.00"], ["a32", "2.1.02", "BOB", "0.00", "100.00"]], False),
    "limite: dos contra-asientos que suman el espejo": ([["a32", "2.1.01", "BOB", "0.00", "50.00"], ["a32", "2.1.02", "BOB", "50.00", "0.00"],
                                                        ["a33", "2.1.01", "BOB", "0.00", "50.00"], ["a33", "2.1.02", "BOB", "50.00", "0.00"]], False),
    "limite: sin contra-asiento": ([], False),
}
fallas = 0
for nombre, (rev, esperado) in CASOS.items():
    r.sql = lambda q, rev=rev: ORIG if "Aporte cobrado" in q else rev
    ok, detalle = r.espejo_exacto("tx")
    veredicto = "PASS" if ok == esperado else "FAIL"
    fallas += veredicto == "FAIL"
    print(f"{veredicto} · {nombre}: espejo_exacto={ok} (esperado {esperado}) · {detalle}")
print("FALLAS:", fallas)
sys.exit(1 if fallas else 0)
