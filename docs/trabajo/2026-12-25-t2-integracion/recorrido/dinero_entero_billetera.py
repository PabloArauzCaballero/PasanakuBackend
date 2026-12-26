#!/usr/bin/env python3
"""T2 · el dinero entero, parte 1: carga, compra con entrega y retiro; CADA pedido se manda dos veces, igual.   dinero_entero_billetera.py <TMP>   (stack con `recorridos_t2.py <TMP> d e` ya corrido)"""
import pathlib, sys
sys.argv = sys.argv[:2]; _f = pathlib.Path(__file__).with_name("dinero_p1.py"); _t = _f.read_text(); exec(compile(_t[:_t.index("\nfor n in PEDIDAS:")].replace("__file__", repr(str(_f))), str(_f), "exec"), globals())
desde = c.uno("SELECT extract(epoch FROM now())"); mal = []; import secrets; s, suc = E["socio"]["id"], E["socio"]["suc"][0]
neg = lambda: D(c.uno(f"SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id='{s}'")); cuantas = lambda t, w: int(c.uno(f"SELECT count(*) FROM {t} WHERE {w}")); mio = f"cuenta_billetera_id='{CTA('ana')}'"
def paso(q, bien, d): print(f"==> {q}: {'PASS' if bien else 'FAIL'} — {d}", flush=True); bien or mal.append(q)
def dos(f): a = f(); b = f(); return a, b
enfriamiento_sintetico()   # el retiro va con un importe distinto en cada corrida: el producto frena otro igual (AP-CU11-25)
a0, n0, k = saldo("ana"), cuantas("nucleo_financiero.orden_recarga", mio), nueva(); x, y = dos(lambda: pedir_carga("ana", "300.00", k)); o = ok(x, "pedir carga")["ordenRecargaId"]; k2 = nueva(); z, w = dos(lambda: pagar_carga("ana", o, k2)); v = pagar_carga("ana", o); a1 = saldo("ana"); n1 = cuantas("nucleo_financiero.orden_recarga", mio)
paso("1 carga", y.get("ordenRecargaId") == o and n1 - n0 == 1 and D(a1[0]) - D(a0[0]) == 300 and a1[1] == a0[1], f"pedir {ver(x)}, igual {ver(y)}, ordenes +{n1 - n0}; el banco avisa {ver(z)}, igual {ver(w)}, con otra clave {ver(v)}; saldo {a0} -> {a1}, esperado +300.00")
g0 = neg(); C0 = cuantas("publicidad.compra_a_aliado", "true"); k, ev = pedido_de_compra(suc); x, y = dos(lambda: comprar(suc, clave=k, ev=ev)); i = ok(x, "comprar")["compraId"]; m = saldo("ana"); cod = ok(http("POST", f"/publicidad/compras/{i}/codigo-de-entrega", tok("ana")), "codigo")["codigo"]; ke = nueva()
z, w = dos(lambda: http("POST", f"/socios/{s}/ventas/{i}/entrega", tok("dueno"), {"codigo": cod}, idem=ke)); est = c.esperar(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{i}'", lambda q: q == "PAGADA", 60); v = http("POST", f"/socios/{s}/ventas/{i}/entrega", tok("dueno"), {"codigo": cod}, idem=True); time.sleep(5); a2 = saldo("ana"); g1 = neg(); C1 = cuantas("publicidad.compra_a_aliado", "true")
paso("2 compra con entrega", y.get("compraId") == i and C1 - C0 == 1 and est == "PAGADA" and D(a1[0]) - D(a2[0]) == 80 and a2[1] == a1[1] and 0 < g1 - g0 <= 80, f"comprar {ver(x)}, igual {ver(y)}, compras +{C1 - C0}, apartado {m}; entregar {ver(z)}, igual {ver(w)}, con otra clave {ver(v)}; queda {est}; saldo {a1} -> {a2}, esperado -80.00; el negocio +{g1 - g0}")
sale = str(D(20) + D(secrets.randbelow(3000)) / 100); n0 = retiros_de("ana"); cu, k, costo = armar_retiro("ana", sale); x, y = dos(lambda: retirar("ana", cu, k)); o = ok(x, "retirar")["ordenRetiroId"]; m = saldo("ana"); z, w = dos(lambda: desembolsar("ana", o)); a3 = saldo("ana"); n1 = retiros_de("ana")
paso("3 retiro", y.get("ordenRetiroId") == o and n1 - n0 == 1 and D(a2[0]) - D(a3[0]) == D(sale) and a3[1] == a2[1], f"pedir {ver(x)}, igual {ver(y)}, ordenes +{n1 - n0}, apartado {m}; el banco paga {ver(z)}, otra vez {ver(w)}; saldo {a2} -> {a3}, esperado -{sale}")
try: paso("4 libro", True, cuadre(desde))
except Corte as x: paso("4 libro", False, str(x))
print("RESULTADO:", "FALLA " + str(mal) if mal else "PASA"); sys.exit(bool(mal))
