# Evidencia — P1 dinero (vuelta adelantada)

- Banco: `dev 6bbe43ddd` + pila aprobada (#993 95a4a1553 → #1053 386df0122 → #1007 2bbc3f7f8), worktree `wip/a1-banco-p1-20261225` HEAD 530069f8f.
- Stack real local (17 servicios + Kong + NGINX), entrada `http://127.0.0.1/api/v1`, rol real, datos sintéticos.
- Lote de A1 (acordado con T2): **retirar, pagar a negocio, pagar cuota, umbral acumulado**. T2: cargar, transferir, pagar QR.
- Peldaño (regla 30): **TESTED/VERIFIED** donde se ejercitó el camino real y se pegó la salida; lo no ejercitado se declara abajo.

## Pagar cuota (CU-21, `pago-con-saldo`) — comportamiento CORRECTO

Ejecutado (`cuota.log`). El producto se comporta bien; los dos `FAIL` del guion fueron **falsos negativos de timing** de la aserción (leí el saldo por API antes de que convergiera: consistencia eventual del saldo tras el pago). Confirmado por SQL posterior: `ana=0,00 beto=0,00 caro=100,00`, las tres cuotas `PAGADO`, cuadre del mayor `0 descuadrados, 0 billeteras en negativo`.

- **Idempotencia**: 8 toques con la misma clave → **un solo pago** (mismo `pagoId`); 2 claves distintas concurrentes sobre la misma cuota → `201` + `422 AP-CU21-01` «ya pagada». Nunca se cobra dos veces.
- **Límite del centavo** (saldo = cuota − 0,01): `422 AP-CU21-03`, cuota sigue `PENDIENTE`. **Un hallazgo previo mío («1 centavo da 201 pagado sin pagar») queda RETRACTADO: era falso.**
- **Inválidos**: cliente dicta monto/canal → `400 AP-VAL-02`; ruta retirada `/pagos` → `410 AP-CU21-11`; sin clave de idempotencia → `400 AP-VAL-02`; pagar la cuota de otro → `422 AP-CU21-06`.
- **Nota de UX (bajo daño)**: `GET /billetera/{cta}/saldo` devuelve el saldo sin descontar unos instantes después de pagar (consistencia eventual). El libro es correcto y converge. Si la app muestra ese saldo viejo sin un «procesando», es un detalle de UX (regla 98.4), no pérdida de dinero.

## Retiro (CU-11, `/billetera/retiros`) — parcial

Ejecutado (`retiro.log`). El **FELIZ y la idempotencia en vuelo exigen evidencia step-up** (JWT firmado por `identidad`, un solo uso, ligado a cuenta+destino+monto): eso lo cubre T2 con `CU11…Test`. A1 verificó cotización y controles negativos:

- **Cotización de retiro de 100,00**: `comision=0,00`, `costoTotal=0,00`, `gratuita=true`. **Hallazgo (dueño: tarifas / E1)**: el retiro no cobra comisión. Coincide con la pista de T2: la rama no trae el arreglo que alinea el concepto de tarifa del retiro, así que el cálculo cae en «gratuita». No ejecutado en runtime el impacto end-to-end (falta el feliz con step-up).
- **Retiro sin cuenta de cobro registrada**: `422 AP-CU11-04` «Registra tu cuenta de cobro en el perfil para poder retirar», **saldo intacto**. El control valida la cuenta de destino antes del MFA.
- Cuadre del mayor `0 / 0` en todos los intentos.

## Umbral acumulado (prioridad) — confirmado, fuera del repo

Confirmado por HTTP (recarga por operación y por acumulado de ventana → rechazo limpio al crear la orden, sin plata a medias; transferencia → pide step-up, saldo intacto). **El detalle y un hallazgo de control por nivel de debida diligencia se enviaron a la orquestadora y a E18** (pedido expreso de no versionarlo en el repo).

## No cubierto / pendiente

- **Pagar a negocio (compra CU-139)**: `POST /publicidad/compras` pide `publicacionId` de una oferta de tienda; **no hay publicaciones sembradas** (0) y el stack no trae un aliado con catálogo. Armar el lado del aliado (negocio + publicación) es un cableado aparte. Contrato nombrado (entrada `publicacionId`+`cuentaBilleteraId`+`montoEsperado`; estados `RETENIDA→ENTREGA_CONFIRMADA→PAGADA→LIBERADA`; tope por concepto `TRANSFERENCIA`). Coordinado con T2 (tiene `CU139CompraRolRealTest`). **No ejecutado por presupuesto de esta vuelta adelantada.**
- **Retiro feliz + idempotencia en vuelo** (incl. repetir con orden `EN_PROCESO`, que T2 reportó como `500 AP-INT-01`): dependen del step-up; los cubre T2/CU11.
- **Retiro a cuenta sin verificar / a nombre de otra persona**: quedaron sin ejecutar (la fuente del número de documento del usuario no es `identidad.usuario`; está en el expediente KYC). Pendiente de re-ejercitar.
- **Umbral en cuota/compra/retiro**: la cuota real (100) no cruza el tope `APORTE` (1000); compra/retiro se cubren al cablear esas celdas.
