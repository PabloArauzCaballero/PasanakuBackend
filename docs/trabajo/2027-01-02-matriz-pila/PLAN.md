> **AVANCE: 3/4 — 75,0 %.**

# Plan — matriz de lo mostrado contra la pila, admisión humana en la app y captura intermitente

- Fecha: 2027-01-02 · Rama: `claude/f1-matriz-20270102` · Predecesor: t2 H3.S5.M10 y cierre-recorridos H1.S2.M10
- Resultado observable: el organizador no ve un «Aceptar» que falla; los guiones de la matriz corren en Actions.
- Kill-test: con `ADMISION_HUMANA_OBLIGATORIA=true` la app sigue ofreciendo «Aceptar».

## Alcance
- IN: `grupos` (lista de solicitudes), tarjeta de solicitud de la app, guiones y flujo `matriz-pila`, registro del e2e web.
- OUT: TEST, `despliegue/`, permisos y cargos, criterio de la fila de la matriz.
- Nada pesado en la Mac: todo se compila y prueba en Actions.

## H1 — lo pedido
**CA:** cada fila de abajo. **DoD:** corridas de Actions citadas en el reporte. **Estado:** A MEDIAS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Admisión humana en la app del organizador | recomienda en vez de aceptar; con propuesta enviada no hay botones | prueba de widget y de `grupos` → verde en la CI | HECHO: app 7/7 (corrida 53290934592), `grupos` en verde (corrida 53292652403) |
| H1.S1.M2 | Guiones de la matriz contra la pila | avisos, calificar, backoffice, traspaso y recarga en revisión corren | flujo `matriz-pila` → `TODO OK` en cada guion | HECHO: 56 de 56 (corrida 53288598982) |
| H1.S1.M3 | Captura intermitente | causa demostrada | experimento acotado en Actions | A MEDIAS: 0 contra 0, no demuestra nada a favor |
| H1.S1.M4 | PR en borrador a `dev` con la CI en verde | todos los trabajos en verde | `gh run view` | HECHO: corrida 53298124971 success; #1314 fusionado |

## Riesgos y bloqueos previstos
| Riesgo | Mitigación |
|---|---|
| La pila de 17 servicios no entra en el corredor | olas de 4, como el guion ya hace |
| El experimento no reproduce la falla | queda A MEDIAS con lo descartado y lo que guarda la CI |
