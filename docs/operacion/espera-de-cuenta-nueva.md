---
tags:
  - operacion
  - retiros
  - parametros
titulo: "Espera de seguridad de una cuenta bancaria nueva"
estado: vigente
fecha: 2026-12-25
---

# Espera de seguridad de una cuenta bancaria nueva

Una cuenta recién verificada no recibe dinero hasta que pasa esta espera. El usuario decidió **24 horas** (2026-12-25).
Rige para retiros y entregas.

> [!warning] Sin este valor nadie puede retirar
> El parámetro no trae valor de fábrica, a propósito. Mientras falte, verificar una cuenta responde 422.

## Qué se carga

| Campo | Valor |
|---|---|
| Parámetro | `ENFRIAMIENTO_DE_CUENTA_DESTINO` |
| Unidad | Días. Admite fracción: `0.5` son 12 horas |
| Valor | `1`, que son 24 horas exactas |

A las 23:59 la cuenta todavía espera; a las 24:00 exactas ya puede recibir. El rechazo dice desde cuándo:
AP-CU11-03, `detalle.disponibleDesde`.

## Cómo se carga

Hacen falta **dos personas** con el permiso `TARIFARIO_ADMINISTRAR`, cada una con su propia sesión. También se puede desde
la pantalla de parámetros del backoffice.

1. La primera propone el valor. La respuesta trae el `id` de la versión, en estado `PROPUESTA`.

   ```http
   POST /api/v1/tarifas/parametros/ENFRIAMIENTO_DE_CUENTA_DESTINO/versiones
   Authorization: Bearer <sesión de la primera persona>
   Idempotency-Key: <un UUID nuevo>

   {
     "valor": "1",
     "vigenteDesde": "<ahora, en ISO-8601 con zona>",
     "procedencia": {
       "fuente": "Decisión del dueño del producto",
       "referencia": "docs/operacion/espera-de-cuenta-nueva.md",
       "fecha": "2026-12-25"
     }
   }
   ```

2. La segunda la aprueba. Si es la misma persona, se rechaza.

   ```http
   POST /api/v1/tarifas/parametros/versiones/<id>/aprobacion
   Authorization: Bearer <sesión de la segunda persona>
   Idempotency-Key: <otro UUID nuevo>
   ```

3. Comprobar: el parámetro vigente devuelve `1`, y verificar una cuenta de prueba deja su fecha de liberación un día después.

## Cambiarlo después

Es el mismo procedimiento, con una versión nueva. Vale para las cuentas que se verifiquen desde entonces: las que ya
estaban esperando conservan la fecha que se les informó.
