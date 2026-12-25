> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Todas las pruebas de identidad con el rol real del servicio (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h8`, desde `dev` `95e828052`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las 52 rojas de 500, clasificadas: ninguna es del producto | `integrationTest -Paportaya.pruebas.rol=svc_identidad` | tabla de abajo |
| H1.S1.M2 | El rol real es el único modo; 29 conexiones propias de las pruebas pasan a la común | `:servicios:identidad:integrationTest` | 506 pruebas, 0 rojas |
| H1.S1.M3 | 78 de 78 operaciones con prueba de rol real (antes 36) | `verificar_rol_real.py` | huecos 0, tope en 0 |
| H1.S1.M4 | Sin la sesión de sistema, la suite da rojo | dos casos de uso saboteados | 27 rojas de 32 |

### Las 52 rojas
| Causa | Cuántas | Qué se hizo |
|---|---|---|
| Comprueban una restricción de la base con una escritura directa | 28 | La escritura directa corre como el dueño: así llega a la restricción |
| Llaman a un repositorio suelto, sin la sesión que le abre su caso de uso | 19 | Se le abre la sesión de quien opera |
| Preparan o leen datos dentro de la transacción del servicio | 5 | Lo hace el dueño |

## A medias
Ninguna.

## Pendiente
Ninguna de este plan.

## Evidencia
```text
antes, con el rol real:  500 pruebas, 52 rojas
despues:                 506 pruebas, 0 rojas
:servicios:identidad:check  BUILD SUCCESSFUL
identidad  operaciones= 78 con_rol_real= 78 huecos=  0 conexiones_sueltas= 0

sabotaje (EmitirTokenDeInvitacion e InvitacionesDeSocio sin sesion de sistema): 32 pruebas, 27 rojas
ERROR: new row violates row-level security policy for table "token_verificacion"
```
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- El control dice que existe una prueba con rol real por operación, no que cubra todos sus caminos.
- Los permisos de cada ruta se prueban aparte, en las pruebas web.

## Desvíos del plan
- El plan se escribió después de convertir las pruebas.

## Riesgos residuales
- Otros PR abiertos tocan las mismas bases de prueba, sobre todo los de roles y segregación. Este entra después y se adapta.
- Una prueba que use el método anterior, `TransaccionesDePrueba.gestor`, no compila: ahora es `conRol`.

## Decisiones y ambigüedades
- Se mantiene una sola conexión que cambia de rol dentro de la transacción, y no dos, porque varias pruebas siembran dentro de la
  transacción que después se deshace. Fuera de una transacción no hay camino que lo esquive: `Datos` la exige.
