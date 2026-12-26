> **AVANCE: 15 / 15 — 100 %.** Queda apagado hasta que Contabilidad diga las cuentas.

# Reporte — E11: cerrar una restitución pendiente (condición 200, CU-245)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h23`, sobre la 180 y la unión 8+9 (4452dfc2a). Sin PR.
- Peldaño de evidencia alcanzado: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1 | La base exige dos personas ajenas al caso, nunca más de lo que falta, y que lo resuelto no se edite ni se borre | `*CU245Rechazos*` | PASS |
| H1.S2 | Recuperar, acordar en pagos, asumir la pérdida y corregir, cada uno con su constancia; repetir o hacerlo seis veces a la vez deja un solo asiento | `*CU245CerrarRestitucion*` | PASS |
| H1.S2.M2 | Sin las cuentas de Contabilidad no se pide ningún acto, ni un acuerdo, y la lista lo dice | `*CU245Rechazos*` | PASS |
| H1.S3 | La alarma ALR-19 deja de sonar al cerrar y con un acuerdo al día, y vuelve si se atrasa. Los listados dicen «Restitución cerrada». Lo recuperado sale del indicador de lo cargado; lo asumido no | `*CU245*`, `*CU14Rev*`, `*Indicadores*` | PASS |
| H2.S1 | *Contabilidad → Devoluciones → Restituciones*: cuánto falta, cada paso y qué se puede hacer | 17 specs, accesibilidad y 33 recorridos en el navegador | PASS |
| H3.S1.M1 | Regresión | ver Evidencia | PASS, salvo lo que ya traía la base |

## A medias
Ninguna.

## Pendiente
Ninguno.

## Evidencia
```text
nucleo-financiero   integración 1202 · web 232 · contrato 23 · unitarias 202 · 0 fallos · cobertura cumplida
auditoria           integración 129 · web 101 · unitarias 118 · 0 fallos
mutaciones          9 de 9 detectadas
esquema             base nueva y base existente, dos vueltas: 0 diferencias
backoffice          2362 pasan, 1 falla (de la base)
```
- Detalle y asientos: `evidencia/verificacion.txt`.
- Artifact de capturas: ninguno todavía. Se miraron en local (360, 834 y 1440 px, claro y oscuro) y se adjuntan al PR.

### Dinero (91.6)
1. Asientos: en `evidencia/verificacion.txt`, con su suma.
2. Idempotencia: la misma clave devuelve el mismo pedido; autorizar dos veces deja un asiento y la segunda recibe `AP-CU245-02`.
3. Cuadre: lo que falta = lo reversado menos lo recuperado y lo asumido, calculado por `fn_bil_restitucion_pendiente`, la misma función en el servicio, los listados y la alarma.
4. Reversa: la corrección escribe el contra-asiento y vuelve a faltar lo mismo.
5. Redondeo: no hay divisiones. Las cuotas las escribe la persona y tienen que sumar al centavo.

### Seguridad (90.6)
- Amenaza: que una sola persona cierre una deuda, o que la cierre quien participó en el caso.
- Control: `CU245CerrarRestitucion` y, por si se escribe por fuera, `fn_bil_acto_de_restitucion`.
- Prueba: `CU245RechazosTest` y `RestitucionesWebTest`.
- Riesgo residual: dos personas de acuerdo entre sí. Queda quién fue cada una, con motivo, constancia y asiento.

## No cubierto
- Con las cuentas reales, que no existen todavía. Varios servicios juntos, humo y volumen.

## Desvíos del plan
- Un estado nuevo en el listado de reversos, `RESTITUCION_CERRADA`: seguir diciendo «ejecutado» habría sido falso, porque ese reverso nunca movió plata.
- Se corrigió `CUIndicadoresFinancierosTest`, que ya no podía pedir un reverso como titular de la operación.

## Riesgos residuales
- De la base 4452dfc2a, no de este cambio: dos archivos de `nucleo-financiero` pasan de 300 líneas, una ruta de avisos que ningún contrato publica (`tareas-por-rol.spec.ts`), dos rutas de ERP en `verificar_rutas_frontend.py`, y ALR-06 y ALR-07. Se vuelven a mirar al unir con la base definitiva.
- Cuando Contabilidad elija las cuentas hay que clasificarlas en el control de custodia (`CustodiaClasificadaTest` lo recuerda).

## Decisiones y ambigüedades
| Tema | Supuesto | Confirma |
|---|---|---|
| A1 · Cuentas de lo recuperado, de lo que se sigue debiendo y de la pérdida | Ninguno: `DECISION_REQUIRED`. Vacías, nada se puede registrar | Contabilidad, por escrito |
| A2 · Cómo cobra la persona a la que se le debía el reverso | Este caso no le acredita nada | Tesorería y Contabilidad |
| A3 · Quién participa en el caso | Quien pidió o autorizó el reverso, y quien tiene una billetera en la operación, propia, de su negocio o de su grupo | Usuario |
| A4 · Cuánto se tolera un atraso | Se elige en cada acuerdo, de 0 a 30 días | Usuario |
| Versión del contrato y números CU-245, R-BIL-58 y R-BIL-59 | Sin confirmar; el contrato sigue en 3.32.0 | F1 |

## Cómo seguir (PRODUCCIÓN, en pausa desde el 2026-12-26)
Todo lo de E11 que espera, en orden. Cada rama está subida; ninguna de estas tiene PR.
| Qué | Dónde | Qué falta |
|---|---|---|
| 150 y, atada, la 260 | `-h16`, b6313e3a0 | Unir a la base definitiva, sumar a `fn_ops_ordenes_sin_respuesta` las devoluciones atascadas tras 12 intentos, con prueba, y correr las de la 250 |
| 182 y después la 223 | `-h19`, 7b01e63e3 | Unir; prueba de repetir un pago propio; volver a avisar la mora cuando reaparece, sin duplicar expedientes |
| 180 | `-h20`, 43250719c | Unir con versiones nucleo-financiero 3.43.0 y aportes 4.11.0 |
| 200 | esta rama | Visto de R1 y de E6 (ALR-19); versión del contrato; cuentas de Contabilidad |
| Retiro del grupo | servidor de grupos y app | Que al confirmar viaje también el momento que la persona vio (AP-CU65-08 si cambió), y 0.00 con moneda si no había nada; que la pantalla final diga que ya no está en el grupo |
| 288 | servidor de grupos | «Bs 100,00» y «día» en el reglamento, solo en los nuevos: la firma va atada al texto. `miSolicitud` opcional en `DetalleEnlaceDelGrupo` |
| 254, freno por reclamo | `RetencionesVencidasRepositorio` | La misma condición en `siguientes`, `tomar` y `contar` |
| 225 | después de la última unión | `RetiroRepositorio.cicloDe` tiene que usar `GrupoEnMarcha.YA_EMPEZO` |
| Libro | después de la última unión | Filtro por período contable, con la misma condición que `LibroDelPeriodoRepositorio.delPeriodo` |
