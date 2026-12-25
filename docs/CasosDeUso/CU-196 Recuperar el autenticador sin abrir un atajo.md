---
tags:
  - caso-uso
  - modulo/01-identidad-usuarios-y-seguridad
codigo: CU-196
criticidad: critica
actores: [Operador del backoffice]
normas: [NIST SP 800-63B-4, OWASP Multifactor Authentication, ISO/IEC 27001 A.8.5]
---

# CU-196 — Recuperar el autenticador sin abrir un atajo

> **Objetivo.** Que un operador que perdió el teléfono y sus códigos recupere el acceso con otra persona, y que ese camino no sirva para tomar una cuenta ajena.

## Actores y disparador

- **Actor principal:** operador sin autenticador ni códigos de respaldo.
- **Actor secundario:** otra persona con `SEGURIDAD_ACCESO_RESTABLECER`.
- **Disparador:** «No puedo entrar» en el ingreso.

## Precondiciones

1. El pedido existe en `solicitud_recuperacion_acceso` y no lo decide su titular.

## Flujo principal

1. El operador pide el cambio. Se avisa al dueño y al oficial de cumplimiento.
2. Otra persona verifica su identidad, escribe el motivo y aprueba con su segundo factor.
3. En ese momento se cierran todas las sesiones del titular y sus dispositivos dejan de ser confiables.
4. Pasadas 24 horas sale el enlace a su correo registrado.
5. Con el enlace, su clave actual y el primer código activa el autenticador nuevo y recibe otros códigos de respaldo.
6. Durante 24 horas puede entrar, pero no confirmar acciones sensibles ni volver a cambiar el autenticador (`AP-CU04-11`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El titular intenta aprobar su propio pedido | `APROBACION_REQUERIDA`; también lo rechaza la base |
| 2b | Hay una recuperación de clave aprobada, o completada hace menos de 72 horas | `RECUPERACIONES_ENCADENADAS` |
| 2c | El pedido venció o ya fue decidido | `SOLICITUD_NO_DECIDIBLE` |
| 3a | El dueño entra con su autenticador | El pedido se cancela y el enlace muere |

## Postcondiciones

- Nunca alcanza con controlar el correo.
- El dueño se enteró del pedido, la decisión y el cambio.

## Contrato · `openapi/identidad.yaml`

`POST /cuenta/recuperaciones`, `/cuenta/recuperaciones/{id}/aprobacion` y `/cuenta/invitacion/completar`.

Los códigos pertenecen al caso de uso que publica la operación (CU-04, CU-08 y CU-09).

| Error | Cuándo se devuelve |
| --- | --- |
| `APROBACION_REQUERIDA` (`AP-CU09-09`) | Quien decide es el titular |
| `RECUPERACIONES_ENCADENADAS` (`AP-CU09-13`) | Clave y autenticador no se restablecen juntos |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `RecuperacionesRepositorio` | Cancelar y detectar recuperaciones encadenadas |
| Organismo | `RecuperacionesDeAcceso` · `AccesoDeOperador` | Aprobar cerrando sesiones; cancelar al entrar |
| Página | `CuentaController` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `identidad.usuario_interno_recuperacion_*` | Aviso al dueño y al oficial de cumplimiento | `SEGURIDAD_ACCESO_RESTABLECER` y step-up |

## Interfaz

- **App:** Sin pantalla en la app.
- **Backoffice:** «No puedo entrar» y la bandeja de recuperaciones.

## Restricciones aplicables

`R-SEG-16`

## Evidencia que deja

`solicitud_recuperacion_acceso` · [[sesion]] · [[bitacora_evento]]

## Criterios de aceptación

```gherkin
Dado un operador con sesiones abiertas que perdió su teléfono
Cuando otra persona aprueba el cambio de autenticador
Entonces sus sesiones se cierran en ese momento y se avisa al dueño
Y el enlace no sale antes de la espera

Dado un pedido de cambio de autenticador que el dueño no hizo
Cuando el dueño entra con su autenticador
Entonces el pedido se cancela y su enlace deja de servir

Dado una recuperación de clave aprobada o reciente
Cuando se quiere aprobar además el cambio de autenticador
Entonces se rechaza hasta que pase el plazo, y al revés también

Dado un operador que completó el cambio de autenticador aprobado por otra persona
Cuando quiere confirmar una acción sensible o cambiarlo otra vez antes de 24 horas
Entonces todavía no puede, ni con el código nuevo ni con uno de respaldo
Y no le quedan sesiones abiertas
```

## Ver también

[[ADR-092 Primer autenticador, códigos de respaldo e invitaciones]] · [[ADR-038 Acceso administrativo · segundo factor y recuperación asistida]] · [[CU-04 Autenticar con MFA y registrar dispositivo]] · [[CU-09 Cambiar credenciales y solicitar la baja]]
