# Plan — recordatorios de cuota

- Fecha: 2027-01-01 · Rama: `claude/f1-recordatorios-cuota-20270101` (desde la del aviso de admisión, PR 1300)
- Resultado observable: con el interruptor encendido, cada persona con una cuota que toca hoy recibe un aviso, una vez.
- Kill-test: contra la pila real, con `grupos` caído y vuelto, no sale el aviso o sale dos veces.

## Alcance
- IN: ruta de `grupos` y de `aportes` que `notificaciones` ya consume, sus contratos y pactos; variable del interruptor de
  recordatorios (apagada por omisión); vueltas del trabajo en el día; ensayo en Actions.
- OUT: valores por omisión de los interruptores, `despliegue/` a mano, servidores, app, días de la escalera reales.
- Hallazgo: además de la ruta de `grupos` faltaban la de `aportes`, la variable del interruptor y la escalera.

## H1 — Los recordatorios salen
**CA:** dado el interruptor encendido y una escalera cargada, cuando una cuota toca hoy, entonces la persona recibe un aviso.
**DoD:** pruebas dirigidas + ensayo contra la pila real. **Estado:** EN CURSO

### H1.S1 — Rutas y encendido
**CA:** rutas solo para la cuenta de servicio. **DoD:** pruebas web y con base. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `grupos`: destinatarios de avisos | 200 según el pacto, 401/403, 404 | `DestinatariosDeAvisosWebTest`, `DestinatariosDeAvisosRepositorioTest` | EN CURSO |
| H1.S1.M2 | `aportes`: obligaciones por vencimiento | paginada, 401/403, 400 | `ObligacionesPorVencerWebTest`, `ObligacionesPorVencerRepositorioTest` | EN CURSO |
| H1.S1.M3 | Variable del interruptor y vueltas en el día | apagada por omisión | compose regenerado | EN CURSO |
| H1.S1.M4 | Ensayo con pila real | un aviso, sin duplicar, preferencias, dueño caído | `guiones/punta_a_punta.sh` en Actions | TODO |
| H1.S1.M5 | Tabla de avisos y qué cargar en TEST | está en el reporte | `REPORTE.md` | TODO |
