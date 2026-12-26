# Plan — Preparar los pases de `dev` a `test` y de `test` a `main` (D1)

- Fecha: 2026-12-25 · Repos: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-24-pase-test/` (ramas de los PR #1001 y #1003, ajenas: se reusan, no se tocan)
- Resultado observable: la orquestadora puede fusionar los dos pases con riesgos, variables, respaldo y vuelta atrás ya ensayados, y una persona con acceso al servidor puede seguir una sola guía.
- Kill-test: levantar una base con el esquema y las semillas de `test` (5b391ffd8), aplicarle el `dev` del momento y encontrar una fila perdida no declarada, un servicio que no arranca o una vuelta atrás que falla.

## Alcance
- IN: `docs/trabajo/2026-12-25-d1-pases/**`; ensayo en Docker de este contenedor; ramas y PR de los pases cuando la orquestadora avise.
- OUT: cualquier servidor; fusionar; ramas y PR ajenos; código de producto, salvo los dos PR chicos que pidió la orquestadora (landing y autodespliegue); abrir los PR de los pases antes del aviso; `.github/.trivyignore`, `osv-scanner.toml`, versión de Tomcat.
- Ambigüedades: «`dev` completo» lo declara la orquestadora. El commit que corre hoy en TEST no se puede comprobar desde acá: se ensaya desde 5b391ffd8 (lo que dice la rama) y se cita el ensayo ajeno desde 63f1ed691.

## H1 — Saber qué frena cada pase
**CA:** Dado el estado del momento, cuando la orquestadora mira la matriz, entonces sabe por condición qué falta, quién la cierra y si frena TEST o producción.
**DoD:** las 21 filas con evidencia citada; riesgos de `main` con comandos.
**Estado:** HECHO (la matriz se actualiza hasta el pase)

### H1.S1 — Matriz y riesgos
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Matriz de las 21 condiciones | 21 filas, cada una con evidencia propia | `grep -cE '^\| [0-9]+ \|' MATRIZ-CONDICIONES.md` → 21 | HECHO |
| H1.S1.M2 | Riesgos de `main`: landing | dice qué se publicaría y cómo evitarlo | `git diff origin/main origin/dev -- landing` citado en RIESGOS-MAIN.md | HECHO |
| H1.S1.M3 | Riesgos de `main`: 40 commits de dependencias | dice qué retrocede y qué avisos de seguridad cambia | comparación de versiones en `evidencia/` | HECHO |
| H1.S1.M4 | Primer informe a la orquestadora | mensaje entregado | respuesta de `send_message` | HECHO |

## H2 — Pase ensayado de verdad
**CA:** Dada una base como la de `test`, cuando se aplica `dev`, entonces no se pierde nada no declarado, arrancan los 17 servicios y se puede volver atrás.
**DoD:** salidas literales en `evidencia/`.
**Estado:** HECHO para `d3d7f9ca5`; se repite con el `dev` final (H4.S1.M1)

### H2.S1 — Datos
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Base de partida 5b391ffd8 con semillas | conteo por tabla guardado | `evidencia/base-antes.txt` | HECHO |
| H2.S1.M2 | Respaldo restaurado y comparado | mismas filas y contenido | diff vacío | HECHO |
| H2.S1.M3 | Esquema de `dev` aplicado | ninguna tabla pierde filas salvo lo declarado | comparación antes/después | HECHO |
| H2.S1.M4 | Deriva cero | sin diferencias contra base limpia salvo lo declarado | diff de catálogos | HECHO |
| H2.S1.M5 | Semillas dos veces | la segunda no inserta | conteos iguales | HECHO |

### H2.S2 — Servicios y vuelta atrás
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S2.M1 | 17 servicios de `dev` arrancan sobre la base pasada | 17 `UP` | readiness de cada uno | HECHO |
| H2.S2.M2 | Vuelta atrás: respaldo restaurado y código 5b391ffd8 | servicios viejos `UP` y una operación real responde | readiness + operación | HECHO |
| H2.S2.M3 | Tiempo sin servicio | minutos medidos por tramo | marcas de hora | HECHO |

## H3 — Lo que necesita quien opera
**CA:** Dada una persona con acceso, cuando sigue la guía, entonces cada paso tiene comando y comprobación.
**DoD:** guía y tabla de variables sin valores secretos.
**Estado:** EN CURSO

### H3.S1 — Variables y guía
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Diferencia de variables para TEST | toda variable nueva con secreta/valor/efecto | diff de compose reproducible | HECHO |
| H3.S1.M2 | Diferencia para producción beta | ídem | ídem | HECHO |
| H3.S1.M3 | Guía única | pasos numerados con comprobación | revisión contra el ensayo | HECHO |

### H3.S2 — Encargos que sumó la orquestadora (2026-12-25, 05:00 a 05:20 UTC)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Landing sin datos falsos y publicación a mano | PR a `dev` | capturas en 3 anchos y 2 temas; `verificar_boveda.py` | HECHO |
| H3.S2.M2 | Los 13 avisos contra las excepciones | cada uno con uso y versión corregida | `AVISOS-DE-SEGURIDAD.md` | HECHO |
| H3.S2.M3 | TEST ofrece «Simular carga» | PR a `dev` | `probar_reconstruir.sh` sin fallos | HECHO |
| H3.S2.M4 | Condiciones 22 a 25 y pasos del portal | en matriz y guía | revisión | HECHO |
| H3.S2.M5 | Ensayo con un solo comando | otra sesión lo levanta desde cero | `todo.sh` en carpeta nueva termina con 18 sanos | HECHO |
| H3.S2.M6 | Producción no sirve pagos ni cobros del ERP | PR a `dev` | `test_generar_gateway.py` y `probar_guardia.sh` sin fallas | HECHO |
| H3.S2.M7 | Plan de Kafka y Spring Boot | versiones, riesgo y prueba | `PLAN-ACTUALIZACIONES.md` | HECHO |
| H3.S2.M8 | Causa del reinicio de PostgreSQL | causa demostrada | reproducirlo | HECHO |
| H3.S2.M9 | Dueño del esquema sin superusuario | los dos casos ensayados | con y sin `BYPASSRLS` | HECHO |
| H3.S2.M10 | Kafka 8.2.5 con los 17 servicios, y PR preparado sin abrir | 17 sanos y mensajes conservados | `ensayo/kafka.sh` y `ensayo/kafka-trafico.sh` | HECHO |
| H3.S2.M11 | Prueba intermitente `accesibilidad-teclado` del sitio público (#1024) | falla reproducida a voluntad y corregida sin reintentos ni plazos | navegador retrasado 1,5 s: antes 3 de 3 mal, después 5 de 5 bien | HECHO |
| H3.S2.M12 | La cabecera del sitio no se mueve cuando llega la ayuda (#1027) | nada se mueve ni se desborda, en 5 anchos y 2 temas | `cabecera-estable`: 6 de 7 mal con el código viejo, 7 de 7 bien con el nuevo; capturas miradas | HECHO |
| H3.S2.M13 | El guion del esquema frena sin `BYPASSRLS` (#1028) | la base queda idéntica | `ensayo/permiso-esquema.sh` | HECHO |
| H3.S2.M14 | Alta de cliente completa y rol a personal, después del pase | 0 pasos mal | `ensayo/alta.py` | HECHO |
| H3.S2.M15 | Grafana con dirección https e ingreso, preparado sin publicar | se entra solo con clave; Prometheus y Loki no se ven desde afuera | `probar_grafana.sh`: 27 comprobaciones, 0 fallas (#1030) | HECHO |
| H3.S2.M16 | Ningún servicio desplegado arranca sin su cuenta (#1038) | los once, con y sin cuenta | `ensayo/cuentas-de-servicio.sh` | HECHO |
| H3.S2.M17 | Ningún texto público promete cobertura del fondo (#1039) | sin promesas en lo compilado | búsqueda en `dist` y capturas miradas | HECHO |
| H3.S2.M18 | Transferir y comprar sin código se rechaza, con comando para la guía | 422 y saldo igual | `ensayo/sin-codigo.py`, con la rama de #1037 | HECHO |
| H3.S2.M19 | La app vieja pide actualizarse (#1049) | se ve el aviso, la app sigue andando y hay a dónde ir | seis pruebas de la app, una de Kong y capturas miradas | HECHO |
| H3.S2.M20 | Las pruebas de navegador de la app corren en CI (#1050) | las cinco, sin aflojar controles | el mismo comando, 5 de 5; falta verlo en Actions | HECHO |
| H3.S2.M22 | El autodespliegue frena si falta una cuenta de servicio (#1051) | no construye, no toca la base ni baja nada | `probar_reconstruir.sh`: 44 bien, 0 fallas | HECHO |
| H3.S2.M23 | Límite de tiempo en los trabajos del CI (#1050) | todos los que lo admiten, sin otro cambio | comparación trabajo por trabajo del YAML | HECHO |
| H3.S2.M24 | Un interruptor mal escrito no deja arrancar (condición 72) | ocho valores en los 17 servicios | `ensayo/interruptores.py`: 136 corridas, 0 mal | HECHO |
| H3.S2.M25 | #1034 no viola datos viejos | filas iguales e índice válido | `ensayo/cotizaciones-viejas.sh` termina sin FAIL en el esquema nuevo | HECHO |
| H3.S2.M26 | La guía cuenta los expedientes abiertos y firmes | siete casos bien clasificados | `ensayo/expedientes-de-mora.sql` | HECHO |
| H3.S2.M27 | Orden de #1034 a #1036 sin retiros a medias | rechaza sin retener si falta alguien | `CU11RetiroRechazadoTest` y `CU11DespachoDeRetirosTest`: 18 de 18 | HECHO |
| H3.S2.M28 | Repetidos que harían fallar los índices de #1043 | la consulta los ve antes del corte | sembrados dos: la consulta da 1 y el esquema falla | HECHO |
| H3.S2.M29 | Probar la lectura de Coolify antes del corte | SEGUIR o PARAR con motivo, sin desplegar | `ensayo/mirar-cuentas.sh`, cinco casos con Coolify simulado | HECHO |
| H3.S2.M30 | P2 de R6 en #1051: la excepción solo vale si `PERFIL_SPRING` es `local` o `test` | con otro perfil, frena | `probar_reconstruir.sh` con ese caso | HECHO |
| H3.S2.M31 | El pase desde `test` 5b391ffd8 y desde e74ddb1b6 | mismo esquema y filas | `ensayo/dos-bases.sh` | HECHO |
| H3.S2.M32 | Las consultas previas andan en las dos versiones | ninguna da error | `ensayo/consultas-de-la-guia.sh` | HECHO |
| H3.S2.M33 | Pruebas de arranque con cuenta sintética en #1038, #1051 y #1054 | suite de los 17 en verde en las tres | los cinco corredores, sin fallas | HECHO |
| H3.S2.M34 | Una base de `main` se actualiza a `dev` sin cortarse | dos pasadas bien, mismas filas, ninguna pieza faltante | `ensayo/base-de-main.sh` | HECHO |
| H3.S2.M35 | La guía aplica el esquema nuevo sobre la copia del respaldo antes del corte | una fila en falta se ve ahí y la base viva no cambia | ensayo con una fila mala y sin ella | HECHO |
| H3.S2.M36 | La guía comprueba la corrida completa del CI, el tipo de cambio, la espera de la cuenta destino, los superusuarios y las funciones incompatibles | cada control dice `SEGUIR` o `PARAR` en los casos bien, límite y mal | `evidencia/consultas-nuevas.txt` | HECHO |
| H3.S2.M37 | Condición 117: cada servicio con su cuenta del almacén de archivos, limitada a su carpeta | con la cuenta de uno, leer, listar o escribir en la carpeta de otro da error; en producción un servicio con una cuenta amplia no arranca | ensayo con MinIO real, las 16 combinaciones, y suite de `comun-archivos` | HECHO |
| H3.S2.M38 | P1 de T2: el guion crea la cuenta de `aportes` (#1099) | en una base real la crea una vez y una prueba exige todas las del compose | `test_generar_compose.py` y dos corridas del guion | HECHO |
| H3.S2.M39 | Condición 131: endurecimiento de funciones y roles de la base | la prueba de humo lo exige en todas, también en las nuevas; dos aplicaciones iguales; suites con roles reales en verde | `prueba_humo.sql`, control de T1 y los cinco corredores | HECHO |
| H3.S2.M40 | Condición 130: la base limita qué retenciones libera la titular | cada caso rechazado con SQL directo; el vencimiento programado sigue andando | prueba de integración | HECHO |
| H3.S2.M41 | #1100: sumar `paginas-de-enlaces/`, de `publicidad` | `publicidad` alcanza sus dos carpetas y nadie más | `cuentas-del-almacen.sh comprobar` | HECHO |
| H3.S2.M42 | Las cuentas de servicio se comprueban con un token y se resincronizan (#1127) | con otra clave en la base, lo detecta y lo repara sin borrar | `aprovisionar_cuentas_servicio_test.sh --comprobar` | HECHO |
| H3.S2.M43 | Qué hace `CODIGO_CORREO_FIJO` | alta sin correo; rechazado fuera del alta | ensayo con identidad real | HECHO |
| H3.S2.M44 | Condición 135 con el `nucleo-financiero` viejo encendido | se rechaza y no se pierde plata | ensayo en Docker | HECHO |
| H3.S2.M45 | Memoria de `identidad` y los 17 servicios juntos (condición 171, #1136) | con la mitad de E17: 1, 3, 11, 40 y 100 ingresos, sin reinicios ni esperas de 30 s | `ensayo/ingresos.py` | HECHO |
| H3.S2.M46 | Reproceso del reembolso apartado, con el servicio nuevo | se paga una vez, también si se reprocesa tres | `ensayo/reembolso-apartado.sh` | HECHO |
| H3.S2.M21 | Cada afirmación pública con su respaldo (#1039) | la que no lo tiene, se saca | `AFIRMACIONES-PUBLICAS.md` | HECHO |

## H4 — Pases abiertos
**CA:** Dado el aviso de la orquestadora, cuando se abre cada PR, entonces no tiene conflictos y su CI está en verde.
**DoD:** PR y checks.
**Estado:** BLOQUEADO (`DECISION_REQUIRED`: la orquestadora declara `dev` completo)

### H4.S1 — PR
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Reensayo con el `dev` final | H2 repetido sobre ese commit, partiendo de `test` e0e600dbc (o el que haya ese día) | evidencia con el sha | TODO |
| H4.S1.M2 | Rama y PR a `test` | sin conflictos: choca en el contrato de `nucleo-financiero`, los catálogos, Postman, `HechosPorHttp.java` y `FixturaDeBilletera.java` (medido con a1cea2507 y 88e35be31). Va lo de `dev`, y los generados se regeneran, `test` sin moverse desde la comparación, CI verde | `gh api .../pulls/N` | TODO |
| H4.S1.M3 | Rama y PR a `main` | TEST verificado antes; sin datos de ejemplo publicados | ídem | TODO |
| H4.S1.M4 | REPORTE.md | tres secciones y avance en la primera línea | `python3 .claude/hooks/report_gate.py` | TODO |

## Riesgos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| `dev` cambia después del ensayo | evidencia vencida | repetir H2 sobre el commit final |
| Dos PR a `test` compiten (#1001, #1003) | pase de un commit viejo | avisar a la orquestadora; no se tocan |
| Variables guardadas en Coolify no visibles | un servicio no arranca | la guía las comprueba antes |
