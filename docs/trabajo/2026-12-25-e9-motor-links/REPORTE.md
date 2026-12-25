> **AVANCE: 18 / 30 — 60,0 %.**

# Reporte — E9 · Motor de links

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e9-motor-links-20261225`
- Peldaño: el enlace corto con su QR (H1) está `VERIFIED` contra nginx, Kong, servicio y base reales. Falta la revisión de R2. H2, H3 y H4 no empezaron.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1 (4) | Tablas, reglas R-ENL-01 a 04, permisos y contrato 2.1.0 | `aplicar.sql` y `sembrar.sql` dos veces; `probar_humo.py` | PASS · [pruebas](./evidencia/h1-pruebas.txt) |
| H1.S2 (6) | Crear, cambiar destino, pausar, vencer, aprobar por otra persona, historial y redirección pública | `:publicidad:test webTest integrationTest` | PASS · 602 pruebas con las que ya existían |
| H1.S3 (8) | Pantallas del backoffice, QR para imprimir, `/e/` y `/q/` en nginx y observaciones de R2 | recorrido real, `ng test`, Playwright | PASS · [recorrido](./evidencia/h1-recorrido-real.txt) |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2 (4) · página de enlaces por bloques | TODO | Nada: sigue |
| H3 (4) · estadísticas diarias | TODO | Nada: sigue |
| H4 (4) · abrir la app | TODO | Se hace contra dobles; el dominio, la huella de firma y el Team ID quedan como configuración |

## Evidencia
- Recorrido real, 14 pasos y uno con el servicio apagado: [h1-recorrido-real.txt](./evidencia/h1-recorrido-real.txt).
- Regresión y verificadores: [h1-pruebas.txt](./evidencia/h1-pruebas.txt).
- Capturas: artifact `backoffice-capturas-<sha>` del CI del PR.

### Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Nuestro QR lleva a un sitio falso | `DestinoDeEnlace` y lista exacta; si no, otra persona (servicio y base) | `DestinoDeEnlaceTest`, `CU185RechazosTest`, recorrido 3 a 6 |
| Probar códigos en serie | 58 bits al azar, misma respuesta para todo lo que no abre, 100 por segundo por IP | recorrido 8 y 11 |
| Reescribir quién hizo qué | `historial_enlace` sin UPDATE ni DELETE para `svc_publicidad` | `CU185RechazosTest` |
| Usar el QR para cobrar | Marco y «No sirve para pagar» | `cu185-enlaces.spec.ts` y capturas |

Riesgo residual: un dominio permitido que tenga su propia redirección abierta. Está en ADR-088 como condición para sumarlo a la lista.

- Unión con `dev`: [h1-union-con-dev.txt](./evidencia/h1-union-con-dev.txt)

## No cubierto
- El ingreso real: los tokens los firmó una clave de prueba y un servidor local hizo de `identidad`.
- Un teléfono real leyendo un QR en papel; se leyó con un decodificador sobre la captura.
- Que el lector de QR de pagos de la app rechace estos QR: la pantalla de pago está en el PR de E2 (#980).
- TEST y las variables reales.

## Desvíos del plan
- El corte por tasa de la ruta pública pasó de 10 a 100 por segundo por IP (R2): en un evento muchos teléfonos comparten IP. Cuenta en ADR-088.
- `nucleo/menu.ts` se tocó con permiso de E5. `errores.interceptor.ts` ahora conserva `detalle.razon`, para mostrar cada rechazo en su campo.

## Riesgos residuales
- `publicidad` es nivel N3: si se apaga en una degradación, los QR impresos no abren.
- El nombre de quien hizo un cambio sale «no disponible» hasta que `identidad` acepte los permisos de enlaces (pedido a E12).
- El PR #980 de E2 también cambia `apps/movil/docker/nginx.conf`, y el #983 de E5, el menú: quien entre segundo junta los dos cambios.

## Decisiones y ambigüedades
- **Dominio** de los enlaces (`ENLACES_URL_BASE`): sin decidir. Hay que elegirlo antes de imprimir, porque cambiarlo rompe lo impreso. A confirmar con el usuario.
- **Lista permitida** (`ENLACES_DOMINIOS_PERMITIDOS`): vacía; todo destino pide otra persona. A confirmar con el usuario.
- **Quiénes**: administra el operador de publicidad, aprueba el aprobador de publicidad, y los dos administradores pueden ambas cosas, nunca sobre lo propio. A confirmar con el usuario.
- **Del otro producto de la casa** no se tomó nada: solo la lista de funciones que trae el inventario. No se vio su código.
