# Reporte — cierre de los tableros

> **AVANCE: 32 / 38 — 84,2 %.**

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-tableros-20261227` (con `dev` `01862b914` unido)
- Peldaño: `TESTED`. No se ejercitó con los servicios levantados ni con Kafka real.

## Filas del modelo A (2026-12-30, rama `claude/f1-fondo-cierre-20261230`)

- 17 filas revisadas: 13 `HECHO`, 4 `DESCARTADO`. Detalle en el plan; salida en `evidencia/filas-modelo-a-20261230.txt`.
- Además: la reversa de un reintegro deja su marca también cuando anuló una partida; y las partidas a aclarar se devuelven a quien
  las pagó con dos personas y motivo (`/garantia/partidas-a-aclarar`), apagado con el interruptor del modelo A.
- Peldaño `TESTED`. Sin Kafka ni servicios levantados. `MODELO_A_HABILITADO` sigue apagado.

Asiento de una devolución y lo que queda en el mayor (datos sintéticos; identificadores recortados):

```text
ASIENTO-PARTIDA {"monto": "30.00", "moneda": "BOB", "asiento": {"origenId": "ad6fe219…", "partidas": [{"debe": "30.00", "haber": "0.00", "cuenta": "CUENTA_POR_COBRAR_AL_MOROSO", "moneda": "BOB"}, {"debe": "0.00", "haber": "30.00", "cuenta": "SALDO_USUARIOS", "moneda": "BOB"}], "origenTipo": "AJUSTE"}, "grupoId": "2712eaf5…", "bolsillo": "FONDO", "partidaId": "ad6fe219…", "usuarioId": "88e2548e…"}
ASIENTO-PARTIDA-MAYOR FG.BOB.00000007 debe=10.00 haber=0.00
ASIENTO-PARTIDA-MAYOR SU.BOB.00000006 debe=0.00 haber=10.00
```

Cuadre: en `garantia`, lo aclarado en el fondo pasa de 30.00 a 0.00 y el saldo del fondo no se mueve (200.00); en el mayor, débito y
crédito suman 10.00 cada uno, y repetir el hecho no asienta de nuevo (`CU29PartidaAAclararTest`, `CU24RecuperacionEnBilleteraTest`).

Decisiones provisorias, a confirmar por el dueño:
- Las dos firmas usan los permisos del reparto de recargos (`REPARTO_RECARGOS_PREPARAR` y `_AUTORIZAR`).
- La única salida de una partida es devolverla a quien la pagó; una sin pagador registrado no se puede devolver desde ahí.
- Las cuatro filas `DESCARTADO`: borrar el código viejo cuando lo confirme.

No cubierto: no hay pantalla; `grupos` no expone `destinatarios-de-avisos`, así que los avisos del fondo están probados con un doble y
no llegarían a nadie con los servicios levantados.

### Vuelta de la revisión (2026-12-30, después de `25faa060ce`)

- Unida `origin/dev` (#1269, #1270, #1271); lo generado se regeneró con sus guiones.
- Rojo antes, verde después: en las 12 filas `HECHO` que solo tenían verde se quitó el arreglo de a uno, la prueba falló y se
  volvió a poner (`evidencia/rojo-por-fila-20261231.txt`). Lo mismo con la reversa de abajo.
- Reversa de un cobro cuya partida ya se devolvió: antes se deshacía entera y quedaba en la cola muerta. Ahora el abono se
  revierte, la partida queda marcada `PARTIDA_DEVUELTA_REVERSADA` y ALR-86 la muestra. Con una
  reposición la billetera del fondo queda corta y el cierre se frena por cuadre (`CUCierreTrasReversaTest`). Con un aporte no:
  esa partida solo nace con el fondo ya cerrado, así que no hay cierre que frenar. Con un sobrante la plata sale del pozo y el
  cuadre del fondo no la ve (leído en el código, sin prueba). En esos dos casos queda solo en ALR-86 (pregunta 2). La marca no se borra sola: la
  tabla solo admite altas.
- Guardia: salieron los tres faltantes `DESCARTADO`; esas tres clases ya no son componentes y `FirmasDelReparto` usa solo CU-29.
  El modelo A sigue sin poder encenderse: faltan el nivel de puntualidad y los destinatarios de los avisos en `grupos`.
- `garantia.partida_devuelta` llega a núcleo por su oyente en los dos casos (reposición y sobrante), con el pacto
  `contratos/pactos/garantia-nucleo-partida-devuelta.json`, que `garantia` cumple al emitir. El mensaje Kafka se construye en la
  prueba: no hay broker.
- La segunda falla de la corrida de 1612 pruebas de núcleo fue `CU10RechazosTest` «rechaza por R-AUD-10»: esperaba 0 eslabones
  rotos de la cadena y halló 3; sola pasa. Depende de lo que dejan otras pruebas en la misma base.

- Guardia: figura también «no hay reparto de recargos cuando quedan deudas vivas», y la guía anota como requisitos antes de
  encender el sobrante que no frena, la marca sin salida y el CU-29 manual que no compara con el libro (esto y lo del
  sobrante: leído en el código, sin prueba).

Preguntas para el dueño (no se decidió ninguna):

1. Si al cerrar hay recargos por mora y todavía hay deudas vivas, ¿cómo se reparten esos recargos? Recomendado: el cierre nuevo
   los incluye con su firma, en proporción a lo que cada persona cumplida pagó.
2. Si se revierte un cobro cuya partida ya se devolvió, ¿quién pone ese importe? Recomendado: registrarlo como deuda de esa
   persona con ese mismo fondo, con aviso y plazo de descargo.

Corridas sobre la unión (PostgreSQL 16 local, cada integración sola en su base):

| Servicio | unitarias | contrato | integración |
|---|---|---|---|
| `nucleo-financiero` | 327/327 | 51/51 | 1628/1628 (en esta corrida `CU10RechazosTest` pasó) |
| `garantia` | 194/194 | 15/15 | 430/430 |
| `aportes` | 131/131 | 8/8 | 621/621 |
| `entregas` | — | — | 467/467 |
| `auditoria` | — | — | 266/267 |

La que falta en `auditoria` es `CU159AntesDeArrancarKafkaTest`: usa Testcontainers y en esta máquina no hay Docker (entorno; la
prueba la CI). Juntar varias suites de `garantia` o `aportes` en una sola base da choques de claves de las fixturas; solas pasan.

## Cierre (2026-12-29, con `dev` `cbc1d724d` unido)
- `testClasses`, `spotlessCheck`, `testBarrido`, `test`/`webTest` de `auditoria`, `garantia` y `nucleo-financiero`, y `test` de `comun-pruebas`: `BUILD SUCCESSFUL`. Backoffice `typecheck` y `lint`: salida 0. `verificar_*.py`: 0 fallas.
- `notificaciones` sin Docker: 27/27 (anulación 6, expediente 14, medidas 7). `CU80AvisosDelExpedienteKafkaTest` exige Kafka: no se corrió.
- La integración completa de `garantia` no se corrió: la corre la CI de la unión. Antes pasaron las clases dirigidas de anulación, cobertura y restricción.
- M19 salió de la rama por T11-2 (código del fondo segregado): revertido, guardado en `b64c2471c`. `CoberturaAutomatica` y `CoberturaRepositorio` quedan como en `cbc1d724d`.
- Contratos finales: auditoría 2.0.0 y garantia 7.0.0, las dos incompatibles (motivo en cada contrato).
- Modelo A §2 y §3: al 29/12 estaban frenadas por T11-2; ver la sección del 30/12.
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
| H2.S3.M6 | DESCARTADO | reemplazada por el recargo por mora de `aportes` (D34), que ya entra al fondo; llamarla cobraría dos |
| H2.S3.M7 | DESCARTADO | reemplazada por `ReintegrarAlFondo` (deuda de esa cuota, nunca de otro grupo) |
| H2.S3.M9 | DESCARTADO | reemplazada por `CierreDelFondoDelModeloA` (ADR-056 A5); la vieja reparte mal y la guardia no deja encender mientras se la llame |
| H2.S3.M10 | DESCARTADO | reemplazada: el cierre nuevo publica `garantia.fondo_devuelto`, no `devolucion_calculada` |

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
