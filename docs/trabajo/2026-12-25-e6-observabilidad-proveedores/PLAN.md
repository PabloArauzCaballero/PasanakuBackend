# Plan — E6 · Observabilidad (Grafana, alertas) y control de proveedores

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Rama: `claude/e6-observabilidad-proveedores-20261225` · Predecesor: L4 (2026-12-12), L11 (2026-12-12)
- Resultado observable: Sistemas entra a Grafana con clave y ve cuatro tableros con datos de los servicios; una alarma llega sola
  a la campana del backoffice; en Sistemas → Proveedores se ve cómo está cada proveedor y se propone encender, apagar o cambiar la
  prioridad de uno de mensajería, y otra persona lo aprueba.
- Kill-test: provocar una cola detenida y mirar la campana; aprobar con la misma persona que propuso y esperar un rechazo.

## Alcance
- IN: `despliegue/observabilidad`, `despliegue/alertas`, `scripts/generar_compose.py` y los compose que genera, la pantalla de
  Proveedores, y lo de proveedores en `servicios/notificaciones` con sus tablas.
- OUT: auditoría, identidad, el envío de push, los archivos del PR #969, `nucleo/menu.ts`, el servidor de TEST, encender o apagar
  proveedores de dinero o de identidad.

## Hechos confirmados (con ruta)
| Hecho | Dónde |
|---|---|
| Grafana solo existía en el compose local, con tres fuentes de datos y ningún tablero | `despliegue/observabilidad/compose.yml`, `grafana/aprovisionamiento/` |
| El compose de Coolify tiene Collector y Prometheus (15 días de retención), sin Grafana | `scripts/generar_compose.py` (`CABECERA_DESPLEGADO`) |
| El evaluador de alarmas no tiene quién lo corra ni a quién avisarle; sus eventos `OPERACION_*` no están sembrados | `despliegue/alertas/evaluar_alarmas.py` |
| Ya existe un canal para operadores: los avisos internos (campana), por rol y con clave de idempotencia | `POST /notificaciones/avisos-internos` |
| La lista de proveedores entrega `prioridad` y `saludPorcentaje`, y la pantalla los descarta | `notificaciones.yaml`, `sistemas/dominio/proveedores.ts` |
| Qué adaptador corre lo decide el entorno, no la base; Gmail ignora la columna `activo` | `ProveedorRepositorio`, `ConfiguracionDeCorreo`, `ConfiguracionDePush` |
| Con el simulador, un envío queda como ENVIADO aunque no salga nada, y la salud sube a 100 | `MensajeriaSimulada`, `MarcadoDelEnvio` |
| **No hay ningún selector de entorno dev/test/prod en Proveedores** | `sistemas/proveedores/`, `sistemas/dominio/proveedores.ts` |
| La evidencia de segundo factor la firma `identidad`, con una lista cerrada de actos | `AtaduraDeEvidencia.java` |

## Normas consultadas y qué cambiaron en el diseño
| Fuente | Qué dice | Qué cambió |
|---|---|---|
| [NIST SP 800-53 r5, AC-3(2)](https://csf.tools/reference/nist-sp-800-53/r5/ac/ac-3/ac-3-2/) | Los actos privilegiados definidos exigen la aprobación de dos personas autorizadas; pide pensar el riesgo cuando hace falta actuar rápido | Propuesta y aprobación son dos pedidos con dos sesiones; la base impide la autoaprobación; el apagado de emergencia queda como decisión pendiente |
| [Google SRE, Monitoring Distributed Systems](https://sre.google/sre-book/monitoring-distributed-systems/) | Latencia, tráfico, errores y saturación; alertar por síntomas | Orden del tablero de servicios; la latencia de los errores va aparte; las alertas nuevas son por síntomas |
| [Prometheus, Instrumentation](https://prometheus.io/docs/practices/instrumentation/) y [Naming](https://prometheus.io/docs/practices/naming/) | Pocas combinaciones de etiquetas y nunca identificadores de personas | La métrica de proveedores lleva solo proveedor, canal, adaptador y resultado |
| [Grafana, Provisioning](https://grafana.com/docs/grafana/latest/administration/provisioning/) | `allowUiUpdates: false` impide guardar cambios hechos en la pantalla | Los tableros se cambian solo por el repositorio |

## Ambigüedades y decisiones pendientes
| Pregunta | Supuesto tomado | A quién |
|---|---|---|
| `identidad` tiene que aceptar el acto nuevo | Se pidió permiso a la orquestadora; hasta entonces se prueba con evidencia firmada por un doble (regla 65) | Orquestadora |
| ¿Se publica Grafana con dominio? | No: red interna y puerto del propio servidor (túnel SSH) | Pablo |
| ¿Pueden conmutarse proveedores de dinero e identidad? | No: solo lectura | Pablo y Cumplimiento |
| ¿Apagado de emergencia por una sola persona? | No: siempre dos | Pablo |
| ¿Se puede encender un canal cuyo adaptador es el simulador? | Sí, con advertencia: es lo que usa TEST | Pablo |
| Umbrales de las alarmas | Provisorios (`apto_produccion: false`) | Operaciones y Tesorería |

## H1 — Grafana con tableros
**CA:** Dado el stack con servicios corriendo, cuando Sistemas entra con su clave, entonces ve cuatro tableros con datos; sin clave no ve nada.
**DoD:** consultas de cada panel ejecutadas contra datos reales + capturas miradas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Métrica de llamadas a proveedores | Cada llamada deja duración y resultado, sin datos personales | `:servicios:notificaciones:test --tests '*MedicionDeProveedores*'` | HECHO |
| H1.S1.M2 | Cuatro tableros generados y versionados | Regenerar no deja diferencias | `generar_tableros.py --verificar` | HECHO |
| H1.S1.M3 | Grafana en el compose desplegado y en el local | Sin anónimo, sin puerto público, sin clave no arranca | `test_generar_compose.py` + `docker compose config` | HECHO |
| H1.S1.M4 | Tableros con datos reales | Ningún panel falla y los de servicios tienen datos | `verificar_tableros.py` contra el stack | HECHO |
| H1.S1.M5 | Memoria y retención medidas | Hay cifras medidas y tope declarado | `docker stats` | HECHO |

## H2 — Alarmas que avisan solas
**CA:** Dada una cola detenida, cuando pasa una vuelta del evaluador, entonces los roles responsables tienen un aviso en la campana, una sola vez.
**DoD:** ensayo con incidente inyectado y servicios reales. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Reglas por métricas: errores, proveedor y servicio sin métricas | Cada una con procedimiento y umbral provisorio | `AlarmasContratoTest` | HECHO |
| H2.S1.M2 | Modo continuo que avisa por la campana, con reintento | Un aviso por alarma aunque se reinicie | `test_avisos.py` | HECHO |
| H2.S1.M3 | Rol y permiso mínimos para emitir y para leer | Solo emite avisos de alerta; solo lee lo que usan las reglas | prueba web negativa + consulta de permisos | HECHO |
| H2.S1.M4 | Evaluador en el compose desplegado | Corre solo y declara su salud | `docker compose config` + ensayo | HECHO |

## H3 — Proveedores: servidor
**CA:** Dado un proveedor de mensajería, cuando una persona propone un cambio y otra lo aprueba, ambas con segundo factor, entonces se aplica una sola vez y queda registro.
**DoD:** pruebas contra PostgreSQL real, con matriz negativa. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Tablas `cambio_proveedor` y `evidencia_step_up_mensajeria` | DDL generado sin diferencias | `generar_ddl.py` + `aplicar.sql` | HECHO |
| H3.S1.M2 | Medición por proveedor: adaptador, latencia, error, consumo, costo | Lo que no se midió viaja ausente | `*OperacionDeProveedores*` | HECHO |
| H3.S1.M3 | Proponer, aprobar y rechazar | Misma persona, evidencia ajena o reusada: rechazo | `*CambioDeProveedor*` | HECHO |

## H4 — Proveedores: pantalla
**CA:** Dado alguien que no es de sistemas, cuando abre Proveedores, entonces entiende cómo está cada uno y qué puede hacer.
**DoD:** Vitest, axe y capturas en tres anchos y dos temas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Salud, prioridad, adaptador, latencia, error, consumo y costo | Sin dato se lee «Sin medición» | Vitest | HECHO |
| H4.S1.M2 | Proponer y resolver cambios | Dinero e identidad no ofrecen acciones | Vitest | HECHO |
| H4.S1.M3 | Enlace a los tableros | Sin dirección configurada se explica cómo entrar | Vitest | HECHO |
| H4.S1.M5 | El acto en `identidad` y encender los cambios | Dos personas aplican un cambio con evidencia firmada por `identidad` | prueba de contrato + ciclo HTTP sin doble | HECHO (2026-12-30): dos operadores aplican un cambio con evidencia firmada por `identidad` real, sin dobles; `evidencia/ciclo-real-20261230.txt` |
| H4.S1.M4 | Capturas miradas y corregidas | 3 anchos × 2 temas | Playwright | HECHO |

H4.S1.M5: el acto entró el 2026-12-27 y falta el ciclo HTTP sin doble; ver `docs/trabajo/2026-12-27-g4-avisos/REPORTE.md`.

SIMULACION-65: aceptado | limite | invalido
- **Contrato que falta:** `POST /sesiones/desafios` con el acto `CAMBIAR_PROVEEDOR_DE_MENSAJERIA` y la audiencia `aportaya-notificaciones`, que
  devuelve una evidencia JWT RS256 atada a persona, acto y recurso.
- **Doble declarado:** `EmisorDeEvidenciaDeOperador` en las pruebas, y la clave sintética del ensayo en `evidencia/H3-ciclo-http.txt`.
- **aceptado:** evidencia válida; una persona propone y otra aplica (`CU83CambioDeProveedorTest`, H3).
- **limite:** el mismo pedido repetido deja un solo cambio; dos aprobaciones a la vez, gana una.
- **invalido:** vencida, de otra clave, persona, audiencia, acto o recurso, o ya usada: 422 `AP-CU83-16`.
- **Sigue sin verificar contra `identidad` real**, y por eso la acción sale apagada: la microtarea no se da por hecha.

## H5 — Cierre
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Variables de despliegue escritas | Cada una dice qué pasa si falta | `despliegue/TEST.md` | HECHO |
| H5.S1.M2 | Generados y regresión en verde | Guardias de CI sin diferencias | guardias + suites | HECHO |
| H5.S1.M3 | Reporte y PR a `dev` | Sin fusionar | enlace del PR | HECHO |

## H6 — Correcciones de la revisión
**CA:** Dados los hallazgos de R3 y de la orquestadora, cuando se repiten sus pruebas, entonces no queda ningún P0 ni P1.
**DoD:** cada hallazgo con su prueba. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | ALR-07 contra la lista esperada | Caída de 24 h sigue disparada | `promtool test rules` | HECHO |
| H6.S1.M2 | Histéresis y recordatorios | Oscilar una hora da 2 avisos | `test_avisos.py` | HECHO |
| H6.S1.M3 | Cifra de tablas selladas | Humo sin fallas | `prueba_humo.sql` | HECHO |
| H6.S1.M4 | Registro del cambio sellado | Reescribir o borrar falla en la base | `*CambioDeProveedor*` | HECHO |
| H6.S1.M5 | Clave usada en otro pedido | 409 | `*CambioDeProveedor*` | HECHO |
| H6.S1.M6 | Simulador prohibido fuera de local y test | 422 al proponer y al aprobar | `*CambioDeProveedor*` | HECHO |
| H6.S1.M7 | La pantalla no ofrece lo que va a fallar | Explica que no está habilitado | Vitest + Playwright | HECHO |

## H7 — Alarmas y paneles pedidos por otros carriles (rama `-h3`)
**CA:** Dada una compra trabada o errores de las apps que no se registran, cuando pasa una vuelta del evaluador, entonces avisa a quien corresponde.
**DoD:** `promtool` + tableros + contrato. **Estado:** HECHO contra series sintéticas; falta verla con los servicios reales cuando entren #977 (E3) y el PR de E10.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | ALR-09, compras trabadas | Un reinicio en 0 no la da por resuelta | `promtool test rules` | HECHO |
| H7.S1.M2 | ALR-10, errores de las apps que se descartan | Suena desde el primer descarte | `promtool test rules` | HECHO |
| H7.S1.M3 | Paneles de compras y de errores de las apps | Las consultas devuelven series | `verificar_tableros.py` + captura mirada | HECHO |

## H8 — Alarmas de dinero, sello y accesos (rama `-h3`)
**CA:** Dada plata movida que el libro no registró, un pendiente de Tesorería, el sello sin controlar o un aviso de seguridad que no salió, cuando
pasa una vuelta del evaluador, entonces avisa a quien corresponde; y si no hay medida, no la da por resuelta.
**DoD:** incidentes inyectados, `promtool` con las consultas reales y contrato. **Estado:** HECHO contra datos inyectados; ver «No cubierto» del reporte.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H8.S1.M1 | ALR-11, dinero sin asentar | Suena por lo atrasado, no por lo reciente ni lo exonerado | evaluador sobre base inyectada | HECHO |
| H8.S1.M2 | ALR-12, consumo del libro apagado | Suena si una réplica lo apaga | `ensayo_metricas.py` | HECHO |
| H8.S1.M3 | ALR-13, pendientes de Tesorería a las 24 horas | Suena a las 25 h y no a las 2 h | evaluador sobre base inyectada | HECHO |
| H8.S1.M4 | ALR-14 y ALR-15, sello de transparencia | Un NaN no la apaga ni la dispara | `ensayo_metricas.py` | HECHO |
| H8.S1.M5 | ALR-16 y ALR-17, avisos de seguridad y sin superusuario | Suenan sin depender del correo | base inyectada y `ensayo_metricas.py` | HECHO |
| H8.S1.M6 | Sin medida no es resuelta (R3) | Con `publicidad` caída 3 horas, ALR-09 queda como estaba | `ensayo_metricas.py`, `test_avisos.py` | HECHO |
| H8.S1.M7 | Las críticas, también por correo a los superusuarios | Una vez, y otra cuando se resuelve | `test_avisos.py` contra un doble | HECHO |
| H8.S1.M8 | El correo, contra la operación real de `identidad` | Le llega al superusuario | recorrido real | HECHO (2026-12-30): `identidad` acepta el pedido y `notificaciones` envía el correo al superusuario (proveedor simulado); `evidencia/ciclo-real-20261230.txt` |
| H8.S1.M9 | ALR-18, compras a medio pedir (hueco hallado por T2) | Cuenta por antigüedad las que no tienen intentos | función sobre base inyectada | HECHO |
| H8.S1.M10 | ALR-11 por par evento y consumidor (R3) | Suena si falla uno solo de los dos consumidores, y la prueba falla si núcleo suma uno sin vigilar | `AlarmasDeDineroContratoTest` y base inyectada | HECHO |

SIMULACION-65 (H8.S1.M8, espera la operación de E13): el contrato es `POST /interno/avisos/superusuarios` con `codigo` y `situacion`. `aceptado`: 202, un
correo al disparar y otro al resolver. `limite`: solo las CRITICA y solo con `ALARMAS_CORREO_HABILITADO=true`; nace apagado. `invalido`: 503, la campana
avisa igual y el correo se reintenta con la misma clave.

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Servidor chico | Grafana compite por memoria | Tope de memoria, medición, sin Tempo ni Loki en el desplegado |
| `notificaciones` caído no puede avisar que está caído | Alarma muda | El evaluador queda no sano y reintenta; riesgo declarado |
| Conflictos con E3 en el generador | Fusión difícil | Bloques propios, cambios localizados |
