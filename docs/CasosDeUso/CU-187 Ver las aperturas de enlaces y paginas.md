---
tags:
  - caso-uso
  - modulo/14-publicidad-y-campanas
codigo: CU-187
criticidad: baja
actores: [Operador de publicidad, Aprobador de publicidad]
normas: [Regla 90.2 (datos personales), minimización de datos]
---

# CU-187 — Ver las aperturas de enlaces y paginas

> **Objetivo.** Saber por día cuántas veces se abrió un enlace o una página, sin saber quién lo abrió.

## Actores y disparador

- **Actor principal:** operador con `ENLACES_GESTIONAR` o `ENLACES_APROBAR`.
- **Disparador:** quiere saber si un enlace o una página se están abriendo.

## Precondiciones

1. El enlace o la página existe.

## Flujo principal

1. Cada apertura se suma aparte de la redirección, con cola acotada: contar nunca hace esperar ni fallar a quien abre.
2. El operador pide las estadísticas y recibe cada día del rango (30 por omisión, hasta 366).
3. Se cuentan **clics** (`/e/`), **escaneos** (`/q/`) y **vistas** de página; los robots aparte. Son aperturas, no personas.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | `desde` después de `hasta`, o más de un año | 422 `AP-CU187-01` |
| 2b | No existe | 404 `AP-CU185-09` / `AP-CU186-09` |
| 1a | La base no responde al contar | Se pierde la cuenta, no la redirección |
| 1b | Demasiadas aperturas a la vez y la cola se llena | Se pierden cuentas; quien abre no espera |
| 2c | Sin sesión o sin permiso | 401 / 403 |

## Postcondiciones

- No queda guardado quién abrió, ni desde dónde, ni a qué hora.

## Contrato · `openapi/publicidad.yaml` 5.8.0

`verEstadisticasDeEnlace` y `verEstadisticasDePagina` (`ENLACES_GESTIONAR` o `ENLACES_APROBAR`).

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `Apertura` | Qué se cuenta y si parece un robot |
| Molécula | `AperturaRepositorio` | Suma en una sola sentencia |
| Organismo | `ContadorDeAperturas` · `ConsultarAperturas` | Contar sin frenar y leer por día |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (ningún otro servicio lo consume) | La suma en segundo plano, dentro del servicio | `ENLACES_GESTIONAR` · `ENLACES_APROBAR` |

## Interfaz

Backoffice: tabla por día en la ficha del enlace y de la página.

## Restricciones aplicables

`R-ENL-08`

## Evidencia que deja

`apertura_diaria`

## Criterios de aceptación

```gherkin
Dadas cincuenta aperturas a la vez
Cuando terminan
Entonces el contador del día dice cincuenta en una sola fila

Dada una vista previa de una aplicación de mensajería
Cuando abre el enlace
Entonces cuenta como robot y no como clic

Dado un enlace sin aperturas en el rango
Cuando el operador pide las estadísticas
Entonces cada día aparece en cero
```

## Ver también

[[CU-185 Crear y administrar un enlace corto con su QR]] · [[CU-186 Armar y publicar una pagina de enlaces]]
