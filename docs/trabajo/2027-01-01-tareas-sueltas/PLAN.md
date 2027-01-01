> **AVANCE: 0/4.**

# Plan — Tareas sueltas del 2027-01-01

- Fecha: 2027-01-01 · Repo: PasanakuBackend · Rama: `claude/f1-tareas-sueltas-20270101` (base `f5b6db6701`)
- Resultado observable: cada fila abierta queda cerrada con su evidencia, o abierta con el motivo exacto.
- Kill-test: una fila marcada HECHO sin la salida del comando de su DoD.

## Alcance
- IN: las cuatro filas de abajo, sus guiones y esta carpeta.
- OUT: `servicios/entregas`, la pantalla de Cobranza, `despliegue/`, los pases, TEST. Tampoco los PLAN/REPORTE de e13: los cambia
  ahora `claude/f1-pantalla-cobranza-20270101`; su estado queda anotado aquí.

## H1 — Cerrar lo que se pueda demostrar
**CA:** Dada una fila abierta, cuando se revisa, entonces queda HECHO con salida pegada o abierta con motivo. **DoD:** tabla. **Estado:** EN CURSO

### H1.S1 — Una microtarea por fila
**CA:** igual al del hito. **DoD:** tabla. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | e13 H1.S3.M3 y H3.S1.M3 | La lista del barrido vacía; el aviso agotado visto en la pantalla del backoffice contra el servicio real | `testBarrido`; recorrido en Actions con el correo local caído | TODO |
| H1.S1.M2 | Intermitente de la captura en la web | Causa demostrada | medición en Actions sobre la página de invitación, con y sin espera | EN CURSO |
| H1.S1.M3 | endurecimiento H14.S1.M1 | F01–F21 con evidencia | reporte por capacidad | TODO |
| H1.S1.M4 | tanda-seis H1.S2.M4 | Revisión del PR #1213 registrada | lectura del diff en su SHA | TODO |
