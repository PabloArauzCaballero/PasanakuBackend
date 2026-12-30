# Reporte — Unir el cribado de personas contra listas, apagado

> **AVANCE: 8 / 9 — 88,9 %.**

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/f1-cierre-dinero-20261227
- Peldaño: pruebas dirigidas. Lo que usa Kafka no se corrió. Sin prueba de punta a punta.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M3 | Las tres etapas (hasta 2db18f79d6) unidas sobre la séptima ed537ea0e | `./gradlew spotlessApply testClasses spotlessCheck` | código 0 |
| H1.S1.M4 | R-UIF-23→27, 25→28, 22→29; 24 y 26 quedan | `verificar_*.py` | sin fallas |
| H1.S2.M1 | Derivados, clientes y catálogos regenerados | `regenerar.sh`, `verificar_*.py` | sin fallas |
| H1.S2.M3 | Base de 7831a185d con semillas, actualizada y sembrada dos veces | `aplicar.sql`, `sembrar.sql` | código 0; el catálogo (columnas, restricciones, triggers, políticas, permisos, índices) queda igual al de una base nueva |
| H1.S2.M4 | Con la configuración por defecto el control de personas no frena | `PrimerRecorridoRepositorioTest.apagadoYVuelta`, `ControlDePersonasWebTest.apagado` | en verde |

## Qué cambia aunque esté apagado
Esto entra en vigor al desplegar, con `CRIBADO_PERSONAS_HABILITADO=false`:

| Cambio | Dónde |
|---|---|
| Se rechaza el retiro (`AP-CU11-22`) con la billetera `LIMITADA`, `CONGELADA` o `CERRADA` | `SalidaDeDinero.puedeRetirar` |
| Una medida de identidad (cuando la emita) frena retirar, transferir, invertir, comprar y pagar por QR; no la cuota con saldo ni su plazo | `SalidaDeDinero`, `ConsumoDeAportes` |
| Con esa misma medida, el pozo que le toca a la persona espera | `entregas`, `AplicarSalidasDePersona` |
| Apartar saldo para gastar exige la billetera `ACTIVA` (`AP-CU13-20`) | `CuerpoDeRetencion.exigirQuePuedaGastar` |
| Transferencia y pago a negocio rechazados responden un texto genérico, sin el estado | `CU12TransferirSaldo`, `PagarANegocioPorQr` |
| La cotización de una recarga informa si la billetera permite sacar dinero | `FondeoDeLaBilletera` |
| `aporte_no_aplicado` usa un solo motivo, `DEBITO_NO_APLICADO` | `AvisosDeAportes`, `aportes` |
| El recorrido de beneficiarios finales corre cada 2 minutos | `RecorridoDeListas` |
| Oyentes nuevos que leen su tópico desde el principio: verificaciones resueltas (anota a quien se aprueba) y salidas actualizadas | `cumplimiento`, `nucleo-financiero`, `entregas` |
| `elevarDiligencia` deja de responder `AP-CU02-03`: el pedido queda esperando | `CU02ElevarDiligencia` |
| Cambia el cotejo de documentos de socios y beneficiarios; los parámetros los define Cumplimiento | `Cotejo` |

Antes de desplegar, contar en TEST las billeteras a las que el retiro les cambia:

```sql
SELECT estado, count(*) FROM nucleo_financiero.cuenta_billetera
 WHERE estado IN ('LIMITADA', 'CONGELADA', 'CERRADA') GROUP BY estado ORDER BY estado;
```

Orden de despliegue: el SQL antes que `cumplimiento`, y `aportes` antes que `nucleo-financiero` (motivo `DEBITO_NO_APLICADO`).

Con el control apagado (sin avisos de salidas), una billetera `ACTIVA` retira, aparta para gastar, compra, transfiere y paga su cuota: `SalidasFrenadasRepositorioTest.apagadoTodoSale`. La excepción de base entre esquemas se prueba con el rol real en `ConParteRepositorioTest`.

Cuota con saldo según el origen: `SalidasPorOrigenRepositorioTest` y `PlazosDePersonasRepositorioTest`. Una cuenta suspendida o bloqueada: `garantia` detiene los plazos de sus expedientes (`R-GAR-22`, evento `identidad.cuenta_restringida`): no quedan firmes ni la restringen. No detiene el vencimiento de la cuota ni su recargo en `aportes`.

## A medias
### H1.S2.M2 — Pruebas de los servicios tocados
- Qué anda: cumplimiento en una sola corrida: unitarias 91, web 189, contrato 8, integración dirigida 130, barrido 2, sin fallas. kyc (unitarias, web, barrido), identidad, aportes, auditoría, entregas, inversiones y comun-pruebas: código 0. Núcleo: 39 de 41 de integración dirigida.
- Qué no anda: nada observado fuera de lo que sigue.
- Qué falta exactamente: correr con Kafka `OperacionesPorKafkaRepositorioTest`, `CribadoDePuntaAPuntaRepositorioTest` (cumplimiento) y `CU11SalidasDePersonaKafkaTest` (núcleo, sus dos casos). La CI de la unión.
- Dónde quedó: en esta rama; compila.

## Pendiente
ninguna

## Evidencia
```text
base nueva, sembrada dos veces; prueba_humo.sql: 197 OK, 0 FALLA; prueba_concurrencia.sql: código 0
ng test (especificaciones de cumplimiento): 63 archivos, 434 pruebas en verde; typecheck, lint y dart format: código 0
```

## No cubierto
- Kafka real, e2e, capturas y la integración completa.
- `CribadoDePuntaAPuntaRepositorioTest` no llegó a arrancar nunca: se le agregó el perfil `test` y sin Docker no se pudo ver el resto.
- `flutter analyze` del cliente generado.
- Ningún proveedor de listas real: solo dobles declarados.

## Desvíos del plan
- La liberación de una persona quedó en `/cribados/{id}/liberacion-de-salidas`; `/liberacion` sigue siendo la de un negocio.
- `aporte_no_aplicado` usa un solo motivo, `DEBITO_NO_APLICADO`: cambia aunque el cribado esté apagado.
- Se quitaron seis entradas duplicadas de `CRIBADO_*` en las semillas de roles y permisos.
- `CRIBADO_HUELLA_CLAVE` sin definir ya no impide arrancar: queda vacía, como describe su comentario.

## Riesgos residuales
- El freno no debe encenderse sin el aviso de que no corre el plazo de pago: falta el oyente de `nucleo_financiero.plazo_de_persona`.
- Identidad todavía no emite `identidad.salidas_actualizadas`.
- `fn_uif_con_parte` mira dos esquemas ajenos (excepción a 98.1.1, anotada en `scripts/modelo.py`): contesta sí o no, se evalúa por fila y no se midió con volumen.
- Para una persona solo se aparta a quien la base reconoce como parte; no se consulta la participación en expedientes de negocio.

## Decisiones y ambigüedades
- A confirmar por quien reparte números: R-UIF-26, 27, 28 y 29; identidad 2.48.0; núcleo 3.60.0; kyc 2.2.0; códigos AP-CU143-19 a 22; alarmas ALR-40 y ALR-42.
- Las listas y los parámetros los define Cumplimiento.
