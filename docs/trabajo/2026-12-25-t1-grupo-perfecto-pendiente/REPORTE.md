# Reporte — «Grupo perfecto» espera a que se cierre el descargo

> **AVANCE: 3 / 3 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h19`
- Peldaño de evidencia alcanzado: `TESTED`. Falta CI y verlo con los servicios levantados.

## Qué pasaba
Al cerrarse el ciclo con un atraso todavía en descargo o apelación, el código pedía «reintentar más tarde». Los reintentos duran un minuto;
un descargo, días. El aviso terminaba en la cola de fallos y el logro no se evaluaba más. De ese logro sale la devolución **anticipada**
del fondo; la normal va por otro camino, así que la plata no se perdía: se demoraba.

## Qué hace ahora
El cierre anota al grupo como pendiente, en la misma transacción que da por atendido el aviso. Cada hora se vuelve a preguntar a `aportes` y
a `garantia`, y se otorga, se descarta o se sigue esperando.

**Por qué cada hora y no con un aviso de `garantia`:** un expediente también se cierra cuando vence un plazo, y eso no avisa nadie. Además,
los avisos de `garantia` llevan el expediente pero no el grupo.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Tabla nueva, con sus permisos | `esquema_sobre_base_existente.sh b5a47bbe8` | OK, dos veces y por los dos caminos |
| H1.S1.M2 | El cierre anota y no falla | `integrationTest --tests '*GrupoPerfecto*'` | PASS |
| H1.S1.M3 | La revisión | el mismo | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
transparencia, integrationTest con rol real: 211 pruebas, 0 rojos
  correcto: mientras el descargo sigue abierto espera; a favor de la persona, otorga una vez y avisa a garantia
  correcto: si el atraso queda firme, se descarta sin otorgar ni avisar a garantia
  invalido: si los duenos no responden por un grupo, ese sigue pendiente y los demas se resuelven igual
  concurrencia: dos vueltas a la vez otorgan una sola vez
:servicios:transparencia:check en verde
```
- Artifact de capturas: ninguno, sin cambio visual.

## Dinero (regla 91.6)
No genera asientos. El logro dispara un solo aviso a `garantia`, que es quien devuelve el fondo y tiene su propia protección contra
repetidos. Probado: dos revisiones a la vez dan un logro y un aviso.

## No cubierto
- `aportes` y `garantia` son dobles en estas pruebas. No se corrió con los tres servicios levantados.
- Si esos servicios no responden **en el momento del cierre** por más de un minuto, el aviso sigue yendo a la cola de fallos, como antes:
  se reprocesa a mano.
- Los grupos que ya cerraron así antes de este cambio no quedan anotados: su aviso está en la cola de fallos y hay que reprocesarlo.

## Desvíos del plan
ninguno

## Riesgos residuales
El medidor `aportaya.transparencia.grupo_perfecto_pendientes.edad_mas_vieja_segundos` muestra si alguno espera de más; no hay alarma sobre él.

## Decisiones y ambigüedades
Se reusa la traza del cierre del ciclo en cada revisión, para poder seguir el caso de punta a punta.
