# Reporte — T2 · Integración de todas las ramas

> **AVANCE: 9 / 23 — 39,1 %.** Hay fallas bloqueantes abiertas: pago por QR, alta de proveedor y permisos de subusuarios.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t2-integracion-20261225` (descartable: sin PR)
- Peldaño de evidencia alcanzado: `TESTED` en compilación y suites; por recorrido, ver la tabla.
- Trabajo en curso: esta es la foto de la vuelta 2 y se actualiza en cada una.

## Recorridos (17 servicios reales detrás de Kong)
| Recorrido | Resultado | Dónde falla | Avisada |
|---|---|---|---|
| a · cargar saldo | ANDA: 0 a 500, repetida no duplica, asiento cuadrado | — | — |
| b · pagar por QR a un negocio | FALLA, sin cobrar nada | la clave `comision-<uuid>` no es un UUID y tarifas la rechaza | E1 |
| c · retirar | ANDA con destrabe: el desafío daba 500 (`42501`) y lo abrí con una política de diagnóstico | `desafio_step_up`; E1 lo corrigió en #982, falta recorrerlo con ese arreglo | E1 |
| d · alta de proveedor | FALLA | nadie otorga KYC INTERMEDIO; el cribado manda un beneficiario como usuario | E7 |
| e · comprar, chatear, entregar, cobrar | SIN RECORRER | depende de d | — |
| f · ticket con operador | ANDA: ticket ajeno 404 y la nota interna no se filtra | — | — |
| g · operador con autenticador | ANDA: sin código y con código malo no entra | — | — |

## Choques entre ramas
| Choque | Ramas | Estado |
|---|---|---|
| Números de CU repetidos (160 a 162 y 165) | E3, E5, E1, E7, E2 | E3 ya renumeró; E7 pendiente |
| Dos `publicidad` 3.0.0 distintas | E3, E7 | abierto |
| `representante_socio_comercial.version` con reglas opuestas; reproducido en la base | E3, E7 | abierto |
| ATENCION confirma una entrega y recibe un 403 después de liberar el dinero (en mi unión de las dos ramas) | E3, E7 | abierto |
| Administrar usuarios del negocio falla con `svc_publicidad` | E7 | abierto |
| El chat no admite el rol A_MEDIDA (leído, no ejecutado) | E3, E7 | abierto |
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

### H2.S1.M4 — Recorrido c
- Qué anda: retiro pagado y asiento n.º 27 cuadrado.
- Qué no anda: sin mi política de diagnóstico, el desafío respondía 500.
- Qué falta exactamente: repetirlo con el arreglo de E1 y sin esa política.
- Dónde quedó: vuelta 3 en construcción.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 | TODO | sumar E8 a E12 |
| H1.S2.M6 | TODO | terminar la generación de clientes de la app |
| H1.S2.M7 | TODO | 15 de 17 guardias en verde; las cifras citadas se recalculan al fusionar |
| H2.S1.M3, M5, M6 | TODO | vuelta 3 |
| H3 completo | TODO | recorridos b y e |

## Evidencia
- `evidencia/base.txt`, `evidencia/choque-version.txt` y el guion `recorrido/recorridos_t2.py`.
- Artifact de capturas: ninguno, sin cambio visual propio.

## No cubierto
La app y las webs contra el stack real, la app en un teléfono, el almacén MinIO (se usa un doble de S3), y E8 a E12.

## Desvíos del plan
- El arranque del stack crea los tópicos de a uno; los creé con un solo cliente para no esperar más de diez minutos.
- Unir `Restricciones.md` y el `.puml` línea por línea mezcló bloques; lo rehíce por bloques enteros.

## Riesgos residuales
La resolución E3/E7 es mía y provisoria: un verde acá no aprueba la fusión de esas ramas.

## Decisiones y ambigüedades
- Bajé el KYC mínimo del representante a BASICO solo en mi stack. Qué nivel se exige: a confirmar por el usuario.
- El enfriamiento de la cuenta de destino usa un valor sintético: falta el valor de negocio.
