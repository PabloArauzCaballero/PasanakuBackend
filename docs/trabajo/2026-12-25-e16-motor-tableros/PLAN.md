# Plan — Motor de tableros del negocio (E16)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-10-16-tableros-por-rol`
- Rama: `claude/e16-motor-tableros-20261225` · ADR-098 · CU-240 a 243 · Revisa: R6
- Resultado observable: cada cargo entra al backoffice, ve los números de su área con su evolución, arma su propio tablero sin ayuda de sistemas, lo comparte con un cargo y lo baja en CSV o PDF.
- Kill-test: una persona de Soporte obtiene un importe de Tesorería por la API, por un tablero compartido o por un reporte; o el valor de un día no coincide con la consulta directa al mayor.
- Hechos: [INVENTARIO.md](./INVENTARIO.md) · Indicadores: [CATALOGO.md](./CATALOGO.md)

## Diseño
1. **Sin servicio nuevo.** Se amplía CU-98 en `auditoria`: guarda el catálogo, las fotos, los tableros, las metas y los avisos.
2. **Cada servicio calcula lo suyo** y lo publica por outbox. Ninguno lee la base de otro. El dinero lo calcula solo `nucleo-financiero`, desde el mayor.
3. **Foto diaria:** el trabajo publica cada día los últimos 7 días cerrados. Repetir no duplica; si un valor cambió, se guarda como corrección con su fecha y la anterior queda.
4. **Valor en vivo:** solo cantidades de toda la plataforma en temas no sensibles, cada 15 minutos, aparte y con su hora. Los importes salen con el día cerrado (R6: restar dos fotos descubre una operación).
5. **Sin dato:** se publica el motivo por un tema nuevo, para no romper a quien ya consume el actual. Un día sin foto es un hueco en el gráfico.
6. **Moneda:** es parte de la identidad del valor. Una cifra por moneda, nunca sumadas.
7. **Permiso:** área por cargo, comprobada en el servidor al leer el indicador. Compartir un tablero no da permiso: quien no puede ver un indicador recibe «sin permiso» en esa tarjeta.
8. **Gráficos:** componentes propios en `packages/ui` sobre SVG (línea, barras, cifra, tabla), sin librería nueva. Cada uno con su tabla equivalente.

9. **Privacidad:** el mínimo cuenta personas distintas y las áreas ven una sola publicación por mes, que no cambia. Detalle en el ADR-098.

## Alcance
- IN: `auditoria` (CU-98 y lo nuevo), los calculadores de cada servicio, `comun-mensajeria` y `comun-dominio` en lo de indicadores, `rutas/tablero`, componentes de gráfico, semillas 19 y 23.
- OUT: Grafana (E6) · roles y permisos (los crea E13) · asientos (E1, E15) · medición de campañas (E8) · SQL o fórmulas libres · app móvil · `test`, `main`, servidores · `.trivyignore`, `osv-scanner.toml`, versiones.
- Ambigüedades: las seis preguntas de «Dudas para el usuario».

## Dudas para el usuario
| # | Pregunta | Recomendación, y supuesto mientras tanto |
|---|---|---|
| D1 | ¿Quién fija las metas? | El dueño del área la propone y Dirección la aprueba, antes de que empiece el período. Se arranca sin metas |
| D2 | ¿Comercial, Marketing y Soporte ven importes de ingresos y resultado? | No. Ven cantidades y lo vendido o consumido de su área |
| D3 | ¿El mínimo de 5 vale también para los totales de toda la plataforma? | Vale para importes, promedios y desgloses. Las cantidades totales se muestran siempre. Los porcentajes siguen con 20 donde ya lo tienen |
| D4 | ¿Por dónde llega el aviso de umbral cruzado? | Dentro del backoffice y por correo a quien lo configuró, como máximo uno por indicador y por día |
| D5 | ¿Cuál es la cifra oficial de «usuarios activos»? | Personas con cupo activo. «Personas que entraron» se muestra aparte, con ese nombre |
| D7 | ¿Se comparte con un cargo o con un área? | Con un área: quienes tienen el permiso de ese tablero. **Confirmado por la orquestadora el 2026-12-25**, con dos agregados: ver antes qué no ve cada área, y que la jefatura pueda tomar un tablero sin dueña. `auditoria` no conoce qué cargo tiene cada permiso, y así quien cambia de cargo deja de verlo en el momento |
| D6 | ¿Se puede compartir un tablero fuera de la empresa? | No. Solo por cargo, dentro del backoffice. Para afuera, la descarga |

## H0 — Inventario y catálogo
**CA:** Dado el pedido, cuando la orquestadora lee la entrega, entonces sabe qué existe, qué se contradice, qué se propone medir y qué debe decidir el usuario.
**DoD:** los tres archivos en la rama y el mensaje enviado.
**Estado:** HECHO

### H0.S1 — Descubrimiento
**CA:** cada falla está citada con su archivo. **DoD:** INVENTARIO.md y CATALOGO.md. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Inventario de piezas y contradicciones | Cada fila cita dónde está | leer `INVENTARIO.md` | HECHO |
| H0.S1.M2 | Catálogo propuesto | Los 35 actuales están y ninguno se marca mal | cruce con la semilla 23 → `evidencia/h0-cruce-catalogo.txt` | HECHO |

## H1 — El motor, con Finanzas
**CA:** Dado Tesorería, cuando abre su tablero, entonces ve cada cifra por moneda, con su evolución, sus huecos y su motivo, y coincide con el mayor.
**DoD:** pruebas con Postgres, Kafka y `svc_*` reales; cuadre contra el mayor; gates de seguridad y dinero.
**Estado:** TODO

### H1.S1 — Corregir lo que hoy muestra de más o mal
**CA:** nadie ve un valor que debía ir oculto. **DoD:** pruebas que fallan sin el arreglo. **Estado:** TODO (falta M4, que espera a E13)
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reporte de indicadores con mínimo de casos (C1); el área va en M4 | Un valor con 3 casos no sale en la consulta | `:servicios:auditoria:integrationTest --tests '*CU58Semillas*'` → `evidencia/h1-s1-verde.txt` | HECHO |
| H1.S1.M2 | Mínimo por punto de la serie y sin la cantidad exacta (C2, C3) | El punto con 3 casos no sale | `:servicios:auditoria:integrationTest --tests '*CU98*'` | HECHO |
| H1.S1.M3 | Serie y variación por versión (C4) | Con dos versiones no hay variación y cada punto dice la suya | mismo comando | HECHO |
| H1.S1.M4 | Áreas por cargo (C5, C6), cuando los permisos de E13 estén en `dev` | Contabilidad no recibe Sistemas; Dirección recibe todo; nadie pierde el tablero que usa | prueba web de autorización negativa | HECHO — `c85c087a9`, `AreasVisiblesTest` e `IndicadoresPermisosWebTest` (`claude/f1-cierre-tableros-20261227`) |
| H1.S1.M5 | Un mes no se compara con un día (C16) | La serie trae una sola granularidad y la variación usa el período inmediato | `:servicios:auditoria:integrationTest --tests '*CU98*'` | HECHO |
| H1.S1.M6 | La pantalla de reportes no promete un archivo (C17) | No ofrece formato y lo dice | `visual-reportes.e2e.ts` y pruebas de la pantalla | HECHO |

### H1.S2 — Foto, corrección, motivo y valor en vivo
**CA:** un día perdido aparece al día siguiente. **DoD:** pruebas de integración. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | ADR-098, con los diez puntos de R6 | Está escrito y responde a cada punto | archivo en `docs/Arquitectura` | HECHO |
| H1.S2.M2 | Esquema: moneda, corrección y motivo (`-h6`); el valor en curso pasa a M6 | Sin deriva contra una base nueva, y una base con datos viejos los conserva | `sql/aplicar.sql` dos veces → `evidencia/h6-esquema-y-cola.txt` | HECHO |
| H1.S2.M3 | Recuperar los últimos 7 días, también en `kyc` (`-h5`) | Con el trabajo apagado tres días, vuelven los días y el mes que cerró | `:plataforma:comun-mensajeria:integrationTest --tests '*PublicacionDeIndicadores*'` → `evidencia/h5-recuperacion.txt` | HECHO |
| H1.S2.M4 | Motivo de sin dato (`-h6`) | La API dice el motivo y nunca 0 | pacto `indicador-sin-valor` en los dos lados y `visual` del tablero | HECHO |
| H1.S2.M5 | Corrección de un valor ya guardado | Quedan las dos filas y se lee la última | `:servicios:auditoria:integrationTest --tests '*CURegistroDeIndicadores*'` | HECHO |
| H1.S2.M6 | Valor en curso, solo cantidades no sensibles | Un importe en curso no se publica | prueba de integración | HECHO — `5ed2cde03`, `CUIndicadoresEnCursoTest` (`claude/f1-cierre-tableros-20261227`) |
| H1.S2.M8 | Las áreas ven una publicación por mes, congelada (cambio de regla pedido tras los hallazgos de R5) | Un atacante con todo lo visible no llega a menos de cinco personas (`-h7`) | `:servicios:auditoria:integrationTest --tests '*CUAtaque*' --tests '*CUOcultamiento*'` → `evidencia/h7-ocultamiento.txt` | HECHO |
| H1.S2.M12 | Un importe con todas sus operaciones reversadas deja de publicarse (P1 de R6, `-h6`) | El tablero dice «sin datos» y «corregido», y la fila queda | `:servicios:auditoria:integrationTest --tests '*CUIndicadoresRetirados*'` | HECHO |
| H1.S2.M13 | `grupos` manda el usuario de cada cupo en el evento de período abierto, como campo opcional, y `aportes` lo guarda | La persona se cuenta aunque nunca haya emitido una orden, y un evento sin el campo se sigue leyendo | pacto en los dos lados y `:servicios:aportes:integrationTest --tests '*CUIndicadoresDeMora*'` | HECHO |
| H1.S2.M15 | La mora se calcula en cada moneda (`-h24`, P3 de R7) | Con cuotas en bolivianos y en dólares hay un importe de cada una, y la tasa cuenta las dos | `:servicios:aportes:integrationTest --tests '*CUIndicadoresDeMora*'` → `evidencia/h24.txt` | HECHO |
| H1.S2.M9 | Retención corregida con versión nueva (C7) y fórmula de comisiones (C8) | Lo ya publicado no cambia y dice desde cuándo rige | pruebas de `grupos` y `nucleo-financiero` | HECHO — `0f413cf3d` y `c550a3802`, `grupos`, `nucleo-financiero`, `EsperaPorMaduracionTest` (`claude/f1-cierre-tableros-20261227`) |
| H1.S2.M10 | El reporte no muestra la variación guardada (P2 de R6, `-h5`) | La columna ya no sale | `:servicios:auditoria:integrationTest --tests '*CU58Semillas*'` | HECHO |
| H1.S2.M14 | Un reverso resta en el mes en que ocurre, en seis importes con versión 2 (`-h7`) | El mes de la operación no cambia | `*CUReversoEnSuFecha*`, `*CUReversosDeGarantia*`, `*CUIndicadoresDeMora*` → `evidencia/h7-ocultamiento.txt` | HECHO |
| H1.S2.M7 | Mismo mensaje dos veces y consumidor caído | Un solo valor, y lo enviado con el servicio apagado llega al volver | `:servicios:auditoria:integrationTest --tests '*CUIndicadoresPorKafka*'` | HECHO |
| H1.S2.M11 | Las personas activas de un día no se recalculan después (P2 de R6, `-h6`) | Dos noches después sale «sin historia» y no un número mayor | `:servicios:identidad:integrationTest --tests '*CUIndicadoresDeIdentidad*'` | HECHO |

### H1.S3 — Indicadores y pantalla de Finanzas
**CA:** el tablero coincide con el mayor. **DoD:** cuadre pegado y capturas. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Tesorería desde el mayor, por moneda: seis indicadores nuevos (`-h8`) | Cada total coincide con la consulta directa | `:servicios:nucleo-financiero:integrationTest --tests '*Indicadores*'` → `evidencia/h8-tesoreria.txt` | HECHO |
| H1.S3.M7 | Lo entregado a participantes, desde el mayor (`-h8`) | Dos entregas de 430 netos, una revertida días después: 860, −430 y 430 en el mes | mismo comando → `evidencia/h8-tesoreria.txt` | HECHO |
| H1.S3.M8 | Dominancia con la regla del p %: umbral configurable y fuente citada (`-h11`). Condición de PRODUCCIÓN | Con cincuenta personas y una con casi todo, el mes no sale y dice por qué | `*CUAtaque*`, `*CUOcultamiento*`, `*PersonasDetras*` → `evidencia/h10-h11.txt` | HECHO |
| H1.S3.M9 | La cobertura suma todo lo ajeno, negocios incluidos, y lo que va en camino (P1 de R2, `-h8`) | Recargar 1.000 y comprar por 300 deja la cobertura en 1; si faltan 300 en custodia da 0,7 | `:servicios:nucleo-financiero:integrationTest --tests '*Indicadores*'` → `evidencia/h8-correcciones.txt` | HECHO |
| H1.S3.M10 | Un indicador que contiene a otro que las áreas ven queda solo para el libro (P1 de R5, `-h8`) | Con los dos a la vista el atacante llega a dos personas; con la regla, no | `:servicios:auditoria:integrationTest --tests '*CUAtaque*'` → `evidencia/h8-correcciones.txt` | HECHO |
| H1.S3.M11 | La cobertura en dos números, con y sin lo que va en camino, y su diferencia en plata (`-h12`) | Falta, sobra y cuadra se distinguen con texto; lo que sobra también se marca | `:servicios:nucleo-financiero:integrationTest --tests '*Indicadores*'`, pruebas del backoffice y `tableros-por-rol.e2e.ts` | HECHO |
| H1.S3.M12 | La custodia se explica con lo ajeno más comisiones e impuestos retenidos, y se muestra lo que queda sin explicar (`-h13`) | Con 100 de comisión retenida y 60 de faltante, sin explicar da −60 | `:servicios:nucleo-financiero:integrationTest --tests '*CUIndicadoresDeCustodia*'` | HECHO |
| H1.S3.M13 | Lo que los morosos le deben al fondo (1.2.02) no se espera en custodia, y lo que va en camino muestra sus días (P1 y P2 de R1, `-h13`) | Recargo, cobertura, entrega y pago del moroso dejan «sin explicar» en cero contando lo en camino | `:servicios:nucleo-financiero:integrationTest --tests '*CUIndicadoresDeCustodia*'` → `evidencia/h13-custodia.txt` | HECHO |
| H1.S3.M2 | Gráfico de evolución accesible en `packages/ui` (`-h9`) | Un hueco corta la línea, se recorre con el teclado y la tabla trae lo mismo, en los dos temas | `yarn ng test` de `packages/ui` → `evidencia/h9-evolucion.txt` | HECHO |
| H1.S3.M3 | Pantalla de Finanzas con evolución y comparación (`-h9`) | Cada número muestra su línea, el período anterior y el mismo mes del año pasado | `tableros-por-rol.e2e.ts` y capturas en tres anchos → `evidencia/h9-evolucion.txt` | HECHO |
| H1.S3.M4 | Clic que lleva a la lista, según permiso (`-h10`) | Sin permiso no hay enlace, y escribir la dirección no abre la lista | `tableros-por-rol.e2e.ts -g lista` y `listas.spec.ts` → `evidencia/h10-h11.txt` | HECHO |
| H1.S3.M5 | Los compuestos: ingresos, gastos y resultado, solo para el libro (`-h14`) | El resultado coincide con la consulta directa; sin una de las dos partes no se publica; las áreas no ven ninguno | `:servicios:nucleo-financiero:integrationTest --tests '*CUIndicadoresDeResultado*'` → `evidencia/h14-h15.txt` | HECHO |
| H1.S3.M14 | Una cuenta ajena en negativo no tapa el faltante de otra y se ve cuál es; los importes con signo muestran el período anterior (P2 de R6 y pedido de R1, `-h15`) | Se deben 999,99, el fondo está en −0,01 y hay 999,98: faltan 0,01 y se ve el fondo en negativo | `:servicios:nucleo-financiero:integrationTest --tests '*CUIndicadoresDeCustodia*'` y `tableros-por-rol.e2e.ts` → `evidencia/h14-h15.txt` | HECHO |
| H1.S3.M16 | Un saldo es solo para el libro (P1 de R5) y un importe sin medir lo dice (P3), `-h16` | Una persona paga 4.000 y entran cinco con 20, y con tres cierres seguidos: las áreas no ven nada de donde estimarla | `:servicios:auditoria:integrationTest --tests '*CUAtaque*'` → `evidencia/h16.txt` | HECHO |
| H1.S3.M17 | La deuda del moroso solo explica lo que le falta al fondo (P2 de R1), `-h16` | Sin plata en el fondo, se deben 700 y hay 600: faltan 100 | `:servicios:nucleo-financiero:integrationTest --tests '*CUIndicadoresDeCustodia*'` → `evidencia/h16.txt` | HECHO |
| H1.S3.M18 | Una cobertura dice 1 solo si alcanza justo (P2 de R6), y la prueba de lo retenido (P3 de R1), `-h17` | Con un centavo de menos dice 0,9999, y con uno de más 1,0001 | `:plataforma:comun-dominio:test` y `:servicios:nucleo-financiero:integrationTest` → 114 y 766, 0 fallas | HECHO |
| H1.S3.M15 | Los desgloses se ocultan con su total (sale de M5: hoy no hay ninguno, se escribe con el primero) | Con una sola parte oculta, también se oculta el total o la parte siguiente | prueba de integración | DESCARTADO en este cierre: no hay ningún desglose sobre el que probarlo; se escribe con el primero (decisión de la ejecutora, a confirmar) |
| H1.S3.M19 | La tarjeta dice cuándo un importe no sale del libro contable (`-h25`, pedido de la orquestadora) | Llevan la marca exactamente los importes cuya definición declara otra fuente, y ninguno del libro | `fuera-del-libro.spec.ts` y `tableros-por-rol.spec.ts` → `evidencia/h25.txt` | HECHO |
| H1.S3.M6 | La pantalla dice desde qué período hay datos (`-h9`) | La fecha es la del primer valor que ESE cargo puede ver | `:servicios:auditoria:integrationTest --tests '*CUOcultamiento*'` y prueba de la pantalla | HECHO |

## H2 — Armador
**CA:** Dado alguien que no es de sistemas, cuando elige indicadores, gráfico, período y filtros, entonces guarda su tablero y lo comparte con un cargo.
**DoD:** recorrido con servicios reales y autorización negativa.
**Estado:** TODO
### H2.S1 — Tableros propios
**CA:** el tablero vuelve igual al reabrirlo. **DoD:** pruebas de API y recorrido. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Guardar, copiar y borrar (CU-240, `-h18`) | Otra persona no puede editarlo | `:servicios:auditoria:integrationTest --tests '*CU240*'` y `TablerosWebTest` → `evidencia/h18.txt` | HECHO |
| H2.S1.M2 | Compartir con un área (CU-241, `-h18`) | Compartir no da acceso a un indicador ajeno | `:servicios:auditoria:integrationTest --tests '*CU241*'` → `evidencia/h18.txt` | HECHO |
| H2.S1.M3 | Pantalla del armador (`-h19`) | Se arma un tablero solo con el teclado | `npx playwright test e2e/tableros-propios.e2e.ts`, y capturas en tres anchos y dos temas → `evidencia/h19.txt` | HECHO |
| H2.S1.M6 | La jefatura del área toma un tablero sin dueña (`-h19`, pedido de la orquestadora) | Pasa a ser suyo, sigue compartido y la bitácora guarda a las dos personas | `:servicios:auditoria:integrationTest --tests '*CU241*'` y `TablerosWebTest` → `evidencia/h19.txt` | HECHO |
| H2.S1.M7 | Copia para un área sin las tarjetas que no ve (`-h21`, pedido de la orquestadora) | La copia trae solo lo que esa área ve y no se comparte sola | `armado.spec.ts`, `pantallas.spec.ts` y `tableros-propios.e2e.ts` → `evidencia/h20-h21.txt` | HECHO |
| H2.S1.M9 | Copiar dos tableros de igual versión desde el mismo cajón no se pisa (P3 de R5, `-h25`) | Dos tableros usan dos claves; repetir el mismo, la misma | `compartir-tablero.spec.ts` → `evidencia/h25.txt` | HECHO |
| H2.S1.M8 | Pasada visual de las pantallas de tableros (`-h23`, pedido de la orquestadora) | Lo que no cierra se ve primero, y todo vacío o error ofrece el paso siguiente | `tableros-por-rol.e2e.ts`, `tableros-propios.e2e.ts` y capturas en 360, 768 y 1280 → `evidencia/h23.txt` | HECHO |
| H2.S1.M4 | Metas fijadas antes del período | Una meta para un período empezado se rechaza | prueba de API | HECHO — `c550a3802`, `CUMetasTest`, `CUMetasApiTest`; aprobar espera que `TABLERO_META_APROBAR` se asigne a un cargo (`claude/f1-cierre-tableros-20261227`) |
| H2.S1.M5 | Avisos de umbral | Dos cruces el mismo día dan un aviso | prueba de integración | HECHO — `c550a3802`, `CUAvisosDeUmbralTest`, `CU80AvisoDeUmbralTest` (`claude/f1-cierre-tableros-20261227`) |

## H3 — Tableros de arranque, descarga y reportes
**CA:** Dado cada cargo, cuando entra, entonces ya tiene su tablero y lo puede bajar.
**DoD:** los diez tableros con datos y las descargas comparadas con la pantalla.
**Estado:** TODO
### H3.S1 — Las diez áreas
**CA:** cada tablero tiene datos o motivo. **DoD:** pruebas por servicio. **Estado:** TODO
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Contabilidad | Coincide con el mayor | pruebas de `nucleo-financiero` y `erp` | HECHO: `CU24IndicadoresTest`, `CUIndicadoresFinancierosTest`; `INGRESOS_PUBLICIDAD` sale solo si erp emite las cuentas de publicidad y solo para quien ve el libro |
| H3.S1.M2 | Riesgos y mora | Coincide con la consulta directa | pruebas de `aportes` y `garantia` | HECHO — `0f413cf3d`, pruebas de `aportes`, `garantia`, `entregas` (`claude/f1-cierre-tableros-20261227`) |
| H3.S1.M3 | Cumplimiento y Soporte | Ningún dato de reportes reservados | pruebas de `cumplimiento` | HECHO — decisión del dueño (2026-12-30): solo la cantidad y solo Cumplimiento. Entró en `3ff77eaf0` (`TableroDeCumplimientoRepositorio.java:53`, operación aparte del cálculo automático). Comprobado el 2026-12-30: `:servicios:cumplimiento` PedidosVencidos (8), CU45Cola (3) e Indicadores (5), 0 fallas → `evidencia/H3.S1.M3-pedidos-vencidos.txt`. El indicador automático `REQUERIMIENTOS_VENCIDOS` no se publica; no hay pantalla nueva. Tickets y reclamos: `c72da9952`, `994d50afe` |
| H3.S1.M4 | Operaciones | Coincide con la consulta directa | pruebas de `kyc` y `notificaciones` | HECHO — `c72da9952`, pruebas de `kyc` y `notificaciones` (`claude/f1-cierre-tableros-20261227`) |
| H3.S1.M5 | Marketing | Coincide con la medición de E8 | pruebas de `publicidad` | HECHO: `CLICS_EN_ENLACES` sobre `apertura_diaria` (`CUIndicadoresDePublicidadTest`, clics en enlaces); `AVISOS_COMERCIALES_ABIERTOS` (`CU184IndicadoresTest`) |
| H3.S1.M6 | Comercial | Coincide con la consulta directa | pruebas de `grupos` | HECHO — `0f413cf3d`, pruebas de `grupos` (`claude/f1-cierre-tableros-20261227`) |
| H3.S1.M7 | Sistemas y Dirección | Dirección ve de todas las áreas | prueba web | HECHO — `147c7df38`, `IndicadoresPermisosWebTest`, `e2e/tableros-por-area.e2e.ts` (`claude/f1-cierre-tableros-20261227`) |
| H3.S1.M8 | Descarga en CSV y PDF | Lo oculto en pantalla sale oculto | prueba del archivo | HECHO — `f3b7e4374`, `CU98ArchivoDelTableroTest` (`claude/f1-cierre-tableros-20261227`) |
| H3.S1.M9 | CU-58 genera y entrega el archivo, con permiso, rastro y vencimiento | El archivo trae lo mismo que la pantalla y vence | prueba de integración | HECHO — `f3b7e4374`, `CU58EntregarArchivoTest`; el reporte sensible no se entrega hasta decidir el cifrado (`claude/f1-cierre-tableros-20261227`) |
| H3.S1.M10 | Pieza común de documentos, modelo y CSV, en `comun-documentos` (`-h3`) | Ningún texto se ejecuta, con cuatro separadores | `:plataforma:comun-documentos:check` y LibreOffice real → `evidencia/h3-csv-libreoffice.txt` | HECHO |
| H3.S1.M11 | La misma pieza en PDF (`-h4`) | Cada página repite el encabezado, los totales van al final, 98 páginas entran en 32 MB y no hay más de dos a la vez | `:plataforma:comun-documentos:check`, páginas miradas → `evidencia/h4-pdf.txt` | HECHO |
| H3.S1.M13 | Tope de tres descargas vivas por persona (P2 de R6, `claude/e16-descargas-por-persona-20261225`, desde `dev`) | La descarga que pasa el tope se rechaza sin afectar a otros | `:plataforma:comun-documentos:test` → 76, 0 fallas; sin el tope, falla | HECHO |
| H3.S1.M12 | Una descarga lenta no deja sin PDF a los demás (P1 de R6, `-h4`) | Con dos descargas trabadas, un tercero recibe el suyo; una persona no junta dos | `:plataforma:comun-documentos:test --tests '*TurnosDePdf*'` → `evidencia/h4-pdf.txt` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Asientos de retiro y de transferencias todavía fuera de `dev` | Dos indicadores sin dato | Se calculan igual; muestran el motivo hasta que entren E1 y E15 |
| Permisos de E13 no listos | No se puede separar por área | Doble local con los permisos acordados, declarado en el reporte |
| E15 elige cómo se genera un PDF | Dos formas distintas | Se usa la suya; hasta entonces, solo CSV |
