"""H3.S6.M1 · CU-12: transferencia entre participantes por alias, repetida con la misma clave + negativos."""
import uuid
from campania_lib import llamar, login, sql

saldo = lambda n: sql(f"select saldo_disponible from nucleo_financiero.cuenta_billetera where numero_cuenta='{n}'")
C1 = sql("select id from nucleo_financiero.cuenta_billetera where numero_cuenta='BOB-0000001'")
C2 = sql("select id from nucleo_financiero.cuenta_billetera where numero_cuenta='BOB-0000002'")
t1, t2 = login("USR1"), login("USR2")
print("saldos antes: USR1", saldo("BOB-0000001"), "USR2", saldo("BOB-0000002"))
print("-- resolver alias de un compañero de grupo (D1)")
llamar("GET", "/grupos/participantes/alias/Juan", t1)
K = str(uuid.uuid4())
cuerpo = {"cuentaOrigenId": C1, "destino": {"tipo": "ALIAS", "valor": "Juan"}, "monto": {"monto": "25.00", "moneda": "BOB"}, "concepto": "Campania CU-12 sintetica"}
e1, r1 = llamar("POST", "/billetera/transferencias", t1, idem=K, cuerpo=cuerpo); print("   respuesta 1:", r1)
e2, r2 = llamar("POST", "/billetera/transferencias", t1, idem=K, cuerpo=cuerpo); print("   respuesta 2 (misma clave):", r2)
print("saldos despues: USR1", saldo("BOB-0000001"), "USR2", saldo("BOB-0000002"))
tx = r1["transaccionId"]
print("SQL transacciones por la clave (debe ser 1):", sql(f"select count(*) from nucleo_financiero.transaccion_billetera where clave_idempotencia='{K}'"))
print("SQL patas del libro:", sql(f"select sentido||' '||monto||' -> saldo '||saldo_disponible_posterior from nucleo_financiero.movimiento_billetera where transaccion_id='{tx}' order by orden").replace("\n", " ; "))
print("SQL cuadre del libro de billetera (D=C):", sql(f"select sum(monto) filter (where sentido='DEBITO')||' = '||sum(monto) filter (where sentido='CREDITO') from nucleo_financiero.movimiento_billetera where transaccion_id='{tx}'"))
print("SQL asiento contable enlazado:", sql(f"select coalesce(asiento_contable_id::text,'NULL') from nucleo_financiero.transaccion_billetera where id='{tx}'"))
print("SQL cuadre global del mayor:", sql("select sum(debe)||' = '||sum(haber)||' cuadra='||(sum(debe)=sum(haber)) from nucleo_financiero.movimiento_contable"))
print("-- negativo: USR2 transfiere desde la cuenta de USR1 (objeto ajeno)")
llamar("POST", "/billetera/transferencias", t2, idem=True, cuerpo={**cuerpo, "monto": {"monto": "1.00", "moneda": "BOB"}})
print("-- negativo: saldo insuficiente")
llamar("POST", "/billetera/transferencias", t1, idem=True, cuerpo={**cuerpo, "monto": {"monto": "9999999.00", "moneda": "BOB"}})
print("-- negativo: alias inexistente")
llamar("POST", "/billetera/transferencias", t1, idem=True, cuerpo={**cuerpo, "destino": {"tipo": "ALIAS", "valor": "NoExiste"}})
