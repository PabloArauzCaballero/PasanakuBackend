> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Todas las pruebas de notificaciones con el rol real del servicio (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h12`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las cinco bases usan la conexión común | `verificar_rol_real.py` | conexiones propias 0 |
| H1.S1.M2 | Las 25 rojas de 210, resueltas: ninguna es de permisos del producto | `:servicios:notificaciones:integrationTest` | 213 pruebas, 0 rojas |
| H1.S1.M3 | 20 de 20 operaciones con prueba de rol real (antes 2) | `verificar_rol_real.py` | huecos 0, tope en 0 |
| H1.S1.M4 | Sin la sesión de sistema, la suite da rojo | un aviso saboteado | 3 rojas |
| H1.S1.M5 | Quien se dio de baja de TODAS las categorías figura dado de baja en cualquiera | `CU80PedidosConRolRealTest` | verde; sin el arreglo, rojo |

### Las 25 rojas
| Causa | Cuántas | Qué se hizo |
|---|---|---|
| La campana del backoffice, probada con sesión de participante | 10 | Sesión de backoffice, como en la ruta |
| Piezas llamadas sin la sesión que ya abrió quien las llama | 14 | Se abre la sesión de sistema, como los avisos reales |
| El despacho de la cola con la sesión de otra persona | 1 | Sesión de sistema, como el trabajo con reloj |

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
antes, con el rol real:  210 pruebas, 25 rojas
despues:                 213 pruebas, 0 rojas
con dev y #1097 unidos:  265 pruebas, 0 rojas
:servicios:notificaciones:check  BUILD SUCCESSFUL
notificaciones  operaciones= 20 con_rol_real= 20 huecos=  0 conexiones_sueltas= 0

sabotaje (AvisoDeAccesoDeOperador sin sesion de sistema): 3 rojas en CU80AvisoDeAccesoTest

baja con categoria TODAS y consulta por COMERCIAL, sin el arreglo:
CU80PedidosConRolRealTest · Expecting value to be true but was false
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- El control dice que existe una prueba con rol real por operación, no que cubra todos sus caminos.

## Desvíos del plan
- El plan se escribió después de convertir las pruebas.
- La corrección de `ConsultarSupresion` se agregó por pedido de la orquestadora (condición 138), en un commit propio.

## Riesgos residuales
- Ninguno conocido. Mientras la consulta respondía mal, el envío sí respetaba la baja, en el código y en la base.

## Decisiones y ambigüedades
- Ninguna.
