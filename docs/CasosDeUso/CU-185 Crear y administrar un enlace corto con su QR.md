---
tags:
  - caso-uso
  - modulo/14-publicidad-y-campanas
codigo: CU-185
criticidad: media
actores: [Operador de publicidad, Aprobador de publicidad, Público sin sesión]
normas: [OWASP Unvalidated Redirects and Forwards, RFC 9110 §15.4 (redirección temporal), Regla 90.1.14 (corte por tasa)]
---

# CU-185 — Crear y administrar un enlace corto con su QR

> **Objetivo.** Que alguien que no es de sistemas comparta una dirección corta con su QR y pueda corregir a dónde lleva,
> pausarla o ponerle vencimiento sin reimprimir nada, y que nadie pueda usarla para mandar a la gente a un sitio falso.

## Actores y disparador

- **Actor principal:** operador con `ENLACES_GESTIONAR`.
- **Actores secundarios:** otra persona con `ENLACES_APROBAR`; cualquiera que toque el enlace o escanee el QR.
- **Disparador:** hace falta compartir algo en un cartel, un volante o un mensaje.

## Precondiciones

1. La persona tiene sesión y el permiso de lo que quiere hacer.
2. Para tener dirección y QR, el entorno tiene `ENLACES_URL_BASE`. Sin ella el enlace se crea igual y la pantalla lo dice.

## Flujo principal

1. El operador escribe un nombre y un destino, y si quiere un vencimiento.
2. El sistema interpreta el destino: https, dominio público, sin credenciales, sin puerto y sin caracteres ambiguos.
3. Crea el `enlace_corto` con un código al azar que no cambia nunca.
4. Si el dominio está en la lista permitida, publica el destino. Si no, guarda la `propuesta_destino_enlace` y espera.
5. Otra persona ve el dominio y el destino completo, y aprueba o rechaza.
6. Quien toca el enlace o escanea el QR recibe una redirección 302 sin caché al destino vigente.
7. El operador cambia el destino, lo pausa, lo reanuda o le cambia el vencimiento. Cada cambio deja su fila en `historial_enlace`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El destino no es https a un dominio público, o es otro enlace corto nuestro | 422 `AP-CU185-01` con la razón, sin efecto |
| 1a | El vencimiento ya pasó | 422 `AP-CU185-07` |
| 5a | Decide quien lo propuso | 422 `AP-CU185-03` |
| 5b | Rechaza sin motivo, o se pausa sin motivo | 422 `AP-CU185-05` |
| 5c | La propuesta ya se decidió o se reemplazó | 409 `AP-CU185-04` |
| 7a | Otra persona cambió el enlace mientras estaba abierto | 409 `AP-CU185-02`, sin efecto |
| 7b | Se propone otro destino con uno pendiente | El pendiente queda `REEMPLAZADA`; el vigente no cambia |
| 7c | Pausar o reanudar sin destino aprobado | 409 `AP-CU185-06` |
| 6a | El código no existe, está en pausa, venció o no tiene destino | La misma página 404 para los cuatro |
| 6b | Demasiadas aperturas desde la misma IP, o el servicio no responde | Página que pide probar de nuevo, sin caché |
| — | Cursor a medias | 422 `AP-CU185-08` |
| — | El enlace no existe | 404 `AP-CU185-09` |
| — | Sin sesión / sin el permiso | 401 / 403 |

## Postcondiciones

- Todo destino publicado tiene una propuesta aprobada, por la lista o por otra persona.
- El código impreso sigue siendo el mismo después de cualquier cambio.

## Contrato · `openapi/publicidad.yaml` 2.1.0

Operaciones: `listarEnlaces`, `verEnlace` y `verHistorialDeEnlace` (`ENLACES_GESTIONAR` o `ENLACES_APROBAR`);
`crearEnlace`, `editarEnlace`, `proponerDestinoDeEnlace` y `cambiarEstadoDeEnlace` (`ENLACES_GESTIONAR`);
`decidirDestinoDeEnlace` (`ENLACES_APROBAR`); `abrirEnlace` (`GET /enlaces/ir/{codigo}`, pública).

```ts
export const EntradaCU185 = z.object({
  nombre: z.string().min(3).max(80),
  destino: z.string().min(1).max(2048),
  venceEn: z.string().datetime().nullable().optional(),
  motivo: z.string().max(300).optional(),
}).strict()

export const ErroresCU185 = {
  DESTINO_NO_ADMITIDO: 'AP-CU185-01',
  ENLACE_CAMBIO: 'AP-CU185-02',
  APRUEBA_QUIEN_PROPUSO: 'AP-CU185-03',
  PROPUESTA_YA_DECIDIDA: 'AP-CU185-04',
  MOTIVO_OBLIGATORIO: 'AP-CU185-05',
  ENLACE_SIN_DESTINO: 'AP-CU185-06',
  VENCIMIENTO_PASADO: 'AP-CU185-07',
  CURSOR_INVALIDO: 'AP-CU185-08',
  ENLACE_NO_ENCONTRADO: 'AP-CU185-09',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `DESTINO_NO_ADMITIDO` | El destino no es https a un dominio público, o es otro enlace corto |
| `ENLACE_CAMBIO` | La versión que se vio ya no es la vigente |
| `APRUEBA_QUIEN_PROPUSO` | Decide la misma persona que propuso |
| `PROPUESTA_YA_DECIDIDA` | La propuesta ya no está pendiente |
| `MOTIVO_OBLIGATORIO` | Rechazar o pausar sin motivo |
| `ENLACE_SIN_DESTINO` | Pausar o reanudar algo que todavía no lleva a ningún lado |
| `VENCIMIENTO_PASADO` | El vencimiento no es futuro |
| `CURSOR_INVALIDO` | Falta la mitad del cursor |
| `ENLACE_NO_ENCONTRADO` | El enlace o la propuesta no existe |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `DestinoDeEnlace` | Interpreta y admite o rechaza un destino |
| Átomo | `CodigoDeEnlace` | Código al azar y su forma |
| Molécula | `EnlaceRepositorio` · `CambiosDeEnlaceRepositorio` | Fila bloqueada, propuesta con precondición, historial |
| Organismo | `CU185AdministrarEnlaces` | Crear, editar, proponer, decidir, pausar |
| Organismo | `AbrirEnlace` | Código → destino o nada |
| Página | Backoffice › Enlaces | Lista, alta, ficha y QR para imprimir |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (ningún otro servicio lo consume; el rastro es `historial_enlace`) | — | `ENLACES_GESTIONAR` · `ENLACES_APROBAR` |

## Interfaz

- **Backoffice:** lista con situación y pendientes de aprobar; la ficha muestra el QR, el destino vigente, lo pendiente y el historial con nombres.
- **QR para imprimir:** lleva marco y la leyenda «No sirve para pagar», para que no se confunda con un QR de cobro.

## Restricciones aplicables

`R-ENL-01` · `R-ENL-02` · `R-ENL-03` · `R-ENL-04`

## Evidencia que deja

`enlace_corto` · `propuesta_destino_enlace` · `historial_enlace`

## Criterios de aceptación

```gherkin
Dado un dominio de la lista permitida
Cuando el operador crea un enlace hacia él
Entonces el enlace nace ACTIVO y su código redirige a ese destino

Dado un dominio que no está en la lista permitida
Cuando el operador crea un enlace hacia él
Entonces el código no redirige hasta que otra persona lo aprueba

Dada una propuesta de destino pendiente
Cuando la decide la misma persona que la propuso
Entonces recibe 422 AP-CU185-03 y el destino no cambia

Dado un enlace activo con su QR impreso
Cuando se publica un destino nuevo
Entonces el mismo código redirige al destino nuevo y el historial dice quién lo cambió

Dado un enlace activo
Cuando se pausa, vence o su código no existe
Entonces la respuesta pública es la misma en los tres casos

Dado un enlace que otra persona cambió después de abrirlo
Cuando se guarda con la versión vieja
Entonces recibe 409 AP-CU185-02 y no se pisa el cambio
```

## Ver también

[[CU-112 Moderar una pieza creativa]] · [[ADR-088 Motor de enlaces dentro de publicidad]] · [[CU-186 Armar y publicar una pagina de enlaces]] · [[CU-187 Ver las aperturas de enlaces y paginas]] · [[CU-188 Abrir un enlace en la app, en la web o en la tienda]]
