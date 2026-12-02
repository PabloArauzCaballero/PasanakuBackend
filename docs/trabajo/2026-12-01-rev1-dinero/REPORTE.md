# Reporte — REV1: revisión estricta de EJEC1 (dinero e idempotencia)

> **AVANCE: 28 / 28 — 100,0 %.** (7 + 7 + 7 + 2 de la adenda + 5 de la cuarta pasada)

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev1-dinero` (solo docs)
- Revisado: `claude/mvp-ejec1-dinero-idempotencia` @ `bf9f5616` (1.ª vuelta) y @ `8f47afcd` (2.ª vuelta) contra `origin/dev` @ `da44e755`
- Peldaño de la revisión: `TESTED` (suites y pruebas de concurrencia reproducidas contra PostgreSQL 16 real). No `VERIFIED`: sin HTTP de punta a punta ni Kafka real.
- **Veredicto 1.ª vuelta (bf9f5616): APROBADO CON OBSERVACIONES** · Bloqueante 0 · Alta 1 (R1-01, preexistente) · Media 3 · Baja 5.
- **Veredicto 4.ª pasada (58739ac5): APROBADO** · R3-02, R3-03 y R3-05 cerrados · CI `FALLOS: ninguno` · 1714/1714 · quedan Baja (R3-04, R1-08b, R4-01) y la decisión P-12.
- **Veredicto 3.ª vuelta, adenda (2598aa18): APROBADO CON OBSERVACIONES** · R3-01 cerrado (CI `FALLOS: ninguno`, 775/775) · abiertos R3-02, R3-03 (Media), R3-04, R3-05 (Baja).
- **Veredicto 3.ª vuelta (f87d0c42): RECHAZADO** por R3-01 (CI roja: `verificar_seguridad.py`, 2 fallas de EJEC1) · R2-01/03/04 cerrados · nuevos: Bloqueante 1 · Media 2 (R3-02 oráculo B-39; R3-03 descargo sin RLS, preexistente) · Baja 2 · regresión 1699/1699.
- **Veredicto 2.ª vuelta (8f47afcd): APROBADO CON OBSERVACIONES** · R1-01…R1-05 cerrados y reproducidos · nuevos: Alta 1 (R2-01, preexistente) · Media 1 (R2-02, preexistente, ERP) · Baja 2 · regresión 1678/1678.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 56 archivos del diff clasificados; 10 desvíos, todos justificados | `git diff --name-status origin/dev...HEAD` | `evidencia/diff-alcance.txt` |
| H1.S1.M2 | Dirigidos de B-01/B-02 reproducidos + tests temporales de 8 hilos y de carrera | `./gradlew :servicios:{garantia,tarifas}:integrationTest --tests …` | garantía 3/3 PASS; CU-33 misma clave PASS; carrera claves distintas **FAIL** (R1-01, también en dev) · `evidencia/rev1-temporales-resumen.txt` |
| H1.S1.M3 | Regresión de los 5 servicios en serie | `./gradlew :servicios:<s>:test :servicios:<s>:webTest :servicios:<s>:integrationTest` | 1665/1665 PASS · `evidencia/regresion-resumen.txt` |
| H1.S1.M4 | Idempotencia SQL (8 sesiones) y NULL | `psql` concurrente | 1 fila por clave; `23505`; NULL ×8 pasan · `evidencia/idempotencia-sql.txt` |
| H1.S1.M5 | Generación sin diff, aplicación ×2, deriva 0 + control negativo 4, roles | `generar_ddl.py`, `psql -f aplicar.sql`, `verificar_deriva.py` | `evidencia/esquema-*.txt`, `deriva.txt`, `privilegios-rol.txt` |
| H1.S1.M6 | Contrato: cambios solo descriptivos, compila en la regresión | lectura del diff + build | `INFORME.md` § Contrato |
| H1.S2.M1 | INFORME, PLAN y REPORTE en la rama | `git push -u origin claude/mvp-rev1-dinero` | ver salida del push en el mensaje de cierre |

### Segunda vuelta
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S1.M1 | R1-01 cerrado por caso de uso y por base | `integrationTest --tests '*CU33Rev2CarreraTest*'`; 8 `psql` como `svc_tarifas` | 1 fila / Bs 18 (16 hilos); SQL: antes 8 filas Bs 84 → después 1 fila · `evidencia2/` |
| H2.S1.M2 | R1-02 cerrado; R2-03 encontrado | `psql -f sql/aplicar.sql`, `sembrar*.sql` ×2, VALIDATE | `evidencia2/semillas.txt` |
| H2.S1.M3 | Barrido propio: 12 OK en alcance; R2-02 (ERP 42501) | `barrido_rev1.py` | `evidencia2/barrido-independiente.txt`, `barrido-erp-42501.txt` |
| H2.S1.M4 | Esquema sin deriva, generado == commiteado | generadores + `verificar_deriva.py` | `evidencia2/esquema-generacion-y-deriva.txt` |
| H2.S1.M5 | Regresión | `./gradlew … test webTest integrationTest` ×5 | 1678/1678 · `evidencia2/regresion-resumen.txt` |
| H2.S1.M6 | R2-01 reproducido | `--tests '*CU33Rev2RolTest*'` | RESPONSABLE_RIESGOS → notas=0 · `evidencia2/rev2-rol-nota-resumen.txt` |
| H2.S2.M1 | INFORME § Segunda vuelta + push | `git push` | ver mensaje de cierre |

### Tercera vuelta
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S1.M1 | CI replicada | `bash ci_pasos.sh` | `FALLOS: [6b · verificar_seguridad.py]` · `evidencia3/ci_pasos.txt` |
| H3.S1.M2 | Regresión | `./gradlew … --rerun-tasks` ×5 | 1699/1699 · `evidencia3/regresion-resumen.txt` |
| H3.S1.M3 | R2-01 cerrado | `--tests '*CU33Rev2RolTest*'` | 3/3, RESPONSABLE_RIESGOS notas=1 |
| H3.S1.M4 | R2-03 cerrado | VALIDATE + `psql -f sql/aplicar.sql` | 4 × t después de re-aplicar |
| H3.S1.M5 | B-36 revisado; R3-03, R3-04 | `psql` con `svc_garantia` | `evidencia3/b36-rls-expediente.txt` |
| H3.S1.M6 | B-39 revisado; R3-02 | `--tests '*CU21ObligacionesDelParticipanteTest.rev3*'` | FAIL 2/2 (oráculo) |
| H3.S2.M1 | INFORME § Tercera vuelta + push | `git push` | ver mensaje de cierre |

### Adenda 2598aa18
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S3.M1 | R3-01 cerrado | `bash ci_pasos.sh` | `FALLOS: ninguno` · `evidencia3b/ci_pasos.txt` |
| H3.S3.M2 | Regresión de los servicios tocados | `./gradlew … --rerun-tasks` ×3 | 775/775 · `evidencia3b/regresion-resumen.txt` |

### Cuarta pasada
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H4.S1.M1 | CI replicada | `bash ci_pasos.sh` | 15/15, `FALLOS: ninguno` · `evidencia4/ci_pasos.txt` |
| H4.S1.M2 | Regresión | `./gradlew … --rerun-tasks` ×5 | 1714/1714 · `evidencia4/regresion-resumen.txt` |
| H4.S1.M3 | R3-03 cerrado; P-12 confirmado; R4-01 | `psql` con `svc_garantia` | `evidencia4/r303-descargo-rls.txt` |
| H4.S1.M4 | R3-02 cerrado | `--tests '*CU21ObligacionesDelParticipanteTest.rev3*'` | 2/2 PASS · `evidencia4/rev4-r302-resumen.txt` |
| H4.S1.M5 | INFORME § Cuarta pasada + push | `git push` | ver mensaje de cierre |

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguno | — |

## Evidencia

```text
$ for s in aportes tarifas garantia nucleo-financiero entregas; do ./gradlew :servicios:$s:test :servicios:$s:webTest :servicios:$s:integrationTest --continue; done
aportes 363 · tarifas 196 · garantia 182 · nucleo-financiero 733 · entregas 191 → TOTAL 1665 · PASS 1665 · FAIL 0 · SKIP 0
$ ./gradlew :servicios:tarifas:integrationTest --tests '*CU33Rev1CarreraTest*'   # EJEC1 y origin/dev
REV1 filas=6 devuelto_centavos=10800 cobrado_centavos=1800
```
Índice completo en `INFORME.md` § Evidencia.

## No cubierto

- HTTP de punta a punta (servicio levantado) de CU-19 `0.00` y CU-33; Kafka real y caída de `nucleo-financiero`.
- Asientos del mayor generados por las devoluciones duplicadas de R1-01 (no se ejercitó el consumidor de `nucleo-financiero`).

## Desvíos del plan

- Cuarta pasada: corregí un error de conteo de la tercera vuelta: `ci_pasos.sh` tiene 15 pasos, no 16.

- Tercera vuelta: **omisión mía** en las vueltas 1 y 2: no corrí `verificar_seguridad.py`, que ya fallaba desde `bf9f5616` (R3-01).

0. Segunda vuelta: un test temporal mío falló (`notas=0`) por usar `app.rol=PARTICIPANTE` (`TEST_BUG` de la revisión); al aislarlo apareció R2-01 con el rol real que tiene el permiso.

1. El primer intento de regresión falló en `generateJooq` por la clave de la base viva en 5433 (`ENVIRONMENT`): mi
   contenedor usa otra clave. Se relanzó con `BD_CLAVE_ADMIN`; salida del intento fallido en `evidencia/intento1-entorno/`.
2. Se agregó la prueba de carrera de CU-33 con claves distintas y su réplica sobre `origin/dev` para clasificar R1-01
   como preexistente.

## Riesgos residuales

- R3-01: cerrado en 2598aa18.

- R2-01 (Alta, preexistente): devolución de comisión sin nota de crédito según el rol. R2-02 (Media, ERP): 42501 en producción.

- R1-01: cerrado en EJEC1 @ `8f47afcd` (reproducido); sigue abierto en `dev` hasta que se integre esa rama.

## Decisiones y ambigüedades

- Veredicto global "con observaciones" y no "rechazado": ningún hallazgo lo introdujo EJEC1 con severidad Bloqueante/Alta;
  la Alta es preexistente. Confirmar con la orquestadora si una Alta preexistente en un archivo tocado debe bloquear la integración.
- A1–A4 de la ejecutora: A1 (0.00 cortado en CU-19) y A4 (disponible de hoy) razonables; A2 (guarda sin escritor) aceptable con R1-02; A3 coincide con R1-03.
