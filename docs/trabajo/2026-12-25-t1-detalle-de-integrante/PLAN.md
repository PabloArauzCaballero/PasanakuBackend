# Plan — El detalle del integrante responde, y ninguna lectura corre sin transacción (condición 210)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-10-21-perfil-del-integrante`
- Resultado observable: en la app, al abrir a un integrante del mismo grupo se ve su reputación; el teléfono dice que no se comparte.
- Kill-test: con los servicios reales, `GET /reputacion/{persona}/perfil-en-grupo/{grupo}` de un compañero responde 422.

## Hechos
- `ConsultarContactoEnGrupo` y `ConsultarPerfilEnGrupo` le preguntan a `grupos` fuera de la transacción (bien) y después leen sin
  abrir ninguna: `Datos.conContexto` se niega y la ruta falla para todos con 422 `AP-DOM-01` y un mensaje interno.
- Sus pruebas abrían ellas la transacción, y por eso estaban en verde.
- La regla `ConContextoSinTransaccion` existía, pero la aplicaba solo identidad y miraba solo el método que nombra `conContexto`.
- El reglamento que se firma (`TextoDelReglamento`) no menciona el teléfono, y `/privacidad` tampoco dice que se muestre al grupo.

## Alcance
- IN: las dos rutas, el interruptor del teléfono, «mismo grupo» = los dos firmaron, el control en los 17 servicios, el texto de la app.
- OUT: decidir con qué permiso se muestra el teléfono; el reglamento y la política; 406 de las descargas (va aparte).
- Decisión abierta (dueño): A) frase en reglamento y política, y lo ven quienes firmaron ese texto; B) cada persona lo activa; C) no se muestra.

## H1 — El detalle del integrante responde lo que corresponde
**CA:** Dado un grupo con dos integrantes que firmaron, cuando uno abre al otro, entonces ve su reputación sin el puntaje exacto y el
teléfono no se comparte; quien no es del grupo, quien se fue y quien no firmó no ven nada.
**DoD:** pruebas de identidad, transparencia, grupos y app en verde, sabotajes en rojo y recorrido con los servicios reales.
**Estado:** HECHO

### H1.S1 — Servidor y app
**CA:** cada pieza rechaza lo que tiene que rechazar. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reputación: abre su transacción después de preguntarle a grupos | la prueba, sin abrirla, lee el perfil | `gradlew :servicios:transparencia:integrationTest --tests '*PerfilEnGrupo*'` → verde | HECHO |
| H1.S1.M2 | Teléfono: igual, y detrás de `CONTACTO_EN_GRUPO_HABILITADO`, apagado | apagado: 403, sin preguntar ni leer | `gradlew :servicios:identidad:integrationTest --tests '*ContactoEnGrupo*'` → verde | HECHO |
| H1.S1.M3 | «Mismo grupo»: los dos firmaron | sin firmar no ve ni muestra | `gradlew :servicios:grupos:integrationTest --tests '*PertenenciaCompartida*'` → verde | HECHO |
| H1.S1.M4 | App: el teléfono apagado no es un error | texto propio, sin «reintentar», y la reputación se ve | `yarn workspace @aportaya/movil test:front` → verde | HECHO |
| H1.S1.M5 | Recorrido con los servicios reales | compañero 200; ajeno, sin firmar y que se fue 403 | `evidencia/servicios-reales.txt` | HECHO |

## H2 — Leer sin transacción no llega a una rama compartida
**CA:** Dado un camino nuevo hasta los datos sin transacción, cuando se corre `check`, entonces falla y dice el camino.
**DoD:** la regla en los 17 servicios, con prueba propia y sabotajes. **Estado:** HECHO

### H2.S1 — La regla
**CA:** señala lo que falla y nada más. **DoD:** los comandos de la tabla. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `TransaccionAbierta` sigue las llamadas hasta la entrada del servicio | antes del arreglo: las dos rutas y ninguna otra | `gradlew test --tests '*ArquitecturaTest'` → `evidencia/regla.txt` | HECHO |
| H2.S1.M2 | Ningún servicio se queda sin ella, tampoco uno nuevo | sacarla de uno da rojo | `gradlew :plataforma:comun-pruebas:contractTest --tests '*TransaccionAbierta*'` → verde | HECHO |
| H2.S1.M3 | El mensaje interno no le llega a la persona | `SinTransaccion` no es un error de dominio | `gradlew :plataforma:comun-datos:test` → verde | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Encender el teléfono sin decidir el permiso | se muestra un dato que no se puede volver a ocultar | apagado por omisión en todo entorno, con prueba del compose |
| La regla da falsas alarmas | se la saltean | reconoce los envoltorios por cómo están escritos; 0 falsas en 17 servicios |
