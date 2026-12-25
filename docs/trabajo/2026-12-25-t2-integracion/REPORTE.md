# Reporte — T2 · Integración de todas las ramas

> **AVANCE: 15 / 23 — 65,2 %.** Hay fallas bloqueantes abiertas: el negocio no cobra sus ventas, el permiso por sucursal no se respeta y el alta de proveedor no termina sin parches.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t2-integracion-20261225` (descartable: sin PR)
- Peldaño de evidencia alcanzado: `TESTED` en compilación y suites; por recorrido, ver la tabla.
- Trabajo en curso: esta es la foto de la vuelta 3 y se actualiza en cada una.

## Recorridos (17 servicios reales detrás de Kong, vuelta 3)
| Recorrido | Resultado | Dónde falla o qué lo sostiene | Avisada |
|---|---|---|---|
| a · cargar saldo | ANDA, con asiento | — | — |
| b · pagar por QR a un negocio | ANDA con parche de T2 | la clave de la comisión no es un UUID y tarifas la rechaza | E1 |
| c · retirar | ANDA, con asiento y el arreglo de E1 | falta el valor de negocio del enfriamiento de la cuenta | E1 |
| d · alta de proveedor y subusuario | ANDA con cuatro parches de T2 | KYC INTERMEDIO que nadie otorga, cribado del beneficiario, permisos de fila y sucursales. El tope de sucursales no se aplica | E7, E3 |
| e · comprar, chatear, entregar, cobrar | FALLA | un cajero de la sucursal A confirma una entrega de la B; sin destrabe, el negocio no cobra | E3, E7, E1 |
| f · ticket con operador | ANDA | — | E5 |
| g · operador con autenticador | ANDA | falta el enrolamiento de E12 | — |
| k · fotos de KYC para el operador | ANDA por `/contenido` | la URL a `minio` es interna, a propósito | E5 |

## Roturas a propósito
| Rotura | Resultado |
|---|---|
| Núcleo caído al comprar y al entregar | 503 sin mover saldo; al volver, una sola compra y la entrega se paga sola |
| Mensaje duplicado | el stock vuelve una sola vez y el saldo no cambia |
| Seis toques simultáneos | un solo cobro. En el QR, entre 1 y 5 de las otras respuestas dicen «no se te cobró nada», y es falso (E1) |
| Token vencido y sesión cerrada | 401 y saldo intacto |

Asientos descuadrados al final: 0.

**Tres caminos más lentos** (mediana, pocas muestras, máquina compartida con todo el stack): pagar por QR 776 ms (6 de las 8 muestras son simultáneas), abrir un ticket 272 ms (1 muestra) e iniciar sesión 220 ms (13). No cuento la entrega: sus 3 s incluyen el corte provocado.

## Destrabes de T2 (sin ellos, los recorridos marcados fallan)
1. Clave de comisión como UUID en `PagarANegocioPorQr` y `CU13PagarAlAliado`.
2. `BILLETERA_OPERAR` para `SERVICIO_PUBLICIDAD`, solo en la base local.
3. KYC mínimo del representante en BASICO, solo en el compose local.
4. El cribado del beneficiario sin `representanteUsuarioId`: así no se coteja su nombre, no es solución.
5. `comoSistema` en `CambiarAccesoDelUsuario` y sucursales leídas de la tabla de E3.
6. `COMPRA_EXIGIR_SEGUNDO_FACTOR=false`, porque E3 todavía no transporta la evidencia.
7. Tópico `.DLT` de miembros creado a mano.

## Llamadas entre servicios
- Aportes manda a tarifas la clave `orden-comision:…` y tarifas responde 400 (está en `dev`): no se emitiría la orden de cobro de una cuota. Probado contra tarifas, sin recorrer la emisión.
- Núcleo reenvía a tarifas el token de quien lo llama: con el de publicidad, tarifas niega.
- Todos los contratos exigen UUID en `Idempotency-Key`. La búsqueda de claves con texto fue por patrón: puede faltar alguna.

## Choques entre ramas
| Choque | Ramas | Estado |
|---|---|---|
| Números de CU repetidos (160 a 162 y 165) | E3, E5, E1, E7, E2 | E3 ya renumeró; E7 pendiente |
| Dos `publicidad` 3.0.0 distintas | E3, E7 | abierto |
| `representante_socio_comercial.version` con reglas opuestas; reproducido en la base | E3, E7 | abierto |
| ATENCION confirma una entrega y recibe un 403 después de liberar el dinero (en mi unión de las dos ramas) | E3, E7 | abierto |
| Administrar usuarios del negocio falla con `svc_publicidad` | E7 | abierto |
| Un usuario A_MEDIDA traba el chat de los negocios nuevos; reproducido con Kafka | E3, E7 | abierto |
| Dos `identidad` 2.7.0 distintas | E1, E7 | abierto |
| El propósito del QR pasó de RETIRO a PAGO_QR (leído) | E1, E2 | avisado |
| La compra no transporta la segunda confirmación (leído) | E1, E3, E4 | avisado |

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Siete ramas unidas, con resolución provisoria | `git diff --diff-filter=U --name-only` | PASS, vacío |
| H1.S1.M2 | Derivados regenerados, segunda corrida igual | generadores dos veces | PASS, 182 archivos en ambas |
| H1.S2.M1 | Base desde cero y semillas dos veces | `sql/aplicar.sql`, `sembrar.sql` | PASS, 2115 filas antes y después |
| H1.S2.M2 | Verificaciones y humo | `probar_humo.py` | PASS, 159 OK y 0 FALLA |
| H1.S2.M3 | El backend compila | `./gradlew testClasses` | PASS |
| H1.S2.M5 | Webs: tipos y pruebas | `yarn typecheck`, `test:front`, `test` | PASS, 1873 y 152 pruebas |
| H2.S1.M1 | Stack local sano | healthcheck | PASS, 18 de 18 |
| H2.S1.M2 | Recorrido a | `recorridos_t2.py a` | PASS |
| H2.S1.M7 | Recorrido f | `recorridos_t2.py f` | PASS |
| H2.S1.M4 | Recorrido c, con el arreglo de E1 | `recorridos_t2.py c` | PASS |
| H3.S1.M1 a M4 | Las cuatro roturas | `recorridos_t2.py r1 r2 r3 r4` | PASS, `evidencia/recorridos-vuelta-3.txt` |
| H3.S1.M5 | Latencia medida, con pocas muestras | mismo guion | PASS |

## A medias
### H1.S2.M4 — Suites de los módulos tocados
- Qué anda: en la vuelta 1, unitarias, web, contrato e integración de `conversaciones`, en verde.
- Qué no anda: integración de `publicidad`, 11 fallas de 307 en la vuelta 1. Con `comoSistema` aplicado, 6 de 48 en las dirigidas.
- Qué falta exactamente: que E3 y E7 acuerden, y correr la integración de los otros cuatro servicios.
- Dónde quedó: en la rama; compila.

### H2.S1.M8 — Recorrido g
- Qué anda: entra con autenticador; sin código o con uno malo, no.
- Qué no anda: nada observado.
- Qué falta exactamente: el enrolamiento de E12 por pantalla, con su rama sumada.
- Dónde quedó: `recorridos_t2.py g`.

### H2.S1.M3, M5 y M6 — Recorridos b, d y e
- Qué anda: completos con los destrabes de arriba.
- Qué no anda: sin ellos; y el permiso por sucursal falla siempre.
- Qué falta exactamente: que E1, E3 y E7 corrijan, y repetir sin destrabes.
- Dónde quedó: `recorrido/recorridos_t2.py`; la rama compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 | TODO | sumar E8 a E12 |
| H1.S2.M6 | TODO | terminar la generación de clientes de la app |
| H1.S2.M7 | TODO | 15 de 17 guardias en verde; las cifras citadas se recalculan al fusionar |

## Evidencia
- `evidencia/recorridos-vuelta-3.txt`, `evidencia/base.txt`, `evidencia/choque-version.txt` y el guion `recorrido/recorridos_t2.py`.
- Artifact de capturas: ninguno, sin cambio visual propio.

## No cubierto
La app y las webs contra el stack real (todo fue por HTTP), WebSocket y adjuntos, las suites de la vuelta 3, la app en un teléfono, el almacén MinIO (se usa un doble de S3), y E8 a E12.

## Desvíos del plan
- El arranque del stack crea los tópicos de a uno; los creé con un solo cliente para no esperar más de diez minutos.
- Unir `Restricciones.md` y el `.puml` línea por línea mezcló bloques; lo rehíce por bloques enteros.

## Riesgos residuales
La resolución E3/E7 es mía y provisoria: un verde acá no aprueba la fusión de esas ramas.

## Decisiones y ambigüedades
- Bajé el KYC mínimo del representante a BASICO solo en mi stack. Qué nivel se exige: a confirmar por el usuario.
- El enfriamiento de la cuenta de destino usa un valor sintético: falta el valor de negocio.
