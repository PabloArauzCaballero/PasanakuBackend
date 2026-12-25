# Resultado por celda contra `dev` d3d7f9ca5

17 servicios reales, PostgreSQL, Kafka, Kong y NGINX. El almacén de archivos y el buzón de correo son dobles. Datos sintéticos.
Los pasos y las salidas no se publican: los tienen la orquestadora y las dueñas.

| Celda | Resultado | Control que falta |
|---|---|---|
| D1-P y D1-L · recarga repetida, ajena y montos límite | PASS | — |
| D4-P · sobregiro simultáneo, doble toque, cruzadas, cuenta ajena | PASS | — |
| D4-P · núcleo muerto a mitad de los envíos | PASS: cada operación ocurrió una vez | — |
| D4-P · Kafka, Redis, tarifas, identidad, grupos y base en pausa | PASS en la plata | Decir «no se pudo comprobar» cuando no se pudo consultar el destino |
| D4-L · montos y textos límite | FAIL | Rechazar una transferencia a la propia cuenta; mensaje propio para importe cero |
| D10-P · rutas de operador con permiso de participante | PASS | — |
| D13-P · lecturas de una billetera ajena | PASS | — |
| O1-L · datos límite del alta | FAIL | Validación de los datos del alta en el servidor |
| O1-P · altas iguales a la vez y código de correo | PASS | — |
| O2-P · sesión cerrada, token alterado, refresco reusado, cuenta que no existe | PASS | — |
| O2-P · claves malas repetidas | FAIL | Que el freno no alcance a la titular |
| O3-F · recuperar la clave de una persona | FAIL | La función no existe |
| Entrada tras reiniciar núcleo | FAIL en 3 de 4 | Que la entrada lo vuelva a encontrar en segundos y no en 50 |
| Cuadre final | PASS: 0 asientos descuadrados, 0 billeteras de personas en negativo | — |

## Grupo y cuota (ejecutado contra `dev`)

| Celda | Resultado | Control que falta |
|---|---|---|
| Ciclo completo: alta, grupo, cuota, sorteo, entrega, reversa, 2.º período, traza | PASS; mayor = contrato = pozo = 300,00 | — |
| O6-P · inicio simultáneo, iniciar sin ser organizador, grupo ajeno | PASS: un solo inicio, el resto 422 | — |
| D6-P · cuota pagada 8 veces a la vez | PASS: una sola, con su asiento | — |
| D6-P · cuota con núcleo caído y reintento con la misma clave | PASS: una sola cuota, saldo bajó 100 | — |
| Pagar la cuota ajena | PASS: 422 | — |
| D6-L · pagar una cuota de 100,00 con saldo de 99,99 | A CONFIRMAR (dueña de `aportes`): responde 201 «pagado», pero la cuota queda PENDIENTE y el saldo no baja. **No hay pérdida ni descuadre**; el mayor cuadra y ninguna billetera de persona queda negativa. Respuesta engañosa | Que el saldo insuficiente dé un rechazo claro, no un 201 |

**Cuadre final, tras todas las pruebas de A1:** 0 asientos descuadrados, 0 billeteras de personas en negativo.
