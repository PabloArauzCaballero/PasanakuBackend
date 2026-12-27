# Plan — Aprobar más límite cambia el límite

- Fecha: 2026-12-25 · Servicios: `nucleo-financiero`, `cumplimiento` · Predecesor: ninguno, sale de `dev` · Origen: condición 106 (TEST)
- Resultado observable: cuando Cumplimiento aprueba la diligencia de una persona, sus topes suben; hoy la aprobación dice «topes nuevos» y nada cambia.
- Kill-test: aprobar ESTANDAR y recargar por encima del tope de SIMPLIFICADA se rechaza.

## Hallazgos (en el código de `dev`)
- CU-02, paso 5: el nivel de la cuenta cambia con la **diligencia** aprobada por un analista. `cumplimiento.diligencia_elevada` sale por outbox y nadie la escucha.
- La verificación de identidad (`kyc.verificacion_resuelta`) no cambia el nivel: que una persona verificada quede en SIMPLIFICADA es lo diseñado (CU-01).
- El evento no dice cuándo se decidió. Va a Kafka con la diligencia como clave: dos de la misma persona pueden llegar cruzadas.
- **Lo consumido se cuenta por límite y cada nivel tiene los suyos:** al cambiar de nivel el contador volvería a cero, y en un mes se sumarían los dos topes.
- Vencimiento: `cumplimiento.revision_vencida` lleva solo una cantidad, y ningún servicio pone una cuenta en `LIMITADA`. Reportado, fuera de este trabajo.

## Diseño
1. `cumplimiento` suma `elevadaEn` al evento (aditivo). Un evento anterior se ordena por la hora de su sobre.
2. `nucleo-financiero` lo escucha: copia el nivel tal cual, solo si la decisión es posterior a la última aplicada (`cuenta_billetera.nivel_desde`, en la escritura).
3. En la misma transacción: la marca del evento, el nivel, lo consumido en las ventanas abiertas pasado al límite equivalente, y la bitácora.
4. Puesta al día: con un interruptor, `cumplimiento` vuelve a publicar las diligencias completas. Repetirlo no cambia nada.

## Alcance
- IN: lo de arriba. OUT: `CU40`, `LimiteRepositorio` y los montos (E18, condición 92); el vencimiento; el aviso a la persona; las pantallas.
- Ambigüedades: ninguna. REFORZADA usa sus topes sembrados, sin suponer que es «más» o «menos» que otro nivel.

## H1 — El límite aprobado rige
**CA:** Dada una persona en SIMPLIFICADA, cuando Cumplimiento aprueba ESTANDAR, entonces puede operar hasta el tope de ESTANDAR, contando lo que ya usó. **DoD:** Kafka real, rol real y regresión. **Estado:** HECHO

### H1.S1 — El cambio
**CA:** una vez, en orden y con rastro. **DoD:** las de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducirlo | La recarga sobre el tope viejo se rechaza después de aprobar | A1 por HTTP en `ae0f18540`; `*NivelDeLaBilletera*`, antes de aplicar el aviso: 422 | HECHO |
| H1.S1.M2 | El evento dice cuándo se decidió, con pacto | `elevadaEn` presente; las dos mitades del pacto pasan | `*DiligenciaElevadaPactoContrato*` | HECHO |
| H1.S1.M3 | Aplicar el nivel | Repetido, cruzado y a la vez: queda el último; un nivel desconocido se rechaza; la cuenta de un grupo no cambia | `*NivelDeLaBilletera*` | HECHO |
| H1.S1.M4 | Lo consumido sigue contando | Subir a mitad de mes no regala cupo; bajar no lo borra | `*NivelDeLaBilletera*` | HECHO |
| H1.S1.M5 | Por Kafka real, con el proceso entero | Publicado dos veces, cambia una | `*CU02DiligenciasElevadasKafka*` | HECHO |
| H1.S1.M6 | Puesta al día, contada | Republica las completas; la segunda vez no cambia nada | `*DiligenciaElevadaPactoContrato*` | HECHO |
| H1.S1.M9 | La puesta al día no eleva a quien hoy se frenaría (R6 y orquestadora) | Caso abierto, otra diligencia sin aprobar o PEP posterior: se cuentan y se listan; resuelto el motivo, se publica | `*DiligenciaElevadaPactoContrato*` (cumplimiento) | HECHO |
| H1.S1.M7 | Regresión de los dos servicios | 0 fallas | los cinco corredores | HECHO |
| H1.S1.M8 | Recorrido por HTTP con los servicios reales | Pedir, aprobar y operar por encima del tope viejo | lo corre A1 | HECHO |
