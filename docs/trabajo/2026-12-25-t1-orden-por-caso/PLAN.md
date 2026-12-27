# Plan — Los avisos de un mismo caso salen siempre en orden (166)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: 164 (PR #1130)
- Resultado observable: si un aviso de un caso no se puede publicar, los posteriores de ESE caso esperan; los de otros casos siguen. Si no sale nunca, suena una alarma y dos personas pueden apartarlo, y deshacerlo.
- Kill-test: con el primer aviso de un caso fallando y el segundo sano, el relevo publica el segundo.

## Alcance
- IN: `Relevo` y su consulta, esquema del outbox (estado `APARTADO`, índice, `evento_apartado`), proceso de una vez para apartar, alarma, procedimiento, medición.
- OUT: orden entre TIPOS de evento distintos (cada tipo es un tópico) y entre casos distintos; pantalla de backoffice.
- Ambigüedades: en un proceso de una vez las dos personas se DECLARAN, no inician sesión. Supuesto: alcanza para esta fase; lo confirma la orquestadora.

## H1 — Un caso no se adelanta a sí mismo
**CA:** Dado un caso con dos avisos, cuando el primero falla, entonces el segundo no se publica antes que el primero.
**DoD:** `integrationTest` de comun-mensajeria en verde, con sabotajes en rojo.
**Estado:** HECHO

### H1.S1 — Relevo
**CA:** ídem H1, con dos relevos y tandas lentas. **DoD:** pruebas dirigidas. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La toma excluye lo que tiene uno anterior sin salir | el 2.º espera; otro caso sale | `RelevoPorCasoRepositorioTest` → verde | HECHO |
| H1.S1.M2 | Dos relevos a la vez no desordenan | cero desórdenes | prueba de cuatro relevos → verde | HECHO |
| H1.S1.M3 | La tanda se corta por tiempo | lo que sobra vuelve sin gastar intentos | prueba de tanda lenta → verde | HECHO |

### H1.S2 — Esquema
**CA:** el índice se crea sin bloquear y la consulta no empeora con 1 M de publicados. **DoD:** esquema sobre base existente + medición. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Estado APARTADO, índice y tabla | base nueva = base existente | `esquema_sobre_base_existente.sh` → iguales | HECHO |
| H1.S2.M2 | Índice en línea | se escribe mientras se crea; uno inválido se rehace | ensayo del guion → OK | HECHO |
| H1.S2.M3 | Medición 1 M + 1000 retenidos | tiempo contra la consulta de hoy | `evidencia/medicion.txt` | HECHO |

### H1.S3 — Salida para el que no sale nunca
**CA:** se aparta con motivo y dos personas, y se deshace. **DoD:** pruebas + ensayo de alarmas. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Proponer, confirmar, volver | una sola persona no puede; deshecho sale en su lugar | `ApartadoDeEventosRepositorioTest` → verde | HECHO |
| H1.S3.M2 | Alarma y procedimiento | con un caso retenido, dispara; sin él, no | `ensayo_alarmas.sh` / contrato → verde | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un aviso trabado retiene su caso | los posteriores esperan | alarma + apartado manual |
| La consulta se encarece | relevo lento | índice parcial y medición |
