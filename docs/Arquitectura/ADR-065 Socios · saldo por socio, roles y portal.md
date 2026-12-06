---
tags:
  - arquitectura
  - adr
  - poder-de-compra
  - comercios
  - dinero
  - microservicios
titulo: "ADR-065 — Socios: saldo por socio en el mayor, roles por socio, retiro como retiro de billetera y portal-socios"
estado: aceptada
fecha: 2026-12-05
---

# ADR-065 — Socios: saldo por socio, roles por socio, retiro y `apps/portal-socios`

> **Estado: aceptada** dentro de las decisiones que Pablo ya tomó el 2026-12-05 (D4, D5, D11, D12, D14 y D15 de
> `docs/trabajo/2026-12-05-marketplace-socios/DECISIONES.md`); la redacta la orquestadora de la Ola 2 y queda
> *pendiente de confirmación de Pablo* en los puntos marcados como ambigüedad (A2-1 a A2-12 del PLAN de la Ola 2).
> No habilita retiros en producción: la bandera queda apagada hasta el dictamen L-11 (D4, ADR-057).

## Contexto

La Ola 2 del marketplace da de alta socios con KYB, les da un portal con varios usuarios y roles, les muestra su
billetera y les deja retirar. Hoy:

- El pago al aliado (`CU13PagarAlAliado`, CU-139) acredita **una sola cuenta común por moneda**,
  `OBLIGACION_ALIADOS` (`CuentasDeSistemaRepositorio.java:36-38`, R-BIL-25). No hay saldo **por socio**: el reparto
  lo «lleva publicidad en la compra», es decir, una suma sobre `compra_a_aliado`, que la regla 91.1.5 prohíbe como
  fuente de un saldo.
- El vínculo usuario↔socio existe (`representante_socio_comercial`, CORR-C H5) pero no dice **qué puede hacer** esa
  persona.
- `nucleo-financiero` ya tiene el retiro de billetera completo (CU-11: `orden_retiro`, `instrumento_fondeo` con
  verificación y `bloqueado_hasta`, retención primero, step-up de un solo uso, proveedor fuera de la transacción).
  `entregas` desembolsa el **pozo de un turno** y, según ADR-057, el **canje** al comercio.
- El backoffice es Angular 22 con `@aportaya/ui`; no hay portal para terceros.

## Opciones evaluadas

| Pregunta | Opciones | Elegida |
| --- | --- | --- |
| ¿Dónde vive el saldo del socio? | (a) suma sobre las compras en publicidad · (b) subcuenta contable por socio en el plan de cuentas · **(c) una `cuenta_billetera` tipo `SOCIO_COMERCIAL` por socio y moneda, cuyo `cuenta_contable_id` es la misma obligación con aliados** | **(c)**: el detalle por socio sale de `movimiento_billetera` (append-only, enlazado al asiento); el mayor conserva una sola cuenta de pasivo y el cuadre es `Σ cuentas de socio + OBLIGACION_ALIADOS = cuenta contable`. (a) viola 91.1.5; (b) multiplica el plan de cuentas por cada comercio |
| ¿Quién paga el retiro del socio? | (a) `entregas` (como el canje de ADR-057) · **(b) `nucleo-financiero`, como un retiro de billetera (CU-11) sobre la cuenta del socio** | **(b)**: el socio retira **su saldo**, no el pozo de un turno. Es exactamente CU-11 con otro titular: misma retención, misma orden, mismo proveedor, mismo enfriamiento. (a) duplicaría el puerto de retiro. ADR-057 sigue valiendo para el canje: `publicidad` nunca ordena un pago |
| ¿Dónde vive el rol del usuario del socio? | (a) roles nuevos en identidad (`SOCIO_ADMIN`…) · (b) `asignacion_rol` con un ámbito nuevo · **(c) rol global existente `ANUNCIANTE` (entra al portal, permiso `PORTAL_SOCIO`) + rol por socio en `representante_socio_comercial.rol`** | **(c)**: publicidad ya es dueña del vínculo y ya hace el control a nivel de objeto con él; el rol por socio es un dato del vínculo, no del usuario (una persona puede ser ADMIN de un socio y VENTAS de otro). (a) y (b) crean un catálogo paralelo de roles (97.4.6) y obligan a identidad a saber de socios |
| ¿Cómo autoriza `nucleo-financiero` al usuario del socio? | (a) proyección local de los vínculos por evento · **(b) consulta sincrónica a publicidad `consultarRepresentacion` con token de servicio, timeout de 2 s y falla cerrado** | **(b)** para dinero: una proyección atrasada dejaría retirar a un ADMIN recién revocado (98.4.2). Un solo salto (portal → nucleo → publicidad), dentro del tope de la regla 98.2.5 |
| ¿Dónde vive el KYB? | (a) servicio nuevo · **(b) publicidad (módulo `alianzas`, ADR-057) con documentos en MinIO, KYC del representante por identidad y cribado por cumplimiento** | **(b)**: es el bounded context que ya tiene al socio (ADR-057). El cribado de empresas es nuevo en cumplimiento (`cribado_contraparte`): `coincidencia_lista` es de personas |
| ¿Portal nuevo o una sección del backoffice? | (a) sección del backoffice · **(b) `apps/portal-socios`, Angular, mismo sistema de diseño (`@aportaya/ui`, `@aportaya/tokens`), menú lateral fijo, login propio** | **(b)** por D5: otro público (terceros), otra superficie de riesgo; el backoffice es de personal interno |
| ¿Cómo se separan los controladores de la Ola 2? | (a) agregar operaciones a las interfaces existentes · **(b) un prefijo propio por servicio (`/socios`, `/billeteras-de-socio`, `/usuarios-de-socio`, `/cribados`) en `modelo.PREFIJOS`** | **(b)**: el generador arma una interfaz por primer segmento; los lotes de la Ola 2 no comparten archivos con los de la Ola 1 (70.4.9) y Kong los publica por la misma vía (ADR-060) |

## Decisión

1. **Saldo por socio en el mayor.** `cuenta_billetera.tipo = 'SOCIO_COMERCIAL'` con `socio_comercial_id` por valor;
   una viva por socio y moneda (R-BIL-34). `retencion_saldo.socio_comercial_id` atribuye cada compra retenida a su
   socio («por liberar»). `pagarAlAliado` acredita la cuenta del socio cuando la retención lo trae; sin él (compras de
   antes), `OBLIGACION_ALIADOS` como en 1.9.0. Reclasificar el saldo viejo es un contra-asiento aparte, nunca un
   `UPDATE` (91.1.3).
2. **Retiro del socio = retiro de billetera (CU-11)** sobre su cuenta, a un `instrumento_fondeo` del socio
   (`usuario_id` NULL, `socio_comercial_id` presente, R-BIL-35), con costo 0 (D15), step-up de identidad y
   `bloqueado_hasta = registro + aportaya.socios.retiros.enfriamiento` (72 h por defecto). Detrás de la bandera
   `aportaya.socios.retiros.habilitados`: **false por defecto**, true solo en TEST (D4).
3. **Roles:** `ANUNCIANTE` (global, identidad) + `PORTAL_SOCIO` (permiso) para entrar; `ADMIN | VENTAS | ATENCION`
   en `representante_socio_comercial.rol` para decidir, resuelto en el servidor en cada pedido. `NULL` = vínculo
   anterior a la Ola 2, sin portal.
4. **Credenciales:** identidad `invitarUsuarioDeSocio` (solo `SERVICIO_PUBLICIDAD`) reusa `EmisorDeInvitaciones` con
   el propósito nuevo `INVITACION_SOCIO` (72 h, un uso, solo correo); la aceptación reusa la de la invitación de
   operador, con TOTP obligatorio.
5. **KYB en publicidad:** `expediente_kyb_socio` (cuatro ojos, R-PUB-12), `documento_socio_comercial` (MinIO,
   R-PUB-13), cribado en cumplimiento (`cribado_contraparte`, R-UIF-14) contra el puerto `FuenteDeListas` —un doble
   declarado hasta importar los datasets desde su fuente (97.5.3)—.
6. **Portal:** `apps/portal-socios`, Angular, `@aportaya/ui`, menú lateral fijo, por Kong como el resto.

## Motivo

- La regla 91.1.5 exige que el saldo salga del mayor; (c) es la única opción que lo cumple sin inflar el plan de
  cuentas y conserva el cuadre con una consulta.
- Reusar CU-11 reusa también su endurecimiento ya revisado (retención primero, idempotencia, step-up de un solo
  uso, enfriamiento, proveedor fuera de la transacción): un segundo camino de retiro sería una segunda superficie de
  fraude.
- El rol por socio vive donde vive el vínculo; identidad no aprende el dominio de publicidad.

## Alternativas descartadas

- **Suma sobre las compras** para el saldo del socio: dos fuentes de verdad (91.1.5).
- **Retiro por `entregas`**: el socio no cobra un turno; duplicaría el puerto de desembolso.
- **Roles de socio en identidad**: catálogo paralelo y acoplamiento de identidad con publicidad.
- **Proyección de vínculos en nucleo** para autorizar retiros: desfase inaceptable en una decisión de dinero.
- **Servicio nuevo `socios`**: no cumple ningún criterio de la regla 98.7 (ADR-057 ya lo descartó).

## Consecuencias

- Contratos aditivos: publicidad 1.4.0, nucleo-financiero 1.10.0, identidad 1.3.0, cumplimiento 1.2.0. Ninguna
  operación existente cambia; `EntradaRetencion` suma un campo opcional.
- Rol de servicio nuevo `SERVICIO_NUCLEO_FINANCIERO` (solo para `consultarRepresentacion`); su credencial se
  aprovisiona en el entorno, nunca en el repo.
- El saldo existente en `OBLIGACION_ALIADOS` queda como está hasta una reclasificación por contra-asiento
  (microtarea de L2; decisión de contabilidad).
- Una cuenta bancaria es de un solo negocio: el índice existente `(usuario_id, hash_identificador) NULLS NOT
  DISTINCT` lo impone para las cuentas de socio (A2-12, a confirmar con cumplimiento).
- Los socios dados de alta por CU-110 sin expediente siguen activándose por el camino viejo hasta que L1 lo retire
  (expandir/contraer, 97.3.5).

## Cómo se verifica

- `generar_ddl.py` sin pendientes y `aplicar.sql` en PostgreSQL 16 real; invariantes R-PUB-12/13/14, R-BIL-34/35 y
  R-UIF-14 en tres niveles (`OLA-2/evidencia/h2-invariantes.txt`).
- `grep` de que `publicidad` no importa ningún puerto de retiro ni de desembolso.
- L2: los cinco puntos de la regla 91.6 sobre `pagarAlAliado` con socio y sobre `solicitarRetiroDeSocio`; cuadre
  `Σ cuentas SOCIO_COMERCIAL + OBLIGACION_ALIADOS = cuenta contable de la obligación`; dos retiros simultáneos por
  el total → uno; bandera apagada → 409 sin efecto.
- L1/L2: publicidad apagado → la billetera responde 503 sin números (98.8.4).
