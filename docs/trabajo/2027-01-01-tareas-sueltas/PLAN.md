> **AVANCE: 3/5 — 60,0 %.**

# Plan — Tareas sueltas del 2027-01-01

- Fecha: 2027-01-01 · Repo: PasanakuBackend · Rama: `claude/f1-tareas-sueltas-20270101` (base `f5b6db6701`)
- Resultado observable: cada fila abierta queda cerrada con su evidencia, o abierta con el motivo exacto.
- Kill-test: una fila marcada HECHO sin la salida del comando de su DoD.

## Alcance
- IN: las cinco filas de abajo, sus guiones y esta carpeta.
- OUT: `servicios/entregas`, la pantalla de Cobranza, `despliegue/`, los pases, TEST. Tampoco los PLAN/REPORTE de e13: los cambia
  `claude/f1-pantalla-cobranza-20270101`; el estado de esas dos filas queda anotado aquí.

## H1 — Cerrar lo que se pueda demostrar
**CA:** Dada una fila abierta, cuando se revisa, entonces queda HECHO con salida pegada o abierta con motivo. **DoD:** tabla. **Estado:** A MEDIAS

### H1.S1 — Una microtarea por fila
**CA:** igual al del hito. **DoD:** tabla. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | e13 H1.S3.M3, rutas por permiso | La lista del barrido queda vacía | `contractTest` (decía `testBarrido`, que solo corre `*BarridoTest`) | HECHO (2027-01-02): su origen, e13 H1.S3.M3, quedó HECHO con el criterio cambiado por el dueño («Dejarlas con su motivo»): las 16 menciones quedan, cada una con su motivo, y una nueva hace fallar la prueba. `comun-pruebas:contractTest` (`RutasPorRolContratoTest`) en verde: corrida 53266395280, trabajo 164957127526, y corrida 53270604969, trabajo 164970518383 |
| H1.S1.M2 | e13 H3.S1.M3, aviso agotado a la vista | El fallo agotado se ve en el backoffice contra el servicio real | recorrido en Actions con el correo caído | HECHO: `evidencia/aviso-agotado.txt` |
| H1.S1.M3 | Intermitente de la captura en la web | Causa demostrada | medición sobre la página de invitación, con y sin espera | A MEDIAS: reproducida (1 contra 0), no concluyente · **2027-01-02:** experimento con el renderizador frenado 20 veces: 0 fallas en 250 capturas sin esperar y 0 en 250 esperando dos cuadros (corrida 53288598982). Sin causa demostrada; la CI ahora guarda además la salida de errores de Chromium ([reporte](../2027-01-02-matriz-pila/REPORTE.md)). Sigue A MEDIAS. |
| H1.S1.M4 | endurecimiento H14.S1.M1 | F01–F21 con evidencia | reporte por capacidad | HECHO (2027-01-01): su origen, endurecimiento H14.S1.M1, quedó HECHO con el criterio cambiado por el dueño («Probar lo que hoy existe»): corrida 53193355628, MAL 0 ([evidencia](../2026-10-08-endurecimiento-integral/evidencia/H14.S1.M1-admision-20270101.txt)). F10–F13 no existen en el producto y quedan fuera por esa decisión |
| H1.S1.M5 | tanda-seis H1.S2.M4 | Visto sobre el SHA antes de unir, con la CI en verde | revisión del PR #1213 | DESCARTADO (2027-01-01): lo decidió el dueño («Descartarla y dejar la nota»). El visto previo que pide el CA ya no se puede dar: la unión ocurrió sin él. No cuenta como hecha; la revisión posterior está en [evidencia](evidencia/revision-pr1213.txt) |
