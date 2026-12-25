> **AVANCE: 6 / 6 — 100 %.**

# Reporte — Que núcleo no pueda correr sin asientos y en silencio

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h8`
- Peldaño: `REGRESSION_VERIFIED` para `nucleo-financiero`; la alarma que usa la medida se entrega aparte (ALR-12, PR #1026).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | En producción no arranca con el consumo de asientos o el de aportes apagado; el mensaje pide encenderlo | `GuardiaDeCuentasLogicasTest` y la imagen real | PASS |
| H1.S1.M2 | Fuera de producción arranca y lo advierte | ídem | PASS |
| H1.S1.M3 | `aportaya_mayor_consumo_encendido{consumo}` vale 1 o 0 | imagen real → recolector → Prometheus | PASS |
| H1.S1.M4 | `CUENTAS_LOGICAS_APTO_PRODUCCION` se lee del entorno, con omisión `false` | `docker-compose.coolify.yml` generado; arranques con y sin la variable | PASS |
| H1.S1.M5 | Suite del servicio, cobertura y guardias | ver Evidencia | PASS |
| H1.S1.M6 | Un valor con espacios («true ») ya no pasa por encendido, y un perfil que no se reconoce (`prod`) cuenta como producción | `InterruptoresTest` compara con Spring; la guarda anterior falla 7 casos; imagen real | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Imagen real de `nucleo-financiero` con el compose de Coolify ([completa](./evidencia/servicio-real.txt)):
```text
== produccion, asientos apagados
Application run failed
El consumo de asientos esta apagado (CONSUMO_DE_ASIENTOS_HABILITADO): la plata se mueve y el libro contable no se entera. En produccion no se arranca asi: ponelo en true.
== produccion, mapeo sin confirmar (omision del compose)
Application run failed
== produccion, todo confirmado
Started Aplicacion
== local, asientos apagados
El consumo de asientos esta apagado (...) Solo sirve para desarrollo.
Started Aplicacion
aportaya_mayor_consumo_encendido consumo=aportes nucleo-financiero = 1
aportaya_mayor_consumo_encendido consumo=asientos nucleo-financiero = 0
```
Suite (`check` de `comun-web`; `test`, `webTest`, `contractTest`, `integrationTest` y `jacocoTestCoverageVerification` de `nucleo-financiero`): `BUILD SUCCESSFUL in 5m 42s`.
- Artifact de capturas: ninguno, sin cambio visual.

### Seguridad (90.6)
- Amenaza: alguien apaga el registro contable para destrabar un arranque y la plata se mueve sin asiento.
- Control: `GuardiaDeCuentasLogicas`. Test: `GuardiaDeCuentasLogicasTest`. Resultado: PASS.
- Riesgo residual: poner `CUENTAS_LOGICAS_APTO_PRODUCCION=true` sin la confirmación de Contabilidad es posible; es una declaración de una persona y queda pedida por
  escrito en `despliegue/PRODUCCION-BETA.md`, fila 10.

### Dinero (91.6)
No cambia ningún asiento, importe, clave de idempotencia ni redondeo: solo decide si el proceso arranca.

## No cubierto
- El perfil `staging`: advierte, no se niega (lo pedido es producción).
- La alarma ALR-12 contra esta medida, juntas: la regla está en otra rama. Se comprobó que el nombre y la etiqueta coinciden.

## Desvíos del plan
- La guarda vigila también el consumo de aportes, que se pidió para la alarma y no para el arranque: apagarlo tiene el mismo efecto.

## Riesgos residuales
- **Producción no arranca hoy hasta que Contabilidad confirme el mapeo.** Es lo buscado; antes la única salida era apagar los asientos o cambiar el compose.
- TEST corre con `PERFIL_SPRING=local`, así que no cambia de comportamiento.

## Decisiones y ambigüedades
- Se compara con el texto `true`, como hace Spring al crear los consumidores: `on`, `1` o un espacio de más cuentan como apagado. La primera versión recortaba el valor: lo encontró R4.
- `local`, `test` y `staging` son los únicos perfiles donde se admite el libro apagado. Sin perfil, tampoco arranca.
- El consumo de socios no se vigila: nace apagado por decisión.
- Confirmar los códigos `CUENTA_LOGICA_*`: Contabilidad (ambigüedad A5, ya abierta).
- El comentario de `application.yml` sobre esta guarda quedó corto; lo ajusta la dueña del servicio, que ya tiene ese archivo en cambio.
