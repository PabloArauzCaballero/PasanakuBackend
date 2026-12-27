# Plan — Avisos, límite restante y vigilancia

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: `b192dbb85` (tercera tanda)
- Rama: `claude/f1-g4-avisos-20261227` · Va en la tanda siguiente a la del domingo.
- Resultado observable: cinco cambios ya escritos quedan sobre la base actual, cada uno en su commit y con pruebas que fallan sin él.
- Kill-test: quitar el cambio de cada pieza y que su prueba siga en verde.

## Alcance
- IN: lo propio de #1117, #1180, #986, #1050 y #1112. Nada de lo que esas ramas traían de otras.
- OUT: disparadores, permisos y secretos de los flujos de CI; las medidas del almacén de archivos (nadie las publica).
- Números: nucleo-financiero 3.47.0, identidad 2.40.0, ALR-67, notificaciones 1.8.0 (la base va por 1.7.1).

## H1 — Las cinco piezas sobre la base actual
**CA:** Dada la base `b192dbb85`, cuando se suma cada pieza, entonces hace lo suyo y las pruebas del módulo siguen en verde.
**DoD:** los comandos de abajo, con su salida en `evidencia/`.
**Estado:** HECHO

### H1.S1 — Notificaciones respeta la baja general (#1117)
**CA:** Dado quien contestó «BAJA», cuando se pregunta si se le puede escribir por cualquier categoría, entonces la respuesta es que no quiere recibir.
**DoD:** `./gradlew :servicios:notificaciones:test`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La consulta mira también la baja de todas las categorías | «Sí» para las tres categorías; «no» para otro contacto | `CU80PedidosConRolRealTest` | HECHO |
| H1.S1.M2 | Las pruebas del servicio corren con su rol de base | Ninguna conexión del código probado es la del dueño | `verificar_rol_real.py` y las pruebas del módulo | HECHO |

### H1.S2 — El rechazo por límite dice cuánto queda (#1180)
**CA:** Dado un límite, cuando la operación lo supera, entonces quien la pidió recibe lo disponible como dato con su moneda, y el importe no está en el texto ni en el evento.
**DoD:** pruebas de CU-40 y CU-11 de nucleo-financiero. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `detalle.disponible` y `detalle.moneda` | Cadena exacta; el menor entre ventanas; nunca negativo | `EvaluacionDeTopeTest`, `CU40CuantoQuedaTest`, `CU40Test` | HECHO |
| H1.S2.M2 | El importe sale del texto y del evento | Ni la bitácora ni `limite_rechazo` lo traen | `CU40CuantoQuedaTest`, `CU40EventoDeRechazoTest` | HECHO |
| H1.S2.M3 | Contrato 3.47.0 | Aditivo y declarado | `regenerar.sh --rapido` sin diferencias | HECHO |

### H1.S3 — El segundo factor para cambiar un proveedor de mensajería (#986)
**CA:** Dado quien opera la plataforma, cuando pide o aprueba un cambio, entonces identidad firma ese acto y solo ese para notificaciones.
**DoD:** pruebas de step-up de identidad y de la pantalla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | El par (acto, servicio) entra a la lista cerrada | Se firma con su recurso y sin importe | `StepUpV2ContratoCambiarProveedorTest` | HECHO |
| H1.S3.M2 | Nada más pasa a poder firmarse | Todo otro par con notificaciones se rechaza | la misma prueba, recorriendo todos los actos | HECHO |
| H1.S3.M3 | La pantalla ofrece los cambios | Botones visibles con permiso; sin él, no | `pantalla-proveedores.cambios.spec.ts` | HECHO |

### H1.S4 — CI (#1050)
**CA:** Dado un cambio en la app, cuando corre CI, entonces corren sus cinco pruebas de navegador, y ningún trabajo queda sin límite de tiempo.
**DoD:** los YAML se leen; disparadores, permisos y secretos idénticos a la base. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | `test:navegador` y su paso | Corre en `app-goldens` | lectura del YAML; correrlo pide Flutter | HECHO |
| H1.S4.M2 | `timeout-minutes` en cada trabajo | Cero trabajos sin límite, según lo medido | script de comprobación | HECHO |

### H1.S5 — Alarma del control del ERP (#1112)
**CA:** Dado que el control diario falla, no corre o deja documentos sin avisar, cuando se evalúa, entonces suena; cuando se arregla, calla.
**DoD:** `ensayo_metricas.py` y los contratos de alarmas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | Confirmar que cada medida existe en el código | Solo pasa lo que alguien publica | búsqueda en `servicios/` y `plataforma/` | HECHO |
| H1.S5.M2 | ALR-67 con su procedimiento | Suena y calla en los casos del ensayo | `ensayo_metricas.py`, `comun-pruebas` | HECHO |

### H1.S6 — Cierre
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S6.M1 | Generados al día | Ningún archivo cambia | `bash scripts/regenerar.sh --rapido` | HECHO |
| H1.S6.M2 | Verificadores | Todos en verde, salvo el de frontend sin tokens generados | `scripts/verificar_*.py` | HECHO |

### H1.S7 — Avisos de la revisión independiente
**CA:** Dado cada aviso, cuando se corrige, entonces una prueba falla si se quita el arreglo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S7.M1 | La firma dice proveedor, acción y prioridad (#986) | La de «encender» no apaga ni cambia la prioridad | `CU83FirmaDelPedidoTest` | HECHO |
| H1.S7.M2 | Cuentan las bajas de todos los canales (#1117) | «Sí» con SMS y con WHATSAPP | `CU80PedidosConRolRealTest` | HECHO |
| H1.S7.M3 | El evento guardado no lleva importe (#1180) | Falla si el importe entra | `CU40EventoDeRechazoTest` | HECHO |
| H1.S7.M4 | ALR-67 sobrevive a un reinicio (#1112) | Suena hasta la noche siguiente | `ensayo_metricas.py`, `CU104PuestaAlDiaTest` | HECHO |
| H1.S7.M5 | Límites por encima de lo medido (#1050) | Ninguna corrida buena los supera | duraciones de 480 corridas | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La lista de actos firmables se amplía | Una firma para lo que no corresponde | Prueba que recorre todos los actos y servicios |
| Un texto de error sin importe | Una pantalla que lo leía del texto | Buscar quién lo lee antes de quitarlo |
| Memoria compartida con otro trabajo | Corridas cortadas | Módulos de a uno y en partes |
