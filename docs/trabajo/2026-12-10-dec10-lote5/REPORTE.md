> **AVANCE: 0 / 8 — 0,0 %.** (filas de mi lista en HECHO sobre el total de filas asignadas; las 8 quedan A MEDIAS, con piezas hechas y probadas dentro de cada una: ver abajo.)

# Reporte — dec10 lote5 (llamadas entre servicios, Idempotency-Key y pactos L4)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec10-lote5-20261210` (sobre `pablo/tren5-20261210`)
- Peldaño de evidencia alcanzado: **TESTED** para lo escrito (pruebas dirigidas y suites de `garantia`, `entregas`, `tarifas` y `plataforma/comun-web` en verde contra PostgreSQL 16 real); no hay recorrido de usuario en un entorno desplegado, así que no hay `VERIFIED`.

## Completado
Nada se cierra como fila `HECHO`. Piezas terminadas y demostradas (cada una dentro de una fila A MEDIAS):

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| L2 M13 | Un solo `ClienteConCircuito` y `ConfiguracionDeCircuito` en `plataforma/comun-web`; 11 copias retiradas | `grep -rln 'class ClienteConCircuito' servicios plataforma` + pruebas de adaptadores | 1 archivo; PASS (`evidencia/M13-*.txt`) |
| L2 M14 | Credencial de servicio: `consultarComoServicio`/`pedirComoServicio` (credencial + clave obligatoria), arranque obligatorio con `aportaya.servicios.credencial-obligatoria` | `:plataforma:comun-web:test --tests '*clientes*'` | PASS, 3/3 y 4/4 (`evidencia/M14-*.txt`) |
| L2 M01 | `declararIncumplimiento` y `restringirDeudor` solo con identidad de servicio; `proponerReemplazo` con chequeo de objeto | `:servicios:garantia:webTest` | PASS 88/0 (`evidencia/L2M01-garantia-webtest.txt`) |
| L2 M11 | R-GAR-18: 14 CHECK `>= 0` en la base | `:servicios:garantia:integrationTest --tests '*CU29ImportesNoNegativosTest'` | PASS 3/0 (`evidencia/L2M11-checks-no-negativos.txt`) |
| L2 M06/M08 | Ya existían y se re-ejecutaron: titularidad de la cuenta destino con trigger; `ejecutarEntrega` 410; una orden viva por entrega | `:servicios:entregas:integrationTest` | PASS 254/0 (`evidencia/L2-entregas-integrationTest.txt`) |
| L5 M13/M15 | Devolución con cuatro ojos (de dec7) y `POST /comisiones/devengos` y `/cobros` retirados (tarifas 4.0.0) | `:servicios:tarifas:test :servicios:tarifas:webTest` | PASS (`evidencia/L5M15-*.txt`) |

## A medias
### l2 H1.S2.M8 (y su espejo dec6-a H1.S1.M14)
- Qué anda: M01 (parcial, ver abajo), M06, M08, M11, M13 y M14 con la evidencia de arriba.
- Qué no anda: M12: solo fondeo, refondeo, verificación por operador y orden de desembolso llevan `Idempotency-Key`; el resto de las mutaciones de garantía/entregas dedupa por estado (`esNueva`) o clave natural y no hay prueba de dos llamadas por cada una. M01: aprobar/ejecutar reemplazo y disolver siguen con `GRUPO_ADMINISTRAR` + chequeo de objeto.
- Qué falta exactamente: una prueba de idempotencia (dos llamadas, `count(*) = 1`) por mutación que sobrevive; decisión de Pablo sobre el rol ORGANIZADOR (P-11).
- Dónde quedó: rama `claude/dec10-lote5-20261210`; compila; tests citados en verde.

### l3l5 H1.S2.M9 (y su espejo dec6-a H1.S1.M5)
- Qué anda: devolución de comisión con cuatro ojos; rutas `/devengos` y `/cobros` retiradas (404, sin efecto).
- Qué no anda: `descuento` sigue en `cotizarComision` (rechazado con 422), en `CalculoDeComision` y en la columna `devengo_comision.monto_descuento`; siguen los segmentos CU-36.
- Qué falta exactamente: retirar el descuento del cálculo y la cotización; el `DROP` de la columna con respaldo verificado (97.3.6, acción destructiva de Pablo); decidir si CU-36 sigue.
- Dónde quedó: misma rama; compila.

### l3l5 H1.S2.M11 (y su espejo dec6-a H1.S1.M6)
- Qué anda: análisis con código: 52 mutaciones de seis servicios declaran la clave y no la usan.
- Qué no anda: la clave se descarta; `Idempotencia` de plataforma no se usa en ningún servicio.
- Qué falta exactamente: tabla `respuesta_idempotente` por esquema (modelo → DDL, RLS), filtro de plataforma que reserva/guarda/replaya, y prueba por endpoint con conteo de outbox.
- Dónde quedó: sin código.

### l4l6 H1.S3.M9 (y su espejo dec6-b H3.S1.M1)
- Qué anda: nada nuevo; el cliente único con credencial de servicio queda listo para los pactos.
- Qué no anda: M04, M08, M09, M11, M15, M16, M17, M19, M21, M23, M24.
- Qué falta exactamente: RLS, tokens y pactos de contrato entre identidad, nucleo-financiero y grupos, uno por ficha.
- Dónde quedó: sin cambios de código.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Las 8 filas de arriba | A MEDIAS | trabajo de código listado; decisiones de Pablo (ORGANIZADOR, CU-36, DROP de columna) |

## Evidencia
Carpeta `evidencia/` de este reporte: `M13-una-sola-copia.txt`, `M13-pruebas-adaptadores.txt`, `M14-cliente-unico-tres-niveles.txt`, `L2M01-garantia-webtest.txt`, `L2M11-checks-no-negativos.txt`, `L2-garantia-suites.txt`, `L2-entregas-integrationTest.txt`, `L5M15-tarifas-suites.txt`, `L5M15-generadores.txt`.

## No cubierto
- Ninguna verificación contra un entorno desplegado (TEST) ni con los servicios reales llamándose entre sí; todo es contra doble o contra Postgres local.
- Evidencia 91.6 (asientos, cuadre, reversa) para M15: no se tocó el asiento; solo se retiraron rutas.
- La verificación de deriva modelo ↔ base ↔ jOOQ se cubre con `generar_ddl.py` sin diff y `generateJooq` en cada build; no hay un comando de deriva aparte.

## Desvíos del plan
- Para compilar `organizador` tomé de `origin/claude/dec10-lote1-20261210` el método `consultar` de `AdministradoresDeGrupo` y su doble de prueba (la base `tren5` llegó con esas dos piezas incoherentes). Es el mínimo, idéntico a lo de lote1; no es mío.

## Riesgos residuales
- Los planes `00`, `05` y `06` citan «225 restricciones»: otros lotes que agreguen restricciones chocarán en esa cifra al fusionar.
- La ruta retirada de tarifas es un cambio mayor (4.0.0) sin pacto de consumidor; no hay clientes en el repo que la llamen.

## Decisiones y ambigüedades
- Supuesto a confirmar con Pablo: se retiran `/devengos` y `/cobros` de golpe (4.0.0) sin esperar al 2027-03-01 de la 3.1.0.
- Supuesto a confirmar con Pablo: `credencial-obligatoria` apagado por omisión (para no romper el arranque local); se enciende en TEST y producción.
- Ambigüedad: la ficha F1.L2.M01 pide retirar `GRUPO_ADMINISTRAR` del rol; se leyó su causa de raíz (ninguna operación de grupo con solo el rol) y se aplicó el chequeo de objeto. A confirmar con Pablo.
