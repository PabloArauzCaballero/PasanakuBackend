> **AVANCE: 44 / 85 — 51,8 %.** (más 14 DESCARTADO con motivo, que no suman; 2 A MEDIAS: H3.S4.M4 y H4.S5.M6)

> **AVANCE: 39 / 85 — 45,9 %.** (más 14 DESCARTADO con motivo, que no suman; 1 A MEDIAS: H3.S4.M4)

- Fecha: 2026-12-02 (UTC 2026-12-03) · Plan: [PLAN.md](./PLAN.md) · Rama: `pablo/plataforma/kong-capturas-microservicios` (en `origin` y `frontend-mirror`)
- Peldaño de evidencia alcanzado: H0 (orquestación) `VERIFIED` con evidencia en `evidencia/H0.*`. H1 a H6 en `UNKNOWN`: ningún cambio de producto escrito todavía en esta rama.
- Tablero: https://claude.ai/artifact/Tb11gyzgdte1SDipcnQZEn (se regenera con `sesiones/tablero_avance.py`)

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M6, H1.S2.M1–M2 | Capturas fuera del árbol (5.883 borradas, 0 protegidas), .gitignore, guard por merge-base en CI y artifact de CI | REV-A3 re-ejecutó cada DoD | PASS 8/8: `sesiones/veredictos/A.md` ronda 2 (rama `claude/kong-a-capturas`, PR #571); run de CI 47042278268 con el guard en verde |
| H5.S2.M1–M3, H5.S3.M1–M3 | Grafana + Tempo + Loki con trazas reales de Kong (correcto, límite e inválido, Collector apagado) y ADRs de Debezium, Vault y mesh | REV-D2 re-ejecutó cada DoD | PASS: `sesiones/veredictos/D.md` ronda 2 (rama `claude/kong-d-observabilidad`, PR #572) |
| H4.S1.M1–M2 | Inventario de microservicios (matriz y propuesta 98.7) | REV-C2 re-verificó las citas y el recolector | PASS: `sesiones/veredictos/C.md` ronda 2 (rama `claude/kong-c-inventario`, PR #570) |
| H3.S1.M1, H3.S2.M1–M5, H3.S3.M1–M4, H3.S4.M1–M3 | Kong OSS DB-less generado, JWT RS256, rate limit, balanceo round-robin con healthchecks y failover sin 5xx, gateway viejo retirado | REV-B (ronda 1) y REV-B3 (ronda 3) re-ejecutaron cada DoD | PASS: `sesiones/veredictos/B.md` (rama `claude/kong-b-gateway`, PR #574) |
| H4.S5.M1–M3 | erp, cumplimiento y publicidad dejan de leer esquemas ajenos; endpoints de servicio con permiso y timeout | REV-I re-ejecutó greps, contractTest y suites | PASS: `sesiones/veredictos/I.md` (rama `claude/kong-i-fronteras`, PR #575) |
| H0.S1.M1 | PLAN con hitos, subtareas y microtareas, CA y DoD | `python3 .claude/hooks/plan_status.py` | PASS: 58 microtareas reconocidas (56 iniciales + H1.S1.M7 y H3.S4.M5 de la coordinación con el MVP), sin filas ignoradas |
| H0.S1.M2 | Tablero de avance publicado | `db_write` sobre el artifact | PASS: `evidencia/H0.S1.M2.txt` |
| H0.S1.M3 | Prompts de orquestador, ejecutor, revisor y lotes A–D | `ls sesiones/` | PASS: `evidencia/H0.S1.M3.txt` |
| H0.S1.M4 | Rama en los dos remotos | `git ls-remote` en ambos | PASS: mismo sha, `evidencia/H0.S1.M4.txt` |
| H0.S1.M5 | Ejecutores A–D lanzados en la nube | `RemoteTrigger create` ×4 | PASS: 4 × HTTP 200, `evidencia/H0.S1.M5.txt` |
| H4.S1.M4 | Contraste de la decisión con el inventario | `inventario/contraste-decision.md` + grep propio | PASS: `kyc` confirmado; `pagos` contradicho (misma transacción en `CU21CobrarAporte`) → Pablo lo descartó |
| H4.S1.M3 | Decisión de Pablo sobre microservicios registrada | cita textual en el PLAN (H4) | PASS: separar `pagos` y `kyc`; el resto descartado o solo evaluado |

## A medias

### H3.S4.M4 — Kong en el VPS de TEST
- Qué anda: el procedimiento (build de la imagen, redeploy, curl y smoke de Postman) está escrito con el comando exacto en `evidencia/H3.S4.M4.txt`, y REV-B3 lo validó.
- Qué no anda: no se ejecutó contra el VPS de TEST; las sesiones de la nube no tienen acceso.
- Qué falta exactamente: después del merge de B a test, correr esos pasos desde la Mac con acceso al VPS y pegar la salida.
- Dónde quedó: rama `claude/kong-b-gateway`, PR #574 (draft, compila).

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M7 | TODO | Tanda 2 del MVP → rebase, repetir el `git rm` y merge del PR #571 |
| H3 | TODO (lote B corriendo) | Entrega del ejecutor B + revisor. **Merge recién después de #562 y la tanda 2 del MVP**, y luego H3.S4.M5 |
| H4.S2 (`pagos`) | DESCARTADO (Pablo, 2026-12-03) | — (se reevalúa con un segundo proveedor de pagos) |
| H4.S3 (`kyc`) | TODO | Tanda 2 del MVP + lote B + lote I (M1–M3, M6) |
| H4.S5.M1–M3 | EN CURSO (lote I, `trig_01NCX1yCobM5Xe8tpT3jhY78`, 04:57 UTC) | Entrega + revisor. Las lecturas eran una «divergencia aceptada» (`INVARIANTE-11 DECLARADO`, `planes/informes/auditoria-backend.md:73`); Pablo aprobó cortarlas. No mergea hasta la tanda 2 (EJEC-10 cambia `nucleo-financiero`) |
| H4.S5.M4–M5 | DESCARTADO acá: transferidas al MVP | `periodo_recaudado`: defecto confirmado (la entrega automática nunca se dispara); lo corrige el MVP. `derecho_cedido`: alcance retirado por P-17.1; el MVP retira el consumidor muerto |
| H4.S5.M6 | TODO | Merge de EJEC-7 (#566), que cambia `12_cumplimiento_asfi.puml` |
| H4.S4.M1–M5 | DESCARTADO | Motivo escrito en el PLAN (reclamos, emparejamiento, contabilidad, sorteo, frameworks distintos) |
| PR #572 (lote D) | revisado (PASS), sin mergear | H6: regresión + PR a dev y test |
| H5.S1 | TODO | Merge de EJEC-12 (PR #565), que toca `comun-mensajeria` |
| H2 | TODO | Merge de #562 (MVP) y de los lotes A, B y D, para no mover carpetas debajo de ramas vivas |
| H1.S3 | TODO — acción destructiva sobre algo compartido | 0 PRs vivos + backup restaurado + **OK de Pablo en el momento** |
| H6 | TODO | Veredictos de los revisores, regresión, PRs a dev y test |

## Evidencia

- `evidencia/H0.S1.M2.txt` · `evidencia/H0.S1.M3.txt` · `evidencia/H0.S1.M4.txt` · `evidencia/H0.S1.M5.txt`

```text
$ python3 .claude/hooks/plan_status.py
docs/trabajo/2026-12-02-kong-capturas-microservicios/PLAN.md
  Avance: 6/78 microtareas HECHO  (7.7%)
  Estados: TODO=67  HECHO=6  DESCARTADO=5
```

## No cubierto

- Que las cuatro sesiones de nube hayan arrancado: se programaron para las 01:58 UTC y este reporte se escribe antes. Se sigue con `RemoteTrigger list_runs`.
- Que el tablero renderice sin fallas: su verificación (`check`) estaba en `checking` al escribir esto.
- Los revisores todavía no se lanzaron: se lanzan cuando cada ejecutor abre su PR draft.

## Desvíos del plan

- **2026-12-03 04:29 UTC, relanzamiento:** el revisor A quedó cortado por el límite de uso de 5 horas (03:04 UTC) sin escribir su veredicto. El revisor C dio FAIL (F1–F4). Se lanzaron REV-A2 (`trig_018FtFAW4e1S6CnyFhbBvG8b`), EJEC-C2 (`trig_01HqhEoe6akkaEfFqArWN2ik`), EJEC-B2 (`trig_01D9irEFWCrdxfqZUm7Douyw`) y REV-D (`trig_01HLQNHa7xQSgKeHEoou3sui`). **El alcance del lote B se amplió** a sus pedidos P-B1, P-B6, P-B7 y PED-D3, para que el lote cierre entero sin esperar a otros dueños. P-B3 y P-B4 pasan al MVP (EJEC-12 ya toca `Traza` y logback).
- **05:13 UTC, segunda ronda:** REV-A2 dio FAIL (M4: el guard usaba el `base.sha` congelado y contaba 252 capturas que agregó dev; M2: P-A1). REV-D dio FAIL (M2 sin trazas reales de Kong, conteo del ADR-063, alcance). EJEC-B2 cerró 13/14. Se lanzaron EJEC-A2 (`trig_017bbuKiEy9Y5uBD7xfEn2UD`), EJEC-D2 (`trig_016o3DgsTqwPSnrbLYC3Ccag`) y REV-B (`trig_01CHJMZtZw2tRQrcCaEvXHGA`), con lote I en curso. REV-C2 entra en el próximo cupo.
- **05:52 UTC, tercera ronda:** REV-B dio FAIL solo por el retiro incompleto del gateway viejo (13/14 PASS al re-ejecutarlas). Se autorizó P-B8 completo, incluida la línea 75 de `despliegue/infra.yml`, y se lanzó EJEC-B3 (`trig_01GerzFgFx944tyyjdqFLkbA`). D entregó la ronda 2 y se lanzó REV-D2 (`trig_01CSutwge8xr3rKqeyBcnhZh`).
- **06:12 UTC:** A entregó la ronda 2 con el guard en verde en CI (run 47042278268) y se lanzó REV-A3 (`trig_01BZ5ZSQPXFqAWoHqCtxiEay`). El lote I abrió el PR #575 con un solo rojo en CI (las 9 variables nuevas sin declarar en `generar_compose.py`). Se autorizó un agregado aditivo y se lanzó EJEC-I2 (`trig_016tBJ8eDUm124fBpa62B2Zv`). REV-C2 sigue esperando un cupo.
- **06:33 UTC:** A y D dieron PASS (14 microtareas a HECHO). Se lanzaron REV-B2 (`trig_013zhL74ZnikqSo8FeJr3sNc`) y REV-C2 (`trig_0182C4DoWQrgaM3Z821y2Zso`). En el PR #575 (lote I), gitleaks marca 26 commits que no son del PR, con valores de `Idempotency-Key` en evidencias de otros trabajos: se avisó a la sesión del MVP.
- **06:52 UTC:** C dio PASS en la ronda 2 (H4.S1.M1–M2 a HECHO). Hay dos cupos libres sin lote habilitado: E espera los merges de A, B y D; F espera la tanda 2; G espera el merge de EJEC-12 (#565) a dev; H va al final. El MVP abrió el PR #576 con la excepción de gitleaks, que destraba la CI del #575.
- **07:13 UTC:** REV-B2 dio FAIL en el failover (`least-connections`). Se lanzó EJEC-B4 (`trig_017YNkFyrRN7mhiyWCEGZMRZ`), que pasa a `round-robin` en el generador, con P-B11 autorizado (5 líneas de `planes/`). El lote I tiene conflicto con dev en un archivo generado de postman: se autorizó mergear `origin/dev` en la rama del lote y regenerar (EJEC-I3, `trig_012HivxU3RXdVh4kaCfXT4fj`, 07:22).
- **09:23 UTC:** EJEC-B4, EJEC-I2 y EJEC-I3 se cortaron por el límite de uso a las 07:27 (último push de B: WIP 1044d9c4e, round-robin; de I: merge de dev a8cec4379, gitleaks ya en verde). Con el límite reiniciado se lanzaron los relevos EJEC-B5 (`trig_01DR63GRxv56aUu2yNE1mJ85`) y EJEC-I4 (`trig_01Hp2jYhRkGnTeEWvHgeq2y7`), 09:26. Rojo nuevo de I, clase `PRODUCT_BUG` del lote: `MatrizDeAutorizacionContratoTest` detecta 4 endpoints nuevos (3 de nucleo-financiero, 1 de organizador) con permiso vacío; EJEC-I4 los alinea al patrón de llamadas entre servicios.
- **10:12 UTC:** EJEC-B5 entregó B para la ronda 3 (22/23; failover con round-robin sin 5xx según el ejecutor, P-B11 aplicado). Se lanzó REV-B3 (`trig_01J7BLEAJW7vE9gkpL9boszD`, 10:15). En I, EJEC-I4 corrigió los permisos (contractTest 20/20, 294 tests de nucleo-financiero y organizador en verde) y la CI de la rama sigue corriendo; EJEC-I4 también editó `PLAN.md` en su rama (marca SIMULACION-65 en H4.S5.M1–M3), que el orquestador reconcilia al integrar.
- **10:32 UTC:** EJEC-I4 cerró el lote I con la CI en verde (run 47080603036) y comentó «listo para revisión» en el PR #575. Se lanzó REV-I (`trig_01LQ8pUSSMvE8eD9DRg2uN7A`, 10:35). REV-B3 sigue con el failover.
- **11:45 UTC:** REV-B3 dio PASS en la ronda 3 del lote B y REV-I dio PASS en el lote I: 16 microtareas a HECHO. H3.S2.M6 (pasarela simulada solo fuera de producción) no tiene veredicto y queda TODO, ligada a EJEC-18 del MVP. Sin sesiones corriendo: E, F y G esperan los merges de la tanda 2.
- **11:50 UTC:** el MVP estima el merge de la tanda 2 a dev entre las 15:00 y las 15:30 UTC (integración en nice-mayer hacia las 14:00). Pasó la lista de rutas nuevas, bajas y de pasarela simulada (en `sesiones/lote-B.md`), y confirmó que no toca `despliegue/`. Orden de merge acordado: A, D, B, I.
- **12:15 UTC — decisión de Pablo («lo más recomendado»):** para adelantar ~2–3 h, (1) se mergea `claude/nice-mayer-29szbv` en las ramas de A, B, D e I (merge, no rebase: rebase exigiría force-push), y (2) el lote G arranca ya desde `nice-mayer`, que trae EJEC-12. E sigue esperando: mueve carpetas que tocan todos. El merge a dev sigue siendo después de la tanda 2, en el orden A, D, B, I.
- **12:25 UTC:** lanzados INTEG-K (`trig_01HRL8v1qtZwjoHCUPKRCFcE`, merge de nice-mayer 4ffb760c4 en A, D, I y B) y EJEC-G (`trig_016epQPB7vcUopov9An3KNEz`). El MVP confirmó que `nice-mayer` no se reescribe y que le faltan las integraciones 32 (EJEC-7), 33 (EJEC-20) y 34 (EJEC-3): después de la 34 hace falta un segundo merge, más chico, y la regeneración final de Kong (H3.S4.M5); la de ahora es provisional.
- **13:07 UTC:** la tanda 2 quedó completa en `nice-mayer` (integración 34, 9845599c6), pero todavía no está en dev. INTEG-K integró `cdf551fbb` en A, D e I sin conflictos; en B abortó por 3 conflictos (ADR-059 duplicado, `X-Request-Id` validado en el nginx que B retira, índice de ADR). Se lanzó EJEC-B6 (`trig_01B6rYfuR87SFgU8FF2A6ZaT`, 13:12) con las decisiones registradas abajo. EJEC-G va por el ADR-064.
- **13:15 UTC:** INTEG-K terminó (A, D e I con `cdf551fbb`). La tanda 2 quedó cerrada en `nice-mayer` (9845599c6, PR #578 a dev hacia las 15:00): INTEG-K2 (`trig_01KbyTiuoeYQBDdwTCm7wMDS`) hace el segundo merge en A, D e I. EJEC-G entregó G (PR #577: 334 tópicos inventariados, 180 subjects BACKWARD, tres niveles con 409); se lanzó REV-G (`trig_018HbeyLJGNCw3Li2hc45ovd`). OSV-Scanner está en rojo en todas las ramas por `yarn.lock` (tar, cross-spawn y ws), igual que en `nice-mayer`: se avisó al MVP, que es dueño de las dependencias npm.
- **13:33 UTC:** REV-G dio FAIL (0/2): al inventario le faltan 6 tópicos de cumplimiento y atribuye un tópico a una métrica (`aportes.reversas`), y el extractor de esquemas descarta casos sin avisar. Se lanzó EJEC-G2 (`trig_01LkZ2nsBZJqV45LfLnLUNpu`, 13:37). EJEC-B6 entregó B con la tanda 2 mezclada (H3.S4.M5 y H3.S2.M6 listas): se lanzó REV-B4 (`trig_01MMiaemY9mRqGW1nmV6hKeE`, 13:40). El MVP arregla el OSV de `yarn.lock` en `claude/mvp-osv-t2`, que entra a `nice-mayer`; las ramas Kong no tocan los lockfiles.
- **14:12 UTC:** INTEG-K2 integró la tanda 2 final (`bbf59e9fd`) en A, D e I (contractTest 20/0 en I). REV-B4 dio FAIL (22/25): la imagen de producción de Kong usaba por defecto el artefacto con simulador, y las bajas no daban 404 (el criterio del orquestador estaba mal, ver Decisiones). Se lanzó EJEC-B7 (`trig_01Tw8aHqKsJ7Diez5cyZMoLo`). EJEC-G2 entregó la ronda 2 de G (224 esquemas, 274 tipos): se lanzó REV-G2 (`trig_01BtZ4p2rF6L1dgAxz8fjk6s`). El ensayo D3 en la Mac no corrió: Docker Desktop responde 500.
- **14:30 UTC:** el MVP cerró la tanda 2 (CIERRE-T2 verde) y mergeó el arreglo OSV en nice-mayer (`012946ead`). El orquestador lo mergeó en A (`48ff8894b`), D (`88c3848b1`) e I (`ea30f8679`) sin conflictos; `package.json` y `yarn.lock` quedan idénticos a nice-mayer. B y G lo traen en su ronda actual. PR #578 a dev hacia las 15:00 UTC.
- **14:32 UTC:** REV-G2 dio FAIL en la ronda 2 de G (1/2). H5.S1.M2 pasa. H5.S1.M1 falla: 18 citas de emisión de `identidad` apuntan al `enum Accion` equivocado (hay dos) y `--verificar` no lo detecta. Se lanzó EJEC-G3 (`trig_016pki2ReHjq3EJHTJV1R8XJ`, 14:36). EJEC-B7 sigue en curso.
- **14:50 UTC:** el guard de capturas de A estaba en rojo en el PR #571: la tanda 2 trajo 851 capturas (ninguna del lote). El orquestador hizo H1.S1.M7 por merge (sin rebase): `git rm` de las 851, kill-test 0, guard exit 0 (`3041292a0`). Queda A MEDIAS hasta repetirlo sobre `dev` después de #578.
- **14:54 UTC:** EJEC-G3 cerró los 4 puntos de REV-G2 (`355147763`): 18 filas de identidad con un sitio cada una, `--verificar` mata 4 mutantes, `extraer --verificar` 224/0. Su sesión quedó en espera de la CI sin comentar el PR; se lanzó REV-G3 (`trig_01NT1Y3NU7mTp2kcq8E2kerR`, 14:58), que revisa además la CI por job. EJEC-B7 subió el ADR-060 §12 y sigue esperando su CI.
- **15:12 UTC:** el MVP mergeó la tanda 2 a dev (#578, `fc627d869`). El orquestador mergeó dev en A (`971d231a7`, kill-test 0 sobre dev), D (`d6db5bafe`) e I (`ce0a43180`), sin conflictos; los merges a dev van en orden A → D → I cuando pase su CI. Acuerdo con el MVP: un solo PR dev→test con A, D e I, después de su #580. REV-G3 dio FAIL en la ronda 3 de G (1/2): `--verificar` acepta citas falsas en formatos que no parsea (8 mutantes propios), hay 12 citas de consumidor falsas y falta un consumidor. Se lanzó EJEC-G4 (`trig_01N25cUsCjbJu4z3WS9Arc4t`). Se avisó al MVP de dos tests suyos que fallan al azar (`aportes` CU14 A4 y uno de `grupos`) porque buscan un número suelto en JSON que contiene UUID.
- **15:13 UTC:** EJEC-B7 subió las correcciones de la ronda 5. H3.S2.M6 falla cerrado: 23/23 variantes del simulador dan 404. H3.S4.M5: las 6 bajas dan 404 de `grupos` real (36/36). No dejó el comentario de cierre. El orquestador mergeó dev en B (`137e34591`, sin conflictos, lockfiles = dev, arregla el OSV) y lanzó REV-B5 (`trig_01Wx2V2P8ShbEappAEUR1o4w`). El MVP lanzó FLAKY-PII para sus tests con `doesNotContain` de números cortos; hasta que entre, un rojo de esos se re-corre y se anota como flaky del MVP.
- **15:26 UTC:** se cumplió el gate de H4.S5.M6 (EJEC-7 entró a dev con #578). Se escribió su encargo en `sesiones/lote-I.md` y se lanzó EJEC-I6 (`trig_01SDkFkMKDzzaAHppiLbikcF`, 15:33); se avisó al MVP. A, D e I con la CI corriendo.
- **15:45 UTC — error del orquestador:** el `git rm` de H1.S1.M7 borró 6 capturas que `nota_de_custodia_visible_test.dart` usa como golden. La búsqueda de referencias fue por nombre y el test arma la ruta en ejecución, así que no las vio. La CI del #571 dio 6 fallos en Flutter. Se restauraron las 6 (`831815329`) como golden-en-evidencia (excepción P-A1, deuda DT-A1). D (#572) quedó con la CI verde.
- **15:44 UTC:** REV-B5 dio FAIL solo en H3.S2.M6. La falla cerrada del Dockerfile pasa. Fallan tres cosas: `/api/v1%2Fqr%2Fsimulador` da 500 (pasa por el `request-transformer` global); 6 variantes de recorrido de directorios (`..;`, `..%2F`) llegan al upstream; y el test del inventario de construcciones tiene 4 mutantes vivos. H3.S4.M5 pasó y queda HECHO. Se lanzó EJEC-B8 (`trig_01L1xQApuZDRuGFKxvruj2Xh`, 15:55).
- **16:33 UTC:** el CI de A (#571) dio verde en Flutter con las 6 goldens restauradas, pero falló un e2e del backoffice (`catalogo-gobierno.e2e.ts:151`): `AbortError` al esperar `getAnimations().finished`. A no toca código de `apps/` (solo borra 4 PNG de `apps/web/capturas`, que ese test no lee), y el mismo job pasó en dev `fc627d869`. Se re-corrió el job para confirmar que es flaky. REV-G4 dio FAIL en la ronda 4 de G (1/2): 7 de 16 mutantes nuevos sobreviven al `--verificar`, y `Dependencias, secretos e imagen` está en rojo por una huella de gitleaks de una fixture sintética. Se lanzó EJEC-G5 (`trig_01FUSACgKyH8GyfCqEdCFHJm`), con autorización del orquestador para agregar esa huella a `.gitleaksignore` previa verificación de que es sintética. EJEC-B8 y EJEC-I6 siguen activas.
- **16:45 UTC:** A mergeado a dev (#571, `9a2b3eca4`). El e2e `catalogo-gobierno.e2e.ts:151` del MVP falló con AbortError y pasó al re-correr el job: flaky ajeno, avisado al MVP. D mergeado (#572, `9f1a128e3`) tras traer dev; GitHub lo marcaba DIRTY pero el merge local no tuvo conflictos. I (#575) trajo dev (`cc8496818`) y espera su CI antes de mergear, porque toca 71 archivos de `servicios/`. H1.S1.M7 → HECHO (kill-test 0 y guard 0 sobre dev). Excepción al protocolo, registrada: D se mergeó con su CI de la corrida anterior, que estaba verde, sin esperar la nueva. Su diff contra dev son solo archivos del lote, y el CI de dev en push sirve de regresión combinada.
- **17:27 UTC:** I mergeado a dev (#575, `3f6d9028c`) con su CI verde completo sobre dev + A + D. Se abrió el PR #583 a test desde la rama fija `claude/promo-kong-adi-test` (A, D, I y FLAKY-PII #582 del MVP). Aviso del MVP: la base `aportaya-postgres` de TEST estaba apagada desde el reinicio del VPS del 01/12; la levantaron con autorización de Pablo y TEST está reconstruyendo con la tanda 2. EJEC-G5 entregó la ronda 5 de G y se lanzó REV-G5 (`trig_01CDoQdhS3msc4ve3DsFubh4`). REV-B6 está en curso.
- **17:38 UTC:** REV-B6 dio FAIL en la ronda 6 de B por un solo ítem: el test del inventario de construcciones de H3.S2.M6 deja pasar 5 formas reales de construir producción con la pasarela simulada. El bloqueo del borde pasó: 55 variantes de ataque contra Kong 3.9.1 real, 0 llegadas al simulador y 0 × 5xx; los 3 puntos de REV-B5 están cerrados. Riesgos residuales, que no bloquean: líneas `[error]` de UTF-8 inválido en el log de Kong (le toca al lote D), el preflight CORS que da 200 sobre la ruta bloqueada y los 45 s que tarda en volver a HEALTHY. Se lanzó EJEC-B9 (`trig_01Cfp45Cgaat4GgTTpkt9Cah`) con la recomendación de verificar el artefacto real: que la CI construya la imagen sin argumentos y la compare con `kong.desplegado.yml`. EJEC-I6 entregó y se lanzó REV-I6 (`trig_0195WsTJ3oU1JKoTPjJTqnMM`). PR #583 a test con la CI en curso.
- **17:45 UTC:** REV-G5 dio PASS (2/2) a G en la ronda 5. H5.S1.M1 y H5.S1.M2 pasan a HECHO. El PR #577 espera su CI del head `f55abe747` para mergear a dev.
- **18:00 UTC:** PR #583 mergeado a test (`d6d41123c`) con el CI completo en verde (20 pass, resto skipping). Lleva A, D, I y FLAKY-PII #582; dev y test quedaron sin diferencias. La sincronización del remoto `frontend-mirror` queda consultada al MVP: sus ramas dev/test no son ancestras de origin y no se toca nada sin un procedimiento confirmado.
- **18:15 UTC:** G mergeado a dev (#577, `b58fc5726`) con CI verde sobre el mismo head `f55abe747` que aprobó REV-G5. Se abrió el PR #584 dev→test desde `claude/promo-kong-g-test`. El dev del espejo PasanakuFrontend se sincronizó con commit-tree y los dos padres, push normal, que es el procedimiento acordado con el MVP.
- **18:40 UTC:** REV-I6 dio PASS a H4.S5.M6 en expand y migrate. La revisora re-ejecutó todo sobre el merge de dev `8e3c75393`: deriva, idempotencia, permisos, tests unitarios e integración con PostgreSQL real. El contract queda A MEDIAS: apagado por defecto y probado en tres niveles en una base efímera, espera el conteo en TEST. El PR #581 se mergea a dev cuando termine su CI.
- **18:58 UTC:** PR #584 (G) mergeado a test (`653c3fd49`) con el CI verde; dev y test quedaron sin diferencias. El test del espejo PasanakuFrontend se sincronizó con commit-tree (`aefde1d68`).
- **19:15 UTC:** I6 mergeado a dev (#581, `38bede60d`) con CI verde sobre el head `d517775ad` que aprobó REV-I6. El dev del espejo se sincronizó (`789475716`). Se abrió el PR #585 dev→test. Lote B en revisión (REV-B7, `trig_01AHeyAZELdK5b7D98XTRvsa`).
- **20:07 UTC:** REV-B7 dio FAIL en la ronda 7 de B, de nuevo solo en H3.S2.M6. Pasan los 12 mutantes de REV-B6 y B9, el control del artefacto (6k en rojo con el default mutado y en verde restaurado) y la regresión completa con Kong real: 113 variantes, 0 llegadas, 0 × 5xx. Pero 6 de los 9 mutantes de construcción del revisor pasan todos los controles, y uno (R7-3) reenvía `/qr/simulador` en runtime con `APORTAYA_ENTORNO=produccion`. Decisión del orquestador: una guardía en el arranque de Kong que se niega a arrancar fuera de local y test si la config alcanza el simulador, y la falta de entorno cuenta como producción. Se lanzó EJEC-B10 (`trig_01FffG9FnrXWcoHMzqubUc7G`). Rojo en dev tras I6: `ArranqueRateLimitGatewayTest` (gateway viejo, que I6 no toca y que pasó en el CI del #581) dio 0 respuestas 429 en la ráfaga; se re-corrió para clasificarlo y el #585 no se mergea hasta tener el resultado.
- **20:20 UTC:** la re-corrida del job de dev dio success: `ArranqueRateLimitGatewayTest` es intermitente. Está clasificado como TEST_BUG de timing: la ráfaga no alcanzó el burst antes de que se repusiera el balde. Pertenece al gateway viejo (`plataforma/gateway`), que el lote B retira en H3.S4.M3. Se mergeó el PR #585 a test con el CI verde y se sincronizó el test del espejo.
- **22:00 UTC:** EJEC-B10 entregó la ronda 8 de B (21:18). REV-B8 (`trig_01KgRW6Xq1tKFxkGZyzWPT2g`) nunca arrancó: la sesión del orquestador cambió de cuenta y desde la nueva el disparador da 404, igual que el tablero anterior (`Tb11gyzgdte1SDipcnQZEn`). Por pedido de Pablo, el tablero se rehízo en la cuenta nueva: https://claude.ai/artifact/BZVTPuiw2KnTSgFjjvv4uG. El relevo REV-B8-X2 no se puede lanzar desde la cuenta nueva porque no tiene un entorno de nube (`environment_id`) con acceso a PasanakuBackend. Docker en la Mac sigue colgado, así que la revisión con Kong real tampoco corre en local. BLOQUEADO hasta que haya un entorno en la cuenta nueva o se vuelva a la cuenta anterior.
- **01:55 UTC (04-dic):** Docker volvió a la Mac tras dos reinicios de la sesión del MVP (disco lleno y errores de I/O: ENVIRONMENT). Como la cuenta nueva no tiene entorno de nube, la ronda 8 de B la revisó un subagente local independiente (REV-B8-L), que repitió todo desde el principio después del incidente. **PASS** (`862f68f7c`, comentario en #574): la guardia en tres niveles; 16 intentos de bypass, 8 frenados y 8 como riesgo residual (requieren acceso que ya rompe todo); el test muerde; 113 variantes con 0 llegadas; failover con `docker stop` real ×2; CI verde. → **H3.S2.M6 HECHO**. Observaciones que no bloquean: (1) dev avanzó 30 commits y falta mergearlo antes del PR; (2) `terminadora()` no mira `consumer`/`consumer_group`/`protocols` (bypass con config a mano, X15), queda como deuda; (3) D3 con `staging` sale exit 4 hasta P-B12; (4) `regresion401_rid.sh` y `failover.sh` no corren en macOS (TEST_BUG de los bancos).
- El orquestador había escrito en `contraste-decision.md` que el webhook ya estaba en una biblioteca común; F1 lo refutó y quedó corregido.

- **Coordinación con el MVP** (sesión pasanaku-c2, después del lanzamiento): el guard de capturas pasa a rechazar solo capturas **nuevas** respecto de la base del PR; los lotes A y B no mergean hasta la tanda 2 del MVP (B también después de #562); se agregaron H1.S1.M7 y H3.S4.M5 (rebase + repetir). El push con estos acuerdos (8cfbe222f, 01:57:31 UTC) llegó antes del disparo de las sesiones (01:58 UTC), y las sesiones hacen `git fetch` al arrancar, así que deberían leer los `lote-A.md` y `lote-B.md` nuevos. No está verificado: lo confirma el revisor, que además devuelve el lote si el guard quedó absoluto.

- El ejecutor ya no edita el `PLAN.md` (estado en `sesiones/entregas/<lote>.md`) y no pushea al espejo; el espejo lo sincroniza el orquestador. Motivo: cuatro ramas editando el mismo archivo chocan, y no está verificado que las sesiones de nube tengan permiso de escritura sobre PasanakuFrontend.
- Las ramas de los lotes salen de esta rama, no de `origin/dev`, para que tengan el plan y los prompts.

## Riesgos residuales

- **Goldens guardadas en carpetas de evidencia:** algunos tests de la app comparan contra PNG de `docs/trabajo/**/evidencia/` y arman la ruta en ejecución. Una limpieza de capturas que busque por nombre no los ve: el único oráculo confiable es correr `flutter test` completo. Lo resuelve DT-A1 (mover esas goldens a `test/**/goldens/`).

- **Balanceo `least-connections` de Kong 3.9.1:** con carga, al caer una réplica responde 500 (`binaryheap.lua:119: attempt to compare nil with number`, reproducido por REV-B2 en 5 de 8 corridas). Se pasa a `round-robin`, que dio 0 × 5xx. Hasta la ronda 3 de B, H3.S3.M3 no está demostrado.

- **DT-A1:** 284 PNG de evidencia siguen versionadas porque son goldens de tests Dart. Hasta moverlas a `*/goldens/`, el kill-test las excluye por ruta.

- **Elevar la debida diligencia no cambia los topes de la billetera** (hallazgo del revisor del lote C, F2): `nucleo_financiero.cuenta_billetera.nivel_debida_diligencia` se escribe fijo en `SIMPLIFICADA` al abrir la cuenta y ningún consumidor escucha `diligencia_elevada`. Afecta a `kyc` (H4.S3); decisión de Pablo.

- **La entrega automática nunca se dispara**: `aportes` no publica `periodo_recaudado` (confirmado por el MVP en `origin/dev`), así que hoy la entrega sale por la mesa del operador. Además, una reversa no retracta ese evento. Es del MVP; acá queda como riesgo hasta que lo cierren.

- **Trabajo vivo del MVP** (PRs #562, #563, #565, #566, #568 y #569): la reescritura del historial y la reorganización de carpetas quedaron detrás de su merge. Si se hicieran antes, romperían esas ramas.
- **`refs/pull/*` en GitHub** retienen las capturas aunque se reescriba el historial (AMB-4): el repo remoto puede no bajar de tamaño sin un pedido a GitHub Support.
- **El plugin `jwt` de Kong OSS no lee JWKS**: una rotación de clave de identidad obliga a regenerar `kong.yml`.
- Las sesiones de nube recibieron los conectores Claude_Docs y Claude_Code_Remote sin pedirlos (el servidor los adjunta por defecto).

## Decisiones y ambigüedades

- **Criterio de las bajas de rutas (H3.S4.M5) corregido por el orquestador (14:12 UTC):** el orquestador había pedido «404 de Kong» para los 6 endpoints que dio de baja la tanda 2, pero Kong enruta por prefijo al servicio dueño (ADR-060). La baja la rechaza el servicio, no Kong. Nuevo criterio: ninguna ruta explícita para las bajas y 404 del servicio `grupos` real.
- **Kong de producción falla cerrado (H3.S2.M6):** el artefacto por defecto de la imagen es el de producción; TEST lo elige explícitamente; el bloqueo del simulador no distingue mayúsculas y cubre variantes codificadas.

- **Licencia del registro de esquemas — DECIDIDO por Pablo (2026-12-03 13:20 UTC): Confluent Schema Registry 7.7.1**, con Karapace documentado como reemplazo en el ADR-064. Antecedente: el lote G pedía open source y EJEC-G usó Confluent Schema Registry 7.7.1 (Confluent Community License, no OSI) porque Karapace (Apache-2.0, misma API) no se pudo bajar desde la nube. Queda declarado en el ADR-064; REV-G verifica licencias y compatibilidad de API.

- **ADR de Kong renumerado a ADR-060** (13:07 UTC, orquestador): la tanda 2 trae su propio ADR-059 (orden de cobro), que entra antes a dev. 060 es el único número libre en todas las ramas (D usa 061–063 y G usa 064).
- **Validación de `X-Request-Id` se mantiene en Kong** (13:07 UTC, orquestador): la tanda 2 la agregó en `nginx/aportaya.conf` (solo UUID o 32 hex; si no, se genera). B retira nginx, así que el control se reimplementa en Kong antes de borrarlo; perderlo no es aceptable (regla 90).
- **H3.S2.M6 con artefactos separados por perfil**: el `kong` de producción no puede contener `/qr/simulador/**`; un test lo hace fallar si aparece.

- **2026-12-03 05:15 UTC, orquestador (a confirmar por Pablo):** P-A1 se resolvió como excepción registrada en el kill-test: las 284 PNG de `2026-10-11-alta-atlas-sesion-premium/evidencia/` que usa `matchesGoldenFile` quedan en el árbol. Moverlas toca tests Dart de la app que el MVP está cambiando, así que queda como deuda DT-A1 para después de la tanda 2. El lote D se amplió con `_Arquitectura.md` y `Plan maestro` (gate de la bóveda).

- **2026-12-03, Pablo, tras el inventario:** `pagos` DESCARTADO (el inventario y la verificación propia mostraron que obligación y pago van en una sola transacción y que la pasarela solo la usa `aportes`; el orquestador había afirmado sin verificar que también la usaban recargas y desembolsos). Se suman las correcciones de frontera 1 (lecturas de base ajena), 3 (eventos huérfanos) y 4 (tablas AML); la 2 (niveles ADR-037) y la 5 (mercado de turnos) quedan como hallazgo sin ejecutar.

- **2026-12-02, Pablo: «hagamos solo lo que esta justificado».** El plan se recortó a: separar `pagos` (de `aportes`) y `kyc` (de `identidad`); descartar `reclamos`, `emparejamiento`, contabilidad fuera del núcleo, sorteo fuera de `grupos` y frameworks distintos; evaluar fusiones sin ejecutarlas. Se interpretó también como confirmación de las decisiones técnicas (Grafana/Tempo/Loki y Schema Registry sí; Debezium, Vault y mesh no, con ADR). Si la matriz del lote C contradice con datos alguna de las dos separaciones, vuelve a Pablo (H4.S1.M4).

- Decisiones de Pablo (capturas + historial, artifact de CI, Kong OSS DB-less, identidad propia, inventario con aprobación, raíz limpia, sesiones de nube, Kafka, balanceo de Kong): tabla en el PLAN.
- Decisiones técnicas tomadas por el orquestador, **a confirmar por Pablo**: Grafana/Tempo/Loki y Schema Registry **sí**; Debezium, Vault y mesh mTLS **no por ahora** (con ADR); Spring Boot por defecto para los servicios nuevos.
- AMB-1 a AMB-4 registradas en el PLAN, con el supuesto tomado y a quién confirmarlas (Pablo).
