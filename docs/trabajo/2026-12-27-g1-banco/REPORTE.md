# Banco: entregas devueltas, cuentas por verificar y a quién se transfiere — reporte

> **AVANCE: 3 / 3 — 100 % del código de las tres piezas.** Falta la revisión de otra persona, unir con las ramas que comparten números de
> contrato y las decisiones del final. No se desplegó ni se encendió nada: el proveedor bancario sigue apagado.

Rama `claude/f1-g1-banco-20261227`, con `dev` en `4d162bbba` ya unido.

## Qué quedó

| Pieza | Commits | Qué hace |
|---|---|---|
| 1 · entrega devuelta (#1064, #1078) | `01bce18c2`, `a2f9e9809`, `cb89a2301`, `51fcd2453`, `a9ba9d17f`, `4ea80053f` | La orden queda devuelta, la entrega vuelve a estar por pagar, sale el contra-asiento y el turno se reabre |
| 2 · cuentas por verificar (#1086) | `11a30df80`, `d6f602621`, `4ea80053f` | La lista del operador, la que más espera primero; al elegir una, el foco va al título |
| 3 · a quién se transfiere (#1138) | `494f8ccfa`, `d34f43972`, `10764bb6f` | Con dos personas del mismo nombre se elige de la lista del grupo y se ve el nombre y el grupo antes de confirmar |

De #1138 ya estaban en `dev` la búsqueda por nombre visible y el código `AP-CU12-20` en `grupos`; se sumó el resto. No se tocaron #1181,
#1185 ni #1119.

## Dinero

- Importes `Dinero`/`numeric` con moneda. Los asientos solo se agregan: una devolución es un contra-asiento.
- El contra-asiento se anota como devolución de su movimiento en la misma transacción (R-BIL-51). CU-14 rechaza después ese movimiento
  (`AP-CU14-01`), y una entrega ya devuelta por otra vía no se devuelve otra vez.
- La orden se libera solo cuando cada pago hecho o posible tiene su devolución (R-DES-10). La cuenta es
  `máximo(hechos + posibles − devoluciones, 0) + pagos de otro importe sin cerrar`, escrita una vez en la base; el servicio la llama.

| Caso | Prueba |
|---|---|
| La misma devolución dos veces | `CU24EntregaDevueltaKafkaTest`, `CU28DevolucionDelBancoTest` |
| Devolución antes de la confirmación, y las dos a la vez | `CU28DevolucionConIntentosTest`, `CU24EntregaDevueltaKafkaTest` |
| Devolución de otro importe | `CU28DevolucionDelBancoTest`, `CU28PagoDeOtroImporteTest` |
| Saldo ya gastado | `CU24EntregaDevueltaEnBilleteraTest`: no queda a medias (`AP-CU12-01`) |
| 0, 1 y 2 pagos × 0, 1 y 2 devoluciones × intento sin desenlace × orden de llegada | `CU28CadaPagoConSuDevolucionTest`, 36 casos |
| Pago de otro importe × 0, 1 y 2 devoluciones; repetida; de otra orden | `CU28PagoDeOtroImporteTest`, 14 casos |
| Avisos repetidos o en otro orden entre servicios | `CU24EntregaDevueltaKafkaTest` (Kafka real) y las del turno en `grupos` |

## Pruebas

Última corrida de cada módulo, sin fallos ni omitidas. PostgreSQL y rol de servicio reales; Kafka real en la unión con el mayor.

| Módulo | Unidad | Web | Contrato | Integración |
|---|---|---|---|---|
| entregas | 115 | 132 | 12 | 317 (CU-28, CU-18, CU-133); CU-28 otra vez tras el último cambio: 196 |
| nucleo-financiero | 301 | 246 | 30 | 522 (CU-12, CU-14, CU-24, CU-215) |
| grupos | 161 | 265 | 13 | 90 (turno, CU-65, compañero, detalle); 53 tras el último cambio |
| notificaciones | 217 | 109 | 1 | 152 (CU-80 y movimientos) |

Además: backoffice, cuentas destino, 36; `packages/simulado`, 820. No se corrieron las suites de integración completas de cada módulo,
solo lo tocado.

Pruebas que fallan sin el cambio: 7 de 21 de la devolución con otros intentos; 8 de CU-24 y CU-215 sin la anotación; 28 de 36 de la
tabla antes de la regla única; 6 de 14 del pago de otro importe antes de separarlo; la del foco en el backoffice.

`scripts/regenerar.sh --rapido` al día, esquema aplicado dos veces sin error y los 17 `scripts/verificar_*.py` en verde.

**Sin comprobar:** no hay Flutter en este entorno, así que la línea de la app (`AP-CU12-20` como rechazo definitivo) no se compiló ni se
probó. `typecheck` del backoffice da 33 errores, todos por el cliente de `publicidad`, que aquí no se generó. Sin capturas de pantalla.

## Base y contratos

- `orden_desembolso`: `devuelta_en`, `devolucion_ref` (única), `motivo_devolucion` y estado `DEVUELTA_POR_BANCO`. `turno`: `devuelto_en`.
  `cuenta_bancaria_beneficiario`: `en_espera_desde` e índice de la cola. Función `fn_des_pagos_sin_devolver` y su disparador.
- `entregas` 6.5.0 (`listarCuentasPorVerificar`), `grupos` 3.14.0 (`identificarCompanero`, `participanteId`), `nucleo-financiero` 3.49.0
  (destino `PARTICIPANTE`, `nombreEnElGrupo`, `grupoNombre`). Todos compatibles, sin campos obligatorios nuevos.
- `nucleo-financiero` 3.48.0 ya lo usa `claude/f1-g2-tarifas-20261227`: por eso esta va en 3.49.0.
- Eventos nuevos: `entregas.entrega_reversada`, `entregas.turno_devuelto`, `entregas.desembolso_devuelto`.

## Orden de despliegue

1. Esquema y semillas (plantillas del aviso).
2. `despliegue/host/crear-topicos.sh`: toma los tres temas nuevos y sus colas muertas del código.
3. `notificaciones`, `nucleo-financiero` y `grupos`, en cualquier orden.
4. `entregas`, después de los tres.
5. Backoffice y app.

## Seguridad

- La lista exige sesión de operador con `VERIFICACION_RESOLVER`: número enmascarado, sin documento, y la lectura queda registrada. El titular
  no decide su cuenta.
- `identificarCompanero` usa el token de quien envía y su política de fila; ajena, retirada, inexistente y propia contestan lo mismo.
- Sin importes ni datos personales en bitácoras, direcciones ni en el aviso de la pantalla bloqueada.

## Decisiones pendientes

1. Quién ordena volver a pagar una entrega devuelta y con qué clave: la automática `desembolso-auto-<periodoId>` devuelve la orden anterior.
2. Devolución parcial: hoy no se aplica y queda para una persona.
3. Una pantalla para cerrar los casos por conciliar. Un pago de otro importe lo cierra solo una persona; después, el mismo aviso repetido
   por el banco completa la devolución si ya está cubierta.
4. Con dos pagos y una devolución la orden sigue `ACREDITADA`: la persona conserva uno.
5. Qué pasa con el turno si quien cobró se retiró antes de la devolución: hoy el turno sigue a su nombre.
6. El aviso del banco no dice qué pago devuelve. Se empareja por orden e importe; conviene pedirle esa referencia al proveedor.
7. Cómo unir con `claude/f1-cuentas-rechazadas-20261227`: está en el PLAN.
