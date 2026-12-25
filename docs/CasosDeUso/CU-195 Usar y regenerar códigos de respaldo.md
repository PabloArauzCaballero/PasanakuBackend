---
tags:
  - caso-uso
  - modulo/01-identidad-usuarios-y-seguridad
codigo: CU-195
criticidad: alta
actores: [Operador del backoffice]
normas: [NIST SP 800-63B-4, OWASP Multifactor Authentication, ISO/IEC 27001 A.8.5]
---

# CU-195 — Usar y regenerar códigos de respaldo

> **Objetivo.** Que perder el teléfono no deje a un operador afuera, sin crear una puerta más débil que el autenticador.

## Actores y disparador

- **Actor principal:** operador con autenticador activo.
- **Disparadores:** activa o cambia su autenticador, entra sin su teléfono, o pide códigos nuevos.

## Precondiciones

1. La cuenta tiene un TOTP confirmado.

## Flujo principal

1. Al confirmar un autenticador recibe diez códigos de 120 bits, una sola vez. En [[factor_mfa]] queda una fila `RESPALDO` por código, con su HMAC.
2. Sin su teléfono, ingresa con un código en lugar del TOTP. El código se gasta y se avisa al dueño.
3. Para poner su teléfono nuevo pide el cambio y lo aprueba otra persona ([[CU-196 Recuperar el autenticador sin abrir un atajo]]). Mientras tanto entra con sus códigos.
4. Cada vez que confirma un autenticador recibe diez códigos y los anteriores se anulan.
5. Con su autenticador puede pedir códigos nuevos desde «Mi perfil».

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Código ya usado, ajeno o mal escrito | `TOKEN_VENCIDO`; cuenta para el bloqueo |
| 2b | El mismo código presentado dos veces a la vez | Uno entra; el otro, `TOKEN_VENCIDO` |
| 3a | Se quiere cambiar el autenticador con un código de respaldo | `CODIGO_INVALIDO` y el código no se gasta: con la clave y la hoja nadie pone su propio teléfono |
| 5a | Se piden códigos nuevos con un código de respaldo | Se rechaza: quien encontró la hoja no puede fabricar otra |
| — | Se presenta en un paso sensible (step-up) | No vale: ahí se exige el autenticador |

## Postcondiciones

- Cada código sirvió como máximo una vez.
- Ningún código quedó legible en la base, los eventos ni los registros.

## Contrato · `openapi/identidad.yaml`

`POST /sesiones` con `factor.tipo: RESPALDO`; `POST /sesion/factores/respaldo` (`regenerarCodigosDeRespaldo`).

Los códigos pertenecen al caso de uso que publica la operación (CU-04, CU-08 y CU-09).

| Error | Cuándo se devuelve |
| --- | --- |
| `CODIGO_INVALIDO` (`AP-CU04-04`) | El código no coincide o ya se usó |
| `NO_ES_PERSONAL_INTERNO` (`AP-CU04-07`) | La cuenta no lleva códigos de respaldo |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `CodigoDeRespaldo` | Generar y normalizar; puro |
| Molécula | `CodigosDeRespaldoRepositorio` | Hash y gasto con la precondición en el `UPDATE` |
| Organismo | `CodigosDeRespaldo` · `RegenerarRespaldos` | Entregar, gastar y avisar |
| Página | `SesionController` | Traduce, sin caché |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `identidad.usuario_interno_respaldo_usado` · `identidad.usuario_interno_respaldo_regenerado` | Aviso al dueño y al oficial de cumplimiento | Sesión `BACKOFFICE` u `OPERADOR` para regenerar |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** Ingreso («Usar un código de respaldo») y «Mi perfil → Autenticador».

## Restricciones aplicables

Las de [[CU-04 Autenticar con MFA y registrar dispositivo]]; no agrega ninguna.

## Evidencia que deja

[[factor_mfa]] · [[intento_autenticacion]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un operador que activa su autenticador
Cuando confirma el primer código
Entonces recibe diez códigos de respaldo distintos
Y la base solo guarda su hash

Dado un operador sin su teléfono
Cuando ingresa con un código de respaldo
Entonces entra y se avisa al dueño
Y el mismo código no sirve otra vez

Dado el mismo código de respaldo presentado a la vez varias veces
Cuando compiten
Entonces uno solo entra

Dado un código de respaldo
Cuando lo presenta otra persona o se usa como código del autenticador en un paso sensible
Entonces se rechaza y no se gasta

Dado un operador que perdió su teléfono y entró con un código de respaldo
Cuando presenta otro código para cambiar el autenticador
Entonces se rechaza, no se gasta y sigue con el mismo
Y con su autenticador puede cambiarlo y los códigos viejos dejan de servir

Dado un operador con su autenticador
Cuando pide códigos de respaldo nuevos con un código vigente
Entonces recibe otros diez y los anteriores dejan de servir
Y con un código de respaldo no puede pedirlos
```

## Ver también

[[ADR-092 Primer autenticador, códigos de respaldo e invitaciones]] · [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]] · [[CU-04 Autenticar con MFA y registrar dispositivo]] · [[CU-09 Cambiar credenciales y solicitar la baja]]
