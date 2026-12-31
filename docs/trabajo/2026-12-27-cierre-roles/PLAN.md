# Plan — Cierre de roles, acceso de personas y soporte

- Fecha: 2026-12-27 · Rama: `claude/f1-cierre-roles-20261227` · Base: tanda cuatro (`deeb430c9`, contiene `dev`)
- Resultado observable: lo pendiente del área queda en esta rama con su prueba, o BLOQUEADO con quién lo destraba.
- Kill-test: una fila del área en PENDIENTES.txt sin estado y sin prueba o motivo.
- Alarmas reservadas: ALR-77 (reclamos), ALR-78 (acceso de personas), ALR-79 (roles y soporte).

## Alcance
- IN: filas de las carpetas 25-e13-*, 25-e17-*, 25-e5-*, 26-e5-*, 25-r6-*, 25-r4-*; y el código que sus planes marcan HECHO pero que no está en la base.
- OUT: PR ajenos abiertos, dinero nuevo, pago automático y banco (apagados), TEST y servidores.
- Ambigüedades: D-1 a D-8 de E13 siguen provisorias (recomendación de INVENTARIO-Y-MATRIZ.md). No se quita ninguna capacidad a los superadministradores sin el sí del dueño.

## Hallazgo de la verificación
No están en la base: recuperación asistida (`e17 -h2`), soporte H7/H8 (`e5 -h3`, `-h6`), aviso de devolución rechazada (`e5 -h18`), mis reclamos (`e5 -h29`).

## H1 — Lo pendiente del área está cerrado o explicado
**CA:** cada fila del área tiene estado real con prueba o motivo. **DoD:** pruebas de los módulos tocados y `verificar_*.py` en verde. **Estado:** A MEDIAS

### H1.S1 — Lotes
**CA:** cada lote sube su avance a la rama. **DoD:** su salida en `evidencia/`. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lote A: recuperación asistida y acceso de personas (E17) | En la base con sus pruebas | suites de identidad, app y backoffice | HECHO |
| H1.S1.M2 | Lote B: soporte H6 a H8 y SUPPORT_MANAGER | En la base con sus pruebas | suites de conversaciones, app y backoffice | HECHO |
| H1.S1.M3 | Lote C: reclamos (aviso de devolución rechazada y mis reclamos) | En la base con sus pruebas | suites de cumplimiento, tarifas, aportes, conversaciones | HECHO |
| H1.S1.M4 | Lote D: roles en identidad (E13) | En la base con sus pruebas | suites de identidad y backoffice | HECHO |
| H1.S1.M5 | Lote E (no entró antes del corte): rutas por permiso, hash de respuesta, lectura general, alarma de correo | En la base con sus pruebas | barrido y suites | HECHO (2026-12-30: rutas por permiso (M10), huella de la respuesta a una autoridad (`CU45AlarmaDePlazoTest` y suites de `cumplimiento`), `LECTURA_GENERAL` (`LecturaGeneralContratoTest`) y ALR-16 ejercitada con el correo caído (`CU80AlarmaDeAvisoSinSalirTest`); evidencia en `2026-12-25-e13-roles-segregacion/evidencia/`) |
| H1.S1.M6 | Revisiones R4 y R6 | Estado por fila | lista con motivo | HECHO |
| H1.S1.M7 | Cierre: verificadores, capturas, reporte | Verde o rojo declarado | salidas pegadas | HECHO (2026-12-30: `verificar_*.py` en verde; `identidad`, `cumplimiento`, `notificaciones` y `comun-pruebas` corridas en local con 0 fallos; la CI completa queda para la unión) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Las ramas viejas tienen conflictos | Se rompe algo de la base | Fusión con pruebas del módulo; ninguna prueba se debilita |
| Lotes tocan generados comunes (contratos, Kong, catálogos) | Conflictos | Se resuelven regenerando, nunca a mano |

## Trabajo agregado durante la sesión (pedido de la sesión orquestadora)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M8 | Las rutas de Sistemas piden su propio permiso | Contabilidad recibe 403; auditoría sigue entrando | `RutasDeSistemasPorCargoWebTest` y suite de `auditoria` | HECHO |
| H1.S1.M9 | Cargo `DIRECCION` para aprobar metas (decisión del dueño) | Solo `DIRECCION` tiene `TABLERO_META_APROBAR` | prueba con la semilla real | HECHO |

## Tanda siete (corte 00:30 UTC del 28/12)
Base: `9547c5a3f7`. Un agente por lote, cada uno en su árbol. La semilla de roles la escribe solo el lote de identidad; los otros le pasan sus filas.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M10 | Rutas por permiso fuera de identidad y conversaciones (e13 H1.S3.M3) | La lista del barrido no tiene rutas de esos servicios sin motivo | `testBarrido` y web tests | HECHO: 16 rutas de cumplimiento, notificaciones y transparencia piden su permiso; las líneas que quedan llevan motivo en `rutas-por-rol.txt` |
| H1.S1.M11 | Identidad: e13 H1.S2.M4, M5, H1.S4.M5, H2.S1.M4, H3.S1.M1, M3, H4.S1.M1, M5, M11 | Cada fila con prueba o motivo; esquema aplicable dos veces | suites de identidad y backoffice | A MEDIAS: las filas están probadas (ver el plan de e13) salvo H4.S1.M5. 2026-12-31: 33 de los 37 cargos hicieron desde la pantalla su tarea principal (`../2026-12-31-final-recorridos/`). Faltan cuatro: COLLECTIONS_AGENT y COLLECTIONS_MANAGER (levantar una restricción no tiene pantalla), MERCHANT_OPERATIONS (su catálogo solo le da entrar) y QA_ENGINEER (su tablero no tiene cifras en la pila) |
| H1.S1.M12 | Reclamo de entrega con publicidad (e5-soporte H7.S2.M5) | Hecho si es acotado, o motivo escrito | suites de publicidad y conversaciones | HECHO · 2026-12-30: recorrido con publicidad, conversaciones y nucleo-financiero reales, interruptor encendido solo en la pila desechable: 41/41, devolución y pago con el mayor cuadrado → `evidencia/H1.S1.M12-reclamo-de-entrega.txt` |

## Octava tanda (quién puede hacer qué: decisiones 3 a 8 del dueño)
Base: unión de la séptima (`7831a185d`). Los estados salen de lo corrido en la Mac, sin Docker.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M13 | Unir la séptima y dejar en verde los controles estáticos | Sin conflictos ni divergencias de bóveda | `verificar_*.py` | HECHO |
| H1.S1.M14 | Decisión 3: Dirección aprueba metas y compras desde Bs 10.000 inclusive | El tope sembrado es inclusivo y solo Dirección aprueba | `CU103TopeSembradoTest`, `CompraGrandeWebTest`, `CargoDireccionRepositorioTest` | HECHO (2026-12-30: `CargoDireccionRepositorioTest` corrido con contenedor, 1 prueba, 0 fallos; el resto ya estaba probado) |
| H1.S1.M15 | Decisión 4: el administrador general da accesos sin dinero, tarifas, datos ocultos ni claves | Con D-1 y D-2 no le queda ninguna de esas tareas | `CU08AdministradorGeneralTest` | HECHO |
| H1.S1.M16 | Decisión 5: Finanzas propone, Contabilidad publica, Comercial consulta | Quien consulta o propone no publica; la misma persona no hace las dos | `tarifas` (web, CU34, propuestas) y backoffice | HECHO |
| H1.S1.M17 | Decisión 6: aprueba identidades quien ve el documento | Sin `DOCUMENTO_IDENTIDAD_VER`, 403 | `kyc:webTest` y spec del expediente | HECHO |
| H1.S1.M18 | Decisión 7: dos en Seguridad y dos que den accesos; sin alias en producción | La base bloquea bajar de dos; el alta rechaza `+` fuera de prueba | `CU08Guarda*`, `CU08AliasDeCorreoTest` | HECHO |
| H1.S1.M19 | Decisión 8: cuatro tareas pasan a Tesorería | La guarda D-1 las mueve | `CU08GuardaDeAdministradoresTest` | HECHO |

## Recuento de las 44 filas viejas del área (antes 20 / 44)
**HECHO 22 / 44 — 50,0 %.** Suman e13 H1.S2.M4 (excepción con segunda persona, ya HECHO en su plan) y e13 H2.S1.M9 (decisión 6).

| Estado | Filas | Cuáles |
|---|---|---|
| HECHO | 22 | las 20 anteriores, e13 H1.S2.M4 y H2.S1.M9 |
| DESCARTADO | 2 | e5-autorizar-reversos H1.S2.M3, e5-corrida-chica H1.S1.M9 |
| BLOQUEADO | 5 | e13-aviso-superusuarios H1.S1.M4, e13-ultima-union H1.S1.M6, r6 H3.S1.M1 a M3 |
| A MEDIAS | 8 | e13 H1.S1.M2 y M3, H1.S2.M5, H1.S3.M3, H3.S1.M1 y M3, H4.S1.M3; e5-soporte H7.S2.M5 |
| TODO | 7 | r6 H3.S1.M108, r4 H1.S1.M6, e13 H1.S4.M5, H2.S1.M4, H4.S1.M1, M5 y M11 |

e13 H1.S1.M2 (filas 1 a 5 de la matriz) no se siembra: como pares prohibidos impedirían que una cuenta tenga dos cargos, y eso lo decide el dueño.

