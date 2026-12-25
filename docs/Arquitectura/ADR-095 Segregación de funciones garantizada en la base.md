---
tags:
  - arquitectura
  - adr
titulo: "ADR-095 — Segregación de funciones garantizada en la base"
estado: propuesta
fecha: 2026-12-25
---

# ADR-095 — Segregación de funciones garantizada en la base

## Contexto

Los pares de permisos incompatibles ya son dato de catálogo (`par_incompatible`), pero los hacía cumplir solo el servicio. Una regla
que protege dinero y accesos tiene que valer también cuando el servicio falla, cuando dos personas actúan a la vez o cuando el cambio
llega por otro camino.

## Decisión

1. **La base rechaza el conflicto (`R-SEG-21`).** Un disparador sobre `asignacion_rol` y otro sobre `rol_permiso` calculan la unión de los
   permisos vigentes de la persona. El servicio sigue comprobando antes, para dar un mensaje claro.
2. **Separación estática.** Se controla al asignar, no al usar. En el modelo RBAC de NIST es la variante estática. Se descarta la
   dinámica, elegir un rol por sesión, porque deja a una misma persona con las dos funciones en días distintos.
3. **Candados siempre en el mismo orden:** primero el del catálogo, después el de la persona. Asignar toma el del catálogo compartido;
   editar los permisos de un rol lo toma exclusivo. Así una asignación y una edición del mismo rol no se cruzan.
4. **El control ve todas las filas o no decide.** Corre con `SECURITY DEFINER`. Si a su dueño lo alcanza la RLS, o la transacción no es
   `READ COMMITTED`, rechaza la escritura en vez de aprobar sobre datos incompletos.
5. **`AFTER`, no `BEFORE`.** La siembra se repite en cada despliegue con `ON CONFLICT DO NOTHING`; un `BEFORE` corre aunque no escriba.
6. **Quitar acceso nunca se rechaza,** aunque la persona ya esté en conflicto.
7. **Un par nuevo no revoca a nadie.** Es paso obligatorio del pase: antes de aplicar el esquema se corre `personas_con_permisos_incompatibles.sql`, que solo lee. Los
   casos se corrigen a mano, cuidando que siempre quede quien administre accesos.
8. **Dar un rol con un permiso `ALTO` o `CRITICO` pide dos personas,** el mismo umbral que ya usa CU-135. Quien aprueba no pidió ni recibe,
   y no le debe su acceso solo a quien pide. Rige igual en el alta, y nadie decide sumarle permisos a un rol que tiene. Un pedido vence a
   los siete días. Por ahora lo garantiza el servicio: `EscritoresDeAccesosBarridoTest` enumera cada lugar que da un rol. Llevarlo a la
   base es el paso siguiente.
   Si lo que se pide es sumarle un permiso a un rol, quien aprueba ve a todas las personas que lo recibirían; si esa lista cambió, se
   pide de nuevo. Se comprueba con el candado del punto 3 tomado: nadie recibe el rol en el medio.
9. **La excepción es la asignación del segundo rol, con vencimiento.** Al vencer cae ese rol. Los pares sin excepción posible los rechaza
   la base aunque haya una aprobación.
10. **Las rutas internas piden permisos, no roles.** Un código de rol en `@Permiso` no lo ven los pares. Un barrido lee las rutas del
    código en cada build y falla si aparece una nueva.

Los puntos 1 a 7 son la primera entrega; 8 a 10 van en las siguientes.

### Excepciones a D6, del 2026-12-25

D6 pide que un rol equivalente tenga los mismos permisos que el original. Al pasar rutas de pedir un rol a pedir un permiso, estos **no** se
heredan. `SegregacionDeFuncionesTest` los nombra uno por uno.

| Rol | Permiso que no hereda | Motivo |
|---|---|---|
| `SUPER_ADMIN` | `ORGANIZADOR_SANCION_APLICAR`, `ORGANIZADOR_APELACION_RESOLVER`, `AUTOMATIZACION_REGLA_DEFINIR`, `AUTOMATIZACION_REGLA_ACTIVAR` | Hoy no entra a esas rutas. Falta decidir qué permisos conservan los superadministradores |
| `COMPLIANCE_MANAGER` | `REQUERIMIENTO_AUTORIDAD_GESTIONAR` | Quien registra un requerimiento también puede responderlo: no se suma a nadie más hasta separarlo |

## Motivo

Quien reparte permisos, quien autoriza y quien ejecuta tienen que ser personas distintas: es lo que hace que un error o un abuso
necesite a más de una. Si la garantía vive solo en el servicio, un camino nuevo la pierde sin que nadie se entere. En la base vale para
todos los caminos, los de hoy y los que vengan.

## Consecuencias

- Cada asignación espera a que termine una edición de permisos de rol en curso. Son actos raros y cortos.
- **El dueño del esquema necesita `BYPASSRLS`** (o ser superusuario). Sin eso no se puede asignar ningún rol. Por eso
  `aplicar-esquema.sh` lo comprueba antes de escribir, e identidad al arrancar: ninguno de los dos sigue.
- El servicio pierde la escritura sobre `par_incompatible`: solo lo cambia la siembra.
- Un conflicto anterior a esta regla sigue vigente hasta que alguien lo corrige.

## Alternativas descartadas

- **Solo en el servicio:** no cubre escrituras simultáneas ni otros caminos.
- **Transacciones `SERIALIZABLE`:** obliga a reintentar en todo camino de escritura, incluidos los que no conocen la regla.
- **Exigir que nadie otorgue lo que no tiene:** obligaría a quien administra accesos a tener permisos de dinero.

## Cómo se verifica

`CU08SegregacionEnLaBaseTest` y `CU08SegregacionSimultaneaTest` escriben directo en la base con `svc_identidad`: segundo rol incompatible, permiso contrario sumado a un rol,
vigencia alargada, cambios simultáneos, revocación con un conflicto previo y un dueño que no ve todas las filas. `ArranqueControlDeAccesosTest` prueba que
identidad no levanta con ese dueño, y `probar_duenio_del_esquema.sh`, que el guion frena sin escribir.

## Fuentes

- [NIST, propuesta de estándar RBAC](https://csrc.nist.gov/csrc/media/projects/role-based-access-control/documents/rbac-std-draft.pdf) y
  [NIST SP 800-53 rev. 5](https://nvlpubs.nist.gov/nistpubs/SpecialPublications/NIST.SP.800-53r5.pdf), controles AC-5 y AC-6. Consultados en
  extractos, no completos.
- No consultados: COSO, ISO 27001 y el reglamento vigente de ASFI. No se afirma cumplimiento de ninguno.

## Ver también

- [[CU-08 Asignar y revocar roles de operador]] · [[Restricciones]] · [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]]
