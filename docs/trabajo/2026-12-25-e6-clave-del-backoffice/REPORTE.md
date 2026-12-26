> **AVANCE: 5 / 5 — 100 %.**

# Reporte — El backoffice conserva la clave cuando no sabe si la operación se hizo

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h25`
- Peldaño de evidencia alcanzado: `TESTED` (cadena de red real del cliente con servidor simulado)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Solo un rechazo de la lista cerrada suelta la clave; 401, 403, 408, 409, 429, 5xx, sin respuesta y códigos desconocidos la conservan | `ng test --include='src/app/nucleo/cadena-de-red*.spec.ts'` | PASS, 39 de 39 |
| H1.S1.M2 | Un 409 `AP-CU00-02` vuelve a consultar con la misma clave (1, 2 y 4 s) y entrega la respuesta de la primera | la misma | PASS |
| H1.S1.M3 | El reintento tras refrescar la sesión lleva la misma clave; antes llevaba otra | la misma | PASS |
| H1.S1.M4 | Suite, tipos y lint del backoffice | `yarn test:front`, `typecheck`, `lint` | PASS, 1864 de 1864 |
| H1.S1.M5 | Si la persona sale, no se reenvía nada más: ni si la espera ya había empezado ni si el 409 llega después, haya o no entrado otra persona. Lo que termina tarde tampoco borra la clave de quien entró | la misma | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
`evidencia/pruebas.txt`. Con la regla vieja puesta a propósito fallaban 9 de las 34 pruebas de entonces; la 35 se agregó después.
- Artifact de capturas: ninguno: sin cambio de diseño (dos textos de error nuevos en el catálogo)

## Seguridad (90.6)
- Amenaza: un operador registra dos veces un pago o un cobro porque el segundo clic sale con otra clave.
- Control: `apps/backoffice/src/app/nucleo/rechazos-definitivos.ts` y `idempotencia.interceptor.ts`.
- Prueba: `cadena-de-red.duda.spec.ts`. Sin cambios de permisos: el servidor sigue decidiendo.
- Riesgo residual: abajo.

## Dinero (91.6)
Ningún importe, asiento ni redondeo cambia: es solo la clave que manda el navegador. La prueba de la misma operación dos veces está del lado del cliente; la del servidor es la que ya existía en `erp` (`CU103IdempotenciaTest`), que no se tocó ni se corrió acá.

## No cubierto
- No se ejercitó contra los servicios reales. R6 lo recorrió en navegador con red simulada: tres envíos, una sola clave.
- No se miraron en pantalla los dos textos nuevos.

## Desvíos del plan
- Dos pruebas existentes usaban como «rechazo definitivo» códigos que esas operaciones no devuelven (`AP-CU22-01`, `AP-CU13-01`). Se cambiaron por `AP-VAL-02` y `AP-CU104-02`; las aserciones son las mismas.

## Riesgos residuales
- La clave vive en memoria: recargar la página o volver a ingresar la pierde, igual que antes.
- Si el servidor muere con la operación a medias, contesta «sigue en proceso» hasta 24 h (punto 12, va en otro trabajo). El operador ve que espere; no se duplica.

## Decisiones y ambigüedades
- Un código que no está en la lista conserva la clave. No traba: el servidor la libera ante un rechazo y la siguiente petición se ejecuta.
- «Vuelve a consultar» se resolvió reenviando la misma petición con la misma clave. R6 de acuerdo.
