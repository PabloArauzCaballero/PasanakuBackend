> **AVANCE: 6 / 6 — 100,0 %.**

# Reporte — dec6-corr-h3a: filas abiertas de H3.S1 y H3.S2 (plan de correcciones)

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec6-corr-h3a-20261210` (desde `origin/pablo/tren-20261209` con las ramas `dec5-*` integradas, y `origin/dev` al final)
- Peldaño de evidencia alcanzado (regla 30): **`TESTED`** en backend. Pruebas dirigidas contra PostgreSQL 16 real, mas la regresión completa de `nucleo-financiero`, `aportes` y `entregas` (`test`, `webTest`, `integrationTest`) y los gates a mano, en verde. **No es `VERIFIED`**: no se ejercitó el camino de punta a punta con todos los servicios y el broker corriendo, ni se rompió un servicio apagando su contenedor (regla 98.8). No hay cambio visual.
- Todo lo verificado vale **contra dobles declarados** donde se indica (garantía para la deuda con el fondo, el proveedor de desembolso, aportes dentro de las pruebas de entregas): ninguno se presenta como el colaborador real.

## Completado

| ID | Qué se logró (observable) | Comando de verificación | Resultado |
|---|---|---|---|
| H3.S1.M3 | El cobro por QR se asienta: Debe custodia (billetera puente) / Haber saldo del grupo; transacción de billetera con las mismas dos patas | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CUConsumoDeAportes*' --tests '*CUAporteNoAplicadoTest'` | PASS · `evidencia/h3s1m3-qr-junit.xml` (4/4 del QR; 26 con las existentes) |
| H3.S1.M4 | Pago automático opcional: tabla `aportes.pago_automatico`, trabajo diario con ShedLock, `PUT/GET /aportes/participantes/{id}/pago-automatico` | `./gradlew :servicios:aportes:integrationTest --tests '*PagoAutomaticoRepositorioTest' :servicios:aportes:webTest --tests '*PagoAutomaticoWebTest'` | PASS · `evidencia/h3s1m4-*` (4/4 y 3/3) |
| H3.S1.M5 | El «confirmado» del pozo se verifica contra el mayor: endpoint `saldo-del-pozo` en nucleo-financiero, adaptador y pacto en aportes | `CU132SaldoDelPozoTest`, `SaldoDelPozoPactoWebTest`, `SaldoDelPozoPorHttpTest`, `CU132RecaudoTest` | PASS · `evidencia/h3s1m5-*` (3/3, 4/4, 5/5, 8/8) |
| H3.S1.M6 | Un pago tardío se reparte (deuda con el fondo, cuota, a favor de la persona) y no se descarta | `CU100PagoTardioTest`, `CUConsumoDeAportesTardioTest`, `RepartoDelPagoTardioTest` | PASS · `evidencia/h3s1m6-*` (5/5, 4/4, 3/3) |
| H3.S2.M1 | La entrega sale sola hasta la orden de desembolso; autorizar y emitir a mano responden 410 | `./gradlew :servicios:entregas:test :servicios:entregas:webTest :servicios:entregas:integrationTest` | PASS · `evidencia/h3s2m1-*` (4/4 del desembolso automático, +2 de saga, 2 de 410) |
| H3.S2.M2 | `POST /desembolsos/avisos/{proveedorCodigo}` público, con firma, entrega al caso de uso del aviso | `./gradlew :servicios:entregas:webTest --tests '*AvisoDeDesembolso*'` | PASS · `evidencia/h3s2m2-*` (3/3 y 1/1) |

Todas quedan en `PLAN.md` del plan de correcciones con su nota, supuestos y lo no cubierto, y cada una cierra **contra los dobles declarados** abajo.

## A medias
Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Pantalla «mesa de entrega» del backoffice (`apps/backoffice/.../operacion/entregas`: `paso-autorizacion`, `paso-orden`) | TODO (fuera de alcance: front de otras sesiones) | Pasarla a solo lectura: llama a las dos rutas que ahora responden 410. Quien lleve el backoffice |
| Aprovisionar la cuenta de servicio `SERVICIO_APORTES` (`APORTES_SERVICIO_TELEFONO/_CLAVE/_TOTP_SEMILLA`) y `ENTREGA_AUTOMATICA_PROVEEDOR_ID` en cada entorno | TODO (acción de Pablo, antes de desplegar) | Sin la primera el recaudo del periodo responde 503 (falla cerrado); sin la segunda la orden de desembolso no se emite |
| Adaptador real de la deuda con el fondo (H3.S3.M3) y que garantía consuma la recuperación | BLOQUEADO por H3.S3 (otra sesión) | Garantía publica `deudaConElFondo` y consume `aporte_cobrado` con `tipo=RECUPERACION_FONDO` |

## Evidencia
Índice en `evidencia/` (JUnit de cada prueba dirigida, `salidas-literales.txt`, `h3s1m4-aplicar-sql.txt`, `h3s1m4-deriva.txt`, `h3s1m5-seed-rol.txt`). Salida literal de los asientos y cuadres:

```text
ASIENTO | cobro QR pago=649f34aa-… | DEBE RC-1-00f4b3b9 500.00 | HABER SG.BOB.289cf8 500.00 | suma debe = suma haber = 500.00
IDEMPOTENCIA | cobro QR pago=f07a0ff8-… | APLICADO, DUPLICADO, YA_APLICADO | transacciones=1 asientos=1
REVERSA | cobro QR | contra-asiento del asiento ac958d00-… | reverso del libro 1e15caf0-…
CUADRE | saldo del pozo segun el mayor 800.00 | libro de la billetera del grupo 800.00
ASIENTO | pago tardio a favor | DEBE custodia 50.00 | HABER SU.BOB.73345e 50.00 | billetera de la persona 0.00 -> 50.00
PAGO TARDIO | pagado=250.00 deuda=100.00 pendiente=100.00 | avisos=[A_FAVOR_DEL_PARTICIPANTE=50.00, APORTE_PERIODICO=100.00, RECUPERACION_FONDO=100.00] | suma aplicada=250.00
PAGO AUTOMATICO | obligacion=0638a5a1-… | pagos=1 | aporte_cobrado=1 | estado=PAGADO
DESEMBOLSO AUTOMATICO | entrega=30ed24d2-… | estado=AUTORIZADA | ordenes=1 | autorizada_por=null | ejecutada_por=null (NULL = el sistema)
```
(identificadores recortados; los datos son sintéticos.)

Gates a mano (salida 0 / «sin divergencias»): `./gradlew testBarrido`, `./gradlew spotlessApply`, `scripts/verificar_criterios.py`, `scripts/verificar_matriz_negativa.py` (209→211 con prueba negativa, 76 huecos, tope bajado), `scripts/verificar_boveda.py`, `scripts/verificar_seguridad.py`, `scripts/verificar_pruebas_web.py`, `scripts/verificar_contratos_limites.py`, `python3 -I scripts/catalogo_de_datos.py --escribir`, y los generadores (`generar_ddl`, `generar_semillas`, `generar_catalogo_operaciones`, `generar_gateway`, `generar_errores`) sin diff.

### Regla 91.6 (dinero)
1. **Asientos generados:** arriba (QR: Debe custodia / Haber grupo; tardío a favor: Debe custodia / Haber saldo de personas; recuperación del fondo: Debe custodia / Haber reserva del fondo, `CUConsumoDeAportesTardioTest`). Cada asiento cuadra (suma debe = suma haber).
2. **Idempotencia ejecutada:** el mismo evento dos veces y el mismo pago con otro id de evento mueven la plata una vez (`CUConsumoDeAportesQrTest`, `CUConsumoDeAportesTardioTest`); el webhook del pago tardío repetido y un segundo evento sobre la orden pagada aplican una vez (`CU100PagoTardioTest`); el pago automático del mismo día, una vez.
3. **Cuadre:** el saldo del pozo se calcula del mayor (`SaldoDelPozoRepositorio`: haber − debe de `SALDO_GRUPOS` en asientos no borrador del grupo) y coincide con el libro de la billetera del grupo (800.00 = 800.00); el reparto del pago tardío suma exactamente el pago.
4. **Caso de reversa:** `CUConsumoDeAportesQrTest#importeMinimoYReversa` y `CU132SaldoDelPozoTest#laReversaLoDevuelveACero`: contra-asiento (el original queda intacto) y el pozo vuelve a 0.00.
5. **Redondeo declarado:** no hay división proporcional: el reparto del pago tardío es por prioridad (fondo, cuota, a favor) con aritmética exacta de `Dinero` a dos decimales; no hay residuo que asignar.

### Regla 98.8 (cruza servicios) — lo que se ejercitó y lo que no
1. **Saltos:** aportes → (webhook firmado) → outbox `aporte_cobrado` → nucleo-financiero (asiento); aportes → nucleo-financiero (saldo del pozo, HTTP con identidad de servicio, un solo salto); entregas → aportes (recaudo, ya existente) y entregas → (orden) → proveedor → (aviso firmado) → entregas.
2. **Prueba de contrato:** pacto nuevo `aportes-nucleo-financiero-saldo-del-pozo` con las dos mitades en verde (`SaldoDelPozoPorHttpTest` y `SaldoDelPozoPactoWebTest`); pacto `aportes-nucleo-financiero-aporte-cobrado` ampliado con dos valores de `tipo`.
3. **Duplicado:** ver 91.6.2.
4. **Caída del dependido: NO ejercitada con el contenedor apagado.** Sí contra dobles: el adaptador del mayor con el servidor apagado abre el circuito y devuelve vacío; el consumidor ausente deja el aviso pendiente en el outbox; el recaudo sin respuesta del mayor responde 503. Apagar el contenedor real queda para el E2E de saga de H3 en la máquina de Pablo.
5. **Traza con `correlationId`: NO ejercitada** (las pruebas no levantan el broker ni el gateway).
6. **Qué queda inconsistente si falla en el medio:** un pago tardío ya asentado como `aporte_cobrado` puede tardar en reflejarse en garantía (la deuda con el fondo no baja hasta que garantía consuma el evento); un recaudo con pago en vuelo responde 503 (reintentable) en vez de una cifra parcial.

### Regla 97.7 (esquema y datos)
Qué cambió en la fuente: tabla `pago_automatico` en `docs/entidades/03_aportes_pagos_qr.puml` (clase y entidad) y rol `SERVICIO_APORTES` en `infra/seeders/minimos/10-roles-y-permisos.json`. Aplicación: `sql/aplicar.sql` sobre una base limpia, salida 0 (`h3s1m4-aplicar-sql.txt`). Deriva en verde (`h3s1m4-deriva.txt`: fuente, DDL y base coinciden en columnas y nulabilidad; el repositorio mapea todas). Segunda corrida de las semillas: 51 roles en las dos corridas, `SERVICIO_APORTES` 1 y 1 (`h3s1m5-seed-rol.txt`). La tabla no abre política de lectura al titular (se niega por omisión): se escribe con el contexto de sistema tras verificar la pertenencia.

### Regla 90.6 (seguridad, áreas sensibles: pagos QR, entregas, tokens)
- **Amenazas consideradas:** quien llama al endpoint del pozo no es el servicio (BOLA/BFLA); un aviso de desembolso falsificado o repetido; activar el pago automático de una participación ajena; una persona autorizando o emitiendo entregas; un pago tardío que se pierda o se duplique.
- **Controles y dónde viven:** `@Permiso("SERVICIO_APORTES")` + `exigirServicio` (`RutasDelPozoParaAportes`, `ConsultarSaldoDelPozo`); firma HMAC y ventana ±5 min antes de leer el cuerpo y ruta `@Publico` con 401 genérico (`DesembolsosController#recibirAvisoDeDesembolso`, `CU28RecibirAvisoDelProveedor`); pertenencia por `grupos` con falla cerrada (`ConfigurarPagoAutomatico`), `usuario_id` siempre el de la sesión, cuerpo con lista blanca; `autorizarEntrega` y `emitirOrdenDesembolso` retirados (410); orden marcada pagada con precondición de vigencia antes de aplicar.
- **Pruebas negativas:** rol ajeno al pozo: 403 (`SaldoDelPozoPactoWebTest`) y AP-CU132-01 (`CU132SaldoDelPozoTest`); firma inválida o sin proveedor: 401; participación ajena: 404 sin cuerpo y nada guardado; una persona no usa la autorización automática (`CU133DesembolsoAutomaticoTest#soloElProceso`); destino de pago tardío con canal de billetera: AP-CU24-08.
- **Riesgo residual:** `DeudaConElFondoSinGarantia` no sabe la deuda, así que hoy un pago tardío no se imputa al fondo; la cuenta de servicio nueva exige aprovisionamiento; sin autorización humana ni cuatro ojos la entrega depende de las precondiciones de negocio (decisión a confirmar, abajo).

## No cubierto
- El camino de punta a punta con broker, gateway y servicios reales; apagar un contenedor; la traza con `correlationId` (ver 98.8.4 y 98.8.5).
- El rechazo por saldo del pago automático encadenado con el trabajo (cada pieza está probada por separado).
- El aviso de notificaciones: `aporte_cobrado` también se emitirá por las partes del pago tardío que no son de la cuota; no se revisó cómo las trata notificaciones.
- La pantalla del backoffice de la mesa de entrega contra los dos 410.
- El adaptador real del proveedor de desembolso (D30) y de la pasarela: todo contra el doble.
- Nada visual: no aplica prueba visual ni de accesibilidad.

## Desvíos del plan
- H3.S1.M3 ya traía la nota «decisión contable pendiente»: se tomó la recomendación (Debe custodia de la billetera puente, la misma pata de la recarga) y se cerró.
- H3.S2.M1 retiró dos endpoints (`autorizarEntrega`, `emitirOrdenDesembolso`) que el plan atribuía a H2.S1.M8; se hizo aquí porque son lo que el CA de M1 exige. H2.S1.M8 conserva lo suyo (admisión humana, retiros, etc.).
- Se agregó la entrada `APORTES_SERVICIO_CLAVE` a `DEUDA_CONOCIDA` de `SecretosSinDefaultBarridoTest` (opcional por diseño, igual que las demás cuentas de servicio).
- Pruebas reescritas, no debilitadas, por la retirada de endpoints (regla 80.5.5): `DesembolsosControllerWebTest` (8 de la emisión manual → una de 410 y una de 403/401), `EntregasControllerWebTest` (3 de la autorización manual → una de 410). El comportamiento de negocio sigue cubierto por las pruebas de caso de uso, que no cambian.
- `CU133EntregaAutomaticaTest` se partió en `BaseDeSagaAutomatica` + sus pruebas + `CU133EntregaAutomaticaHastaLaOrdenTest` por el límite de 300 líneas del barrido; `ConsumoDeAportes` extrajo `AvisosDeAportes` por la misma razón.

## Riesgos residuales
- Desplegar `nucleo-financiero` **antes** que `aportes`: un nucleo anterior llevaría los dos `tipo` nuevos al pozo del grupo.
- Entornos sin `SERVICIO_APORTES`: el recaudo se corta con 503 hasta provisionar la cuenta (falla cerrado, intencional).
- `POZO_GRUPO` no tiene código por omisión: si la salida del pozo se asienta contra otra cuenta que `SALDO_GRUPOS`, el saldo del mayor no baja tras entregar (el tope queda conservador, nunca informa de más); lo confirma el contador.

## Decisiones y ambigüedades (todas «a confirmar con Pablo»)
| # | Supuesto tomado | A quién confirmarle |
|---|---|---|
| 1 | Contrapartida contable del cobro QR: Debe custodia (billetera puente) / Haber `SALDO_GRUPOS` (o reserva del fondo) | Pablo y el contador |
| 2 | Pago automático: opt-in por participación, se cobra al vencer la cuota y solo dentro de la gracia, un intento por día; si no alcanza el saldo no se cobra (rechazo por saldo y compensación existentes) | Pablo |
| 3 | El mayor manda para «confirmado»: si el mayor es menor que lo pagado, 503 reintentable; si es mayor, no cambia el cálculo | Pablo / contador |
| 4 | Prioridad del pago tardío: deuda con el fondo, cuota pendiente, a favor de la persona (billetera, D22). «Después del corte» se detecta porque la cuota ya no admite el pago | Pablo |
| 5 | Eliminar la autorización humana y los cuatro ojos de la entrega; la autorización y la orden las hace el sistema, con `autorizada_por`/`ejecutada_por` NULL | Pablo |
| 6 | Un único proveedor de desembolso por entorno (`ENTREGA_AUTOMATICA_PROVEEDOR_ID`) | Pablo |
