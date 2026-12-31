# Reporte — cierre de los tableros

> **AVANCE: 19 / 38 — 50,0 %.**

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-tableros-20261227` (con `dev` `01862b914` unido)
- Peldaño: `TESTED`. No se ejercitó con los servicios levantados ni con Kafka real.

## Cierre (2026-12-29, con `dev` `cbc1d724d` unido)
- `testClasses`, `spotlessCheck`, `testBarrido`, `test`/`webTest` de `auditoria`, `garantia` y `nucleo-financiero`, y `test` de `comun-pruebas`: `BUILD SUCCESSFUL`. Backoffice `typecheck` y `lint`: salida 0. `verificar_*.py`: 0 fallas.
- `notificaciones` sin Docker: 27/27 (anulación 6, expediente 14, medidas 7). `CU80AvisosDelExpedienteKafkaTest` exige Kafka: no se corrió.
- La integración completa de `garantia` no se corrió: la corre la CI de la unión. Antes pasaron las clases dirigidas de anulación, cobertura y restricción.
- M19 salió de la rama por T11-2 (código del fondo segregado): revertido, guardado en `b64c2471c`. `CoberturaAutomatica` y `CoberturaRepositorio` quedan como en `cbc1d724d`.
- Contratos finales: auditoría 2.0.0 y garantia 7.0.0, las dos incompatibles (motivo en cada contrato).
- Modelo A §2 y §3: 16 filas `BLOQUEADO` por T11-2 (cita en el plan). No se escribió nada de eso.
- Despliegue: esquema y semillas antes que `nucleo-financiero`, `auditoria` y `garantia`; después el backoffice. Sin variables de entorno nuevas respecto de `dev`.

## Unión de la séptima (2026-12-29)
- Unida `7831a185d`. 337 restricciones. Las semillas quedan con los permisos de las dos ramas.
- Los dos cambios que estaban a medias tienen ahora sus pruebas dirigidas en verde: restricción propia (queda `A MEDIAS` solo por las suites completas, ver su plan) y bitácora reservada.
- Cobertura automática y `MODELO_A_HABILITADO`: siguen apagados.
- Para encender el modelo A sigue faltando todo lo de [`modelo-a-como-encender.md`](../../operacion/modelo-a-como-encender.md) (decisiones, §2 código que falta y §3 código a corregir).
- El tablero de pedidos de autoridades vencidos no se hizo: decisión pendiente.
- Las pruebas de `notificaciones` sin correr en este paso figuran arriba, en «Cierre». Evidencia: `evidencia/union-septima-20261229.txt`.
- Lo que este reporte dice más abajo sobre «nadie puede aprobar metas» ya no vale: la siembra unida le da `TABLERO_META_APROBAR` a `DIRECCION` (leído en la semilla).

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| M1 | Cada cargo ve las áreas que le tocan | pruebas de `auditoria` (`AreasVisiblesTest`) | PASS |
| M2 | El expediente nuevo enlaza al anulado que reemplaza | `ng test` de cumplimiento | PASS, `evidencia/expediente-reemplazo.txt` |
| M3 | Tablero en CSV y PDF; lo oculto sale sin número | `CU98ArchivoDelTableroTest`, e2e | PASS |
| M4 | CU-58 entrega el archivo con permiso, rastro y vencimiento | `CU58EntregarArchivoTest` | PASS (salvo reportes sensibles, ver Riesgos) |
| M5 | Metas: se proponen y aprueban antes del período | `CUMetasTest`, `CUMetasApiTest` | PASS |
| M6 | Avisos de umbral: uno por día, correo sin cifras | `CUAvisosDeUmbralTest`, `CU80AvisoDeUmbralTest` | PASS |
| M7 | Valor del mes en curso, solo cantidades | `CUIndicadoresEnCursoTest` | PASS |
| M8 | Retención v2 y comisiones | `grupos`, `EsperaPorMaduracionTest` | PASS |
| M10 | Contabilidad, con transferencias entre personas e ingresos por publicidad | `nucleo-financiero`, `erp` | PASS |
| M11 | Riesgos y mora | `aportes`, `garantia`, `entregas` | PASS |
| M13 | Operaciones | `kyc`, `notificaciones` | PASS |
| M15 | Comercial | `grupos` | PASS |
| M16 | Sistemas y Dirección en el backoffice | `e2e/tableros-por-area.e2e.ts`, `AreasVisiblesTest` | PASS |
| M17 | El aviso de umbral comprueba el permiso en `identidad` al mandar; quien lo perdió no lo recibe | `CU80AvisoDeUmbralTest`, `CU98PermisoVigenteTest`, `PermisosVigentesPorHttpTest`, `CUAvisosDeUmbralTest` | PASS |
| M18 | La descarga respeta las áreas y CU-58 recorta y oculta | `IndicadoresPermisosWebTest`, `CU58EntregarArchivoTest` | PASS |
| M14 | `CLICS_EN_ENLACES`: clics de enlaces y páginas por día, sin robots (E9 ya entró) | `CUIndicadoresDePublicidadTest` · publicidad test, webTest, integrationTest y cobertura | PASS |

## A medias
### M12 — Cumplimiento y Soporte
- Qué anda: cumplimiento, reclamos y los dos de tickets (`994d50afe`; `conversaciones` 64 / 140 / 249 en verde).
- Qué no anda: falta `REQUERIMIENTOS_VENCIDOS`.
- Qué falta exactamente: lo destraba el dueño: decidir si el cálculo automático puede contar requerimientos.
- Dónde quedó: subido y compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| M9 (desgloses) | DESCARTADO | No hay ningún desglose todavía; la regla se escribe con el primero. A confirmar. |
| M19 (cobertura solo sobre expedientes abiertos) | BLOQUEADO por T11-2 | Opinión de Cumplimiento (L-01) o que el dueño levante T11-2. Guardado en `b64c2471c` |
| H2.S2.M1 reparto de lo incobrable | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S2.M2 cierre tras una cobertura | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S2.M3 billetera del fondo al abonar | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S2.M4 CU-29 y cierre | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M1 SaldoDelFondoEnElMayor | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M2 CriterioDeResiduo | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M3 crear el fondo | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M4 AporteAlFondoDelModeloA | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M5 CoberturaAutomatica | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M6 RecargoPorMoraAutomatico | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M7 RecuperacionDeLaDeudaConElFondo | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M8 SolvenciaPeriodicaDeLosFondos | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M9 CierreDelCicloDelFondo | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M10 oyente devolucion_calculada | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M11 oyente cobertura_sin_saldo | BLOQUEADO por T11-2 | Igual que M19 |
| H2.S3.M12 oyente fondo_en_alerta | BLOQUEADO por T11-2 | Igual que M19 |

## Variables
| Variable | Valor por defecto | Nota |
|---|---|---|
| `TABLEROS_CARGOS_QUE_VEN_TODO` | `EXECUTIVE_READONLY,AUDITOR_INTERNO,AUDITOR_READONLY,SUPER_ADMIN,DIRECCION` | `auditoria`; el compose ya la pasa |
| `INDICADORES_RELLENO_MESES` / `_DIAS` | servicio 0; compose 13 / 35 | ahora la leen también `cumplimiento`, `erp`, `notificaciones`, `publicidad` |

| `NOTIFICACIONES_CONSULTAS_HABILITADO` y la cuenta `NOTIFICACIONES_SERVICIO_*` | `false` | **Sin esto no sale ningún correo de aviso de umbral**: no se puede comprobar el permiso y el mensaje termina en `.DLT` |
| `ERP_FACTURAS_PUBLICIDAD_HABILITADO` y `_DIAS_VENCIMIENTO` | `false` | ya existían; apagadas, `INGRESOS_PUBLICIDAD` no tiene asientos que sumar |

`auditoria.archivos.maximo-de-paginas: 100` es configuración fija. `auditoria` depende ahora de `comun-documentos`.

## Cambio de base (SQL)
Todo en `sql/`, generado; En una base PostgreSQL 16 desechable con el esquema de `dev` `01862b914`, `sql/aplicar.sql` de la rama de entonces corrió dos veces sin error (`evidencia/base-existente.txt`). No se repitió sobre la base de `dev` actual.
- Tablas nuevas: `auditoria.meta_de_indicador`, `aviso_de_umbral`, `aviso_emitido` (sin UPDATE ni DELETE), `indicador_en_curso`.
- `ck_area_de_tablero_area` se amplía (DROP y ADD del CHECK).
- Semillas: `15-eventos-y-plantillas` (evento y plantilla del aviso), `23-indicadores-tableros`.

## Orden de despliegue
1. `sql/aplicar.sql` y después `sql/60_semillas/sembrar.sql`.
2. Temas: los que lista `python3 scripts/listar_topicos.py` (en particular `aportaya.auditoria.umbral_cruzado`, los `indicador_calculado` / `indicador_sin_valor` de cada servicio y sus `.DLT`).
3. `identidad` primero (operación nueva `comprobarPermisoVigente`, contrato 2.41.0), después `notificaciones`, los demás servicios dueños de indicadores y por último `auditoria`.
4. Backoffice.

## Evidencia
- `evidencia/pruebas-java.txt`: 12 769 pruebas de Java, 0 fallas, 0 salteadas; la puerta de cobertura de `comun-pruebas` falla (no lo modifica la rama).
- `evidencia/backoffice-y-verificadores.txt`, `evidencia/base-existente.txt`, `evidencia/expediente-reemplazo.txt`, `evidencia/riesgos-y-mora.txt`.
- Capturas de las pantallas cambiadas: 24 (tres anchos, dos temas), miradas, tomadas antes de unir `dev`. No se versionan y no se publicaron como adjunto: quedaron en el contenedor de la sesión.

## No cubierto
Kafka real y servicios levantados. Envío real del correo. Backoffice contra el backend real (el e2e lo simula). Capturas posteriores a la unión de `dev`.

## Desvíos del plan
- `CUAvisosDeUmbralTest` cambió una expectativa por la revisión: ahora el aviso de un indicador que ya no se ve aparece en la lista, para poder apagarlo.
- «Dirección y Auditoría ven todo» no funcionaba con un token real (compara el cargo, que viaja entre los permisos): corregido, con su prueba.
- `FamiliasVisiblesTest` se reemplazó por `AreasVisiblesTest`: cambió el requisito (áreas por cargo).
- La pantalla de reportes ahora ofrece archivo y su prueba cambió con ese requisito.
- Dos expectativas cambiaron en `PublicacionDeIndicadoresRepositorioTest`.

## Cambios visibles al desplegar

- Tesorería, Contabilidad y Auditoría (los cargos de `TABLEROS_CARGOS_QUE_VEN_EL_LIBRO`) empiezan a ver los importes del día que antes no veían. Es lo buscado (coordinación, 27/12).
- El tablero de Marketing suma «Clics en enlaces»: hace falta sembrar `23-indicadores-tableros.sql`.

## Riesgos residuales

- `comun.bitacora_evento.reservada` no entra en el hash de la cadena: cambiar la marca no la rompe, así que la cadena no la protege.
- El bloqueo de `bitacora_evento` al aplicar el cambio dura hasta el `COMMIT` de `aplicar.sql`: ventana corta en la que no se escribe la bitácora.
- Sin M19, la cobertura automática no mira si el expediente fue anulado. Hoy no actúa (`MODELO_A_HABILITADO` apagado); hay que resolverlo antes de encenderlo.

- Corregido después de la sexta: las cifras reservadas al libro (`TABLEROS_CARGOS_QUE_VEN_EL_LIBRO`) se comparaban solo con el rol del token; ahora también con los cargos que viajan en él (`IndicadoresPermisosWebTest.publicoConTokenReal`). Reemplaza lo que este reporte diga antes sobre ese punto.

- Quien se queda sin ningún permiso de tablero deja de recibir el aviso de umbral, pero no puede verlo ni apagarlo por la API: las rutas de avisos piden un permiso de tablero. Abrirlas a todo operador dejaba tareas sin pantalla (`tareas-por-rol.spec.ts`); falta una pantalla para eso.
- **Ya estaba en `dev` y no se cambió:** `TABLEROS_CARGOS_QUE_VEN_EL_LIBRO` se compara con el rol del token, que para el personal es `BACKOFFICE` u `OPERADOR`. Hoy ningún cargo ve las cifras reservadas al libro, `INGRESOS_PUBLICIDAD` incluido. Corregirlo muestra más importes: lo decide quien revisa o el dueño.
- **Las metas las aprueba Dirección** (dueño, 2026-12-27). Hasta unir `claude/f1-cierre-roles-20261227`, que crea `DIRECCION` con `TABLERO_META_APROBAR`, nadie puede aprobar. **Al unir las dos ramas hay que borrar** la línea `nadie POST /indicadores/metas/{metaId}/aprobacion` de `tareas-que-no-cierran.txt`, o `tareas-por-rol.spec.ts` falla.
- Los cargos que solo tienen `AUDITORIA_LEER` dejan de ver indicadores.
- El archivo de un reporte sensible no se entrega hasta que el dueño decida el cifrado. XLSX no se entrega.
- Una cantidad en curso que vuelve a 0 conserva la última cifra provisoria hasta el cierre.
- `ALR-80` a `ALR-82` no se usaron.

## Decisiones y ambigüedades
| Supuesto tomado | A quién confirmar |
|---|---|
| El archivo de CU-58 se vuelve a generar y solo se entrega si coincide la huella | Dueño |
| «Reportes en plazo» cuenta enviados o aceptados a tiempo; los nunca generados no entran | Cumplimiento |
| Vencido por cobrar y por pagar incluye lo que vence el día del cierre | Contabilidad |
| La meta la propone quien ve el área (`TABLERO_COMPARTIR`), la aprueba otra persona y aprobada no cambia | Dueño |
| El aviso de umbral es un correo transaccional sin cifras, sobre el valor mensual visible | Dueño |
| Operaciones no ve `ENTREGAS_PENDIENTES` ni el tiempo de turno | Dirección |

## Actualización 2026-12-30 (recorridos2)
H1.S1.M12: HECHO, ver evidencia/H1.S1.M12-sin-reservados.txt. Las secciones de arriba son del cierre anterior.
