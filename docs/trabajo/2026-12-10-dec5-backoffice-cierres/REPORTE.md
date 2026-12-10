# Reporte — dec5: cierres de backoffice y tanda2

> **AVANCE: 1 / 2 — 50,0 %.**

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec5-backoffice-cierres-20261210`
- Peldaño de evidencia alcanzado: `TESTED` (specs con HTTP simulado). Ninguna fila subió a `VERIFIED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Specs de bitácora y catálogos operativos ejecutados | `yarn ng test --watch=false --include=…bitacora… --include=…catalogos-operativos…` | PASS 9 archivos / 27 tests (`evidencia/H1-S1-M1-specs-bitacora-catalogos.txt`) |

## A medias
### H1.S2.M1 — Cumplimiento: cuatro ojos PEP y controles regulatorios (origen: impl4-tanda2 H2.S1.M4 y M5)
- Qué anda: nada nuevo; el triage quedó escrito en las dos filas origen.
- Qué no anda: `aprobadaPor`/`segundaRevisionPor` siguen viniendo en el cuerpo (`cumplimiento.yaml:1411-1425`); `comiteConQuorum`/`hayNoObjecion` siguen sin fuente en el servidor.
- Qué falta exactamente: M4 → dos operaciones, estado PENDIENTE_SEGUNDA_REVISION, CHECK en `generar_ddl.py`, contrato versionado y clientes. M5 → decisión de quién registra la no objeción (Pablo/cumplimiento).
- Dónde quedó: solo docs; `dev` sin cambios de código.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| como-atlas H5.S1, H5.S2 | A MEDIAS (antes TODO) | recorrido real en TEST y capturas (Pablo/orquestador) |
| como-atlas H5.S3–S14 y plan 10-24 H5 | TODO | el plan 10-24 H5 no tiene microtareas (por eso «sin contar»); hay que descomponerlo antes de ejecutar |
| 10-17 H5.S1.M1 | A MEDIAS | tabla Atlas→Pasanaku de 8 roles (`DECISION_REQUIRED`, Pablo/Seguridad) |
| 10-16 carril-a H7.S5.M2 | A MEDIAS | 28 de 30 lecturas: decidir a quién se atribuye el rastro en listados; helper y GRANT por servicio |
| 10-16 tableros H6.S3.M4 | A MEDIAS | operador con `TABLERO_SISTEMAS_VER` y Prometheus con periodo cerrado, o decisión de periodo en curso |
| 10-24 H1.S1.M2/M3, H2.S0–S10, H4.S1.M4/M5, H6.S1.M3 | A MEDIAS/TODO/BLOQUEADO | sesión real contra TEST, `DECISION_REQUIRED` de tutoriales y extracción |
| cierre-tanda2 M2–M5, dec3-cierres M6–M8, dec3-cierres-2 M3/M4 | A MEDIAS | dependen de TEST, backup/DROP, trace de CI y firmas de Pablo (re-triadas sin cambio) |

## Evidencia
```text
./gradlew :servicios:auditoria:generarClienteAngular -> Successfully generated code to clientes/angular/auditoria
yarn ng test --watch=false (bitacora + catalogos-operativos) -> Test Files 9 passed (9) · Tests 27 passed (27)
```

## No cubierto
Recorrido real contra backend, capturas por viewport y tema, consola y red (95.7). No se corrieron los gates Java ni Flutter: no hay cambios de código.

## Desvíos del plan
Ninguno.

## Riesgos residuales
Las filas de como-atlas H5.S1/S2 podrían tener defectos que solo aparecen contra backend real.

## Decisiones y ambigüedades
- Se dejó sin tocar el control regulatorio de cumplimiento antes que parcharlo sin contrato (regla 96.4, 97.5.2). Confirmar con Pablo.
- Un `gradlew.bat` con cambio de EOL previo al inicio quedó guardado en `git stash` (no mío).
