# Plan — endurecer el código por WhatsApp y el correo desde el perfil

- Fecha: 2027-01-01 · Repo: PasanakuBackend · Rama: claude/f1-correo-del-perfil-20270101 · Predecesor: ../2027-01-01-otp-whatsapp (PR #1301, fusionado apagado)
- Resultado observable: antes de encender WhatsApp, nadie lo agota ni deja a otro afuera; quien se registró solo con celular puede agregar un correo.
- Kill-test: las pruebas de M1–M4 fallan sin el arreglo y pasan con él.

## Alcance
- IN: correo desde el perfil (API, app, goldens); M1–M4 y bajas de la revisión de seguridad; la prueba CU40 que falla a veces.
- OUT: recuperar la clave por WhatsApp (decidido: no); segundo factor de operadores; movimientos de plata.
- Ambigüedades: M2 usa el código por WhatsApp como paso extra del ingreso SOLO para la persona sin otro canal. Es un uso nuevo del canal: a confirmar con el dueño.

## H1 — Correo desde el perfil
**CA:** Dado alguien con sesión, cuando escribe su clave, un correo y el código que le llegó, entonces ese correo queda verificado y el anterior (si había) recibe un aviso.
**DoD:** CU09CorreoDelPerfilTest, pruebas de app, goldens en Linux, CI verde. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | API y dominio | pide clave, confirma con código, avisa, topes | `it.sh --tests '*CU09CorreoDelPerfilTest'` 0 fallas | HECHO |
| H1.S1.M2 | Contratos generados y CU-09 | sin deriva | verificadores de scripts/ci en rc 0 | TODO |
| H1.S2.M1 | Pantalla y oferta a quien no tiene correo | cuatro estados | `flutter test` de sus archivos | TODO |
| H1.S2.M2 | Goldens en Linux | mirados | artefacto de Actions | TODO |

## H2 — Endurecer antes de encender
**CA:** cada hallazgo M1–M4 tiene una prueba que falla sin su arreglo. **DoD:** esas pruebas en verde y CI verde. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | M2: cuenta solo con celular no queda trabada | entra con clave y código; sin código sigue fuera | CU04CelularSinOtroCanalTest: rojo antes, verde después | EN CURSO |
| H2.S1.M2 | M1: topes de confirmación y de envío | una red o un número no gasta el total | CU01TopesDelCelularTest | TODO |
| H2.S1.M3 | M3: envío lento no invalida un código que va a llegar | la fila queda confirmable | CU01 y adaptador | TODO |
| H2.S1.M4 | M4: la app avisa que la confirmación venció | deja reenviar (celular y correo) | `flutter test` | TODO |
| H2.S2.M1 | Bajas: /64, X-Real-IP, comentario, ADR-099 | aplicadas | pruebas / revisión | TODO |
| H2.S2.M2 | CU40 sin falso rojo | mira solo lo suyo | `test --tests '*CU40*'` | TODO |
