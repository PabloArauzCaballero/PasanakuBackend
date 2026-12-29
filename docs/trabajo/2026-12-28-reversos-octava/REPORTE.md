> **AVANCE: 7 / 18 — 38,9 %.** No está listo para revisión: faltan las integraciones que piden Docker y el backoffice.

# Reporte — Octava tanda: reversos, restituciones y arreglos que no se habían unido

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-reversos-octava-20261228`
- Peldaño de evidencia: `WRITTEN` para el conjunto (hay áreas sin ejecutar); `aportes`, `auditoria` y `nucleo-financiero` pasan unitarias y web.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M2 | El aviso dice quién pidió y quién autorizó | `nucleo-financiero:integrationTest --tests '*CU14*'` (base local) | `CU14PactoConAportesTest` 1/1 |
| H2.S1.M1 | El esquema se aplica dos veces sobre base con semillas | `aplicar.sql`, `sembrar.sql`, `aplicar.sql` | exit 0; `pg_dump -s --no-comments` sin diferencias (sin volumen) |
| H4.S1.M3 | Verificadores en verde | `verificar_*.py`, `test_*.py` | todos 0 (ver notas en evidencia) |
| H4.S2.M1 | Unida la séptima (`d678046aa`) | `git merge` | sin choques, `97a4d77d7` |
| H4.S2.M2 | El listado de reembolsos conserva quién aprobó | `integrationTest --tests '*CU19ListadoTest'` | rojo antes, 2/2 después |
| H4.S2.M3 | `notificaciones` vuelve a compilar sus pruebas | `test testBarrido spotlessCheck` | BUILD SUCCESSFUL |
| H4.S2.M4 | Archivo de explicaciones bajo 200 líneas | `verificar_frontend.py` | TODO OK |

### Causa de `CU19ListadoTest`
Dos cosas. La prueba esperaba `EJECUTADO` al aprobar, pero desde `753c1eb4f` aprobar deja `APROBADO` hasta que el libro
confirma (prueba vieja). Al corregirla y agregar la confirmación apareció un defecto del producto: la confirmación la
escribe el sistema sin `ejecutado_por`, y el listado tomaba solo el último paso, así que un reembolso hecho perdía quién
lo aprobó. Ahora lo toma del paso `APROBADO` (`ReembolsosRepositorio`).

## A medias
Todas las microtareas que siguen: el código está en la rama y compila.

### H1.S1.M1, H1.S1.M3 — Pedir un reverso y ver las devoluciones
- Qué anda: listados de `aportes` (`CU19*`, `CU14*` en verde), `webTest`, operaciones reales `CU192OperacionesRealesTest`.
- Qué no anda: ninguna falla vista.
- Qué falta exactamente: con Docker, `CU14PedirDesdeElLibro`, `CU14RechazarReverso`, `CU14BeneficiarioNoDecide`, `CU192*`; `yarn` `vitest` de `tareas-por-rol` y `devoluciones`; capturas.
- Dónde quedó: la rama, compila.

### H2.S1.M2, M3, M4 — Cerrar una restitución (CU-245)
- Qué anda: compila; `webTest` en verde; el interruptor de asumir la pérdida no se tocó.
- Qué no anda: sin observar. Las 19 pruebas `CU245*` no corrieron (piden Docker).
- Qué falta exactamente: `integrationTest --tests '*CU245*'` con Docker; `vitest` y `restituciones.e2e.ts`.
- Dónde quedó: la rama, compila.

### H3.S1.M1, M2, M3 — Arreglos sueltos
- Qué anda: código traído.
- Qué no anda: sin observar.
- Qué falta exactamente: `CU21RepetirSinOtrosServiciosTest` (Docker), `vitest` de cumplimiento, `flutter test` de billetera y capturas.
- Dónde quedó: la rama.

### H4.S1.M1, M2, M4 — Cierre
- Qué anda: `regenerar.sh --rapido` al día; `test`, `webTest`, `testBarrido`, `spotlessCheck` de `aportes`, `auditoria`, `nucleo-financiero` en verde.
- Qué no anda: `contractTest` 5 fallos, todos «no valid Docker environment».
- Qué falta exactamente: `regenerar.sh` completo (clientes y simulado), `contractTest` e integración completas con Docker, `yarn lint`, `test:front`, `test:a11y`.
- Dónde quedó: la rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Asumir una pérdida | BLOQUEADO (`DECISION_REQUIRED`) | El dueño decide; Contabilidad define las tres cuentas de CU-245 |

## Evidencia
[pruebas.txt](./evidencia/pruebas.txt) (28-dic) y [pruebas-2026-12-29.txt](./evidencia/pruebas-2026-12-29.txt). Artifact de capturas: ninguno, no se tomaron.

## No cubierto
Integraciones y contratos que usan `BaseDePrueba` (piden Docker), Kafka, backoffice (`yarn`; no hay `node_modules`),
Flutter, e2e, capturas, accesibilidad, retiro de cada arreglo (salvo el de `CU19ListadoTest`), evidencia de dinero de la
regla 91.6 y sección de seguridad 90.6.

## Desvíos del plan
La séptima se unió dos veces (`354233443c` y `d678046aa`). Las integraciones de `ComoElServicio` corrieron contra una
PostgreSQL local y no contra el contenedor. Una primera pasada de `test_*.py` lanzó el Gradle de
`test_entradas_de_pruebas.py` fuera del turno compartido.

## Riesgos residuales
- `d678046aa` (la séptima) no compila las pruebas de `notificaciones`: `constancia` quedó `private` en la clase base.
  Acá está corregido; en su rama no.
- `test_entradas_de_pruebas.py` con Gradle en paralelo mezcló el código generado entre servicios (`publicidad` dejó de
  compilar). Regenerando sin paralelo ni caché compila y la prueba pasa.
- `CU50Test.compensa` falló en la corrida entera contra la base local compartida y pasa sola sobre base limpia (dato).

## Decisiones y ambigüedades
- Pedir un reverso exige solo `REVERSO_SOLICITAR`; quien autoriza ya no pide. A confirmar en la revisión.
- Lo recuperado resta en los indicadores el día en que se asienta; el día original no cambia.
- `RESTITUCION_ASUMIR_PERDIDA_HABILITADO` queda apagado. A confirmar con el dueño.
