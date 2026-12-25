# Reparto del resto de la matriz — CUATRO lotes parejos (~200 min) para las testeadoras nuevas

Pedido de la orquestadora (ajustado): repartir **el resto** de `MATRIZ.md` (todo lo que NO es P1·Dinero)
en **cuatro lotes disjuntos y parejos de ~200 min**, **limpios por dominio** (dos de Marketplace, dos de
soporte/operación/grupos), cada uno en **su propio contenedor** y con lo de **mayor daño primero**.

- Alcance del "resto": **P2** Marketplace/proveedores/publicidad/links = `M1–M12` (**12 flujos**) +
  **P3** Soporte/avisos/autenticador/operación/grupos = `O1–O14` (**14 flujos**) = **26 flujos**, 78 celdas
  (3 por flujo: feliz/peor/límite). (Corrijo mi conteo anterior: eran 26, no 24 — P2 tiene 12 y P3 tiene 14.)
- **G4** (reembolso de un aporte) → va a **Dinero, con T2** (ya conoce la 172). No entra a estos lotes.
- **ST1–ST5** → **uno por lote** (cuatro) y **el que sobra (ST5) a T2**.
- Ya resueltos por A1 (fuera de reparto): `G1,G2,G3,G5,G6`.

## Estimación (es ESTIMACIÓN, no medición)

No corrí estos flujos. Estimo por: montaje de personas/datos + las 3 celdas; la **peor (P)** —concurrencia,
caída, doble gasto— es la más cara; daño 1 (plata, cuadre, asientos) e integraciones externas suben; daño 3/4 bajan.
Minutos por flujo (sus 3 celdas), tramos de 5. Las ST estimadas en ~30 (d1) / ~25 (d2/d3).

## Lote 1 — Marketplace A · **~215 min** · contenedor+prefijo propios

| Fila | Flujo | Daño | Min | 
|---|---|---|---|
| M1 | Comprar en la tienda | 1 | 45 |
| M6 | Billetera y retiro del negocio | 1 | 45 |
| M11 | Crear publicidad y medir el consumo | 1 | 35 |
| M5 | Accesos y subusuarios | 2 | 30 |
| M8 | Chat con el proveedor | 2 | 20 |
| M9 | Buscar, filtrar y guardar | 4 | 15 |
| ST3 | Asiento automático y extracto descargable | 1 | 25 |

## Lote 2 — Marketplace B · **~215 min** · contenedor+prefijo propios

| Fila | Flujo | Daño | Min |
|---|---|---|---|
| M2 | Entregar con código y cobrar | 1 | 45 |
| M3 | Cancelar, vencer y reclamar | 1 | 35 |
| M4 | Alta del proveedor (KYP) | 2 | 35 |
| M10 | Sucursales, fotos y productos | 3 | 30 |
| M12 | Enlaces cortos y QR | 2 | 20 |
| M7 | Paquetes de productos | 3 | 20 |
| ST4 | ERP comercial | 1 | 30 |

## Lote 3 — Soporte/operación/grupos A · **~235 min** · contenedor+prefijo propios

| Fila | Flujo | Daño | Min |
|---|---|---|---|
| O6 | Grupos: crear, invitar y entrar | 1 | 40 |
| O10 | Avisos por hechos de la cuenta | 1 | 30 |
| O1 | Alta de una persona | 2 | 35 |
| O2 | Ingreso y sesión | 2 | 30 |
| O5 | Recuperar el autenticador de un operador | 2 | 30 |
| O11 | Campañas al teléfono | 2 | 25 |
| O8 | Tickets de soporte | 2 | 20 |
| ST1 | RBAC raíz y segregación de funciones | 2 | 25 |

## Lote 4 — Soporte/operación/grupos B · **~240 min** · contenedor+prefijo propios

| Fila | Flujo | Daño | Min |
|---|---|---|---|
| O7 | Sorteo | 1 | 40 |
| O3 | Recuperar el acceso de una persona | 2 | 35 |
| O4 | Primer ingreso al backoffice con autenticador | 2 | 30 |
| O9 | Reclamo formal | 2 | 30 |
| O14 | Velocidad y falta de conexión | 3 | 30 |
| O12 | Proveedores externos | 3 | 25 |
| O13 | Errores, pendientes y tableros | 3 | 25 |
| ST2 | Correos obligatorios a superusuarios | 2 | 25 |

## Resumen

- Cuatro lotes: **215 / 215 / 235 / 240 min** (parejos; los de soporte pesan un poco más por los flujos daño-1 de grupos/sorteo).
- **Disjuntos y limpios por dominio:** Lotes 1–2 solo Marketplace; Lotes 3–4 solo soporte/operación/grupos. Ningún flujo repetido.
- **ST:** una por lote (ST3, ST4, ST1, ST2); **ST5 (motor de tableros, daño 3) → T2**.
- **G4 → Dinero con T2** (no está en estos lotes).
- Aislamiento: cada lote en su contenedor, con sus personas y su prefijo; los flujos **no dependen unos de otros ni del orden**.
- **Caveat:** duraciones **estimadas**, no medidas; A1 no ejecutó estos flujos. Se ajustan con la primera corrida real.

## Pasada final de accesos — E17 (ejecutada, su mitad)

Reportado por E17 (dato de par, no medición propia de A1). Ejecutada con identidad real (jar + PostgreSQL + Kafka)
sobre `4452dfc2a` (unión 8+9): **51 comprobaciones, 0 fallas**. Cubre O1/O2/O3/O5 y las medidas de cuenta:
- Registro y edad mínima (11): alta 30 años; cumple 18 hoy entra / mañana no y sin cuenta; fecha futura; sin correo confirmado; clave derivada del teléfono; teléfono ya con cuenta → misma respuesta, no duplica.
- Ingreso y bloqueo por intentos (6): 4 fallos entra; 5 → espera 1 min real y luego entra; no queda bloqueada; cuenta inexistente → misma respuesta.
- Recuperar clave + espera 24 h (10): correcto / código malo / clave corta / la vieja no entra / 23:58 espera, 24:01 ya no.
- Medidas de cuenta (24): quién propone / quién decide / 2º factor / descargo / una sola apelación resuelta por otra persona / la cuenta vuelve / la sesión abierta antes de la medida se corta en <1 s.
- No cubre: horas de la espera 24 h adelantadas en base; correo es doble en archivo; no pasó por Kong ni pantallas.
- **Hallazgo PRODUCCIÓN (en TEST no se aplican medidas):** el plazo de descargo y el de apelación contaban sábados y domingos como hábiles. Corregido en `-h24` `471f188047710941d66c166607a1ad2d7d04e822`, **sin revisar todavía**. *(Relevante a mi escenario 6: yo ejercí los plazos pero NO el conteo de días hábiles; queda cubierto por E17 + este fix.)*

## Avisos de entorno (F1, para D1/E14)

- Con el ERP (**#1177**, última unión): `CONSUMO_DE_SOCIOS_HABILITADO` queda **encendido** si nadie lo carga (hoy la omisión es apagado); viene con guardia de arranque de E14.
- Con **#1032**: `CUENTAS_LOGICAS_APTO_PRODUCCION` deja de estar fija en el compose y se lee de Coolify, **false** por omisión; `true` sólo con confirmación de Contabilidad (abre producción). D1 ya lo tiene.
