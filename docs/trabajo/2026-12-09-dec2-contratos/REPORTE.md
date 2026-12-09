> **AVANCE: 10 / 10 — 100,0 %.** (microtareas HECHO / total del PLAN.md de este trabajo; las filas abiertas de los otros cuatro planes **no** están en este número, ver «Pendiente»).

# Reporte — Decisiones 2: contratos (D26 traspaso 503, D28 retiro de `cobrarAporte`, D29 cotización del BCB)

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec2-contratos-20261209` (desde `origin/dev`, con `git merge origin/dev` hecho)
- Peldaño de evidencia alcanzado (por área): grupos / aportes / tarifas → `TESTED` con base real y runtime local (tests web con MockMvc, Testcontainers `postgres:16`, descarga HTTP contra un servidor local). **No** `VERIFIED` end-to-end: nada se ejercitó contra el BCB real desde el código (solo se descargó la página con `curl` para verificar su formato), ni con los servicios levantados en conjunto, ni con el navegador/app. Por eso no se dice «listo» ni «cerrado».
- Decisiones aplicadas: D26, D28, D29 (`docs/trabajo/2026-12-09-decisiones-pablo-2/DECISIONES.md`, rama `pablo/docs/decisiones-2-20261209`).

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 (D26) | `ServicioNoDisponible` → 503 con `Retry-After` y su `AP-CU..` en el manejador global | `./gradlew :plataforma:comun-dominio:test --tests '*ServicioNoDisponibleTest' :plataforma:comun-web:webTest --tests '*ManejadorGlobalDeErroresWebTest'` | PASS · `evidencia/H1.S1.M1.txt` |
| H1.S1.M2 (D26) | `nivelDeKycSiResponde` distingue la caída de identidad (vacío) del KYC no aprobado (`NINGUNO`); `nivelDeKyc` queda intacto para alta de grupo y postulación | `./gradlew :servicios:grupos:test --tests '*HechosCaidaTest' --tests '*NivelDeKycSiRespondeTest' --tests '*HechosPorHttpTest'` | PASS 7/0 + 5/0 + 10/0 · `evidencia/H1.S1.M2.txt` |
| H1.S1.M3 (D26) | `traspasarCupo` con identidad caída → **503 AP-CU64-07** reintentable (`Retry-After: 60`), sin ejecutar el traspaso; el reintento con identidad de vuelta lo ejecuta | `./gradlew :servicios:grupos:webTest --tests '*TraspasoKycDelEntranteWebTest' --tests '*CU64IdentidadNoDisponibleWebTest' …` | PASS 6/0 + 1/0 · `evidencia/H1.S1.M3-M4.txt` |
| H1.S1.M4 (D26) | Contrato `grupos` 2.3.0 (503 aditivo), CU-64 (error, flujo 2b y escenario) y generadores sin diff; regresión de grupos | `generateOpenApiClients`, `catalogo_de_datos.py --escribir`, `verificar_criterios.py`; `:servicios:grupos:test :servicios:grupos:webTest` | PASS · grupos test 150/0, webTest 194/0 · `evidencia/H1-regresion-grupos.txt` |
| H2.S1.M1 (D28) | `cobrarAporte` fuera del OpenAPI de aportes (2.0.0) y del controlador; `POST /aportes/obligaciones/{id}/pagos` responde **410 AP-CU21-11** («actualizá la app») sin efecto; sin sesión 401, sin permiso 403 | `./gradlew :servicios:aportes:webTest --tests '*CobroRetiradoWebTest'` | PASS 4/0 · `evidencia/H2.S1.M1-M3.txt` |
| H2.S1.M2 (D28) | Las pruebas que usaban `cobrarAporte` como fixture migraron a `pagarCuotaConSaldo` (se quitaron solo las específicas del cuerpo viejo) | `./gradlew :servicios:aportes:test :servicios:aportes:webTest :servicios:auditoria:test :servicios:auditoria:webTest` | PASS · aportes 97/0 y 124/0, auditoría 66/0 y 82/0 |
| H2.S1.M3 (D28) | Clientes, simulado, catálogos de operaciones/datos/flujos y postman regenerados | `grep -rIn cobrarAporte apps/movil packages --exclude-dir=node_modules` | PASS · 0 coincidencias |
| H3.S1.M1 (D29) | Formato real de la portada del BCB verificado el 2026-12-09 | `curl -L https://www.bcb.gob.bo/` | PASS · `evidencia/H3.S1.M1.txt` y `evidencia/bcb/` (recorte literal) |
| H3.S1.M2 (D29) | Lector estricto + descarga + orquestación, doble con HTML grabado en tres niveles | `./gradlew :servicios:tarifas:test` | PASS · 27/0 + 5/0 + 7/0 · `evidencia/H3.S1.M2-M3.txt` |
| H3.S1.M3 (D29) | Tarea diaria `CotizacionOficialDiaria` → `catalogo.tipo_cambio` con `fuente_url`, `fecha` y `cargado_en`; idempotente; con base real | `TESTCONTAINERS_RYUK_DISABLED=true ./gradlew :servicios:tarifas:integrationTest` | PASS · tarifas test 73/0, webTest 66/0, integrationTest 167/0 (incluye `CU30TipoDeCambioTest` 3/0 y `TipoDeCambioRepositorioTest` 6/0 y `ArranqueTest`) |

Filas de otros planes cerradas por este trabajo (cada una cita su D en el propio plan): `tanda2-l3l5` H1.S1.M4 (D26) y H1.S2.M8 (D29); `tanda2-l1` H1.S1.M3 (D28); `impl4-tanda2` H2.S1.M2 (D28); `impl3-decisiones-producto` H4.S1.M3 (D29).

## A medias

Ninguna fila del plan de este trabajo quedó a medias. Lo que sigue son límites de lo verificado (ver «No cubierto»).

## Pendiente

Las demás filas abiertas que pidió la consigna («después, las demás filas abiertas de tanda2-l3l5, tanda2-l4l6, tanda2-l1 e impl4-tanda2») **no se abordaron en esta sesión**: se dedicó a cerrar las tres decisiones con evidencia. Estado, sin cambios respecto de su triage del 2026-12-08, y qué las destraba:

| Plan · ID | Estado | Qué lo destraba |
|---|---|---|
| l3l5 H1.S1.M5, H1.S1.M7, H1.S1.M8 | TODO | M5 toca `nucleo-financiero` e `identidad`; M7 es `apps/movil`; M8 cambia contrato con datos vivos en TEST (expandir/contraer + respaldo) |
| l3l5 H1.S2.M1, M6, M7, M9, M10, M11 | TODO / A MEDIAS | M6 necesita la API de saldos de `nucleo-financiero` (no existe); M7 es un protocolo compromiso-revelación nuevo; M9 es dinero (regla 91.6, evidencia propia); M1, M10, M11 son lotes por servicio |
| l3l5 H2.S1.M1, M2 | TODO | retiro del organizador profesional / aprobaciones eliminables: cruza grupos, organizador, identidad y apps |
| l3l5 H3.S1.M3, H3.S1.M4, H4 | A MEDIAS / TODO | consumidor de `grupo_iniciado` y consulta por grupo; pantalla del backoffice con prueba visual (exige navegador y servidor de desarrollo) |
| l4l6 H1.S3.M2, M8, M9, H1.S4.M4, H2.S1.M1–M4, M13 | TODO / A MEDIAS | cuatro ojos reales de PEP (dos operaciones + CHECK), controles regulatorios con hechos del servidor, resto de anexos L4/L6, retiro de doble aprobación de retiros |
| l1 H1.S1.M5, M13 | A MEDIAS | M5: validar en TEST que los consumidores usan la identidad de servicio (sin acceso a TEST); M13: particionar `webhook_pasarela` (cambio de esquema con datos vivos) |
| impl4 H2.S1.M3, M6, M7 y otras | TODO / A MEDIAS | `DECISION_REQUIRED` de contabilidad (cuentas 9.x) y las anteriores |

## Evidencia
Índice de `docs/trabajo/2026-12-09-dec2-contratos/evidencia/`: `H1.S1.M1.txt`, `H1.S1.M2.txt`, `H1.S1.M3-M4.txt`, `H1-regresion-grupos.txt`, `H2.S1.M1-M3.txt`, `H3.S1.M1.txt`, `H3.S1.M2-M3.txt`, `H3-esquema-psql.txt` (columna, CK, permisos y consultas de verificación: 0 BCB sin URL, 0 duplicados) y `bcb/home-tc-oficial-recorte-20261209.html` (recorte literal de la tarjeta, sin datos de personas).

```text
$ python3 scripts/verificar_criterios.py     → Sin divergencias entre la boveda y el codigo.
$ python3 scripts/verificar_boveda.py        → TODO OK
$ psql … -f sql/aplicar.sql (2 veces)        → exit 0 (columna fuente_url, ck_tipo_cambio_url_del_bcb, GRANT svc_tarifas)
```

Deriva (regla 97.2): fuente de verdad (`docs/entidades/03_aportes_pagos_qr.puml` + `Restricciones.md` + `modelo.py`) → `generar_ddl.py` → base local aplicada → jOOQ regenerado desde la base en cada build (compilan grupos, aportes, tarifas, auditoría); el generador y `inyectar_metadata.py` quedaron sin diff tras volver a correrlos, también después del merge con `dev`. No existe un script de deriva contra entidades de ORM en este repo (el acceso es jOOQ generado de la base): la comprobación es esa.

## No cubierto
- **BCB real desde el código**: la descarga se probó contra un servidor local y con HTML grabado; el formato real se verificó con `curl`. Ninguna corrida del job contra `bcb.gob.bo` desde la aplicación. Sábado/domingo: la página tiene CSS para una «etiqueta de fin de semana» con rango; hoy es miércoles y ese HTML no se observó. El lector rechaza (alerta) cualquier fecha que no sea una sola `<time datetime="AAAA-MM-DD">`; si el BCB publica así los fines de semana, la tarea alertará en esos días hasta que se confirme el formato.
- **Alerta**: no existe en el repo un canal de alertas ni reglas de monitoreo a las que enchufarla; se dejó `ALERTA D29` en el log (`ERROR`), el contador `aportaya.tarifas.tipo_cambio_bcb.alertas` y el gauge `…ultimo_exito_epoch_segundos`. Falta la regla de Prometheus/Grafana que avise (despliegue).
- **Dos servicios y apps**: el 503 del traspaso no se vio con `identidad` apagado de verdad (regla 98.8.4); se ejercitó con el doble de red caída (`DependidoDeEnsayo.caer()`, circuito abierto, 5xx) y MockMvc. La app móvil (`errores_del_traspaso.dart`) no mapea `AP-CU64-07`: muestra su error genérico hasta que se agregue (fuera de alcance de esta sesión, `apps/movil`).
- **App vieja y 410**: no se midió cuántas apps desplegadas siguen llamando `cobrarAporte`; la ruta queda montada solo para devolver el 410 y se borra cuando la telemetría no muestre llamadas.
- Tests de `integrationTest` de **aportes, grupos y auditoría** no se corrieron (solo `test` y `webTest`); los casos de uso de aportes no cambiaron. Smoke cross-browser, visual y e2e: no aplican (sin cambio visual).

## Desvíos del plan
- `plataforma/**` figuraba en OUT del plan de `tanda2-l3l5`, pero el 503 reutilizable (`ServicioNoDisponible` + manejador) vive en `comun-dominio`/`comun-web`; es el único cambio ahí y se declaró en el alcance de este plan.
- `CU30CotizarComision` pasa a usar `reloj.hoy()` (fecha de Bolivia) en vez de la fecha UTC para convertir: con UTC, de 20:00 a 24:00 en La Paz «hoy» es mañana y una cotización vigente envejecía un día antes. Lo reveló `CU30TipoDeCambioTest` con la base real.
- `jOOQ` con SQL plano mandaba `OffsetDateTime` como `varchar`: `TipoDeCambioRepositorio.registrar` castea (`cast(? as timestamptz)`); lo reveló la base real, un test con ORM mockeado no lo habría visto.
- Las filas de dinero (91.6) no aplican: no se acredita ni se mueve un importe; la cotización es un dato de catálogo. Aun así: idempotencia probada (segunda corrida), sin pisar una distinta, solo INSERT (el rol conserva UPDATE por ADR-029), redondeo sin cambios (`HALF_EVEN`, ya declarado en `ConversionConTipoDeCambioOficial`).
- `verificar_boveda` exigía citar `R-TAR-21` en un CU y actualizar «216 → 217 restricciones» en tres documentos de planes; se hizo.

## Riesgos residuales
- Si el BCB cambia el HTML de la portada, la tarea falla cerrado y alerta; la conversión sigue con la cotización anterior hasta que venza (5 días, **valor propuesto**, a confirmar) y luego rechaza (AP-CU30-05). Nadie debería poder cobrar con un valor inventado.
- Sin cotización cargada en un entorno nuevo (el job corre a las 08:00/12:00), todo cobro en dólares se rechaza hasta la primera carga.
- Solo se carga USD → BOB. BOB → USD (lo que hoy usa el catálogo MANUAL de DEV para UIF) no se deriva: invertir la tasa sería inventar un valor oficial.
- ADR-029 concede UPDATE además de INSERT a `svc_tarifas` sobre `catalogo.tipo_cambio`; el código solo inserta y `ON CONFLICT DO NOTHING`, pero la base permitiría corregir una cotización (regla 91.1.3 pide inmutabilidad): endurecerlo a solo INSERT requiere cambiar el generador de permisos y se deja anotado.
- `pagarCuotaConSaldo` conserva el parámetro `montoDeclarado` del caso de uso que ya nadie envía (limpieza fuera de alcance).

## Decisiones y ambigüedades
- **Código del 503**: `AP-CU64-07 IDENTIDAD_NO_DISPONIBLE`; `Retry-After: 60`. Supuesto a confirmar con Pablo: el mensaje exacto («No pudimos verificar tu identidad ahora, probá en unos minutos.») y los 60 s.
- **Caída vs. «no existe»**: un 404 de identidad al pedir el KYC se trata como persona sin KYC (`NINGUNO`, 422 si el grupo exige más); cualquier otro rechazo (401/403/429/5xx, red, circuito abierto, cuerpo ilegible) es caída → 503. A confirmar con identidad.
- **410 sin operación en el OpenAPI**: por «retirar del contrato» y «grep vacío en clientes», la operación no figura en el contrato; la ruta queda en un controlador propio (`CobroRetiradoController`) y el `CHANGELOG` del contrato la documenta. Distinto del patrón de `pagarAlTercero` (que sigue en el contrato como «RETIRADA 410»): si Pablo prefiere ese patrón, se vuelve a declarar la operación con `deprecated` y 410, pero los clientes la volverían a generar.
- **Fuente del BCB**: la portada `https://www.bcb.gob.bo/` (tarjeta «Tipo de cambio oficial», «Bolivianos por dólar estadounidense»), no una API. A confirmar con negocio/cumplimiento que es la fuente deseada y su condición de uso (licencia no verificada; es un dato oficial público). La hora guardada es la de la descarga (`cargado_en`): la página no publica hora.
- **Antigüedad máxima 5 días** y horarios 08:00/12:00: propuestos (regla 97.5.4), a confirmar.
