> **AVANCE: 2 / 5 — 40,0 %.**

# Reporte — Tareas sueltas del 2027-01-01

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-tareas-sueltas-20270101` · Peldaño: `VERIFIED` solo para H1.S1.M2
- No cambia código del producto: agrega guiones de medición y de recorrido, evidencia y notas en los planes.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M2 (e13 H3.S1.M3) | Con el correo caído, los 9 envíos terminan `FALLIDO · AGOTADOS_LOS_REINTENTOS` y en cola muerta, ALR-16 se dispara y `SYSTEMS_ADMIN` la ve en la campana del backoffice (3 anchos, claro y oscuro) y abre Sistemas › Proveedores. Antes de la falla no estaba, y quien no es de Sistemas no la recibe | corrida 53172303161 (`guiones/aviso_agotado.cjs`) | PASS: `evidencia/aviso-agotado.txt`; capturas miradas, en el artefacto `alarma` de esa corrida |

**2027-01-01, plan de últimas filas:** H1.S1.M4 pasó a HECHO porque su origen (endurecimiento H14.S1.M1) quedó HECHO con el criterio cambiado por el dueño ([evidencia](../2026-10-08-endurecimiento-integral/evidencia/H14.S1.M1-admision-20270101.txt)). H1.S1.M5 pasó a DESCARTADO: el dueño decidió «Descartarla y dejar la nota».

## A medias
### H1.S1.M1 — e13 H1.S3.M3
- Qué anda: ninguna ruta pide un cargo y una nueva hace fallar el build (`RutasPorRolContratoTest`, evidencia del 2026-12-30).
- Qué no anda: el criterio pide la lista vacía y `rutas-por-rol.txt` tiene 16 menciones «a-mano». Ninguna abre una ruta. 4 no son cargos (la partición `COMERCIAL` en 2 clases, el tipo de autor `SOPORTE` de un ticket y el departamento `SOPORTE`); 12 son listas de cargos para destinatarios de avisos o lectores.
- Qué falta exactamente: que el dueño cambie el criterio, o permisos nuevos en la siembra para las 12 (en este lote no se podían agregar). Las 4 que no son cargos no se tocaron: sacarlas pide aflojar la prueba o disfrazar los textos.
- Dónde quedó: sin cambios. En esta sesión no se volvió a correr `testBarrido`.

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
- El dueño contestó M4 («Probar lo que hoy existe»), M5 («Descartarla y dejar la nota») y M1 («Dejarlas con su motivo»); M1 falta cerrarla con `testBarrido` corrido.
- e13: anotar H3.S1.M3 como HECHO en su PLAN cuando se una la rama de Cobranza, que hoy cambia esos archivos.
