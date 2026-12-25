# Plan — Los registros de los sitios guardan la ruta, no la consulta

- Fecha: 2026-12-25 · Repos: PasanakuBackend · Predecesor: ninguno (condición 191, la parte de los registros)
- Resultado observable: quien lee los registros de los sitios ve qué ruta se pidió y cómo terminó, y nunca lo que iba después del «?».
- Kill-test: pedir una ruta con un dato en la consulta y encontrarlo en el registro.

## Alcance
- IN: los tres nginx desplegados (app web, backoffice y portal de proveedores) y su prueba.
- OUT: sacar datos personales de la dirección (E17, E13, E3 y E4); Kong; Traefik, que se configura en Coolify.
- Ambigüedades: ninguna.

## H1 — Registros sin datos de la consulta
**CA:** Dado un pedido con un dato en la consulta, cuando el gateway responde o está caído, entonces el dato no queda escrito, y la ruta y el estado sí.
**DoD:** `scripts/probar_registro_nginx.sh` en verde, y en rojo con las configuraciones anteriores.
**Estado:** HECHO

### H1.S1 — Configuración y prueba
**CA y DoD:** los del hito. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba con la imagen real | falla con las configuraciones de `dev` | `scripts/probar_registro_nginx.sh` → 6 fallas del dato | HECHO |
| H1.S1.M2 | Formato propio y errores desde `crit` en los tres | el dato no se escribe, y un gateway caído se ve como `502` | el mismo guion → `TODO PASS` | HECHO |
| H1.S1.M3 | La prueba que ya tenía la app web | sigue igual | `apps/movil/docker/probar-nginx.sh` → `TODO PASS` | HECHO |
