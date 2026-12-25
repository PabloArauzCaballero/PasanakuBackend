# Plan — El retiro de un negocio se despacha solo y Tesorería ve lo que espera

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: condición 84 (`…-h26`) · Origen: condición 133
- Resultado observable: un retiro de un negocio sale con las mismas reglas que el de una persona, y Tesorería ve cada retiro sin terminar con su antigüedad.
- Kill-test: un retiro de un negocio AUTORIZADO sigue igual después de que corre el despacho.

## Hallazgos
- `ColaDeRetirosRepositorio` deja afuera a los negocios a propósito («tiene su propia bandera»), y ningún otro proceso los toma.
- El despacho en sí (`RetirosConProveedor`) ya sirve para los dos: enfriamiento, encaje y freno se miran por orden.
- En TEST, `simularDesembolso` termina un retiro solo si la billetera es de quien lo pide: el de un negocio no termina nunca.
- No hay una lista de retiros sin terminar para operadores.

## Diseño
1. El despacho incluye a los negocios cuando sus retiros están habilitados (`SOCIOS_RETIROS_HABILITADOS`). Apagados, no sale nada nuevo.
2. `GET /contabilidad/retiros-pendientes` (AUDITORIA_LEER, como el resto de Tesorería): del más viejo al más nuevo, con horas de espera y sin nombres ni cuentas.
3. En ambientes de prueba, el ADMIN del negocio también puede terminar su retiro con `simularDesembolso`.
4. «En proceso» sale del estado que ya se informa: el texto es del portal (E9).

## Alcance
- IN: `nucleo-financiero` y su contrato. OUT: portal, backoffice (E6), proveedor real de pagos.
- Ambigüedades: ninguna.

## H1 — Ningún retiro queda olvidado
**CA:** Dado un retiro de un negocio autorizado, cuando corre el despacho, entonces sale con las mismas reglas que el de una persona. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — Los cambios
**CA:** apagada la bandera no sale ninguno. **DoD:** los de abajo. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Despachar los de negocio | Encendida sale; apagada, en enfriamiento o frenado, espera | `*CU149Despacho*` | TODO |
| H1.S1.M2 | La lista para Tesorería | Orden, antigüedad, páginas y 403 sin permiso | `*RetirosPendientes*` | TODO |
| H1.S1.M3 | Terminarlo en TEST | El ADMIN sí; otro rol u otro negocio, no; en producción no existe | `*CU149Despacho*` | TODO |
| H1.S1.M4 | Regresión | 0 fallas | cinco corredores y `testBarrido` | TODO |
