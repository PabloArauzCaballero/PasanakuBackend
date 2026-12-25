> **AVANCE: 14 / 15 — 93,3 %.**

# Reporte — El banco devuelve una entrega ya confirmada (condición 69)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h13`
- Peldaño de evidencia alcanzado: `VERIFIED` en `entregas`, `nucleo-financiero` y `notificaciones`. El turno en `grupos` no está en esta rama.

Si el banco devuelve la plata de un turno ya pagado, la entrega vuelve a estar por pagar, el libro recibe un contra-asiento, la plata vuelve a la billetera del grupo y la persona recibe un aviso
con el dato que tiene que corregir. Después se paga con otra orden.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El aviso firmado distingue pago de devolución | `ProveedorDeDesembolsoSimuladoTest` | PASS · `evidencia/suites.txt` |
| H1.S1.M2 | La base exige los datos de la devolución y admite otra orden | `CU28DevolucionDelBancoTest` | PASS |
| H1.S1.M3 | Orden, entrega, historial y eventos cambian una sola vez | la misma clase | PASS |
| H1.S1.M4 | Repetida, antes de la confirmación, simultánea, parcial o sobre una orden cerrada: nunca paga ni asienta dos veces | la misma y `CU28DevolucionConcurrenciaTest` | PASS |
| H1.S1.M5 | No se paga otra vez a la cuenta que el banco devolvió (`AP-CU28-25`) | la misma clase | PASS |
| H1.S1.M6 | Lo recibido y los indicadores bajan | pruebas de indicadores | PASS |
| H1.S1.M7 | Una base con una orden devuelta anterior se actualiza, y las semillas entran en una nueva | `aplicar.sql`, `sembrar_dev.sql`, `sembrar_volumen.sql` | PASS · `evidencia/base.txt` |
| H1.S2.M1 | Contra-asiento exacto, una vez; el pago nuevo se asienta | `CU24EntregaDevueltaEventosTest` | PASS |
| H1.S2.M2 | El pago nuevo que llega antes que la devolución no se toma por repetido | `CU24EntregaDevueltaEnBilleteraTest` | PASS |
| H1.S2.M3 | La devolución se lee aunque el pago nuevo se esté reintentando | núcleo apagado y vuelto a prender | FAIL antes, PASS después · `evidencia/recorrido-real.txt` |
| H1.S3.M1 | Un aviso por devolución, con qué corregir y sin datos de la cuenta | `CU80AvisoDeEntregaDevueltaTest` | PASS |
| H1.S3.M2 | El aviso sale sin prender nada | recorrido real | FAIL antes, PASS después |
| H1.S4.M2 | La plata vuelve a la billetera del grupo y el pago nuevo la saca otra vez | `CU24EntregaDevueltaEnBilleteraTest` y recorrido real | PASS |
| H1.S5.M1 | Suites completas de los tres servicios con cobertura, guardias y recorrido real | `evidencia/suites.txt` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S4.M1 | DESCARTADO acá | El turno en `grupos` lo hace E11 sobre #1048. Hasta entonces el turno sigue figurando cobrado. El evento `entregas.turno_devuelto` y su pacto ya están |

## Evidencia
```text
devolucion con firma mala 401
devolucion (200, '{"resultado":"PROCESADO","estadoDeLaOrden":"DEVUELTA_POR_BANCO"}')
  devuelta: entrega=AUTORIZADA · billetera=3025.00 · asientos=2
pago nuevo (200, '{"resultado":"PROCESADO","estadoDeLaOrden":"ACREDITADA"}')
  pagada otra vez: entrega=ENTREGADA · billetera=2025.00 · asientos=3
```
- Completa: `evidencia/recorrido-real.txt`, `evidencia/suites.txt`, `evidencia/base.txt`.
- Artifact de capturas: ninguno: sin cambio visual.

### Dinero (regla 91.6)
1. **Asientos** (código, debe, haber): pago 2.1.02 1000,00 / 1.1.01 1000,00; contra-asiento 1.1.01 1000,00 / 2.1.02 1000,00; pago nuevo, igual al primero. Suman 3000,00 y 3000,00.
2. **Idempotencia**: la devolución repetida no agrega asientos ni mueve la billetera; ocho a la vez dejan una sola.
3. **Cuadre**: la billetera del grupo va de 3025,00 a 2025,00, vuelve a 3025,00 y queda en 2025,00 con el pago nuevo. El neto del mayor por esa entrega acompaña cada paso.
4. **Reversa**: es el caso de este trabajo. Nada se edita: contra-asiento y movimiento inverso en la misma transacción.
5. **Redondeo**: no hay divisiones.

### Seguridad (regla 90.6)
- **Amenaza**: alguien inventa una devolución para que un turno se pague dos veces, o un aviso repetido devuelve plata dos veces.
- **Control**: la firma se verifica antes de leer el cuerpo; el importe tiene que ser el pagado; la referencia es única; en la base, una entrega no puede salir otra vez si la salida anterior no
  tiene contra-asiento (`tg_tx_una_salida_por_entrega`).
- **Prueba**: firma mala, 401 sin escribir nada; `laBaseLoSostiene` rechaza una segunda salida escrita por fuera del código.
- **Riesgo residual**: el proveedor real no existe. El formato de su aviso se revisa cuando haya uno.

### Entre servicios (regla 98.8)
- **Saltos**: el banco avisa a `entregas`; `entregas` publica; `nucleo-financiero`, `notificaciones` y `grupos` leen cada uno lo suyo.
- **Caída**: con núcleo apagado, `entregas` sigue. Al volver, núcleo aplica pago, devolución y pago nuevo; tardó unos 70 segundos, con el arranque incluido.
- **Mientras tanto**: la entrega ya figura por pagar y la billetera todavía no subió.

## No cubierto
- El turno en `grupos` y el recorrido con ese consumidor.
- La devolución de un proveedor real.
- El envío por correo o notificación al teléfono: en el recorrido el aviso quedó en la bandeja de la app.

## Desvíos del plan
- Las pruebas estaban en verde y el recorrido real mostró dos fallas. La devolución y el pago nuevo compartían hilo de lectura, así que el pago nuevo terminaba en la cola muerta. Y el aviso
  dependía de un oyente apagado en todos los entornos, que consulta direcciones que nadie construyó. Las dos quedaron corregidas y se repitió el recorrido.
- Las semillas de desarrollo y volumen creaban órdenes devueltas sin sus datos. Se corrigió su origen, y la regla nueva no revisa filas anteriores.
- El aviso ya no nombra el grupo ni el número de turno: `entregas` no conoce el nombre del grupo.

## Riesgos residuales
- **Al desplegar hay que correr `despliegue/host/crear-topicos.sh`**: hay tres temas nuevos y sus colas muertas. Sin ellos los eventos esperan y salen al crearlos.
- El aviso de cobro acreditado (`ENTREGA_ACREDITADA`) sigue apagado en todos los entornos por la misma razón. Es anterior a este trabajo y no se tocó.
- Si la entrega repuso el fondo de garantía y el fondo ya usó esa plata, la devolución no se aplica a medias: va a la cola muerta y la tiene que resolver una persona.
- `transparencia` publica una sola vez por entrega: el bloque del primer pago no se corrige solo cuando el banco devuelve.
- Una cobertura y una entrega comparten hilo de lectura. Si la entrega llega primero y falta esa cobertura, le puede pasar lo mismo que se corrigió acá. Avisado a E15.

## Decisiones y ambigüedades
- Emitir sola la orden nueva sigue pendiente de decisión: hoy la emite una persona.
- Una devolución parcial no mueve nada y abre una incidencia crítica. A confirmar con el dueño del producto.
- La devolución no deja expediente de reverso (`reverso_transaccion`), porque ese expediente exige una persona que autorice y acá el banco informa un hecho.
