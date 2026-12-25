> **AVANCE: 23 / 26 — 88,5 %.**

# Reporte — Revisión R6: roles, ERP comercial y tableros

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama(s): `claude/r6-revision-20261225`
- Peldaño: `TESTED` para los ataques sobre `dev` d3d7f9ca5; `DISCOVERED` para las propuestas

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M4 | Cuatro ataques ejecutados sobre `dev` d3d7f9ca5 | Pruebas dirigidas de integración, PostgreSQL real | Ejecutados; hallazgos enviados a sus dueñas, salida reservada |
| H2.S1.M1 a M3 | Propuestas de E13 (9fa8f1927), E14 (e7f4890135) y E16 (8e23e3894) respondidas | `send_message` | Entregado |
| H3.S1.M4 | #1013 de E14 aprobado en fd02bcef6, solo su último commit | `:servicios:erp:integrationTest` | 135 pruebas, 0 fallas, más ataques dirigidos |
| H3.S1.M5 | Primera parte de E13 revisada en 474868c3b | Ataques dirigidos con `svc_identidad` | No aprobada; detalle enviado a su dueña |
| H3.S1.M6 | Primera parte de E13 aprobada en f073f3cb3 | `:servicios:identidad:integrationTest`, clases dirigidas | 28 pruebas, 0 fallas, más ataques dirigidos |
| H3.S1.M7 | Cambio chico de E16 aprobado en a3e3e6940 | `:servicios:auditoria:integrationTest`, clases dirigidas, y `visual-reportes` | 47 pruebas y 8 recorridos, 0 fallas |
| H3.S1.M8 | Escritor de CSV de E16 revisado en 492de188c | `:plataforma:comun-archivos:test` y apertura en una planilla | No aprobado; detalle enviado a su dueña |
| H3.S1.M9 | Padrón y avisos de E13 revisados en e728b5237 | `:servicios:identidad:integrationTest`, clases dirigidas | No aprobado; detalle enviado a su dueña |
| H3.S1.M10 | Permisos y control de rutas de E13 revisados en 3febc0677 | `:plataforma:comun-pruebas:contractTest --rerun` y siembra doble | No aprobado; detalle enviado a su dueña |
| H3.S1.M11 | CSV (00ed94ab0) y PDF (f8eea730f) de E16 aprobados | `:plataforma:comun-documentos:test`, LibreOffice y `pdftoppm` | 58 pruebas, 0 fallas; la dependencia la revisa R4 |
| H3.S1.M12 | ADR-098 aprobado en 0c14d5e4c | Lectura | Diseño, sin código |
| H3.S1.M13 | Correcciones de E13 aprobadas en d32d9e38f y 9f6095c51 | `:servicios:identidad:integrationTest` y `:plataforma:comun-pruebas:contractTest` | Aprobadas por separado; juntas dan conflicto, avisado |
| H3.S1.M14 | Segunda persona de E13 revisada en 6d7af26e2 | `:servicios:identidad:integrationTest`, clases dirigidas | No aprobada; detalle enviado a su dueña |
| H3.S1.M15 | Documentos de E16 revisados en 3da62db0e | `:plataforma:comun-documentos:test` y LibreOffice | No aprobado; detalle enviado a su dueña |
| H3.S1.M16 | Días recuperados de E16 aprobados en 39c8d65c7 | `:servicios:auditoria` y `:servicios:kyc`, pruebas dirigidas | 34 y 3 pruebas, 0 fallas |
| H3.S1.M17 | Lote nuevo de E14 revisado en de9df1ef2 | `:servicios:erp:integrationTest` y dos sesiones de base | No aprobado; 160 pruebas suyas sin fallas; detalle enviado a su dueña |
| H3.S1.M18 | Unión de E13 aprobada en 727121b83 | `contractTest` de `comun-pruebas` y dirigidas de identidad | 57 pruebas, 0 fallas |
| H3.S1.M19 | E13 aprobada en 576f65b6f | Ataques con `svc_identidad`, dirigidas de identidad y Playwright | 14 pruebas suyas y 36 recorridos, 0 fallas; pantallas con backend simulado |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S1.M1 a M3 | BLOQUEADO | Las partes siguientes de E13, E14 y E16 |

## Evidencia
La salida literal no se publica: el repositorio es público y hay correcciones en curso. Capturas de la pantalla de reportes miradas en tres anchos y dos temas, con backend simulado; no se publicaron.

## No cubierto
La rama base de T1 (#989), la suite completa de identidad, servicios completos levantados, gateway, pantallas, correos y tableros.

## Desvíos del plan
Se agregaron H1.S1.M4, y H3.S1.M4 a M19. La primera corrida ejecutó toda la suite de identidad por un filtro mal puesto.

## Riesgos residuales
Hay hallazgos sin corregir en `dev`, comunicados a la orquestadora. El detalle se agrega cuando estén corregidos.

## Decisiones y ambigüedades
D-1 a D-8 de E13, las 7 preguntas de E14 y las 6 de E16 las decide el usuario, por medio de la orquestadora.
