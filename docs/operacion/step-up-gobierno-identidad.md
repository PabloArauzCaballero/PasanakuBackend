# Runbook — fin de la evidencia step-up v1 en los actos de gobierno de `identidad`

Qué es: los actos de gobierno de `identidad` (roles y solicitudes de rol, asignaciones, baja de operador, usuarios
internos, cuentas de servicio, recuperación de acceso, medidas de cuenta y revelar un dato de participante) exigen la
evidencia step-up **v2** atada a su acto: `aud = aportaya-identidad`, `acto` (uno de `ActoDeGobierno`) y `recurso`
(salvo en las altas). Hasta la fecha de corte («convivencia») también se acepta la **v1** (`aud =
aportaya-nucleo-financiero`, sin `acto`), porque el backoffice todavía la manda. Desde la fecha de corte, una v1 se
rechaza y el acto no ocurre (falla cerrado).

- Origen: R10-15 (REV-10) y REV-13, trabajo `docs/trabajo/2026-12-02-ejec13-stepup-v2/`. Mismo criterio que el corte
  de entregas y núcleo (`docs/operacion/step-up-corte.md`, R10-16): la fecha es configuración, no código.
- Quién decide la fecha: **Pablo (P-18)**. El repositorio **no** trae valor de partida para los entornos desplegados
  (REV-13 B7): `application.yml` dice `${IDENTIDAD_STEP_UP_V1_HASTA}` sin omisión. Solo el compose local de
  desarrollo (`scripts/generar_compose.py`, `DE_DESARROLLO`) y las pruebas usan `2026-12-15T00:00:00Z` (el de entregas).

## Configuración

| Servicio | Propiedad | Variable de entorno |
|---|---|---|
| identidad | `aportaya.step-up.gobierno.v1-hasta` | `IDENTIDAD_STEP_UP_V1_HASTA` |

- Formato: ISO-8601 **con zona** (`2026-12-15T00:00:00Z`, `2027-01-31T00:00:00-04:00`). **Ausente**, vacía, sin zona o
  ilegible: **identidad no arranca** (regla 90.3.4). No hay tope en el código: una prórroga decidida se configura.
- Al arrancar, identidad registra en INFO la fecha efectiva:
  `Step-up de gobierno: la evidencia v1 sin atadura se acepta hasta <fecha>`.
- Mientras dura la convivencia, cada v1 aceptada deja un WARN `Step-up v1 sin atadura aceptado en convivencia (hasta
  <fecha>): acto=<ACTO>` (sin datos de la persona ni el token). Es el indicador de cuánto falta migrar.

## Antes del corte: qué tiene que estar listo

1. **El backoffice pide la v2 de identidad** en cada acto de gobierno: `POST /sesiones/desafios` con
   `proposito: ADMIN`, `audiencia: aportaya-identidad`, `acto: <ACTO>` y `recurso: <id>` (sin recurso en
   `CREAR_ROL`, `CREAR_USUARIO_INTERNO`, `REGISTRAR_CUENTA_DE_SERVICIO`; nunca `monto` ni `moneda`). Contrato:
   `servicios/identidad/src/main/resources/openapi/identidad.yaml` (`EntradaDesafioDeStepUp`, 1.1.0).
2. **Los WARN de v1 llegaron a cero** en los días previos: si siguen apareciendo, hay pantallas sin migrar.

## Mover la fecha (prórroga o adelanto)

1. Decisión registrada de Pablo (P-18) con el motivo.
2. Cambiar `IDENTIDAD_STEP_UP_V1_HASTA` en el entorno (no el código) y reiniciar identidad.
3. Verificar en el log de arranque la línea INFO con la fecha nueva.
4. Avisar al backoffice: la fecha es parte del contrato de los actos de gobierno.

## Síntomas y qué hacer

| Síntoma | Causa | Acción |
|---|---|---|
| identidad no arranca: `Could not resolve placeholder 'IDENTIDAD_STEP_UP_V1_HASTA'` | variable ausente en el entorno (p. ej. no cargada en Coolify) | cargarla con la fecha decidida por Pablo (P-18) |
| identidad no arranca: `v1-hasta es obligatoria` / `no es una fecha ISO-8601 con zona` | variable vacía o mal escrita | corregir la variable |
| Después del corte, un acto de gobierno responde «Confirma esta accion con tu segundo factor» (`AP-CU08-09`, `AP-CU134-03`, etc.) | la pantalla todavía pide la v1, o pide la v2 de otro acto o recurso | pedir la evidencia para ESE acto y ESE recurso (punto 1) |
| `POST /sesiones/desafios` responde 403 `AP-SEG-01` | `proposito: ADMIN` pedido por una sesión que no es de operador | correcto: la evidencia de operador solo la obtiene un operador |
| `POST /sesiones/desafios` responde 422 `AP-CU04-12` | atadura incoherente (falta un campo, acto de otra audiencia, monto en un acto de gobierno, recurso en un alta) | corregir el pedido según el punto 1 |

## Rastro

Cada evidencia de operador emitida deja el hecho `identidad.usuario_interno_step_up_emitido` (outbox →
`auditoria.bitacora_evento`) con `desafioId`, `jti`, `contrato` (v1/v2), `acto`, `audiencia` y `recursoId`; nunca el
token, el monto ni la moneda.
