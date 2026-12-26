---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-150
criticidad: media
actores: [Socio comercial]
normas: [D3 (sentimiento por reglas, sin IA), Regla 90.2.4 (el texto no sale del sistema), D1, D8]
---

# CU-150 — Ver la analítica y el sentimiento del socio

> **Objetivo.** Que el socio entienda qué dicen de su tienda: calificaciones del socio y de sus
> productos, tendencia semanal, sentimiento positivo, neutro o negativo y los términos más
> mencionados, calculados **por reglas y estrellas, sin IA ni proveedor externo** (D3); y que
> responda reseñas y atienda sugerencias desde su portal.

## Actores y disparador

- **Actor principal:** un usuario `ADMIN`, `VENTAS` o `ATENCION` del socio.
- **Disparador:** «Analítica», «Reseñas» y «Sugerencias» en el portal.

## Precondiciones

1. La persona representa al socio.
2. Existen los [[termino_sentimiento]] activos (catálogo interno propuesto, A2-7).

## Flujo principal

1. El portal pide `verAnaliticaDelSocio` con un rango (por defecto 90 días).
2. El servidor toma las [[resena_compra]] `PUBLICADA` y las [[sugerencia_socio]] no ocultas del
   rango; arma la calificación con `CalificacionAgregada` (la misma de la tienda), la tendencia por
   semana (lunes, America/La_Paz), y el sentimiento: normaliza el texto, suma los pesos de los
   términos positivos y negativos con negación simple («no», «nunca» antes del término); sin texto,
   decide por las estrellas (4–5 positiva, 3 neutra, 1–2 negativa).
   Quien trabaja en algunas sucursales ve los números de las compras de esas: lo decide el servidor con su
   vínculo, leído en cada pedido. Una compra sin sucursal la cuenta solo quien las tiene todas.
3. `ATENCION` y `ADMIN` listan reseñas (`listarResenasDelPortal`) y responden una vez
   (`responderResenaDesdeElPortal`, el organismo de [[CU-141 Calificar y reseñar una compra]]).
4. Listan sugerencias (`listarSugerenciasDelPortal`) y las marcan leídas (`marcarSugerenciaLeida`).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | `desde` posterior a `hasta`, o más de 366 días | 400 `AP-CU150-01` |
| 1b | Sin reseñas en el rango | Ceros y promedio nulo; la UI orienta («todavía no hay reseñas») |
| 3a | Responde un `VENTAS` | 403 `AP-CU150-02` |
| 3b | La reseña ya tiene respuesta | 409 `AP-CU141-04` |
| 3c | Reseña o sugerencia de otro socio | 404 |
| 2a | La persona no tiene ninguna sucursal vigente | Ceros: no es lo mismo que tenerlas todas |
| — | La persona no representa al socio | 404 |

## Postcondiciones

- Las métricas coinciden con las reseñas publicadas del rango; el texto nunca salió del sistema.

## Contrato · `openapi/publicidad.yaml`

Publicidad 1.4.0: `verAnaliticaDelSocio`, `listarResenasDelPortal`,
`responderResenaDesdeElPortal`, `listarSugerenciasDelPortal`, `marcarSugerenciaLeida`
(`PORTAL_SOCIO` + rol en el socio).

```ts
export const ConsultaCU150 = z.object({
  desde: z.string().date().optional(),
  hasta: z.string().date().optional(),
}).strict()

export const ErroresCU150 = {
  RANGO_INVALIDO: 'AP-CU150-01',
  ROL_INSUFICIENTE: 'AP-CU150-02',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `RANGO_INVALIDO` | El rango está invertido o pasa de 366 días |
| `ROL_INSUFICIENTE` | El rol del usuario no permite esa acción (VENTAS no responde; ATENCION no ve ventas) |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `MotorDeSentimiento` | Normaliza, cuenta términos con peso, resuelve negación simple |
| Átomo | `CalificacionAgregada` | Promedio y distribución (la de la Ola 1) |
| Molécula | `AnaliticaDelSocioRepositorio` | Lecturas por rango con índices existentes |
| Organismo | `CU150AnaliticaDelSocio` | Arma el tablero; reusa el organismo de respuesta de CU-141 |
| Página | Portal «Analítica», «Reseñas», «Sugerencias» | Tablero accesible, bandejas |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| — (lectura) · `publicidad.resena_respondida` (el de CU-141) | — | `PORTAL_SOCIO` + rol en el socio |

## Interfaz

- Tablero con tarjetas (promedio, cantidad, sentimiento), distribución de estrellas, tendencia
  semanal y términos frecuentes; cada gráfico con tabla alternativa y etiquetas (no solo color);
  a quien trabaja en algunas sucursales se le dice que los números son de esas;
  estados de carga, vacío que orienta y error accionable; claro y oscuro.

## Restricciones aplicables

`R-PUB-10` (solo cuentan reseñas de compras entregadas) · `R-PUB-11` (sugerencias de clientes reales).

## Evidencia que deja

[[resena_compra]] · [[sugerencia_socio]] · [[termino_sentimiento]].

## Criterios de aceptación

```gherkin
Dadas dos reseñas PUBLICADAS del socio con 5 y 3 estrellas y una EN_REVISION con 1
Cuando el ADMIN ve la analítica
Entonces el promedio es 4.0 con 2 reseñas

Dada una reseña con el texto "no me gustó, llegó tarde"
Cuando se calcula el sentimiento
Entonces cuenta como negativa

Dado un rango de 400 días
Cuando el ADMIN pide la analítica
Entonces recibe 400 AP-CU150-01

Dado un usuario de una sola sucursal
Cuando ve la analítica
Entonces cuenta solo las reseñas, las sugerencias y las ventas de esa sucursal
```

## Ver también

[[CU-148 Consultar las ventas y la billetera del socio]]
