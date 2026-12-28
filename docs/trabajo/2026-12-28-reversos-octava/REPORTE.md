> **AVANCE: 0 / 14 — 0.0 %.** Trabajo frenado antes de terminar; no está listo para revisión.

# Reporte — Octava tanda: reversos, restituciones y arreglos que no se habían unido

- Fecha: 2026-12-28 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-reversos-octava-20261228`
- Peldaño de evidencia: `WRITTEN` para el conjunto; el servidor compila.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| ninguna | | | |

## A medias
Todo el código está en la rama y compila. No quedan commits de origen por traer.

### H1 — Pedir un reverso y ver las devoluciones
- Qué anda: servidor y pantallas escritos; pruebas unitarias y web en verde.
- Qué no anda: la integración de `aportes` no quedó toda en verde (`CU19ListadoTest`).
- Qué falta exactamente: resolver esa prueba; repetir `tareas-por-rol` tras separar el permiso de pedir; `devoluciones.e2e.ts` con capturas miradas.
- Dónde quedó: la rama, compila.

### H2 — Cerrar una restitución (CU-245)
- Qué anda: integración de CU-245 en verde antes de unir la séptima; esquema dos veces sin error.
- Qué no anda: ninguna falla vista.
- Qué falta exactamente: repetir la integración con la séptima unida; esquema y semillas dos veces sobre base con volumen; `restituciones.e2e.ts` con capturas.
- Dónde quedó: la rama, compila.

### H3 — Importes en Cumplimiento y extracto en la app
- Qué anda: código traído; `flutter analyze` sin avisos.
- Qué no anda: ninguna falla atribuida al cambio.
- Qué falta exactamente: repetir Flutter con el define de pruebas; specs de Cumplimiento; capturas.
- Dónde quedó: la rama.

### H4 — Gates
- Qué anda: verificadores de Python en 0; bóveda OK.
- Qué no anda: `regenerar.sh` y `spotlessCheck` completos no salen en 0; los avisos son de archivos fuera de este alcance.
- Qué falta exactamente: `testBarrido`, `contractTest`, `check` de los servicios tocados; `yarn lint`, `test:front`, `test:a11y`; quitar cada arreglo y ver fallar su prueba.
- Dónde quedó: la rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Asumir una pérdida | BLOQUEADO (`DECISION_REQUIRED`) | El dueño decide; Contabilidad define las tres cuentas de CU-245 |

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt). Artifact de capturas: ninguno, no se tomaron.

## No cubierto
Recorridos e2e, capturas, accesibilidad, retiro de cada arreglo, evidencia de dinero de la regla 91.6 y sección de seguridad 90.6.

## Desvíos del plan
Se unió la séptima (`354233443c`) a mitad del trabajo: ya usaba `nucleo-financiero` 3.56.0, así que este queda en 3.57.0.

## Riesgos residuales
Las corridas previas a esa unión no valen como evidencia final.

## Decisiones y ambigüedades
- Pedir un reverso exige solo `REVERSO_SOLICITAR`; quien autoriza ya no pide. A confirmar en la revisión.
- Lo recuperado resta en los indicadores el día en que se asienta; el día original no cambia.
- `RESTITUCION_ASUMIR_PERDIDA_HABILITADO` queda apagado. A confirmar con el dueño.
