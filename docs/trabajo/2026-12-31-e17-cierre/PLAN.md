# Plan — cierre de la revisión de E17 (segunda persona en tres operaciones)

- Fecha: 2026-12-31 · Predecesor: `claude/final-e17-20261231` · Rama: `claude/f1-e17-cierre-20261231`
- Resultado observable: una base nueva de desarrollo se siembra; la base rechaza firmar por otra persona o cambiar el
  administrador de un grupo suelto; el motivo no guarda datos personales; quien pide puede retirar.
- Kill-test: un `UPDATE` directo con el rol del servicio que firme por otra persona o marque un administrador.
- Nota honesta: el punto 1 se escribió antes que este plan.

## Alcance
- IN: puntos 1, 3 y 4 de la revisión, retiro del pedido y el botón de retirar.
- OUT: punto 2 (qué cargo es la segunda persona, lo decide el dueño), permisos, la bandeja del portal salvo el botón.
- Supuesto: retira solo quien pidió, mientras nadie decidió. A confirmar con el dueño.

## H1 — Los pedidos de dos personas no se saltean ni se traban
**CA:** Dado un pedido pendiente, cuando alguien intenta decidirlo a nombre de otro, entonces la base lo rechaza.
**DoD:** suites de aportes, grupos e inversiones en verde. **Estado:** EN CURSO

### H1.S1 — Revisión cerrada
**CA:** los puntos 1, 3, 4 y el retiro tienen prueba. **DoD:** tabla. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Semilla de QR_INTEROP | base vacía y base de dev quedan sembradas | `e17-db.sh vacia` y `actualizar`, salida 0 | HECHO |
| H1.S1.M2 | Firma atada a la sesión | un servicio no firma por otro | `*FirmaTest` en rojo sin la regla y en verde con ella | EN CURSO |
| H1.S1.M3 | Administrador protegido | un UPDATE/INSERT directo se rechaza | `CU68FirmaTest` | EN CURSO |
| H1.S1.M4 | Motivo sin datos personales | un motivo con un teléfono se rechaza | prueba dirigida de grupos | TODO |
| H1.S1.M5 | Retirar el pedido (tres operaciones) | quien pidió lo retira y deja de estar pendiente | pruebas dirigidas y web | TODO |
| H1.S1.M6 | Botón de retirar | se ve en lo propio | pruebas del backoffice | TODO |
| H1.S1.M7 | Cierre | verificadores, spotless, reporte | salidas pegadas | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Mitigación |
|---|---|
| La nube corrige lo mismo | `git fetch` antes de cada subida |
