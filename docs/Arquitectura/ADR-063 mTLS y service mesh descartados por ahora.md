---
tags:
  - arquitectura
  - adr
  - seguridad
  - microservicios
titulo: "ADR-063 — mTLS y service mesh descartados por ahora: la llamada entre servicios se autentica con JWT"
estado: aceptada
fecha: 2026-12-03
---

# ADR-063 — mTLS y service mesh descartados por ahora

> No se agrega mTLS ni un service mesh (Istio, Linkerd, Consul Connect). La regla 98.6.3 admite «token de servicio
> con alcance acotado» como alternativa a mTLS, y hoy **toda llamada entre servicios se autentica con un JWT RS256**
> que cada servicio vuelve a validar contra el JWKS de `identidad`. Medido el 2026-12-03: una llamada entre servicios
> sin credencial, con un token basura, con un JWT firmado por una clave ajena o con una identidad en cabecera sin
> firmar responde **401** en los siete endpoints internos probados (`H5.S3.M3.txt`). Se revisa con los disparadores
> de la sección final.

> **Constancia (veraz).** Redactado por el ejecutor del lote D (H5.S3.M3 del trabajo
> [`2026-12-02-kong-capturas-microservicios`](../trabajo/2026-12-02-kong-capturas-microservicios/PLAN.md)).
> **Pendiente de la confirmación de Pablo** en el PR del lote D (#572); hasta entonces rige como la decisión tomada en el plan.

## Contexto

Regla 98.6: cada servicio valida el token y resuelve la autorización sobre el recurso (98.6.1); no se cree una
cabecera de identidad sin firmar (98.6.2); la comunicación entre servicios va **autenticada, por mTLS o por token de
servicio con alcance acotado** (98.6.3).

Lo que existe (con ruta):

| Pieza | Dónde | Qué hace |
|---|---|---|
| Validación de JWT en cada servicio | `plataforma/comun-web/.../seguridad/` (JWKS de `identidad`, `ValidadorDeRevocacion`) | Rechaza firma ajena, token mal formado y sesión revocada; sin la lista de revocaciones al día, falla del lado seguro (ADR-030 §3) |
| Cuentas de servicio | `servicios/garantia/.../ConfiguracionDeCredencialDeServicio.java`, `RecaudoPorHttp.java`; `grupos/.../clientes/ClienteConCircuito.java` (`consultarComoServicio`) | El servicio entra a `identidad` con su cuenta (rol `SERVICIO_*`) y llama con ese token; el destino exige el permiso (`@Permiso("SERVICIO_GRUPOS")` en `aportes/web/AportesController.java`) |
| Token del usuario propagado | `plataforma/comun-web/.../clientes/ClienteDeServicio.java:94` (`propagarElToken`); `garantia/.../EfectoDeReclamosPorHttp.java` | El destino decide con el permiso de la persona que originó el pedido |
| Red interna | `despliegue/compose/base.yml` (`aportaya-interna`) | HTTP plano entre contenedores de un mismo host; ningún servicio publica puerto |

## Decisión

**No se adopta mTLS ni service mesh por ahora.** La autenticación entre servicios es el JWT (de cuenta de servicio o
del usuario), validado por cada destino. Las llamadas nuevas entre servicios que no actúan en nombre de una persona
usan **cuenta de servicio con alcance acotado**, no el token del usuario.

## Motivo

1. **98.6.3 ya se cumple por la vía del token.** El destino no confía en la red: sin token válido, 401 (medido).
2. **Un solo host, sin orquestador.** Un mesh necesita sidecars y un plano de control (Kubernetes en la práctica);
   hoy el despliegue es Docker Compose en un VPS (ADR-025). mTLS «a mano» exige una CA interna, emisión y rotación de
   certificados por servicio y su monitoreo: una operación nueva sin dueño.
3. **La amenaza que cubre mTLS es pequeña hoy**: el tráfico no sale del host. Quien lee la red interna ya está en la
   máquina, donde también lee el entorno de los procesos (ver ADR-062).
4. **Kong (lote B) es el borde**, no un mesh: valida el JWT en la entrada y cada servicio lo vuelve a validar.

## Consecuencias y riesgo residual

- **Sin confidencialidad en tránsito dentro del host**: los tokens viajan en claro por `aportaya-interna`.
- **garantia → cumplimiento viaja con el token del usuario** (`EfectoDeReclamosPorHttp.java`, decisión abierta ya
  declarada en su javadoc): si la persona no tiene `RECLAMO_VER`, cumplimiento responde 403 y garantia **frena**
  (falla cerrado). Es seguro pero puede bloquear una operación legítima. Se registra como pedido del lote D
  (PED-D5) para que el dueño de `garantia` decida si pasa a cuenta de servicio.
- El JWT de un usuario capturado dentro del host vale contra cualquier servicio hasta que vence (15 min) o se revoca.

## Disparadores de revisión

1. **Más de un host** o paso a Kubernetes (ADR-037): el tráfico entre servicios empieza a cruzar una red que no es
   la del proceso, y mTLS (o un mesh) pasa a ser la forma barata de cifrar y autenticar.
2. Un requisito regulatorio de **cifrado en tránsito interno**.
3. Un incidente de token capturado dentro de la red interna.
4. Más de un equipo operando servicios con distinto nivel de confianza.

## Alternativas descartadas

| Alternativa | Por qué no ahora |
|---|---|
| Service mesh (Istio/Linkerd) | Requiere orquestador y plano de control; costo operativo alto para un VPS |
| mTLS con CA interna propia | Emisión y rotación de certificados por servicio sin dueño; no agrega autenticación que el JWT no dé hoy |
| Confiar en la red interna (sin token entre servicios) | Prohibido por 98.6.3 |

## Cómo se verifica

- Matriz de autorización entre servicios: 7 endpoints internos × {sin credencial, token basura, JWT con firma ajena,
  identidad en cabecera sin firmar} → 401; token de persona sin rol de servicio → 403
  (`docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H5.S3.M3.txt`).
- El control continuo son las matrices de autorización negativa de cada suite. Contadas el 2026-12-03
  (`git ls-files | grep -iE "AutorizacionNegativa[A-Za-z]*Test\.java$"`) son **6**:
  - **3** con el nombre exacto `AutorizacionNegativaTest` — `servicios/aportes/…/AutorizacionNegativaTest.java`,
    `servicios/auditoria/…/AutorizacionNegativaTest.java` y `servicios/nucleo-financiero/…/AutorizacionNegativaTest.java` —,
    que prueban la pertenencia del recurso (nivel de objeto: otro usuario u otro grupo → falso);
  - **3** web — `servicios/cumplimiento/…/web/AutorizacionNegativaWebTest.java`,
    `servicios/notificaciones/…/web/AutorizacionNegativaWebTest.java` e
    `servicios/identidad/…/web/UsuariosAutorizacionNegativaWebTest.java` —, que prueban 401 sin token y 403 con otro rol.
  Además, 14 de los 15 servicios tienen al menos un test con `isUnauthorized()`
  (`git grep -l "isUnauthorized()" -- 'servicios/*/src/test/*'`); el único sin ninguno es `inversiones`.
