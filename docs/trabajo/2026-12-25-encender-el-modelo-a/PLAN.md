# Plan — Que el modelo A no se pueda encender incompleto

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h11` · Predecesor: ninguno
- Resultado observable: quien ponga `MODELO_A_HABILITADO=true` ve qué falta y dónde está la lista; `garantia` no arranca.
- Kill-test: encenderlo hoy falla con «falta un bean de tipo SaldoDelFondoEnElMayor», que no dice nada del resto; y quien agregue esas dos piezas lo deja encendido con
  pedidos de dinero que nadie escucha.

## Alcance
- IN: la guarda en `garantia`, su prueba contra el código real y `docs/operacion/modelo-a-como-encender.md`.
- OUT: construir lo que falta (espera a Cumplimiento, decisión T11-2), `application.yml` (E12), CU-66 y CU-67 (E7).

## Decisiones
| Decisión | Por qué |
|---|---|
| La lista vive en el código y una prueba la compara con lo que hay | Escrita solo en un documento, queda vieja apenas alguien agrega una pieza |
| Se niega en todos los entornos | Con pedidos sin oyente, TEST también perdería plata en silencio |

## H1 — No se enciende a medias
**CA:** Dado el modelo A incompleto, cuando alguien lo enciende, entonces `garantia` no arranca y el mensaje nombra lo que falta. **DoD:** pruebas. **Estado:** HECHO

SIMULACION-65: no hay bloqueo. aceptado (apagado) | limite (encendido) | invalido (la lista no coincide con el código).

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La guarda | Encendido no arranca y nombra lo que falta; apagado arranca | `GuardiaDelModeloATest` | HECHO |
| H1.S1.M2 | La lista coincide con el código | Falla si algo de la lista ya existe o si aparece un pedido nuevo sin oyente | `ModeloACompletoContratoTest` | HECHO |
| H1.S1.M3 | El documento único | Nombra cada faltante de la lista | la misma prueba | HECHO |
| H1.S1.M4 | Suite, guardias, reporte y PR | En verde | suite | HECHO |
