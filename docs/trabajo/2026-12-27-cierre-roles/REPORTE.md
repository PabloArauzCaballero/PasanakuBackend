# Reporte — Cierre de roles, acceso de personas y soporte

> **AVANCE: 19 / 19 — 100 %.** (microtareas del plan, al 2027-01-01; las secciones de abajo son de cierres anteriores.)

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-roles-20261227`
- Peldaño de evidencia: TESTED (suites y backoffice). Sin Kafka, correo, Kong, teléfono ni servidor reales salvo lo que cada fila dice.

## Cierre de la octava (2026-12-29)
Unido `ed537ea0e`. Números: `identidad` 2.46.0 (3.1.0 en la unión), `tarifas` 7.0.0 (incompatible), `kyc` 3.0.0 (incompatible). Estado por microtarea en el PLAN.

- Sumado: 16 rutas pasan del nombre del cargo a un permiso ya sembrado (`INCIDENTE_SEGURIDAD_GESTIONAR`, `AVISO_INTERNO_EMITIR`, `PLANTILLA_MENSAJE_*`, `PROVEEDOR_MENSAJERIA_*`, `REPUTACION_CALCULAR`, `RESENA_MODERAR`). Nadie gana ni pierde acceso (`RutasConvertidasContratoTest`). El backoffice sigue preguntando por el cargo.
- Arreglado: `SalidasDeDineroDeclaradas` no conocía las rutas de propuestas del tarifario.
- Sin Docker antes del cierre: `kyc` `integrationTest` 91/91 y `contractTest` con recorrido 14/14; `conversaciones` reclamos 18/18 y `webTest` 150/150.
- No corrido: integración completa de `identidad`, `tarifas`, `aportes`, `auditoria`; `*ContraTarifasRealTest`; publicidad; Kafka, e2e. Los corre la CI de la unión. `CU152MemoriaMinioRealTest` falló en la Mac (pide MinIO; la rama no lo toca).
- Corrida de cierre: `spotlessCheck testClasses testBarrido`, `test`/`webTest` y `comun-pruebas` `BUILD SUCCESSFUL`; verificadores 17/17; backoffice `typecheck` 0 y `lint` 0. Por tarea (pasan/total): aportes:testBarrido 4/4, auditoria:test 144/144, auditoria:testBarrido 2/2, auditoria:webTest 184/184, comun-mensajeria:testBarrido 2/2, comun-pruebas:contractTest 118/118, comun-pruebas:test 84/84, comun-pruebas:testBarrido 11/11, comun-web:testBarrido 3/3, conversaciones:testBarrido 2/2, cumplimiento:test 73/73, cumplimiento:testBarrido 2/2, cumplimiento:webTest 167/167, entregas:testBarrido 2/2, erp:testBarrido 2/2, garantia:testBarrido 2/2, grupos:testBarrido 2/2, identidad:test 374/374, identidad:testBarrido 4/4, identidad:webTest 286/286, inversiones:testBarrido 2/2, kyc:test 28/28, kyc:testBarrido 2/2, kyc:webTest 118/118, notificaciones:test 245/245, notificaciones:testBarrido 2/2, notificaciones:webTest 111/111, nucleo-financiero:testBarrido 4/4, organizador:test 21/21, organizador:testBarrido 2/2, publicidad:testBarrido 2/2, tarifas:test 94/94, tarifas:testBarrido 2/2, tarifas:webTest 122/122, transparencia:test 67/67, transparencia:testBarrido 2/2, transparencia:webTest 83/83.
- Despliegue: `sql/aplicar.sql` → siembra → servicios. Sin la siembra, esas 16 rutas responden 403. Sin variables de entorno nuevas en la octava.

## Octava tanda (decisiones 3 a 8 del dueño)

Al empezar, la rama no tenía ninguna corrida de CI (ni en la punta ni en sus 60 commits), así que las fallas se buscaron corriendo en la Mac, sin Docker.

**Fallas encontradas y arregladas:** un cuerpo de prueba web de `tarifas` sin el borde de propuestas (la sábana de seguridad no levantaba); pruebas que ponían en vigencia sin segunda persona contra R-TAR-30; consultas armadas pegando cadenas; dos casos de uso sin sus criterios; una tabla sin narrativa; cifras de los planes; archivos de más de 300 líneas; una ruta sin prueba negativa y un repositorio sin prueba con el rol real.

### Completado
| ID | Qué se logró | Prueba | Resultado |
|---|---|---|---|
| M13 | Unión con la séptima y controles estáticos | `verificar_*.py`; `sembrar.sql` dos veces sobre base nueva | 17/17; salida 0 y 0 (con los avisos de que D-1 y D-2 esperan gente en los cargos) |
| M15 | Administrador general con D-1 y D-2 sin dinero, tarifas, datos ocultos ni claves | `CU08AdministradorGeneralTest` | 1/1 |
| M16 | Proponer, publicar y consultar el tarifario con personas y permisos distintos | `tarifas`: `test`, `integrationTest` de `*CU34*` y `*Propuestas*`, web; backoffice | 94/94; 104/104; sábana y 403 en verde |
| M17 | Decide una identidad solo quien ve el documento (contrato de `kyc` 3.0.0) | `kyc:webTest` `*Verificaciones*` y `*QuienVeElDocumento*`; specs del expediente | 27/27 |
| M18 | La base no deja bajar de dos en Seguridad ni de dos que den accesos; sin alias en producción (`AP-CU08-24`) | `identidad:integrationTest` `*CU08*`; `CU08AliasDeCorreoTest` | 135 con 1 falla por Docker (es de M14) |
| M19 | Cuatro tareas pasan a Tesorería | `CU08GuardaDeAdministradoresTest` (dentro de la corrida anterior) | en verde |

Al final: `identidad` `test` 374/374 y `webTest` 286/286; `auditoria` `test` 144/144 y `webTest` 184/184.

Backoffice: typecheck salida 0 y 675/675 en `nucleo`, `configuracion` y `cumplimiento/verificaciones`.

### A medias
#### M14 — Dirección aprueba metas y compras desde Bs 10.000
- Qué anda: `CU103TopeSembradoTest` 2/2, `CompraGrandeWebTest` 4/4; en la base sembrada, las dos tareas las tiene solo `DIRECCION`.
- Qué no anda: nada observado.
- Qué falta: correr con Docker el caso de `CargoDireccionRepositorioTest` que lo pide; correr las pruebas de metas de `auditoria` que usan base real.
- Dónde quedó: sin cambios de código en la octava para esta decisión.

### Sin correr (necesitan Docker o no se corrieron)
- `AutorizacionNegativaTest` de `kyc`, `*ContraTarifasRealTest` de `aportes` y `nucleo-financiero`, contrato y arranque de `tarifas`.
- `integrationTest` entera de `identidad`, `tarifas` (la corrida completa previa solo falló por lo arreglado arriba y por Docker), `aportes`, `auditoria`; `ng lint`; E2E; Kafka, correo, Kong y servidor.

### Decisiones pendientes del dueño
- ¿Una misma cuenta puede tener dos cargos en producción? Hoy no se bloquea: «una persona por cargo» se aplicó solo como prohibición de alias.
- Siguen abiertas las de la sección 6 de CONTINUAR.

## Completado
| Carpeta | Filas | Prueba (detalle en el PLAN.md de cada carpeta) |
|---|---|---|
| e13-roles-segregacion | H1.S3.M18, H2.S1.M3, H2.S1.M5, H2.S2.M1 | `identidad`, `padron.spec.ts`, `matriz-de-roles.spec.ts` |
| e17-acceso-personas | H1.S1.M10, H1.S2.M2, H1.S2.M3, H1.S3.M5 | `SalidasDeDineroContratoTest`, app y backoffice |
| e5-aviso-al-caso-de-origen | H1.S2.M1, M2; H2.S1.M1 a M5; H3.S1.M4 | `aportes`, `cumplimiento`, `conversaciones`, `tarifas` |
| e5-soporte | H6.S1.M2, H8.S1.M6 | `CU155*KafkaTest`, `RespuestasConLaSemillaWebTest` |
| e5-corrida-chica | H1.S1.M11 | E2E del backoffice 6 + 610 + 597, sobre `1b090be67c` |
| e5-mis-reclamos | H1.S1.M2 | `flutter analyze` y `flutter test` |

Descartadas: e5-autorizar-reversos H1.S2.M3 (pantalla nueva, rama aparte) y e5-corrida-chica H1.S1.M9.

Pedido durante la sesión (no son filas de la lista):
- Las rutas de Sistemas piden `TABLERO_SISTEMAS_VER`; `AUDITORIA_LEER` sola ya no las abre. `RutasDeSistemasPorCargoWebTest`.
- Cargo `DIRECCION`, decidido por el dueño: ver tableros y `TABLERO_META_APROBAR` (riesgo ALTO), sin nadie asignado. `CargoDireccionRepositorioTest`.

- La pantalla «Recuperar cuentas de personas» se movió de «Configuración» a «Cumplimiento»: soporte la usa y no tiene Configuración. Sin cambio de permisos. `f2-posiciones-y-roles.e2e.ts` 12 de 12 y backoffice 2517 de 2517.

Rutas de Sistemas, quién las pierde por API (buscado a propósito): Cumplimiento, Contabilidad, Finanzas, Riesgos, Fraude, Tesorería, administración de identidad y cualquier cargo personalizado que solo tenga `AUDITORIA_LEER`. Ninguna pantalla de esos cargos las llama (`tareas-por-rol.spec.ts`). `RESPONSABLE_SEGURIDAD` las conserva (`RutasDeSistemasPorCargoWebTest`, por HTTP con la semilla real). A un cargo personalizado que las necesite hay que sumarle `TABLERO_SISTEMAS_VER`.

**Cambio visible:** Tesorería, Contabilidad y los demás cargos que entraban con `AUDITORIA_LEER` ya no ven «Arquitectura y estado» (`/operacion/estado`): no hay tarjeta en el Tablero y la dirección directa vuelve al Tablero. La ven quienes operan y tienen `TABLERO_SISTEMAS_VER` (administrador de plataforma, auditoría). Las pruebas de navegador de esa pantalla entran como `ADMIN_PLATAFORMA` y suman el caso negativo de Tesorería; los 4 archivos tocados pasan (26 + 10 casos, contando la repetición), backoffice 2517 de 2517, typecheck y lint en verde. `RESPONSABLE_SEGURIDAD` y `SYSTEMS_ADMIN` no tienen Operación, así que tampoco la veían antes.

## A medias
### e13 H1.S1.M2 — Pares incompatibles
- Qué anda: filas 7 y 8 sembradas (17 pares), con prueba.
- Qué no anda: faltan las filas 1 a 5.
- Qué falta exactamente: las decisiones D-1 y D-2 del dueño.
- Dónde quedó: en la rama, compila.

### e13 H1.S1.M3 — Cargos duplicados
- Qué anda: cinco duplicados no se ofrecen ni se dan; la marca es dato del catálogo (`identidad.rol.clase_catalogo`).
- Qué no anda: quedan cargos de la fila sin resolver.
- Qué falta exactamente: D-1 del dueño.
- Dónde quedó: en la rama, compila.

### e13 H1.S3.M3 — Rutas por permiso
- Qué anda: las rutas de Sistemas, reclamos, soporte y acceso de personas.
- Qué no anda: la lista del barrido no quedó vacía.
- Qué falta exactamente: convertir el resto, servicio por servicio.
- Dónde quedó: sin cambios pendientes en el árbol.

### e13 H4.S1.M3 — Siembra de operadores
- Qué anda: el comodín invita solo a los cargos raíz; repetir no crea a nadie.
- Qué no anda: no se probó el correo de invitación.
- Qué falta exactamente: corrida con correo local y D-7 del dueño.
- Dónde quedó: en la rama, compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| e13-aviso-superusuarios H1.S1.M4 | BLOQUEADO | Quien despliega TEST: cuenta de correo real |
| e13 H2.S1.M9 | BLOQUEADO | El dueño (código listo en rama aparte) |
| e5-soporte H7.S2.M5 | BLOQUEADO | Publicidad (eventos de reclamo de entrega) y el núcleo |
| e13-ultima-union H1.S1.M6 | BLOQUEADO | La mergeadora: el CI corre en el PR de unión |
| r6 H3.S1.M1, M2, M3 | BLOQUEADO | Dependen de que cierren E13, E14 y E16; D-1, D-5, D-8 |
| r6 H3.S1.M108 | TODO | Áreas de E14 y E1 |
| r4 H1.S1.M6 | TODO | La sesión orquestadora (R4 pausada) |
| e13 H1.S2.M4, M5 | TODO | Tabla nueva y cambio de R-SEG-21 |
| e13 H1.S4.M5, H2.S1.M4, H3.S1.M1, H3.S1.M3 | TODO | Otra tanda |
| e13 H4.S1.M1, M5, M11 | TODO | Otra tanda (M1 y M11 piden cambio de esquema) |

## Séptima tanda (corte 00:30 UTC del 28/12)

**Hecho, con pruebas propias de cada lote** (la corrida completa sobre la punta unida se anota en «Evidencia»):
- Rutas por permiso fuera de identidad y conversaciones (`f468a7e65`, `c53b0641e`); quedan líneas con su motivo en `rutas-por-rol.txt`.
- Excepción temporal de segregación con segunda persona (`7e93f96fe`) y su pantalla (`4774da6b0`; las pruebas del backoffice no se volvieron a correr tras la unión).
- D-1 (`9ec7b703f`): los administradores dejan las tareas de dinero y de restablecimiento; cuatro pasan a Tesorería. Solo se aplica con 2 personas activas en Seguridad y 1 en Tesorería; si faltan, nada cambia y la siembra dice cuál. Nada se devuelve solo.
- Reclamo de entrega con dos personas, segundo factor y permiso propio; publicidad apagada (`PUBLICIDAD_RECLAMOS_HABILITADOS=false`).
- Observaciones de la revisora: rutas de plataforma con prueba negativa, reclamo propio, aviso de corte del padrón, recuperación asistida sin cuentas del personal, prueba de «otra persona aprueba».

**No hecho (octava):** D-2, parámetros del tarifario, propuesta → publicación del tarifario y H2.S1.M9. D-1 en tarifas se completa en la octava. También H1.S4.M5, H2.S1.M4, H3.S1.M1, H3.S1.M3, H4.S1.M1, H4.S1.M5 y H4.S1.M11.

**Decisión del dueño:** vencimiento de las descargas del padrón. Hoy el sistema no guarda el archivo, así que no hay nada que venza. Recomendación: no guardarlo. No se construyó nada.

**Regla de la carrera del reclamo** (acordada con la sesión coordinadora): si el código del cliente y la confirmación de Soporte se cruzan, gana lo que se escribe primero en la compra; así el ticket y la plata terminan iguales.

**Pendiente de decisión del dueño:** qué cargos confirman un reclamo de entrega. Hoy quedó `RECLAMO_DE_ENTREGA_CONFIRMAR` en `SUPPORT_MANAGER`, `RESPONSABLE_RIESGOS` y `RISK_MANAGER`, por indicación de la sesión coordinadora; no hay constancia de que el dueño haya decidido que confirme la jefatura de soporte.

**Para el dueño:** Tesorería no tiene un par incompatible con lo que recibe (da de alta al proveedor de pago y paga en el ERP). La compra ya pide otra persona para aprobar y otra para confirmar la cuenta. Se puede bloquear por seguridad a la penúltima persona de Seguridad, con la alarma ALR-78. La siembra marca el permiso de confirmar reclamos con motivo obligatorio y confirmar no lo pide.

**Evidencia de la séptima** (sobre la unión con la sexta; 28/12, 00:08 UTC):
- `verificar_*.py` 19/19; `sql/aplicar.sql` en limpio y siembra dos veces, salida 0.
- Identidad: `test` 372, `webTest` 286, `integrationTest` 784, `contractTest` 26. Cumplimiento: `test` 71, `webTest` 161, `integrationTest` 531, `contractTest` 7. Conversaciones: `test` 64, `webTest` 150 (una falló, se corrigió y se corrió su clase), `integrationTest` 283. Publicidad: `test` 265 (una agotó 5 s con la máquina cargada; su clase pasa sola), `webTest` 260, `integrationTest` 654. `comun-pruebas` 84 y 89. Sin fallas pendientes.
- Backoffice: 2661 de 2661, typecheck y lint.
- Sin correr sobre esta punta: pruebas de navegador del backoffice, `flutter test`, y las suites de aportes, tarifas, auditoría, notificaciones, organizador, transparencia, grupos (solo compila), núcleo y las demás que trae la sexta.

**Despliegue:** `sql/aplicar.sql` → dar los cargos → `psql -v ON_ERROR_STOP=1 -f sql/60_semillas/sembrar.sql` (repetir si avisó que faltaba gente) → identidad → conversaciones y backoffice → demás servicios. Publicidad, según `docs/operacion/Encendido del reclamo de entrega.md`.

## Cambios de base, contratos y despliegue
Orden: `sql/aplicar.sql` → `sql/60_semillas/sembrar.sql` → `identidad` → `cumplimiento` y `conversaciones` → `aportes`, `tarifas`, `notificaciones`, `auditoria` → gateway (rutas públicas nuevas de identidad) → backoffice y app.

- Tablas: `identidad.recuperacion_asistida`; `encuesta_ticket`, `respuesta_guardada`, `version_respuesta_guardada`, `reclamo_entrega`; `tarea_de_reclamo`. Columnas: `aportes.reembolso.origen_clase/origen_id`, `identidad.rol.clase_catalogo`.
- La semilla va antes de los servicios: sin ella, el responsable de seguridad queda sin Sistemas y los cargos duplicados se vuelven a ofrecer.
- Variables de `aportes`: `URL_CUMPLIMIENTO`, `URL_CONVERSACIONES` y su credencial de servicio.
- Tema nuevo: `aportaya.aportes.reembolso_rechazado` y su DLT.
- Consumidores encendidos por defecto, con interruptor `aportaya.cumplimiento.consumo-de-devoluciones-rechazadas.habilitado`, `aportaya.cumplimiento.consumo-de-reembolsos-rechazados.habilitado`, `aportaya.conversaciones.consumo-de-reembolsos-rechazados.habilitado`.
- Parámetro `aportaya.acceso.recuperacion.memoria-del-freno` (P90D).

Al unir con la rama de tableros: la fila de `TABLERO_META_APROBAR` queda la de esta rama (ALTO); tableros suma `DIRECCION` a `TABLEROS_CARGOS_QUE_VEN_TODO`; `IndicadoresController` cambia en las dos ramas; al unirlas hay que borrar de `tareas-que-no-cierran.txt` la línea de la aprobación de metas. La rama de ERP le suma a `DIRECCION` `CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE`.

## Evidencia
```text
Backoffice sobre la punta de código:  Test Files 342 passed (342) · Tests 2515 passed (2515)
flutter analyze sobre la punta:       No issues found!
Verificadores:                        19/19 (verificar_rol_real repetido tras ajustar la prueba de Dirección)
SQL sobre base nueva:                 aplicar.sql rc=0; sembrar.sql repetida rc=0
CargoDireccionRepositorioTest:        integrationTest 1 de 1, 0 fallos (20:52 UTC)

Servicios sobre la punta (corrida detenida a los 14 min por el corte; lo que terminó, 0 fallos):
  conversaciones  test 64 · integrationTest 274 · webTest 148 · contractTest 1
  cumplimiento    test 71 · integrationTest 521 · webTest 160 · contractTest 7
  identidad       contractTest 26
  webTest         aportes 179 · tarifas 119 · auditoria 169 · notificaciones 109

Antes, sobre 848a266b21 (base nueva): los siete servicios completos, 0 fallos y 0 omitidas.
E2E del backoffice sobre 1b090be67c:  6 + 610 + 597 passed
```
- Capturas: en el contenedor de la sesión, no versionadas; se regeneran con los `visual-*.e2e.ts`. Sin artifact.

## No cubierto
- Sobre la punta no terminaron: `identidad` (test, integrationTest, webTest) ni las pruebas unitarias y de integración de `aportes`, `tarifas`, `auditoria`, `notificaciones`. Cada lote corrió las suyas al entregar; `auditoria` entera corrió en verde a las 20:10 UTC. El CI del PR de unión es la corrida completa que falta.
- `flutter test` no se repitió sobre la punta (solo `flutter analyze`).
- El E2E completo del backoffice corrió sobre `1b090be67c`, antes de la segunda vuelta de reclamos, los últimos cambios de roles y las rutas de Sistemas. No se repitió sobre la punta.
- `web` y `portal-socios`: corridos antes de esos últimos cambios; esos cambios no tocan sus fuentes.
- Kafka real para la devolución rechazada; correo real; Kong; teléfono; servidor.
- El aviso de vencimiento de la revelación no tiene captura.

## Desvíos del plan
El lote E (H1.S1.M5) no entró antes del corte. Se sumaron H1.S1.M8 y M9 por pedido de la orquestadora.

## Riesgos residuales
- Devolución parcial: no hay regla para el monto parcial de un reembolso rechazado.
- Reclamos viejos sin moneda y el traspaso de una tarea vencida sin bitácora propia.

## Decisiones y ambigüedades
- D-1 a D-8 de E13 siguen provisorias (dueño).
- Dueño: en esta rama (no en `dev`) cualquier agente de soporte, incluida la jefatura, puede resolver un reclamo de entrega que libera o paga dinero retenido.
- Dueño: `RESPONSABLE_SEGURIDAD` recibió `TABLERO_SISTEMAS_VER` para no perder pantallas que ya usaba.
- Legal: el plazo de 2 días hábiles de la tarea de reclamo es valor de prueba; el umbral de ALR-77 (24 h) es provisorio.

## Actualización 2026-12-30 (recorridos2)
H1.S1.M12: HECHO, ver evidencia/H1.S1.M12-reclamo-de-entrega.txt. Las secciones de arriba son del cierre anterior.

## Actualización 2027-01-01
H1.S1.M11 HECHO: ver [el reporte](../2027-01-01-pantalla-cobranza/REPORTE.md).
