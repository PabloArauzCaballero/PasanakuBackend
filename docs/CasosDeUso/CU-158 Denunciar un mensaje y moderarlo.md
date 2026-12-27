---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-158
criticidad: media
actores: [Participante, Socio comercial, Moderador]
normas: [D16 de Pablo (denuncia de mensajes), Regla 90.2.7 (rastro de lectura), Regla 91.4 (debido proceso, por analogía)]
---

# CU-158 — Denunciar un mensaje y moderarlo

> **Objetivo.** Que quien recibe un mensaje lo denuncie y que una persona de la plataforma decida, viendo solo lo denunciado y dejando rastro.

## Actores y disparador

- **Actor principal:** el participante que recibió el mensaje.
- **Actor secundario:** un operador con `CONVERSACIONES_MODERAR` (rol `MODERADOR_CONTENIDO`).
- **Disparador:** «Denunciar» en el menú del mensaje.

## Precondiciones

1. La persona participa de la conversación y **no** es autora del mensaje.

## Flujo principal

1. La persona envía `denunciarMensaje` con `motivo` ∈ {`ACOSO`, `FRAUDE`, `CONTENIDO_SEXUAL`, `SPAM`, `DATOS_PERSONALES`, `OTRO`} y `detalle` opcional (≤ 500).
2. El sistema crea la `denuncia_mensaje` `ABIERTA` y pasa el mensaje a `EN_REVISION` (sigue visible para quien lo escribió; para quien denunció se muestra atenuado).
3. El moderador lista las denuncias abiertas (`listarDenunciasDeMensajes`): ve el mensaje denunciado y los dos anteriores y posteriores, sin datos de contacto; cada lectura queda en `registro_acceso_datos`.
4. `resolverDenunciaDeMensaje` con `decision` ∈ {`PROCEDENTE`, `IMPROCEDENTE`} y `motivo` obligatorio: procedente pasa el mensaje a `RETIRADO` y emite `MENSAJE_RETIRADO`; improcedente lo vuelve a `VISIBLE`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | La autora denuncia su propio mensaje | 422 `AP-CU158-01` |
| 1b | La misma persona denuncia el mismo mensaje otra vez | 409 `AP-CU158-02` |
| 4a | La denuncia ya fue resuelta | 409 `AP-CU158-03` |
| 3a | Un operador sin `CONVERSACIONES_MODERAR` | 403 |
| 4b | Resolver sin motivo | 400 de validación del contrato |
| — | La conversación no existe o la persona no es su cliente ni un miembro ADMIN/ATENCIÓN del socio | 404, sin contar por qué (BOLA) |
| — | Sin sesión / con un rol que no es participante | 401 / 403 |

## Postcondiciones

- Retirar un mensaje pasa siempre por una decisión registrada con quién, cuándo y por qué.
- El contenido retirado se conserva hasta la retención para una eventual apelación.

## Contrato · `openapi/conversaciones.yaml` 0.1.0

Operaciones: `denunciarMensaje` (`POST /conversaciones/{conversacionId}/mensajes/{mensajeId}/denuncia`, `PARTICIPANTE`), `listarDenunciasDeMensajes` (`GET /conversaciones/denuncias`) y `resolverDenunciaDeMensaje` (`POST /conversaciones/denuncias/{denunciaId}/resolucion`), las dos con `CONVERSACIONES_MODERAR`.

```ts
export const EntradaCU158 = z.object({
  motivo: z.enum(['ACOSO', 'FRAUDE', 'CONTENIDO_SEXUAL', 'SPAM', 'DATOS_PERSONALES', 'OTRO']),
  detalle: z.string().max(500).optional(),
}).strict()

export const ErroresCU158 = {
  NO_SE_DENUNCIA_EL_PROPIO: 'AP-CU158-01',
  MENSAJE_YA_DENUNCIADO: 'AP-CU158-02',
  DENUNCIA_YA_RESUELTA: 'AP-CU158-03',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `NO_SE_DENUNCIA_EL_PROPIO` | La autora no denuncia su propio mensaje |
| `MENSAJE_YA_DENUNCIADO` | Una denuncia por persona y mensaje |
| `DENUNCIA_YA_RESUELTA` | La denuncia ya tiene decisión |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `DenunciaRepositorio` | Crea con unicidad y resuelve con la precondición `estado = 'ABIERTA'` |
| Molécula | `ContextoDeLaDenuncia` | El mensaje y dos alrededor, sin contacto; registra la lectura |
| Organismo | `CU158DenunciarYModerar` | Denuncia, revisión y resolución con eventos |
| Página | Menú del mensaje (app y portal) · pantalla de moderación del backoffice (PENDIENTE H3.S5.M2) |  |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.mensaje_denunciado` · `conversaciones.evento_publicado` (`MENSAJE_RETIRADO`) | — | `PARTICIPANTE` para denunciar · `CONVERSACIONES_MODERAR` para listar y resolver |

## Interfaz

- **App y portal:** «Denunciar» con motivos en lenguaje claro y confirmación «Gracias, lo va a revisar una persona». El mensaje retirado se muestra como «Mensaje retirado por moderación».
- **Backoffice:** bandeja de denuncias (pantalla PENDIENTE, fuera de los cuatro lotes de la Ola 3).

## Restricciones aplicables

`R-CHT-01` (moderar cambia solo `estado_moderacion`; el contenido no se edita).

## Evidencia que deja

`denuncia_mensaje` · `mensaje_chat.estado_moderacion` · `registro_acceso_datos` · `bitacora_evento`.

## Criterios de aceptación

```gherkin
Dado un mensaje del socio que el cliente recibió
Cuando el cliente lo denuncia por acoso dos veces
Entonces la segunda vez recibe 409 AP-CU158-02 y hay una sola denuncia

Dado un mensaje propio
Cuando la autora lo denuncia
Entonces recibe 422 AP-CU158-01

Dada una denuncia abierta
Cuando un moderador la resuelve como procedente
Entonces el mensaje queda RETIRADO y los dos lados reciben MENSAJE_RETIRADO

Dado un operador sin permiso de moderar conversaciones
Cuando pide las denuncias
Entonces recibe 403
```

## Ver también

[[CU-151 Iniciar una conversación con un socio]] · [[CU-152 Enviar un mensaje al socio o al cliente]] · [[CU-153 Recibir mensajes en tiempo real y reanudar tras un corte]] · [[CU-154 Reaccionar a un mensaje]] · [[CU-155 Organizar la bandeja del socio en carpetas]] · [[CU-156 Bloquear, silenciar y apagar el visto]] · [[CU-157 Borrar un mensaje]] · [[ADR-070 Servicio conversaciones]] · [[ADR-071 Protocolo de tiempo real de conversaciones]] · [[CU-161 Atender los tickets de soporte]]
