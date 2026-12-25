# Segunda tanda — accesos, ERP comercial, contabilidad bancaria y tableros

Pedido del usuario del 2026-12-25 (05:15 UTC), textual:

> a los correos de super usuario del backoffice de sistemas debe llegarles si o si correos de esto. Necesito un sistema de RBAC con las raices de los principales usuarios porque necesito una profunda segragacion de funciones entre usuarios de arranque con todos los permisos, pero con datos ofuscados. por otro lado, tambie necesito usuarios de risk, usuarios de marketin y todos los que corresponda a una app del corte bancario que tenemos. Necesito tener el padron de usuarios pero con datos ofuscados, aunque creo que esto ya lo tenemos o algo asi.
> Luego necesito que porfavor tengamos como un erp tal como lo hemos propuesto siempre, que es el backoffice pero comercial. Este debe tener los usuarios que mencione. por otro lado, tambien necestio que penses que debe haber la posibilidad de registro contables automaticos para cada cosa porfavor. Enseiro esto es muy importante chat. Igual registros contables cuando alguien deposito tenes que hacerlo como una contabilidad bancaria y esto debe ser descargable tal cual por parte del usuario como un extracto de movimientos. Tal cual es una app bancaria asi que tiene que tener la robusrtez que se requiere chat. En este orden de ideas porfavor necesito que se hago lo mejor posible y considerados todos las fuentres de reisgo porfavor. necesito que trabajemos con la misma metodologia. fiNALMENTE NECESITO UN MOTOR DE DASHBOARDS COMO EL QUE SE ESTA TRABAJANDO PARA ALOVIDA.

## Reparto

| Sesión | Qué hace | ADR | Revisa |
|---|---|---|---|
| E13 | Roles raíz, segregación de funciones, usuarios de arranque, padrón ofuscado, correos a superusuarios | 095 | R6 |
| E14 | ERP comercial | 096 | R6 |
| E15 | Asiento automático para cada hecho y extracto descargable; toma de E11 el asiento de transferencias entre personas | 097 | R1 |
| E16 | Motor de tableros | 098 | R6 |

## Lo que ya existe en `dev` (leído, sin ejecutar)

- `infra/seeders/minimos/10-roles-y-permisos.json`: 51 roles, entre ellos SUPER_ADMIN, SYSTEMS_ADMIN, RISK_MANAGER, FINANCE_MANAGER, TESORERIA y AUDITOR_READONLY.
- `apps/backoffice/src/app/rutas/cumplimiento/participantes/`: directorio que exige justificación para buscar y muestra el contacto enmascarado.
- `servicios/erp`: períodos, presupuesto, compras, cuentas por cobrar, activos y estado financiero (CU-100 a CU-106).
- CU-15: extracto en núcleo y en la app; falta comprobar la descarga real.

## Método

El mismo de la primera tanda: inventario, dudas con recomendación, ejecución, revisión ultraestricta por otra sesión y ciclos hasta cero P0 y P1. Valen las reglas y decisiones de REGLAS-SESIONES.md.
