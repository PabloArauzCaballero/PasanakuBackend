> AVANCE: 34/38

# Reporte — recorridos finales: tarea de cada cargo y matriz

- Fecha: 2026-12-31 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/final-recorridos-20261231` (desde `dev` `2781f20521`)
- Peldaño: `VERIFIED` para lo recorrido en la pila local (17 servicios, Kong, PostgreSQL y Kafka; datos sintéticos; banco, pasarela, almacén y correo
  dobles). No es TEST. No se corrió la CI antes del último commit.

## En una línea
De los 37 cargos, 33 hicieron su tarea desde la pantalla (30 en esta sesión). La recarga rechazada y la entrega que falla ya se vieron. Se
corrigieron dos defectos del producto. Quedan 4 cargos sin tarea y «pagar por QR», que pide un teléfono real.

## Completado
| ID | Qué se vio | Cómo | Evidencia |
|---|---|---|---|
| H1.S1 | Accesos y sistemas: cuatro cargos (alta interna, segundo cargo, incidente, ficha de tabla) | `guiones/g1_sistemas.cjs` | `evidencia/g1-*` |
| H1.S1–S2 | Cumplimiento, fraude y seguridad: casos, medida, texto de la medida, bloqueo, ficha de persona | `g2_cumplimiento.cjs`, `g2b_participantes.cjs` | `evidencia/g2-*` |
| H1.S3 | Finanzas: proveedor, pago, meta, reverso entre dos, parámetro | `g3_finanzas.cjs` | `evidencia/g3-*` |
| H1.S4 | Publicidad: anunciante, campaña, pieza | `g4_publicidad.cjs` | `evidencia/g4-*` |
| H1.S5 | Soporte y operaciones: dos tickets, respuesta guardada, dos reclamos, solicitud escalada | `g5_soporte.cjs` | `evidencia/g5-*` |
| H1.S6 (cuatro) | Auditores (reporte), ejecutivo (tablero propio), calidad de datos (ficha de tabla) | `g6_consulta.cjs` | `evidencia/g6-*` |
| H2.S1.M1 | El proveedor de prueba puede rechazar una recarga; en `production` la ruta es 404 | pruebas en rojo y luego verde | `evidencia/h2-rechazo-pruebas.txt` |
| H2.S1.M2 | La app dice que la recarga no se acreditó; saldo y libro sin cambios (claro y oscuro) | `recarga_rechazada.cjs` | `evidencia/h2-recarga-rechazada.*` |
| H2.S1.M3 | Entrega rechazada: aviso, «Cobrar mi turno» y bandeja del operador | `entrega_rechazada.cjs` | `evidencia/h2-entrega-rechazada.*` |
| H2.S1.M4 | Matriz versión 11 y filas de origen | diff | este commit |

## Defectos corregidos (cada uno con su prueba vista en rojo)
1. **«Cobrar mi turno» no decía que el banco rechazó el envío.** Decía «Autorizada» y «Lista para recibir» sobre la cuenta rechazada. Ahora lo dice,
   aclara que la plata sigue guardada y deja cambiar la cuenta. `mi-cobro` (entregas 7.5.0) suma `envioRechazado`; criterios en CU-22.
2. **El alta de un anunciante rechazada decía «Algo salió mal de nuestro lado. Probá de nuevo».** Ahora dice por qué (`AP-CU110-01/02/03/05`).

Además se agregó al simulador el rechazo de una recarga (`nucleo-financiero` 4.11.0, solo `local`/`test`). La entrega que falla no necesitó cambios en
el simulador: ya rechazaba un importe configurable.

## Dinero (regla 91.6)
- Rechazo de recarga: sin asiento (27 antes y 27 después), saldo 600,00 sin cambio, orden sin transacción. Repetido dos veces da lo mismo. Una recarga
  acreditada no se puede rechazar, ni la propia. No hay reversa ni redondeo: no se mueve dinero.
- Entrega rechazada: orden `RECHAZADA`, entrega `AUTORIZADA`, entregado 0,00, una sola orden. El cambio en `entregas` es solo de lectura.

## A medias
### H1.S6 — cuatro cargos sin tarea hecha (cierre-roles H1.S1.M11, e13 H4.S1.M5)
- Qué anda: los cuatro entran y abren su menú.
- Qué no anda: `COLLECTIONS_AGENT` y `COLLECTIONS_MANAGER` tienen `COBRANZA_GESTIONAR`, pero levantar una restricción no tiene pantalla.
  `MERCHANT_OPERATIONS` solo tiene permiso de entrar. `QA_ENGINEER` abre el tablero de sistemas, que en esta pila no tiene cifras.
- Qué falta exactamente: decidir la pantalla de cobranza y la tarea de operaciones de comercios; recorrer el tablero de sistemas donde haya telemetría.
- Dónde quedó: sin código; anotado en las filas de origen.

### Matriz (t2 H3.S5.M10, cierre-recorridos H1.S2.M10)
- Qué anda: «cargar rechazada» y «errores de la entrega» vistas por pantalla.
- Qué no anda: nada visto en esas dos.
- Qué falta exactamente: «pagar por QR», **pendiente de un teléfono real**.
- Dónde quedó: matriz versión 11.

## Pendiente
ninguna fila sin empezar.

## Regresión
- Backoffice: 2957 de 2958; lint en verde. La que falla es `tareas-por-rol.spec.ts`, **que ya fallaba en `dev`** antes de tocar nada: dos rutas de
  «partidas a aclarar» (`garantia`) sin pantalla. No se tocó: ese tema lo tiene otra sesión.
- App: `flutter test --dart-define=PAGOS_DE_PRUEBA=true test/pasanaku test/widget`, 1155 de 1155. Sin ese parámetro, 4 pruebas de la cuenta de cobro
  fallan también sin mis cambios.
- Servidor: las pruebas dirigidas de `nucleo-financiero` y `entregas`, y sus `webTest` completos, en verde.

## No cubierto
- TEST, teléfono real, lector de pantalla. El backoffice se vio solo a 1280×900 en claro; la app, en móvil claro y oscuro.
- Corregir la cuenta después del rechazo y que el envío salga de nuevo.
- La suite completa de integración de los servicios y la CI.
- De cada cargo se hizo **una** tarea, por el camino correcto; los rechazos y bordes de cada pantalla no se probaron.

## Desvíos del plan
- Precondiciones escritas por SQL en la base desechable: alertas de monitoreo, una solicitud ya escalada, el registro de alta de un grupo de ejemplo y
  la baja del autenticador sintético de la persona beneficiaria. Otras se hicieron por la API con datos sintéticos.
- Solo en la pila, con archivos fuera del repositorio: espera de cuenta de proveedor de 24 h a 2 s, e importe que el banco simulado rechaza igual al
  neto de la entrega (300,00). Ningún valor por defecto cambió.
- Se agregó un cambio no previsto (defecto 1), con su prueba.
- Las capturas por cargo se miraron y no se versionan; sí las dos de la matriz.

## Riesgos y cosas vistas sin corregir
- Un caso de cumplimiento ya decidido sigue ofreciendo «Confirmar decisión».
- La pantalla de metas deja elegir bolivianos para «Grupos nuevos».
- La bandeja de desembolsos muestra el código del banco y no ofrece ninguna acción en la fila.
- El ejecutivo puede poner en su tablero un número que después ve oculto.
- En la pila, el pago a proveedor queda sin asentar: no hay mes abierto.
- Los guiones dependen de la pila local y no corren en CI.

## Decisiones y preguntas
- La «tarea principal» de cada cargo la elegimos por sus permisos y las rutas. Falta que Operaciones la confirme.
- ¿Levantar una restricción de cobranza necesita pantalla? Recomiendo sí: hoy dos cargos no pueden hacer su trabajo desde el backoffice.
- ¿Qué hace `MERCHANT_OPERATIONS`? Recomiendo definirlo o dejar de ofrecer el cargo.
