---
tags:
  - caso-uso
  - modulo/14-publicidad-y-campanas
codigo: CU-188
criticidad: media
actores: [Público sin sesión]
normas: [Android App Links, Apple Universal Links]
---

# CU-188 — Abrir un enlace en la app, en la web o en la tienda

> **Objetivo.** Que un enlace corto abra la app si está instalada y, si no, lleve a la web o a la tienda según el enlace.

## Actores y disparador

- **Actor principal:** quien toca un enlace corto o escanea su QR.
- **Disparador:** abre `/e/<codigo>` o `/q/<codigo>`.

## Precondiciones

1. Para abrir en la app: dominio verificado según `docs/operacion/enlaces-en-el-telefono.md`.

## Flujo principal

1. El teléfono con la app y el dominio verificado abre `/e/<codigo>` o `/q/<codigo>` dentro de la app.
2. La app pregunta el destino sin seguirlo. Si es de la app web propia, abre su pantalla; si no, el navegador.
3. Sin la app, el navegador recibe la redirección de CU-185. Con `sinApp = TIENDA`, un teléfono va a la ficha de la app.
4. Si no hay ficha configurada (`ENLACES_URL_TIENDA_*`), va al destino en la web.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El enlace no está disponible | La app lo dice y ofrece volver al inicio |
| 2b | Sin conexión o error | Permite reintentar |
| 2c | El teléfono no abre el navegador | Queda un botón |
| 3a | Sin ficha de tienda configurada | Va al destino en la web |

## Postcondiciones

- La apertura queda contada como en CU-187.

## Contrato · `openapi/publicidad.yaml` 5.8.0

`abrirEnlace` (`GET /enlaces/ir/{codigo}`, pública) y `sinApp` (`WEB` o `TIENDA`) en el enlace.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `rutaDeEnlaceCorto` · `rutaPropiaDe` | Reconocer el enlace y el destino propio |
| Átomo | `ConfiguracionDeTiendas` | Web o tienda |
| Organismo | `PantallaEnlaceCorto` | Preguntar y abrir |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (ningún otro servicio lo consume) | — | Ninguno: es público |

## Interfaz

App: pantalla de paso con los estados abriendo, no disponible, afuera y error.

## Restricciones aplicables

`R-ENL-02` (solo destinos aprobados).

## Evidencia que deja

`apertura_diaria` (un contador).

## Criterios de aceptación

```gherkin
Dado un enlace hacia una pantalla de la app web propia
Cuando se abre con la app instalada
Entonces la app muestra esa pantalla

Dado un enlace con sinApp TIENDA y sin ficha configurada
Cuando lo abre un teléfono sin la app
Entonces va al destino en la web

Dado un enlace pausado o vencido
Cuando se abre con la app instalada
Entonces la app dice que no está disponible y ofrece volver al inicio
```

## Ver también

[[CU-185 Crear y administrar un enlace corto con su QR]]
