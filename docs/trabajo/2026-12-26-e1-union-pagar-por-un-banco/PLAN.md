# Plan — Unir #1181 (pagar por un banco) sobre #1178

- Fecha: 2026-12-26 · `nucleo-financiero` 3.45.0 · Predecesor: `90d2b4a3a` (#1178) y `f019cf23a` (#1181) · **PRODUCCIÓN: en pausa**
- Resultado observable: todo lo de las dos ramas, en una sola, con sus pruebas en verde.
- Kill-test: una operación del contrato de cualquiera de las dos ramas falta o cambió.

## Alcance
- IN: resolver los once choques y probar la unión. OUT: funciones nuevas.
- **Entra por antecesores de #1181:** #1125 (dos firmas para liberar retiros de negocio acumulados; condiciones 133 y 188), el freno de salidas por negocio (84) y la 221.
- Ambigüedades: ninguna.

## H1 — Una sola rama
**CA:** Dadas las dos ramas, cuando se unen, entonces no se pierde nada de ninguna y todo pasa. **DoD:** los de abajo. **Estado:** A MEDIAS

### H1.S1 — La unión
**CA:** ídem. **DoD:** ídem. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Sin choques | Compila todo, y el esquema se aplica dos veces | `compileTestJava`, `aplicar.sql` | HECHO |
| H1.S1.M2 | El contrato completo | Todas las operaciones y esquemas de las dos ramas, iguales a su origen | comparación por operación | HECHO |
| H1.S1.M3 | Regresión | 0 fallas | `nucleo-financiero`, `auditoria`, `sagaTest`, `testBarrido` | HECHO: las cuatro rojas se corrigieron y las demás pasan sobre `dev` ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |
| H1.S1.M4 | Revisión | R1 en #1125 y R7 en #1181 | visto de cada uno | HECHO (2026-12-27, según la sesión que coordina; no quedó escrito en los PR): las sesiones R1 y R7 ya no existen y las reemplazan dos revisiones independientes del autor sobre `d2060b89adf8`: servicios y dinero (#1118 APTO, #1125 APTO CON AVISOS, #1181 APTO CON AVISOS, #1185 APTO; 408 pruebas de integración y sabotajes de a uno) y pantalla, Kong y documentos (APTO CON AVISOS) |
