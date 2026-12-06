---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-146
criticidad: media
actores: [Socio comercial]
normas: [Regla 90.1.5 (lista blanca, sin mass assignment), Regla 96.2.2, Pedido literal del 2026-12-05]
---

# CU-146 — Editar el perfil del socio

> **Objetivo.** Que el socio mantenga su perfil público (logo, descripción, rubro, contacto,
> categoría principal) sin poder tocar lo que respalda su verificación: NIT, razón social,
> matrícula SEPREC, domicilio legal y representante legal (A2-10). La lista blanca vive en el
> servidor; la interfaz solo la refleja.

## Actores y disparador

- **Actor principal:** un usuario `ADMIN` del [[socio_comercial]] en `apps/portal-socios`.
- **Disparador:** «Perfil» en el menú lateral del portal.

## Precondiciones

1. La persona tiene un [[representante_socio_comercial]] `ACTIVO` con rol `ADMIN` en ese socio.

## Flujo principal

1. El portal pide `verPerfilDelPortal`: perfil con los campos protegidos de solo lectura y la lista
   `camposProtegidos`.
2. El `ADMIN` edita y envía `editarPerfilDelSocio` con solo los campos cambiados.
3. El servidor revisa primero los nombres del cuerpo: un campo protegido → 422 `AP-CU146-01` con el
   campo en `detalle`; un campo desconocido → 400 de validación. Después valida y guarda en una
   transacción.
4. El perfil público de la tienda (CU-140) muestra los cambios.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | El cuerpo trae `razonSocial`, `numeroDocumento`, `matriculaSeprec`, `domicilioLegal` o `representanteLegalId` | 422 `AP-CU146-01`; nada cambia |
| 3b | Un campo que no existe | 400 `AP-VAL-01` |
| 3c | Correo o teléfono mal formados | 400 `AP-VAL-01` asociado a ese campo |
| 2a | Edita un `VENTAS` o `ATENCION` | 403 `AP-CU145-03` |
| 2b | La persona no representa al socio | 404 |
| — | Sin sesión / sin `PORTAL_SOCIO` | 401 / 403 |

## Postcondiciones

- Solo cambió lo editable; los datos del expediente siguen iguales y lo cambian solo Operaciones con
  un nuevo expediente.

## Contrato · `openapi/publicidad.yaml`

Publicidad 1.4.0: `verPerfilDelPortal`, `editarPerfilDelSocio` (`PORTAL_SOCIO` + rol `ADMIN`).

```ts
export const EntradaCU146 = z.object({
  logoUrl: z.string().url().max(500).nullable().optional(),
  descripcion: z.string().max(600).nullable().optional(),
  rubro: z.string().max(60).nullable().optional(),
  categoriaPrincipal: z.string().regex(/^[A-Z][A-Z0-9_]{1,39}$/).nullable().optional(),
  emailContacto: z.string().email().max(120).optional(),
  telefonoContacto: z.string().regex(/^\+?\d{7,15}$/).nullable().optional(),
}).strict()

export const ErroresCU146 = {
  CAMPO_PROTEGIDO: 'AP-CU146-01',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CAMPO_PROTEGIDO` | El cuerpo intenta cambiar un dato del expediente |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `CamposDelPerfil` | La lista blanca y la lista de protegidos, en un solo lugar |
| Molécula | `PerfilDeSocioRepositorio` | Actualiza solo las columnas de la lista blanca |
| Organismo | `CU146EditarPerfil` | Rechaza protegidos antes de validar y guarda |
| Página | Portal «Perfil» | Formulario con protegidos de solo lectura y errores por campo |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `publicidad.perfil_de_socio_actualizado` (outbox) | — | `PORTAL_SOCIO` + rol `ADMIN` en el socio |

## Interfaz

- Formulario con los protegidos visibles, deshabilitados y con la explicación «Lo cambia
  Operaciones»; vista previa del perfil como lo ve la tienda; errores asociados a su campo.

## Restricciones aplicables

`R-PUB-12` (los datos del expediente respaldan la activación y no se editan desde el portal).

## Evidencia que deja

[[socio_comercial]] · [[representante_socio_comercial]].

## Criterios de aceptación

```gherkin
Dado un ADMIN del socio
Cuando cambia la descripción y el teléfono
Entonces el perfil queda actualizado y la tienda lo muestra

Dado un ADMIN del socio
Cuando envía razonSocial en el cuerpo
Entonces recibe 422 AP-CU146-01 con el campo razonSocial y nada cambia

Dado un usuario VENTAS del socio
Cuando intenta editar el perfil
Entonces recibe 403 y nada cambia
```

## Ver también

[[CU-145 Invitar y administrar a los usuarios del socio]] · [[CU-147 Gestionar los productos del socio]]
