# Reporte — REV1: revisión estricta de EJEC1 (dinero e idempotencia)

> **AVANCE: 7 / 7 — 100,0 %.**

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev1-dinero` (solo docs)
- Revisado: `claude/mvp-ejec1-dinero-idempotencia` @ `bf9f5616` contra `origin/dev` @ `da44e755`
- Peldaño de la revisión: `TESTED` (suites y pruebas de concurrencia reproducidas contra PostgreSQL 16 real). No `VERIFIED`: sin HTTP de punta a punta ni Kafka real.
- **Veredicto: APROBADO CON OBSERVACIONES** · Bloqueante 0 · Alta 1 (R1-01, preexistente) · Media 3 · Baja 5.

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

1. El primer intento de regresión falló en `generateJooq` por la clave de la base viva en 5433 (`ENVIRONMENT`): mi
   contenedor usa otra clave. Se relanzó con `BD_CLAVE_ADMIN`; salida del intento fallido en `evidencia/intento1-entorno/`.
2. Se agregó la prueba de carrera de CU-33 con claves distintas y su réplica sobre `origin/dev` para clasificar R1-01
   como preexistente.

## Riesgos residuales

- R1-01 sigue abierto en `dev` y en EJEC1: fuga de dinero en concurrencia de CU-33. Requiere un trabajo propio.

## Decisiones y ambigüedades

- Veredicto global "con observaciones" y no "rechazado": ningún hallazgo lo introdujo EJEC1 con severidad Bloqueante/Alta;
  la Alta es preexistente. Confirmar con la orquestadora si una Alta preexistente en un archivo tocado debe bloquear la integración.
- A1–A4 de la ejecutora: A1 (0.00 cortado en CU-19) y A4 (disponible de hoy) razonables; A2 (guarda sin escritor) aceptable con R1-02; A3 coincide con R1-03.
