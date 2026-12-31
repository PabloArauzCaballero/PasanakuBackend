# Plan: cierre de H1.S4.M1 de E17 (segunda persona y permisos)

- Fecha: 2026-12-31. Repos: PasanakuBackend. Base: `dev` 2781f20521. Predecesor: 2026-12-27-cierre-e17.
- Resultado observable: dar de alta un proveedor de pago, devengar o reintentar inversiones a mano y cambiar al
  administrador de un grupo lo pide una persona y lo decide otra; quien decide tiene una bandeja en el portal.
- Kill-test: con una sola persona, cualquiera de los tres actos se completa (por la API o directo en la base).
- OUT: `garantia` (partidas a aclarar), cuota por QR (orden de cobro), `apps/movil`, PR #1003, #1011, #1020, #972,
  interruptores, cargos sembrados.
- Ambiguedad registrada: los commits originales creaban un permiso aparte para aprobar y lo daban a `ADMIN_PLATAFORMA`.
  Supuesto: se aprueba con el MISMO permiso que se usa para pedir, y la segunda persona se exige por identidad (servicio y
  base). No se toca ningun cargo. A confirmar con el dueño.

## Que dice cada commit y donde queda
| Commit | Que agrega | En `dev` | Que se hace |
|---|---|---|---|
| 593a0fb7ae | permisos sin cargo y retiro de concesiones | no | no se aplica: choca con c53b0641e8 y con la regla de no tocar cargos |
| 75d0bf8729 | a un proveedor lo activa otra persona | no | se escribe (M1) |
| 8971ec12dd | devengo y reintento a mano con segunda persona | no | se escribe (M2) |
| f4d6366e83 | cambio de administrador entre dos personas | no | se escribe (M3), con la correccion de 243671f1ed |
| 9aa67b91a3 | listar y rechazar lo que espera | no | se escribe junto con M1, M2 y M3 |
| d840bcd1b1 | bandeja unica en el portal | no | se escribe (M4) |

## H1: segunda persona
CA: Dado un acto pedido por una persona, cuando lo intenta decidir ella misma, entonces se rechaza y nada cambia; cuando lo
decide otra, se aplica una sola vez.
DoD: suites de los servicios tocados, contractTest, testBarrido, spotless, `scripts/verificar_*.py`, `scripts/regenerar.sh`.

### H1.S1: servidor
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Proveedor de pago: nace apagado; otra persona lo activa o lo rechaza; lista de pendientes | la misma persona no; la base tampoco | prueba en rojo y despues `:servicios:aportes` test, webTest, integrationTest | HECHO (evidencia/m1-rojo.txt, m1-verde.txt) |
| H1.S1.M2 | Inversiones: devengar y reintentar a mano quedan pedidos | idem | idem en `inversiones` | HECHO (evidencia/m2-rojo.txt, m2-verde.txt) |
| H1.S1.M3 | Grupos: cambio de administrador pedido, aprobado o rechazado por otra | idem, y un pedido viejo no revive | idem en `grupos` | HECHO (evidencia/m3-rojo.txt, m3-verde.txt) |

### H1.S2: portal
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M4 | Bandeja «por autorizar» con proveedores, trabajos y cambios de administrador | cada seccion aparece con su permiso; aprobar y rechazar llaman a su ruta | specs del backoffice, typecheck, lint y capturas miradas | HECHO (evidencia/m4-portal.txt y capturas) |

## H2: cierre
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M5 | 593a0fb7ae explicado, sin aplicar | dice con que choca | REPORTE con archivo y linea | HECHO (REPORTE.md, evidencia/busqueda-en-dev.txt) |
| H2.S1.M6 | Verificacion completa y fila de E17 actualizada | todo en verde o declarado | salidas en `evidencia/` | HECHO (evidencia/verificacion-final.txt; una prueba roja ajena declarada) |

## Riesgos
| Riesgo | Mitigacion |
|---|---|
| La rama de cuota por QR (`claude/cien-qr-cierre-20261230`) tambien sube la version de `aportes.yaml` | declararlo |
| Los contratos piden `motivo`: cambio incompatible | version mayor y declarado |
| R-TAR-31 y AP-CU99-07 ya se usan para otra cosa en `dev` | numeros nuevos: R-TAR-34, R-INV-11, R-GRP-27, AP-CU99-08 en adelante |
