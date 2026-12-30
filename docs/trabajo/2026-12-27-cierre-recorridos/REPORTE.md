> **AVANCE: 19 / 21 — 90,5 %.** De las 19, tres están hechas solo contra un doble: la integración real sigue pendiente.

# Reporte — Cierre de recorridos con todos los servicios juntos

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-recorridos-20261227` · Base: `dev` 84c61c883
- Peldaño: `TESTED` para el arreglo de tarifas; cada recorrido HECHO está `VERIFIED` contra el stack local con datos sintéticos.
- **Producción, TEST y servidor real: no se tocaron.** Sin PR.

## Después del primer cierre
- Doble factura (`57eb30c560`): emitir la factura de un mismo devengo toma un candado y la base admite una sola viva
  (R-TAR-09). `tarifas` 523 pruebas, 0 fallas; con los dos controles quitados salen 8 facturas donde va 1.
  Si ya hubiera duplicados, `aplicar.sql` se detiene sin tocar filas. No se corrieron las pruebas de `auditoria`
  tras regenerar su catálogo.
- `septima` (`cbd97b840f`) con el stack entero: cuota por banco y pago con saldo
  ([salida](evidencia/grupo-umbral-septima.txt)); billetera del fondo alimentada por un recargo pagado
  ([salida](evidencia/fondo-por-recargo.txt), con la cobertura escrita por SQL).
- Pactos de avisos ya definitivos ([salida](evidencia/pactos-avisos.txt)).
- Avisos de compra: «en confirmación», «confirmada» y «no realizada» ahora avisan a quien compró; un hecho
  desconocido va a la cola de fallos (`63c30e8a32`, [salida](evidencia/avisos-de-compra.txt)). Sin probar con el stack entero.
- R-TAR-09 (`0e8ea2a7c0`): el mensaje ya no manda anular con nota de crédito, que no anula. `aplicar.sql` dos veces, rc 0.
  **Propuesta, a decidir:** una operación «anular factura» con dos personas (una propone, otra aprueba), motivo,
  registro ante el SIN y bitácora; hoy ninguna ruta pasa una factura a `ANULADA`.
- Para la octava: retirar `CU21EmitirOrdenDeCobro` (sin llamador), con la prueba de que nada lo usa. No se hizo.
- Recibido al final y **no empezado** por el corte de las 00:30 UTC: retirar `CU21EmitirOrdenDeCobro` (no es un
  borrado simple: 8 archivos de prueba de `aportes` arman sus órdenes con esa clase, entre ellos los de CU-100),
  «anular factura» con dos personas, y traer `49d2a8dde1`, `46efe45ab4`, `2e294af43e`, `b9cf401a18`.
- Siguen sin poder probarse: `publicidad` no publica los eventos del reclamo (e4-app-marketplace H7.S1.M2,
  e5-soporte H7.S2.M5) y `GET /identidad/medidas-cuenta/mia` solo está en ramas de E17 (e4-cuenta-suspendida H1.S3.M3).
- Sin ejecutar: e18 H3.S2.M15 (sin el aviso de causa común en esta rama), s5 H1.S1.M3 (falla intermitente de CI).

## Las filas pedidas
| Origen | HECHO | Abiertas |
|---|---|---|
| a1-auditoria | H4.S2.M1, H4.S2.M2, H4.S3.M2, H4.S4.M6, H4.S4.M7 | H4.S3.M11 (A MEDIAS) |
| t2-integracion (recorridos) | H3.S3.M7, H3.S3.M8, H3.S5.M5 | H3.S5.M10 (A MEDIAS) |
| e4-reclamo-que-frena | H1.S2.M2 | — |
| e4-app-marketplace, e4-cuenta-suspendida, e5-soporte | — | H7.S1.M2, H1.S3.M3, H7.S2.M5 (no corrieron) |
| Filas viejas: tanda-tres, e11, e1-union | M4, M5 · S2.M3, S3.M1, S3.M2 · S1.M3 | e1-union S1.M4 (A MEDIAS) |
| Filas viejas: t2-integracion H1.S2.M4–M7, e5-corrida-chica | DESCARTADO: M4–M7 y M9 | M11 (A MEDIAS) |

## Falla encontrada y arreglada
Una comisión cobrada se seguía leyendo `DEVENGADO` (la fila del devengo es de solo agregar y el cobro queda en su cargo):
no se podía facturar (`AP-CU32-04`) ni devolver (`AP-CU33-03`). Arreglo en `DevengoRepositorio` con prueba en `CU31Test`
(roja antes), commit `ced60d636`. **Todavía no está en `dev`.**

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M2 | 18 contenedores sanos | arnés de d1-pases, `ejercicio.py` | `operaciones mal: 0` — [salida](evidencia/stack-junto.txt) |
| H1.S2.M1 | Retiro negado sin verificar o ajeno | `guiones/retiro_cuentas.py` | [salida](evidencia/retiro.txt) |
| H1.S2.M2 | Pagar a un negocio | recorridos de T2 | [salida](evidencia/pagar-negocio.txt) |
| H1.S2.M3 | Umbral de reporte por HTTP | `guiones/umbral_uif.py` | [salida](evidencia/umbral-uif.txt) |
| H1.S2.M5 | Devolución del fondo, apagada y encendida, sin duplicar | recorrido manual | [salida](evidencia/fondo-devuelto.txt) |
| H1.S2.M6 | Comisión devuelta entera y en dos partes; cuentas en 0 | `guiones/comision_devuelta.py` | `MAL: 0` — [salida](evidencia/comision-devuelta.txt) |
| H1.S2.M7 | Sello de más de un año, cola muerta vacía | recorrido manual | [salida](evidencia/sello-mas-de-un-anio.txt) |
| H1.S2.M8 | La app ingresa y paga | `guiones/app_paga.js` | [salida](evidencia/app-contra-stack.txt) |
| H1.S2.M9 | Adjuntos del chat | recorrido `adj` | [salida](evidencia/recorridos-base.txt) |
| H1.S2.M13 | Reclamo con la cuenta real | `recorridos.py reclamos` | 10 PASS — [salida](evidencia/reclamo-que-frena.txt) |
| H2.S1.M1–M5 | Filas viejas revisadas | `gh api`, `merge-base` | [salida](evidencia/filas-viejas.txt) |

| H1.S2.M11 (**contra un doble**) | Reclamo de entrega en la app | `flutter test test/alianzas/reclamo_test.dart` | 14 PASS — [salida](evidencia/dobles.txt) |
| H1.S2.M12 (**contra un doble**) | Cuenta suspendida en la app | `flutter test test/cuenta_suspendida/…` | 16 PASS — [salida](evidencia/dobles.txt) |
| H1.S2.M14 (**contra un doble**) | Reclamo en soporte, con eventos simulados | `integrationTest --tests '*CU162*'` | 11 PASS — [salida](evidencia/dobles.txt) |

## A medias
### H1.S2.M4 — Ciclo de grupo con QR externo (a1 H4.S3.M11)
- Qué anda: el umbral registra al sumar (aporte + transferencia) y la primera entrega paga el pozo entero, sin deducciones; el mayor cuadra ([salida](evidencia/grupo-umbral.txt)).
- Qué no anda: la cuota por QR externo no se puede iniciar: en `dev` ninguna ruta ni consumidor llama a la emisión de la orden de cobro.
- Qué falta exactamente: publicar esa emisión y repetir el guion; el segundo turno quedó programado sin correr.
- Dónde quedó: `guiones/grupo_umbral.py`.

### H1.S2.M10 — Matriz de lo mostrado (t2 H3.S5.M10)
- Qué anda: la matriz existe (versión 8).
- Qué no anda: quedan filas de dinero e identidad con «sin probar», casi todas de pantalla.
- Qué falta exactamente: mostrar en pantalla las filas que nombra el plan de origen y actualizar la matriz.
- Dónde quedó: `origin/claude/t2-integracion-20261225`; no se editó.

### Filas viejas abiertas
- e1-union H1.S1.M4: anda la unión en `dev` (#1210); no está escrito el visto de los revisores R1 y R7; falta que lo dejen; no hay código pendiente.
- e5-corrida-chica H1.S1.M11: andan las corridas E2E; ninguna afirma que la fuente sea DejaVu Sans; falta esa aserción en CI; no se tocó código.

## Pendiente
Ninguna microtarea de este plan. Siguen abiertas **en su plan de origen**, por faltar en `dev` la pieza real:
| Fila de origen | Qué la destraba |
|---|---|
| e4-app-marketplace H7.S1.M2 | contrato de CU-162 en `dev` y recorrido con el servidor |
| e4-cuenta-suspendida H1.S3.M3 | E17 y E1 en `dev`; el plan está en otra rama y no se editó |
| e5-soporte H7.S2.M5 | eventos de E3 y congelación de E11, con el dinero |

## Evidencia
Índice en `evidencia/`, enlazado arriba. Las comisiones cumplen 91.6 en `comision-devuelta.txt` (asientos, repetición sin duplicar, saldo por cuenta, reversa); redondeo: sin división en estos importes.
```text
./gradlew :servicios:tarifas:test :…:integrationTest :…:webTest :…:contractTest  → 518 pruebas, 0 fallos, 0 saltadas
./gradlew :servicios:tarifas:spotlessApply :servicios:tarifas:spotlessCheck      → rc=0
```
- Capturas: ninguna versionada; las de la app se miraron en la sesión.

## No cubierto
- No se ensayó el pase entre dos versiones: solo `dev`.
- App: un solo tamaño (390×844), tema claro, web. Sin Android, iOS, tablet, escritorio ni doble toque.
- La regresión de tarifas corrió; la de los demás servicios no (no se tocaron).

## Desvíos del plan
- `despliegue/ensayos/integracion/{mundo,acciones,lib,h14}.py`: el arnés estaba viejo; se le dio semilla TOTP real, se quitó la capacidad de respaldo retirada, el incumplimiento lo declara el actor de garantía y el paso del tiempo se simula envejeciendo filas sintéticas.
- Precondiciones **sintéticas** sembradas en la base descartable donde `dev` no tiene ruta: datos de facturación, fondos de garantía y su billetera, límites y nivel de diligencia de algunas cuentas, un asiento con fecha de más de un año, conceptos de comisión.
- Interruptores de prueba encendidos en el stack local (consumo de asientos, sello, tope de piloto ampliado, segundo factor de cuenta destino apagado).
- El arreglo de tarifas no estaba en el plan inicial.

## Riesgos residuales
- Hasta que `ced60d636` llegue a `dev`, lo cobrado no se factura ni se devuelve.
- La devolución del fondo sale de la billetera del fondo del grupo; conviene confirmar que los aportes al fondo también la alimentan.
- Al pagar con saldo, la app habla de «la pasarela» aunque se acredita al instante.

## Decisiones y ambigüedades
- Ambigüedades: ninguna. Decisión: las filas que piden la pieza real no se cerraron contra un doble.

## Actualización 2026-12-30 (recorridos2)
H1.S2.M10 A MEDIAS, quedan tres casillas. Las secciones de arriba son del cierre anterior.
