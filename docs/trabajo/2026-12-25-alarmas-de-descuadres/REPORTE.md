> **AVANCE: 8 / 8 — 100 %.**

# Reporte — Que un descuadre o una historia alterada llegue a alguien (condición 82)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h15`
- Peldaño alcanzado: `VERIFIED` para cadenas y liquidación (servicios reales); `TESTED` para sorteo, extracto y discrepancia. Falta la CI completa.

**Qué cambia:** cuando algo no cuadra o la historia de un grupo aparece alterada, se abre un incidente en Sistemas › Incidentes y suena una alarma hasta que alguien lo resuelve. Antes no se enteraba nadie.

**Dos defectos encontrados y corregidos:**
- La liquidación del mes que no cuadraba no dejaba ningún rastro: el rechazo borraba su propio aviso.
- La historia de un grupo solo se revisaba si alguien abría la página pública. Ahora se revisa toda, cada madrugada.

## Alarmas nuevas
| Alarma | Suena cuando | Avisa a |
|---|---|---|
| ALR-21 (crítica) | La historia de un grupo o un sorteo no da lo que se selló | Sistemas y Seguridad |
| ALR-22 (crítica) | Un extracto o la liquidación del mes no cuadran | Tesorería y Sistemas |
| ALR-23 | El proveedor de pagos contradice una carga o un retiro | Tesorería y Sistemas |
| ALR-24 (crítica) | Cambió la cuenta de cobro de un negocio y no se le pudo avisar | Tesorería y Sistemas |
| ALR-25 | La cotización del Banco Central tiene más de 3 días (vence a los 5) | Sistemas y Tesorería |
| ALR-26 | El control de las historias no terminó bien en 26 horas | Sistemas y administración |

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | El aviso de la liquidación sobrevive al rechazo | `CU35RechazosTest`, rojo antes | PASS |
| H1.S2.M1 | Un solo incidente sin resolver por hecho (R-AUD-17) | `CU159HechoGraveTest` | PASS |
| H1.S2.M2 | Repetido, ocho a la vez y reaparecido | `CU159HechoGraveTest`; recorrido, pasos 3 y 5 | PASS |
| H1.S2.M3 | Pacto de los cinco hechos | `ConsumidorDeHechosGravesKafkaTest`, `HechosGravesContratoTest` | PASS |
| H1.S3.M1 | Control diario de todas las cadenas | `CU73ControlDiarioTest`; recorrido, paso 2 | PASS |
| H1.S4.M1 | ALR-21 y 22 suenan y callan | recorrido, pasos 2, 4 y 6 | PASS |
| H1.S4.M2 | ALR-24, 25 y 26 | `ensayo_metricas.py`; ALR-25 sonó en la base local, sin cotización cargada | PASS |
| H1.S5.M1 | Suites, guardias, recorrido | abajo | PASS |

## A medias
Ninguna.

## Pendiente
| Qué | Estado | Qué lo destraba |
|---|---|---|
| ALR-09 y la lista de compras trabadas | Sin empezar | La -h2 de E3 |
| Control diario de saldos contra el libro (condición 68) | Sin empezar | La función de E15 |
| Dejar de sellar bloques nuevos sobre una cadena rota (lo pide CU-73) | No existe | Decidir si se hace; hoy solo se avisa |

## Evidencia
```text
auditoria: test 96, integrationTest 126, webTest 101, testBarrido 2                       -> 0 fallas
transparencia: test 61, integrationTest 207, webTest 76, contractTest 4, testBarrido 2    -> 0 fallas
tarifas: test 83, integrationTest 225, webTest 114, testBarrido 2                         -> 0 fallas
comun-pruebas: test 70, integrationTest 22, contractTest 26, testBarrido 10               -> 0 fallas
guardias del repositorio                                                                  -> todas en 0
```
[recorrido.txt](./evidencia/recorrido.txt): `transparencia`, `tarifas`, `auditoria`, base y Kafka reales. Con `auditoria` apagada el aviso espera y el incidente se abre al volver.

- **Actualización de una base existente:** esquema de dev, un incidente viejo cargado y `aplicar-esquema.sh` de esta rama: agrega las dos columnas y conserva la fila.
- **Permisos:** `rol_alarmas` ve cuántos hay y desde cuándo, no la descripción; `svc_tarifas` no puede llamar a la función.
- **Seguridad (90.6):** el incidente guarda el identificador del registro, nunca importes ni personas; en el recorrido, 0 incidentes con importes.
- **Entre servicios (98.8):** el detector → Kafka → `auditoria`. Mientras `auditoria` no lee, el hecho está publicado pero todavía sin incidente.
- **Dinero (91.6):** no se generan asientos ni se mueve dinero.
- Capturas: ninguna, no hay cambio visual; la pantalla de incidentes ya existía.

## No cubierto
- Sorteo, extracto y discrepancia no se provocaron en el recorrido; los cubren las pruebas de cada servicio y el pacto.
- ALR-24 con su métrica real: llega con la -h2 de E3.

## Desvíos del plan
- El control de comun-pruebas confundía un texto entre comillas con una tabla: ahora ignora lo que va entre comillas. Sigue revisando las tablas de verdad.

- **Corregido tras la revisión de R3:** `auditoria` se salteaba lo publicado antes de escuchar por primera vez, y un aviso que sale una sola vez se perdía. Ahora lee desde el principio; lo prueba `CU159AntesDeArrancarKafkaTest`, en rojo sin el cambio. Suma `commons-codec`, solo para pruebas, igual que `notificaciones`.

## Riesgos residuales
- **Falsas alarmas del extracto:** la versión actual resta las retenciones de hoy a un cierre viejo. E15 lo corrige en su -h8: conviene que entre antes.
- Quien recibe el aviso en Tesorería no puede cerrar el incidente: lo cierra Sistemas (`INCIDENTE_GESTIONAR`).
- Al desplegar: correr `despliegue/host/crear-topicos.sh`. En su primer arranque `auditoria` lee también los avisos viejos que Kafka conserve: puede abrir incidentes de días anteriores.

## Decisiones y ambigüedades
| Tema | Supuesto | Quién confirma |
|---|---|---|
| Umbral de la cotización | 3 días, dos antes de vencer | Tesorería |
| Quién cierra los incidentes de dinero | Sistemas, con lo que averigüe Tesorería | Usuario |
