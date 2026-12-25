# Reporte — T2 · Integración de todas las ramas

> **AVANCE: 17 / 23 — 73,9 %.** No está listo para fusionar: hay fallas abiertas en inversiones, en el reintento de cobros y en el chat del negocio.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t2-integracion-20261225` (descartable: sin PR)
- Peldaño de evidencia alcanzado: `WRITTEN` como trabajo completo, porque hay suites en rojo; por recorrido, ver la tabla.
- Trabajo en curso: esta es la foto de la vuelta 4 (E1 a E12 y T1 unidas). Las puntas publicadas después de las 03:50 UTC van en la vuelta 5.

## Recorridos (18 servicios reales detrás de Kong, vuelta 4)
| Recorrido | Resultado | Dónde falla o qué lo sostiene | Avisada |
|---|---|---|---|
| a · cargar saldo | ANDA, con asiento | — | — |
| b · pagar por QR a un negocio | ANDA con parche de T2 | la clave de la comisión no era un UUID; E1 ya publicó el arreglo, sin probar todavía | E1 |
| c · retirar | ANDA, con asiento | corrió con un enfriamiento sintético | E1 |
| d · alta de proveedor y subusuario | ANDA con un destrabe | KYC mínimo en BASICO | E7 |
| e · comprar, chatear, entregar, cobrar | ANDA | el negocio no puede abrir su bandeja de chat (404) | E5, E7 |
| f · ticket con operador | ANDA | — | — |
| g · operador con autenticador | ANDA | sin probar el enrolamiento de E12 por pantalla | — |
| Cuota: alta, grupo, cobro, entrega, segundo periodo y reversa | ANDA (dos veces) | la salida a banco es simulada; el sello de transparencia del periodo falla | E1, orquestadora |
| Compra con comisión del 2 % sintética | ANDA y cuadra | 80 = 78,40 + 1,60 | — |
| Rescate de inversiones | **FALLA (P0)** | la segunda persona no puede cobrar: la custodia no recibe el rendimiento | orquestadora |
| WebSocket de soporte por Kong | ANDA, 8 de 8 | — | — |

## Webs en navegador contra el stack real
| Superficie | Resultado |
|---|---|
| Backoffice: seis roles, 17 pantallas | Todas abren sin errores de consola ni de red. Tres más lentas: Operaciones del sistema 6 s; el resto, menos de 1 s |
| Portal: dueña, nueve pantallas | Ocho abren bien. Chats falla con 404 y culpa a la conexión |
| Portal: cajero | Ve Ventas; Billetera y Usuarios lo mandan a «Sin acceso» |

## Roturas a propósito
| Rotura | Resultado |
|---|---|
| Núcleo caído al comprar y al entregar | 503 sin mover saldo; al volver, una sola compra y la entrega se paga sola |
| Mensaje duplicado | un solo efecto |
| Seis toques simultáneos | un solo cobro. En el QR, 5 de 6 respuestas dicen que no se cobró, y es falso; E1 ya publicó el arreglo |
| Token vencido y sesión cerrada | 401 y saldo intacto |
| Núcleo reiniciado entre un cobro fallido y su reintento | **FALLA (P1)**: el reintento se rechaza hasta 24 h |

Asientos descuadrados al final: 0.

**Tres caminos más lentos** (vuelta 3, pocas muestras, máquina compartida): pagar por QR 776 ms, abrir un ticket 272 ms e iniciar sesión 220 ms.

## Hallazgos abiertos de la vuelta 4
| Prioridad | Hallazgo | Evidencia | Avisada |
|---|---|---|---|
| P0 | El rescate de inversiones deja la custodia corta | `evidencia/rescate-inversiones.txt` | lo toma E11 |
| P1 | El cuerpo de la cotización cambia de orden en cada arranque y la idempotencia lo rechaza | `evidencia/clave-y-orden-del-cuerpo.txt` | E1, E3 |
| P1 | Ningún grupo nuevo se sella en transparencia: 7 de 7 pedidos fallan; es código de `dev` | `evidencia/sello-de-transparencia.txt` | lo toma E10 |
| P1 | La app no compila con E4 y E3/E7 juntas: `Sucursal` repetida | `dart analyze`, 4 errores | E4: corregido en su -h2, sin probar |
| P1 | La app no manda la segunda confirmación en la compra (leído) | — | E4: escrito en su -h2, espera la pantalla de E2 |
| P1 | La bandeja del chat del negocio responde 404 | recorrido e y portal | E5, E7 |
| P1 | La punta de E7 no se une con la de E3: 22 archivos | unión manual | F1 |
| P2 | La ruta pública `abrirEnlace` no está en la política de acceso de mi unión | `contractTest` | E9: corregido en 22ad463b9, sin probar |
| P2 | La semilla de E8 trae 8 pares incompatibles y la prueba espera 6 | `integrationTest` | E8 |
| P2 | `esRechazoDefinitivo` de E2 deja afuera códigos de E4 y E5 | 2 pruebas en rojo | E2: códigos sumados en sus ramas, sin probar |
| P2 | El Control de asientos muestra verde arriba y «falta el asiento» abajo | navegador | E11 |
| P2 | «Por liberar» dice «ventas entregadas» y suma ventas sin entregar | navegador y base | E3 |
| P2 | Una compra con pago rechazado «requiere Operaciones» y no encontré pantalla | leído | E3 |

## Destrabes de T2 (sin ellos, lo marcado falla)
1. Clave de comisión como UUID en `PagarANegocioPorQr`.
2. KYC mínimo del representante en BASICO, solo en el compose local.
3. Enfriamiento de la cuenta y tarifas del 2 %, sintéticos, solo en la base local.
4. Aliado de inversiones simulado.
5. `hide Sucursal` en dos archivos de la app.
6. `CONSUMO_DE_ASIENTOS_HABILITADO=true` con el mapeo desplegado. En desarrollo viene apagado, y entonces la entrega queda sin asiento.
7. Dos pruebas de T1 apartadas, porque usan firmas viejas.

## Memoria de la observabilidad (30 min, 107 muestras)
| Contenedor | Mediana | Máximo | Límite |
|---|---|---|---|
| alarmas | 14 | 17 | 96 MiB |
| Prometheus | 177 | 243 | 512 MiB |
| Grafana | 286 | 354 | 512 MiB |
| otel-collector | 144 | 170 | 256 MiB |

Sin reinicios. Prometheus seguía subiendo: su techo no está demostrado.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 y M3 | E1 a E12 y T1 unidas, con resolución provisoria | `git diff --diff-filter=U --name-only` | PASS, vacío |
| H1.S1.M2 | Derivados regenerados | generadores dos veces | PASS |
| H1.S2.M1 y M2 | Base desde cero, semillas dos veces, humo | `aplicar.sql`, `probar_humo.py` | PASS, 159 OK y 0 FALLA |
| H1.S2.M3 | El backend compila | `./gradlew testClasses` | PASS |
| H1.S2.M5 | Webs: tipos y pruebas | `yarn typecheck`, `yarn test` | PASS: tipos en las tres; backoffice 2066 y portal 157 pruebas |
| H2.S1.M1, M2, M4, M6 y M7 | Stack y recorridos a, c, e, f | `recorridos_t2.py a c e f` | PASS |
| H3.S1.M1 a M5 | Roturas y latencia | `recorridos_t2.py r1 r2 r3 r4` | PASS |

## A medias
### H1.S2.M4 — Suites de los módulos tocados
- Qué anda: integración de núcleo (855), identidad (499 de 500), publicidad (349), entregas (265), notificaciones (229) y conversaciones (166); todas las web de los servicios; contrato 32 de 33 en plataforma. Las unitarias pasan salvo dos de identidad, que E6 ya corrigió en su punta nueva.
- Qué no anda: `CU08ParesIncompatiblesTest` espera 6 pares y E8 agregó dos; `MatrizDeAutorizacionContratoTest` no conoce la ruta pública `abrirEnlace` de E9.
- Qué falta exactamente: repetir con las puntas nuevas.
- Dónde quedó: en la rama; compila.

### H1.S2.M6 — App
- Qué anda: 2718 pruebas pasan y el análisis queda limpio con el destrabe.
- Qué no anda: sin el destrabe no compila. Fallan 4 pruebas: dos por códigos de rechazo (E2 con E4 y E5), una por el conteo de rutas (deben ser 46) y una por seis rutas fuera del inventario de capturas (E2 y E5).
- Qué falta exactamente: que las dueñas corrijan y repetir; probar la app contra el stack.
- Dónde quedó: `apps/movil`; compila con el destrabe.

### H1.S2.M7 — Guardias
- Qué anda: carriles, maqueta y sin capturas.
- Qué no anda: bóveda (4) y seguridad (1), por índices y cifras citadas: 249 restricciones, 148 casos de uso, 406 tablas.
- Qué falta exactamente: recalcular las cifras al fusionar.
- Dónde quedó: sin tocar, son archivos ajenos.

### H2.S1.M3, M5 y M8 — Recorridos b, d y g
- Qué anda: completos.
- Qué no anda: b y d necesitan los destrabes 1 y 2.
- Qué falta exactamente: probar el arreglo de E1, decidir el nivel de KYC y enrolar un autenticador por pantalla.
- Dónde quedó: `recorrido/recorridos_t2.py`.

## Pendiente
ninguna microtarea sin empezar.

## Evidencia
- `evidencia/`: `base.txt`, `choque-version.txt`, `recorridos-vuelta-3.txt`, `cuota-vuelta-4.txt`, `ciclo-completo-vuelta-4.txt`, `rescate-inversiones.txt`, `websocket-soporte.txt`, `clave-y-orden-del-cuerpo.txt`, `sello-de-transparencia.txt`, `entrega-sin-asiento.txt`.
- Guiones: `recorrido/recorridos_t2.py`, `recorrido/ws_soporte.mjs`, `recorrido/webs.js`.
- Artifact de capturas: ninguno, sin cambio visual propio. Las capturas del recorrido de webs las miré por muestreo y no se versionan.

## No cubierto
- Que un negocio real vea en el portal un cobro por QR: mis QR van a un negocio de demostración.
- La app contra el stack real o en un teléfono, y acciones por pantalla en las webs: solo abrí las pantallas.
- Evidencia de compra vencida, cuota con comisión, un solo viewport de escritorio y tema claro.
- El almacén MinIO (se usa un doble de S3) y la salida real a un banco.

## Desvíos del plan
- La vuelta 4 sumó a pedido de la orquestadora la cuota, las inversiones, el WebSocket y la memoria de la observabilidad.

## Riesgos residuales
Las uniones son mías y provisorias: un verde acá no aprueba la fusión de esas ramas.

## Decisiones y ambigüedades
- El usuario fijó 24 horas de enfriamiento, según E1; mi stack sigue con un valor sintético.
- Nivel de KYC del representante: BASICO, decidido por el usuario según la orquestadora; falta que E7 lo suba.
- Compra entregada con pago rechazado: provisorio de la orquestadora, la alarma ALR-09 abre un caso para Finanzas, que reintenta con la misma clave. A confirmar por el usuario.
