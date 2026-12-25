> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Todas las pruebas de notificaciones con el rol real del servicio (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h12`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las cinco bases usan la conexión común | `verificar_rol_real.py` | conexiones propias 0 |
| H1.S1.M2 | Las 25 rojas de 210, resueltas: ninguna es de permisos del producto | `:servicios:notificaciones:integrationTest` | 212 pruebas, 0 rojas |
| H1.S1.M3 | 20 de 20 operaciones con prueba de rol real (antes 2) | `verificar_rol_real.py` | huecos 0, tope en 0 |
| H1.S1.M4 | Sin la sesión de sistema, la suite da rojo | un aviso saboteado | 3 rojas |

### Las 25 rojas
| Causa | Cuántas | Qué se hizo |
|---|---|---|
| La campana del backoffice, probada con sesión de participante | 10 | Sesión de backoffice, como en la ruta |
| Piezas llamadas sin la sesión que ya abrió quien las llama | 14 | Se abre la sesión de sistema, como los avisos reales |
| El despacho de la cola con la sesión de otra persona | 1 | Sesión de sistema, como el trabajo con reloj |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| — | Fuera de alcance | `verificarSupresion` responde «no» para quien se dio de baja de TODAS las categorías. Es código de producción: lo toma quien diga la orquestadora |

## Evidencia
```text
antes, con el rol real:  210 pruebas, 25 rojas
despues:                 212 pruebas, 0 rojas
:servicios:notificaciones:check  BUILD SUCCESSFUL
notificaciones  operaciones= 20 con_rol_real= 20 huecos=  0 conexiones_sueltas= 0

sabotaje (AvisoDeAccesoDeOperador sin sesion de sistema): 3 rojas en CU80AvisoDeAccesoTest

baja con categoria TODAS y consulta por COMERCIAL:
CU80PedidosConRolRealTest · Expecting value to be true but was false
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- El control dice que existe una prueba con rol real por operación, no que cubra todos sus caminos.

## Desvíos del plan
- El plan se escribió después de convertir las pruebas.

## Riesgos residuales
- La consulta de supresión no manda mensajes: el envío sí respeta la baja de TODAS, en el código y en la base. Lo que falla es la
  respuesta. Ninguna de nuestras pantallas la usa hoy.

## Decisiones y ambigüedades
- Ninguna.
