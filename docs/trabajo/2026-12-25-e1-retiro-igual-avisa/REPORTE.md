> **AVANCE: 0 / 3 — 0 %.** Lo marcado SIN CORRER está escrito y todavía no se probó.

# Reporte — Un retiro igual y reciente avisa antes de salir

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h43` (sobre transferir a una sola persona)
- Peldaño: `WRITTEN`. Todavía no se corrió nada de esto.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Pedir otra vez el mismo retiro con otra clave contesta 422 AP-CU11-25, dice cuál es y no aparta nada. Con `esOtro` sale, con la misma clave y el mismo código. Seis a la vez: sale uno. Con la misma clave no avisa | `*CU11RetiroIgual*` | SIN CORRER |
| H1.S1.M2 | `publicidad` pregunta por la compra y recibe la última retención, o `null`. A cualquier otro, 403 | `*CU139RetencionDeCompra*`, `*PagoAlAliadoWeb*` | SIN CORRER |
| H1.S1.M3 | Regresión de `nucleo-financiero` y `auditoria`, y barrido | [pruebas.txt](./evidencia/pruebas.txt) | SIN CORRER |

## A medias
ninguna

## Pendiente
- La pantalla que muestra el aviso y manda `esOtro` (E2).
- Lo que `publicidad` hace con la respuesta (E3).

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos, reversa y redondeo | No cambian: el aviso sale antes de apartar saldo |
| Idempotencia | La misma clave devuelve la misma orden. Claves distintas a la vez: un solo retiro |
| Cuadre | Con uno de 100,00 y el aviso: 900,00 disponible y 100,00 apartado. Con `esOtro`: 800,00 y 200,00 |

## Seguridad (regla 90.6)
| Punto | Respuesta |
|---|---|
| Amenaza | Que el aviso o la consulta muestren retiros o compras ajenos |
| Control | El aviso se busca solo en la billetera propia, ya bloqueada. La consulta exige `SERVICIO_PUBLICIDAD` y no dice el importe ni de quién es |
| Prueba | 403 a una persona, a Tesorería y a otro servicio; 401 sin token |
| Riesgo residual | El de abajo |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- Los servicios encendidos juntos, ni TEST.

## Desvíos del plan
- La forma «objeto o nulo» por referencia no la admite el generador de código: se escribió en línea.

## Riesgos residuales y deuda
- Una app que no manda `esOtro` no puede pedir dos retiros iguales mientras el primero está en camino.
- La consulta de la compra recorre las retenciones sin un índice propio. Con mucho volumen hay que agregarlo.

## Decisiones y ambigüedades
- Diez minutos es la ventana que la app ya usa para avisar de un pago igual. La confirma el usuario.
