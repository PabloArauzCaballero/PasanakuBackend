# Reporte — T2 · Integración de todas las ramas

> **AVANCE: @@AV@@.** No está listo para fusionar: si publicidad o tarifas mueren en medio de una compra, el dinero queda trabado hasta 24 horas o más, y ningún grupo nuevo se sella en transparencia.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t2-integracion-20261225` (descartable: sin PR)
- Peldaño de evidencia alcanzado: `WRITTEN` como trabajo completo, porque hay fallas abiertas; por recorrido, ver las tablas.
- Foto de la vuelta 5: puntas de E1 a E12 y T1 hasta las 05:06 UTC, sobre `dev` d3d7f9ca5, con el consumo de asientos encendido como en el desplegado.

## Recorridos (17 servicios reales detrás de Kong)
| Recorrido | Resultado | Avisada |
|---|---|---|
| a · cargar saldo; c · retirar; f · ticket; g · operador con autenticador | ANDAN | — |
| b · pagar por QR a un negocio | ANDA, ya sin parche de T2 | E1 |
| d · alta de proveedor y subusuario limitado | ANDA, ya sin parches de T2 | E7 |
| e · comprar, chatear, entregar, cobrar | ANDA; el cajero de A no ve ni confirma lo de B; el negocio recibe el chat | E3, E5, E7 |
| Cuota completa: cobro, entrega con su asiento, segundo periodo, reversa | ANDA | — |
| Rescate de inversiones | ANDA: cada una recupera 1.000; custodia 2.000 → 1.000 → 0 | E11 |
| Reversa de una compra pagada con comisión | ANDA: 80,00 / 78,40 / 1,60 con contra-asiento; la compra sigue PAGADA en publicidad (P2) | E3 |
| Webs en navegador | Portal 9 de 9 pantallas y backoffice 18 de 18, sin errores de red salvo un 422 esperado (sin periodo vigente) | — |

Al final: mayor 23.847,50 = 23.847,50 y ninguna billetera distinta de la suma de sus movimientos.

## Qué pasa si el servicio muere a mitad
| Operación | Muere | Resultado |
|---|---|---|
| Retirar, pagar QR, recargar, retener y pagar una compra | núcleo | una sola vez |
| Pagar una cuota con saldo | aportes | una sola vez |
| Invertir | inversiones | una sola vez, tras sincronizar |
| Comprar en la tienda | publicidad | **TRABADA (P1)**: sin reintento ni cancelación; se libera a los 7 días |
| Cobro del negocio por una compra entregada | tarifas | **TRABADA (P1)** 24 h |
| Cotizar un retiro | tarifas | trabada con la misma clave; con otra, anda |
| Pagar a un proveedor, registrar un cobro | erp | trabadas 24 h con la misma clave |

En ningún caso hubo pérdida ni duplicado. Kafka ausente al arrancar: los 17 servicios quedan sanos y los 45 oyentes activos consumen cuando aparece.

## Hallazgos abiertos
| Prioridad | Hallazgo | Evidencia | Avisada |
|---|---|---|---|
| P1 | Compra trabada si muere publicidad; además no dispara la alarma | `evidencia/compra-trabada-al-morir-publicidad.txt` | E3, orquestadora |
| P1 | Cobro trabado si muere tarifas al cotizar | `evidencia/muertes-por-operacion.txt` | E1, orquestadora |
| P1 | Ningún grupo nuevo se sella en transparencia (código de `dev`) | `evidencia/sello-de-transparencia.txt` | lo toma E10; sin rama todavía |
| P2 | Tras una caída de 10 s, Kong sigue respondiendo 503 hasta 35 s después de que el servicio está sano (hasta 50 s en otra corrida) | recorrido `r5` | orquestadora, en el resumen |
| P2 | Pagos del backoffice trabados con la misma clave | `evidencia/muertes-por-operacion.txt` | orquestadora |
| P2 | La inversión y su rescate no generan asiento | base | E11 |
| P2 | La ruta `/identidad/avisos` falta en el inventario de capturas | `flutter test` | E8, por la orquestadora |

Los choques entre ramas que se resuelven mal en silencio (ocho) se pasaron a F1.

## Destrabes de T2 vigentes
1. Enfriamiento de la cuenta y tarifas del 2 %, sintéticos, solo en la base local.
2. Aliado de inversiones simulado y `INVERSIONES_ORDENES_HABILITADAS=true`.
3. Alarma de compras trabadas desde 2 intentos en vez de 8.
4. Adelanté el vencimiento de tres reservas de tarifas en la base local, para simular el paso de 24 h.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M3 | Todas las ramas unidas y derivados regenerados | `git diff --diff-filter=U --name-only` | PASS, vacío |
| H1.S2.M1 a M3 | Base desde cero, semillas dos veces (2153 = 2153 filas), humo, compilación | `aplicar.sql`, `probar_humo.py`, `./gradlew bootJar testClasses` | PASS, 159 OK y 0 FALLA |
| H1.S2.M5 | Webs: tipos y pruebas | `yarn typecheck`, `yarn test` | @@WEB@@ |
| H2.S1.M1 a M7 | Stack y recorridos a, b, c, d, e, f | `recorridos_t2.py` | PASS, `evidencia/recorridos-vuelta-5.txt` |
| H3.S1.M1 a M5 | Roturas y latencia | `recorridos_t2.py r1 r2 r3 r4` | PASS |
| H3.S2.M1, M2, M4 y M5 | Caídas por operación, Kafka tardío, inversiones, reversas | ver `PLAN.md` | PASS en la prueba; los defectos hallados están arriba |

## A medias
### H1.S2.M4 — Suites de backend
- Qué anda: @@SI@@
- Qué no anda: @@NO@@
- Qué falta exactamente: repetir con las puntas nuevas.
- Dónde quedó: en la rama; compila.

### H1.S2.M6 — App
- Qué anda: compila con todas las ramas y sin destrabes; 2870 pruebas pasan.
- Qué no anda: 1 falla, el inventario de capturas no tiene `/identidad/avisos`.
- Qué falta exactamente: el arreglo de E8 y probar la app contra el stack.
- Dónde quedó: `apps/movil`; compila.

### H1.S2.M7 — Guardias
- Qué anda: carriles, maqueta y sin capturas.
- Qué no anda: bóveda (4) y seguridad (1), por índices y cifras citadas: 153 casos de uso, 254 restricciones, 414 tablas.
- Qué falta exactamente: recalcularlas al fusionar.
- Dónde quedó: sin tocar, son archivos ajenos.

### H2.S1.M8 — Recorrido g
- Qué anda: entra con autenticador; sin código o con uno malo, no.
- Qué no anda: nada observado.
- Qué falta exactamente: enrolar un autenticador por pantalla (E12).
- Dónde quedó: `recorridos_t2.py g`.

### H3.S2.M3 — Alarma de compras trabadas
- Qué anda: dispara, avisa una vez a cada rol y sobrevive al reinicio de publicidad.
- Qué no anda: @@ALR@@
- Qué falta exactamente: mirar el tablero de Grafana.
- Dónde quedó: contenedores `t2-*` locales.

## Pendiente
ninguna microtarea sin empezar.

## Evidencia
- `evidencia/`: `recorridos-vuelta-5.txt`, `muertes-por-operacion.txt`, `compra-trabada-al-morir-publicidad.txt` y las de vueltas anteriores.
- Guiones: `recorrido/recorridos_t2.py`, `recorrido/ws_soporte.mjs`, `recorrido/webs.js`.
- Artifact de capturas: ninguno, sin cambio visual propio. Las capturas las miré por muestreo y no se versionan.

## No cubierto
- Matar el servicio al transferir (lo hace A1), aceptar una cotización, cancelar una compra, reversar o retirar como negocio.
- El interruptor de segunda confirmación apagado, el sello de un grupo de más de un año, y E1-h6.
- La app contra el stack o en un teléfono; adjuntos del chat; acciones por pantalla; otros tamaños de pantalla y tema oscuro.
- Que un negocio real vea en el portal un cobro por QR: mis QR van a un negocio de demostración.
- MinIO (se usa un doble de S3) y la salida real a un banco.

## Desvíos del plan
- Corrí por error la prueba de humo contra la base del stack y dejó un asiento de prueba incompleto. Rehíce la base entera; los resultados de arriba son posteriores.
- Generé los clientes en paralelo y se mezclaron contratos; los regeneré en serie.
- El entorno se reinició dos veces y hubo que levantar todo de nuevo.
- Se agregó H3.S2 a pedido de la orquestadora.

## Riesgos residuales
Las uniones son mías y provisorias: un verde acá no aprueba la fusión de esas ramas. En CU-141 y CU-142 tomé la regla de permisos de E7, distinta de la de E3.

## Decisiones y ambigüedades
- La orquestadora decidió una reserva corta por operación, no para todos. Falta dueña para las dos de erp.
- Compra entregada con pago rechazado: provisorio, un caso para Finanzas. A confirmar por el usuario.
