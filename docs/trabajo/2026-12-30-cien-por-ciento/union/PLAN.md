# Plan — unión de los lotes del cien por ciento

- Fecha: 2026-12-30 · Repo: AportaYa · Rama: `claude/f1-union-nube-20261230` · Predecesor: los lotes de esta misma carpeta.
- Resultado observable: una sola rama con los lotes y `dev`, con sus suites en verde.
- Kill-test: una base creada desde `dev` y actualizada con la rama difiere de una base nueva, o una suite tocada en rojo.
- Este plan se escribió al cierre, a partir de los pedidos que fueron llegando durante la unión.

## Alcance
- IN: avisos, roles (dos entregas), compras, plata-hecha, recorridos, negocios, `dev`, las correcciones de revisión.
- OUT: `cien-guia`, `cien-qr-cuota` y `cien-recorridos2`; el servidor; encender interruptores.

## H1 — La unión entra a `dev`
**CA:** dado `dev`, cuando se une la rama, entonces no hay conflictos sin resolver ni suites tocadas en rojo.
**DoD:** suites de los módulos tocados, `scripts/verificar_*.py`, base actualizada contra base nueva.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir los lotes y `dev` | sin marcas de conflicto | `git grep` de marcas vacío | HECHO |
| H1.S1.M2 | Correcciones de las revisiones | cada punto con su prueba | pruebas dirigidas | HECHO |
| H1.S1.M3 | Causa de las rojas | reproducida y resuelta | corrida antes y después | HECHO |
| H1.S1.M4 | Base actualizada desde `dev` | igual a una nueva | diferencia de esquemas 0 y `aplicar.sql` dos veces | HECHO |
| H1.S1.M5 | Impedir en la base una ficha interna sin solicitud | la base la rechaza | prueba negativa | DESCARTADO: no es chico (ver REPORTE) |
| H1.S1.M6 | Suites finales | en verde | salidas | HECHO |
