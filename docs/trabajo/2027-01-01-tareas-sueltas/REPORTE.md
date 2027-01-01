> **AVANCE: 1 / 5 — 20,0 %.**

# Reporte — Tareas sueltas del 2027-01-01

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-tareas-sueltas-20270101` · Peldaño: `VERIFIED` solo para H1.S1.M2
- No cambia código del producto: agrega guiones de medición y de recorrido, evidencia y notas en los planes.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M2 (e13 H3.S1.M3) | Con el correo caído, los 9 envíos terminan `FALLIDO · AGOTADOS_LOS_REINTENTOS` y en cola muerta, ALR-16 se dispara y `SYSTEMS_ADMIN` la ve en la campana del backoffice (3 anchos, claro y oscuro) y abre Sistemas › Proveedores. Antes de la falla no estaba, y quien no es de Sistemas no la recibe | corrida 53172303161 (`guiones/aviso_agotado.cjs`) | PASS: `evidencia/aviso-agotado.txt`; capturas miradas, en el artefacto `alarma` de esa corrida |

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

### H1.S1.M4 — endurecimiento H14.S1.M1
- Qué anda: F01, F02, F04, F05, F09, F14, F15, F18 y F19 tienen recorrido contra la pila real (según la fila, al 2026-12-30).
- Qué no anda: F10–F13 (compraventa de turno) no existen en el producto; F16/F17 (invertir y rescatar) están apagados por decisión del dueño (ADR-094); F20/F21 esperan la base regulatoria (H15). Además, la fila no cita evidencia de F03, F06, F07 ni F08, y el guion no los recorre por su nombre.
- Qué falta exactamente: las decisiones del dueño; después, sumar al guion F03 (o declararlo reemplazado por D25), F06, F07 y F08.
- Dónde quedó: sin cambios. No se corrió la pila para esta fila: no podía cerrarla.

### H1.S1.M5 — tanda-seis H1.S2.M4
- Qué anda: revisión posterior, independiente y de solo lectura, del SHA `ed537ea0e5`: la aprobaría en lo leído (muestra por riesgo) y halló un defecto bajo en D-1 (`evidencia/revision-pr1213.txt`).
- Qué no anda: el criterio pide el visto sobre el SHA para fusionar; el PR se unió el 2026-12-29 sin que quedara.
- Qué falta exactamente: que el dueño acepte la revisión posterior o dé la fila por descartada.
- Dónde quedó: sin cambios de código.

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
- Para el dueño: las preguntas de H1.S1.M1, M4 y M5.
- e13: anotar H3.S1.M3 como HECHO en su PLAN cuando se una la rama de Cobranza, que hoy cambia esos archivos.
