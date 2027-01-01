> **AVANCE: 9 / 13 — 69,2 %.**

# Plan — Código de verificación del celular por WhatsApp (OpenWA-OTP)

- Fecha: 2027-01-01 · Repo: PasanakuBackend · Rama: `claude/f1-otp-whatsapp-20270101` (desde `origin/dev` 50f226ccc0)
- Resultado observable: con `IDENTIDAD_WHATSAPP_HABILITADO=true`, quien crea su cuenta puede elegir «Celular (WhatsApp)» y confirma su número con un código que le llega por WhatsApp; apagado, todo queda como hoy.
- Kill-test: apagado, `GET /usuarios/verificaciones/canales` devuelve solo `CORREO`; un alta `WHATSAPP` sin confirmación consumida es rechazada.

## Hechos descubiertos
- El alta confirma solo correo (`canalVerificacion` enum `[CORREO]`; correo y `verificacionCorreoId` obligatorios). No existe verificación del teléfono: `usuario.telefono_verificado_en` no se escribe nunca.
- La política `VERIFICACION_TELEFONO` ya está sembrada (600 s, 6 dígitos, 5 intentos, canales `SMS,WHATSAPP,LLAMADA_VOZ`): no hace falta cambiar el esquema.
- La recuperación de clave no usa el teléfono como canal (ADR-099), solo como identificador. No se toca.
- OpenWA-OTP 1e86b6e9: genera y verifica el código, en memoria, una sola instancia; panel abierto sin `ADMIN_PASSWORD`; lockfile de pnpm.

## Alcance
- IN: identidad (puerto, adaptador, caso de uso, contrato, alta), app (elección de canal), compose/Kong, imagen de la pasarela en Actions, ADR-100, guía, pruebas.
- OUT: segundo factor (R-SEG-10), confirmación de operaciones de dinero, recuperación de clave, servidores, `docs/trabajo/2026-12-25-d1-pases`, archivos de otros agentes (garantia, entregas, notificaciones, grupos).
- Ambigüedades (a confirmar con el dueño):
  1. Por la vía celular **no se pide correo** (uno sin confirmar no sirve para nada y puede ser de otra persona). La cuenta queda sin correo.
  2. Un teléfono que ya tiene cuenta recibe el código igual: llega a su dueño, y así la respuesta es idéntica. El alta posterior cae en el señuelo que ya existe.

## H1 — El celular se confirma en el servidor
**CA:** Dado el interruptor encendido, cuando la persona pide y escribe el código correcto, entonces su alta queda con el teléfono confirmado; con código malo, vencido, usado, de otro teléfono o pasarela caída, no.
**DoD:** compila en local; pruebas de identidad en verde en la CI.
**Estado:** A MEDIAS (ver REPORTE)

### H1.S1 — Puerto, adaptador y casos de uso
**CA:** el adaptador traduce cada respuesta y no escribe teléfono ni código en ningún registro. **DoD:** pruebas del adaptador.
**Estado:** A MEDIAS (ver REPORTE)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Puerto + adaptador con tiempo máximo, cortacircuitos, sin reintento | cada fallo da su resultado | `:servicios:identidad:test` (OpenWaOtp) | HECHO |
| H1.S1.M2 | Interruptor y configuración validada | encendido sin URL o clave no arranca | prueba del constructor | HECHO |
| H1.S1.M3 | Topes, envío y confirmación sobre `token_verificacion` | la concurrencia no pasa los topes | integración en CI | HECHO |
| H1.S1.M4 | Contrato, rutas, alta `WHATSAPP`, Kong | sin confirmación no hay alta | pruebas web e integración en CI | HECHO |

## H2 — La app ofrece elegir
**CA:** encendido: dos opciones; apagado: igual que hoy. **DoD:** `flutter test` de lo tocado.
**Estado:** A MEDIAS (ver REPORTE)

### H2.S1 — Alta
**CA:** como H2. **DoD:** pruebas de widget.
**Estado:** A MEDIAS (ver REPORTE)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Canales desde el servidor | sin respuesta, solo correo | prueba de widget | HECHO |
| H2.S1.M2 | Paso del código por WhatsApp: espera, reenvío, error, «usar correo» | cada estado se ve | pruebas de widget | HECHO |

## H3 — La pasarela se despliega aislada y apagada
**CA:** imagen desde el commit fijado, sin puertos ni dominio, sin base ni Kafka, no root, solo lectura. **DoD:** workflow `Pasarela WhatsApp` en verde.
**Estado:** A MEDIAS (ver REPORTE)

### H3.S1 — Imagen y compose
**CA:** como H3. **DoD:** workflow y `test_generar_compose.py`.
**Estado:** A MEDIAS (ver REPORTE)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Dockerfile + parche + arranque que exige secretos | sin contraseña no arranca | job de la imagen | A MEDIAS: escrito, lo ejecuta el workflow en GitHub (ver REPORTE) |
| H3.S1.M2 | Servicio en el generador de compose con red propia | generador y sus pruebas en verde | salida | HECHO |
| H3.S1.M3 | Dependencias: vulnerabilidades, licencias, scripts de instalación | informe pegado | job | A MEDIAS: escrito, lo ejecuta el workflow en GitHub (ver REPORTE) |
| H3.S1.M4 | Contrato contra la pasarela real (`DEV_MODE=true`) | correcto, límite e inválido | job | A MEDIAS: escrito, lo ejecuta el workflow en GitHub (ver REPORTE) |

## H4 — Queda escrito
**CA:** el dueño puede vincular su número siguiendo la guía. **DoD:** verificadores de bóveda y CI en verde.
**Estado:** A MEDIAS (ver REPORTE)

### H4.S1 — Documentos y PR
**CA:** como H4. **DoD:** CI.
**Estado:** A MEDIAS (ver REPORTE)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | ADR-100, notas en ADR-035/058, PX-7, CU-01 | enmienda explícita | `verificar_boveda.py` | HECHO |
| H4.S1.M2 | Guía de operación | pasos sin secretos | lectura | HECHO |
| H4.S1.M3 | PR en borrador a dev con CI en verde | SHA en verde | `gh api` | A MEDIAS: ver el PR |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Bloqueo del número por WhatsApp (modo no oficial) | No salen códigos | Correo siempre disponible; topes bajos; número dedicado |
| Reinicio de la pasarela | Se pierden los códigos vivos | «Pedí uno nuevo» |
| Sin Docker en la Mac | Integración solo en CI | Dobles declarados (regla 65) |

## Agregado durante el trabajo
- Las tres rutas públicas entraron al gateway (`scripts/generar_gateway.py`) y a los catálogos generados (H1.S1.M4).
- La pasarela quedó en un compose aparte (`despliegue/coolify/whatsapp.yml`), no como perfil del principal: no se verificó que Coolify respete perfiles.
- Cuatro pruebas existentes de la app se ajustaron porque el primer paso ahora consulta los canales (H2.S1.M1).
