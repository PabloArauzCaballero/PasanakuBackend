> **AVANCE: 3 / 5 — 60,0 %.**

# Reporte — Tareas sueltas del 2027-01-01

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-tareas-sueltas-20270101` · Peldaño: `VERIFIED` solo para H1.S1.M2
- No cambia código del producto: agrega guiones de medición y de recorrido, evidencia y notas en los planes.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M2 (e13 H3.S1.M3) | Con el correo caído, los 9 envíos terminan `FALLIDO · AGOTADOS_LOS_REINTENTOS` y en cola muerta, ALR-16 se dispara y `SYSTEMS_ADMIN` la ve en la campana del backoffice (3 anchos, claro y oscuro) y abre Sistemas › Proveedores. Antes de la falla no estaba, y quien no es de Sistemas no la recibe | corrida 53172303161 (`guiones/aviso_agotado.cjs`) | PASS: `evidencia/aviso-agotado.txt`; capturas miradas, en el artefacto `alarma` de esa corrida |
| H1.S1.M1 (e13 H1.S3.M3) | Las 16 menciones quedan, cada una con su motivo, por decisión del dueño | `comun-pruebas:contractTest`, corridas 53266395280 y 53270604969 (trabajos 164957127526 y 164970518383) | success |

**2027-01-01, plan de últimas filas:** H1.S1.M4 pasó a HECHO porque su origen (endurecimiento H14.S1.M1) quedó HECHO con el criterio cambiado por el dueño ([evidencia](../2026-10-08-endurecimiento-integral/evidencia/H14.S1.M1-admision-20270101.txt)). H1.S1.M5 pasó a DESCARTADO: el dueño decidió «Descartarla y dejar la nota».

## A medias
### H1.S1.M3 — Intermitente de `invitacion.e2e` (kong H6.S1.M10 y espejos)
- Qué anda: la falla salió sobre la página real, con el mismo mensaje que la CI: sin esperar, 1 en 14251; esperando dos cuadros, 0 en 14244; con la ventana chica de entrada, 0 en 14239 (`evidencia/captura-medicion.txt`). En la que falló, pedir la captura otra vez enseguida también falló.
- Qué no anda: 1 contra 0 no demuestra la causa. Los 6 corredores incluyeron 3 con carga, y la única falla fue sin carga.
- Qué falta exactamente: del orden de 100 000 capturas por variante (unas 9 horas de corredor), o un rojo nuevo en la CI con su traza. Se largó una corrida de 10 corredores y se canceló porque dejaba en cola la CI de las otras ramas.
- Dónde quedó: el arreglo `esperarDibujo` ya está en `dev` desde el 2026-12-31; no se cambió nada más.

## Pendiente
ninguna

## Evidencia
```text
aviso-agotado.txt     salida del recorrido (corrida 53172303161)
capturas              artefacto `alarma` de la corrida 53172303161 (vence a los 30 días; el repositorio no guarda capturas)
captura-medicion.txt  medición de la captura (corrida 53167953605)
revision-pr1213.txt   revisión posterior del PR #1213
```

## No cubierto
- Un correo real y el Prometheus de las reglas por métricas. La pila del recorrido tenía 3 servicios: el tablero muestra un 503 de desembolsos porque `entregas` no estaba.
- En el recorrido hubo un 401 al refrescar la sesión y un 422 al ingresar en cada entrada; el ingreso terminó bien y no se investigaron.

## Desvíos del plan
- Para respetar `[skip ci]`, la medición y el recorrido se lanzaron a mano reemplazando por un rato `boveda-y-esquema.yml` en esta rama; quedó restaurado desde `dev`. Para volver a correrlos hay que escribir ese flujo de nuevo (está en el commit `e5780bc2a4`).
- La primera corrida del recorrido dio los envíos como `ENVIADO`: la semilla de desarrollo enciende un correo simulado. La primera medición no compiló por no generar los clientes.

## Riesgos residuales
- D-1 (`sql/60_semillas/10-roles-y-permisos.sql`) cuenta a una persona temporal de Seguridad y `restricciones.sql` no: puede quedar una sola persona para restablecer accesos.

## Decisiones y ambigüedades
- El dueño contestó M4 («Probar lo que hoy existe»), M5 («Descartarla y dejar la nota») y M1 («Dejarlas con su motivo»). M1 quedó cerrada con `comun-pruebas:contractTest`, corridas 53266395280 y 53270604969.
- e13: anotar H3.S1.M3 como HECHO en su PLAN cuando se una la rama de Cobranza, que hoy cambia esos archivos.
