> **AVANCE: 37 / 40 — 92,5 %.**

# Reporte — E6 · Observabilidad (Grafana, alertas) y control de proveedores

- PR: https://github.com/PabloArauzCaballero/PasanakuBackend/pull/979 (a `dev`, sin fusionar)
- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225`
- Peldaño: servidor, alarmas y tableros `VERIFIED` en un stack levantado en el contenedor; pantalla `VERIFIED` contra dobles; el cambio de
  proveedor de punta a punta queda en `TESTED` hasta que `identidad` acepte el acto.
- **Falta algo para usarlo:** pedir cambios de proveedor sale **apagado** y la pantalla lo dice. `identidad` rechaza el acto
  (400 `AP-VAL-02`) porque su lista es cerrada. Va en un PR propio, después del de E1.
- **No había selector de entorno dev/test/prod en Proveedores.** Se buscó en la pantalla, en su dominio y en sus textos. No se
  sacó nada ni se inventó uno.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M5 | Cuatro tableros versionados con datos de cinco servicios reales; Grafana pide clave y no tiene puerto público | `verificar_tableros.py` | PASS: 41 consultas, 0 rotas, 3 sin series · [H1-tableros.txt](./evidencia/H1-tableros.txt) |
| H2.S1.M1–M4 | Ocho alarmas que se evalúan solas cada minuto y avisan en la campana | stack con incidentes inyectados · `AlarmasContratoTest` 9/9 · `test_avisos.py` 18/18 | PASS: sonaron ALR-03, 05, 06, 07 y 08 · [H2-alarmas.txt](./evidencia/H2-alarmas.txt) |
| H3.S1.M1–M3 | Proponer, aprobar y rechazar un cambio con dos personas; la base también lo impide | `:servicios:notificaciones:test webTest integrationTest` | PASS: 411 pruebas, 0 fallas · ciclo HTTP en [H3-ciclo-http.txt](./evidencia/H3-ciclo-http.txt) |
| H4.S1.M1, M3, M4 | Salud, prioridad, conexión en uso, demora, fallas, mensajes y costo; enlace a los tableros | Vitest + Playwright con axe | PASS: 7/7 E2E con la pantalla como sale (cambios apagados), 3 anchos × 2 temas; los diálogos se miraron antes con 13/13 y vuelven con su PR |
| H6.S1.M1–M7 | Correcciones de la revisión de R3 y de la orquestadora (tabla abajo) | `test_avisos.py` · `:servicios:notificaciones` · `promtool` | PASS |
| H5.S1.M1–M3 | Variables documentadas, guardias en verde, PR abierto | [H5-guardias.txt](./evidencia/H5-guardias.txt) | PASS |
| H8.S1.M1–M7, M9 | Ocho alarmas nuevas (ALR-11 a ALR-18), los dos ajustes de R3 y las críticas también por correo, contra un doble | `evidencia/H8-alarmas-de-dinero-y-sello.txt` | PASS |
| H8.S1.M10 | ALR-11 mira cada par evento y consumidor: ve la devolución que no llegó a las billeteras y lo que pidieron los socios. «Sin medición» va en gris | `AlarmasDeDineroContratoTest`; `AlarmaDineroSinAsentarRepositorioTest` con base real, que falla con la función anterior; Grafana real | PASS |

## A medias
### H4.S1.M2 — Proponer y resolver cambios desde la pantalla
- **Qué anda:** los diálogos, el motivo, el segundo factor y la aprobación de otra persona, contra dobles. El servidor real completó el
  ciclo por HTTP con sesiones reales de `identidad` y la evidencia firmada por un doble (regla 65: correcto, límite e inválido).
- **Qué no anda:** `identidad` contesta 400 `AP-VAL-02`. Por eso la pantalla no ofrece la acción (`CAMBIOS_DE_PROVEEDOR_HABILITADOS`).
- **Qué falta exactamente:** en `identidad`, agregar `CAMBIAR_PROVEEDOR_DE_MENSAJERIA` a los actos sin dinero y a los valores
  permitidos de `acto`, y `aportaya-notificaciones` a los de `audiencia`, con su prueba de contrato. Es un agregado, no rompe a nadie.
- **Dónde quedó:** esta rama; compila y sus pruebas pasan. El espejo de la pantalla está en `sistemas/dominio/paso-de-seguridad-v2.ts`.

## Pendiente
**H8.S1.M8 — BLOQUEADO:** el correo de las críticas contra `identidad` real. Lo destraba la operación `POST /interno/avisos/superusuarios` (E13). Mientras
tanto nace apagado y las críticas llegan solo a la campana.

| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M5 · el acto en `identidad` y encender los cambios | BLOQUEADO | Que entre el PR 2 de E1, que toca los mismos archivos; el contrato ya se simuló en sus tres niveles |

## Evidencia
```text
$ ./gradlew :servicios:notificaciones:test :servicios:notificaciones:webTest :servicios:notificaciones:integrationTest
RC=0 · 411 pruebas, 0 omitidas, 0 fallas, 0 errores
$ ng test --watch=false            (suite completa del backoffice)
Test Files  315 passed · Tests  1938 passed
$ playwright test e2e/visual-proveedores.e2e.ts
7 passed
$ aplicar.sql + prueba_humo.sql sobre base vacía · semillas dos veces
aplicar=0 · 159 ok, 0 falla · 53|86|279 → 53|86|279 (roles, permisos, asignaciones: la segunda corrida no agrega nada)
```
- Artifact de capturas: `backoffice-capturas-<sha>` del CI de este PR. Las de Grafana se miraron en el contenedor y no están en el CI.

### Defectos propios encontrados al probar, ya corregidos
| Qué pasaba | Cómo se vio | Arreglo |
|---|---|---|
| Con errores 500 reales el tablero decía 0 % | 60 errores provocados | La consulta cuenta también las series recién nacidas |
| ALR-07 sonaba al reiniciar el recolector | reinicio del Collector | Ventana de cinco minutos |
| ALR-08 se daba por resuelta al reiniciar `notificaciones`, con mensajes todavía pendientes | reinicio del servicio | No se publica nada hasta medir, y la regla tolera el hueco |
| Con la consulta caída, la pantalla decía «Con simulador 0», «Apagado» y «no tiene configurada su dirección» | captura del estado parcial | Dice «—» y «Sin medición», y no afirma lo que no sabe |
| El costo 0 de fábrica se leía como gratis | comparar lista y ficha | «Sin medición»; lo demás dice «estimado» |

### Revisión de R3 y de la orquestadora
| Hallazgo | Arreglo | Cómo se probó |
|---|---|---|
| P1-1 · ALR-07 se «resolvía» con el servicio caído | Compara con la lista de servicios que tienen que estar | `promtool`: caída de 24 h y servicio que nunca informó; en el stack, detectó los 12 que faltaban |
| P1-2 · 118 avisos por una condición que oscila | 2 de las últimas 5 lecturas para disparar, 10 en calma para resolver, 60 si vuelve | Oscilación de una hora: 2 avisos |
| P1-3 · 70 de 69 tablas selladas | Cifra actualizada | Humo: 159 bien, 0 fallas |
| P1-4 · acción que en un servidor real falla | No se ofrece y se explica | Vitest y E2E |
| P2-1 · el registro del cambio se podía reescribir | Trigger: nace pendiente, solo se escribe su resolución, no se borra | `CU83CambioDeProveedorTest` |
| P2-2 · una alarma sin atender avisaba una vez | Recordatorio cada 4 h, hasta 6 | 48 h simuladas: 1 aviso y 6 recordatorios por rol |
| P2-3 · misma clave con otro pedido | 409 `AP-CU83-18` | Otro pedido y otra persona |
| P2-4 · memoria con 17 servicios | Sigue sin medir: ver «No cubierto» | — |
| Encender un simulador en producción | Prohibido en el servidor al proponer y al aprobar: 422 `AP-CU83-17` | `CU83CambioDeProveedorTest` |
| Propio · el evaluador se caía con un estado guardado de otra versión | Lo descarta y sigue | Visto en el stack; prueba con estados viejos y dañados |

### Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Una sola persona apaga un canal | Dos sesiones distintas y `ck_cambio_proveedor_cuatro_ojos` en la base (R-NOT-05) | `CU83CambioDeProveedorTest`: por la aplicación y por la base |
| Reusar o desviar un segundo factor | Atado a persona, acto y recurso; un solo uso, en una tabla sellada | Vencida, ajena, de otro acto, de otro recurso y repetida: rechazadas |
| Entrar a Grafana sin permiso | Sin anónimo, sin registro, puerto solo en el propio servidor, no arranca con clave corta | Anónimo 401 · `admin/admin` 401 |
| El evaluador como puerta a los datos | Rol propio que lee solo las columnas de las reglas, y cuenta que solo emite alertas | `permission denied` y `read-only transaction` en H2 |
| Datos personales en métricas | Etiquetas: proveedor, canal, adaptador y resultado | `MedicionDeProveedoresTest` |

Riesgo residual: la evidencia se ata al proveedor o al cambio, no a la acción (encender, apagar, prioridad); la acción la controla la
segunda persona, que la ve antes de firmar.

## No cubierto
- **ALR-09 con servicios reales: verificada por T2** (dispara, avisa a los dos roles y un reinicio no la apaga). Falta ver el aviso de «resuelta» y el tablero.
- **H8:** ALR-12, 14, 15 y 17 se probaron con series inventadas. Las medidas reales llegan con la guarda de asientos (E6), #995 (E10) y la rama de E13; hasta
  entonces esas reglas quedan mudas, sin error. Falta confirmar el nombre final de cada una en Prometheus.
- **H8:** ALR-14 con más de una réplica de `transparencia` seguiría sonando por la que quedó con una medida vieja. Hoy hay una sola.
- Memoria: la sesión T2 la midió 30 minutos con los 17 servicios y esta configuración, sin reinicios (cifras en `despliegue/TEST.md`). Faltan el
  techo de Prometheus, que seguía subiendo (243 MiB de 512), varios días de retención y la máquina de TEST.
- El servidor de TEST (no se tocó) y un arranque por Coolify.
- Un envío real por Gmail, Firebase o SMS: Gmail se ejercitó con credenciales falsas, para verlo fallar.
- ALR-01, 02 y 04 no se inyectaron en este trabajo; su ensayo es el de `despliegue/ensayos/alarmas/`, que no se volvió a correr.
- El guion que crea la cuenta `SERVICIO_ALARMAS` en TEST: revisada la sintaxis, sin ejecutar.
- Lector de pantalla real.
- Paneles sin series: eventos de Kafka no procesados (no hubo ninguno) y llamadas a proveedores de los últimos minutos al medir.

## Desvíos del plan
Archivos fuera de la lista literal del encargo, por necesidad:
- `Dockerfile.esquema` y `aplicar-esquema.sh` (la imagen y la clave del evaluador), `scripts/modelo.py`, `generar_ddl.py`, semilla de roles
  (`SERVICIO_ALARMAS`, `ALARMA_EMITIR`) y `sql/` generado; runbooks ALR-05 a 08; `AlarmasContratoTest`; dos líneas en `ci.yml`.
- `servicios/auditoria`: **solo** tres catálogos JSON generados, que el CI exige al día. Ningún código.
- Backoffice: `sistemas/dominio`, `sistemas/textos.ts` y la matriz de roles (un rol más).
- `aprovisionar_cuentas_servicio_test.sh`: una línea para la cuenta de las alarmas.

## Riesgos residuales y deuda

- Con `CONSUMO_DE_SOCIOS_HABILITADO` apagado (la omisión del compose), ALR-11 suena apenas un socio cobra o retira: es cierto que el libro no lo registró.
- Las funciones de conteo dependen de que su dueño pueda ver todas las filas. Si no puede, fallan (`row_security = off`) y el evaluador queda no sano.
- Si `identidad` o `notificaciones` están caídos, la alarma no llega a la campana: reintenta y el contenedor queda «no sano». Falta un
  canal externo.
- Si `notificaciones` se reinicia justo después de una tanda de fallas, ALR-06 puede perder esa tanda.
- La bitácora central no recibe el cambio (auditoría es de otro carril). El rastro es la tabla `cambio_proveedor`.
- Pagos e identidad no informan qué adaptador corre ni sus mediciones: la pantalla dice «Sin medición».
- No hay pantalla para reprocesar mensajes en cola muerta; el procedimiento está en ALR-08.
- SOPORTE no puede leer la campana (le falta un permiso): por eso se avisa también al rol de escalamiento.

## Decisiones y ambigüedades
| Pregunta | Supuesto tomado | A quién |
|---|---|---|
| El acto en `identidad` | Asignado a E6, en un PR propio | Resuelto por la orquestadora |
| ¿Se publica Grafana con dominio? | No: túnel | Pablo |
| ¿Se pueden conmutar proveedores de dinero o de identidad? | No: solo lectura | Pablo y Cumplimiento |
| ¿Apagado de emergencia por una sola persona? | No: siempre dos | Pablo |
| ¿Se puede encender un canal que usa el simulador? | Solo con los perfiles `local` y `test`, con advertencia | Resuelto por la orquestadora |
| Umbrales, esperas y recordatorios de las alarmas | Provisorios (`apto_produccion: false`) | Operaciones y Tesorería |
