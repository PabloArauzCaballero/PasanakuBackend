> **AVANCE: 9 / 13 — 69,2 %.**

# Reporte — Código del celular por WhatsApp (OpenWA-OTP)

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-otp-whatsapp-20270101`
- Peldaño: identidad y app `TESTED` contra dobles declarados; pasarela, imagen y despliegue `WRITTEN`. **Nada se verificó con un mensaje real.**
- Lo que falta de la CI se ve en el PR; este archivo se escribió antes de que corriera.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Adaptador traduce cada respuesta; sin reintento; nada de teléfono ni código en registros | `:servicios:identidad:test` | 394 pruebas, 0 fallas |
| H1.S1.M2 | Encendido sin URL o clave no arranca | `test --tests *ConfiguracionDeWhatsAppTest` | 7 pruebas, 0 fallas |
| H1.S1.M3 | Topes, envíos e intentos concurrentes | `integrationTest --tests *CU01VerificacionCelularTest` (Postgres temporal local) | 11, 0 fallas |
| H1.S1.M4 | Rutas, contrato, alta `WHATSAPP`, gateway | `:servicios:identidad:webTest`, `test_generar_gateway.py` | 318 y 44, 0 fallas |
| H2.S1.M1 | Sin respuesta o apagado: solo correo | `flutter test …/alta_por_whatsapp_test.dart registro_por_whatsapp_test.dart` | 6, 0 fallas |
| H2.S1.M2 | Espera, reenvío, error, caída y «usar correo» | ídem | ídem |
| H3.S1.M2 | Compose con red propia | `test_generar_compose.py`, `verificar_limites_compose.py` | 33, 0 fallas; límites OK |
| H4.S1.M1 | ADR-100 y notas | `verificar_boveda.py`, `verificar_criterios.py` | sin fallas |
| H4.S1.M2 | Guía `docs/operacion/whatsapp-otp.md` | lectura | sin secretos ni números |

Controles que fallan sin ellos: quitando a la vez el candado, la precondición de intentos, la devolución del intento, el tope
por red, el rechazo de correo y el interruptor, fallaron 8 de las 11 pruebas de `CU01VerificacionCelularTest` (corrida
manual; no se mutó cada control por separado).

## A medias
### H3.S1.M1, M3 y M4 — Imagen, dependencias y contrato
- Qué anda: Dockerfile, parche, `entrada.mjs`, `contrato.py` y el workflow están escritos.
- Qué no anda: nunca se ejecutaron (en la Mac no se instala ni se corre la pasarela).
- Qué falta exactamente: la corrida en verde de «Pasarela WhatsApp» en el PR, con su informe de dependencias.
- Dónde quedó: `despliegue/openwa/`, `.github/workflows/pasarela-whatsapp.yml`.

### H4.S1.M3 — PR con la CI en verde
- Qué anda: las comprobaciones locales de arriba.
- Qué no anda: la CI de GitHub todavía no corrió al escribir esto.
- Qué falta exactamente: abrir el PR en borrador y esperar sus trabajos.
- Dónde quedó: la rama de arriba.

## Pendiente
Ninguna.

## Evidencia
```text
./gradlew spotlessCheck                                                          rc=0
./gradlew check -x test -x jacocoTestCoverageVerification -x jacocoTestReport    check rc=0
./gradlew :servicios:identidad:test :servicios:identidad:webTest                 rc=0 (394 y 318)
bash scripts/test_front.sh                                                       +2921 -16
  las 16 fallan igual con apps/movil/lib de origin/dev 50f226ccc0 (goldens y visuales en la Mac)
flutter analyze                                                                  No issues found
verificar_frontend.py movil                                                      TODO OK
verificar_seguridad.py                                                           0 bloquean, 49 avisos
```

## No cubierto
- Envío real y confirmación de un código real (necesita el número del dueño).
- El contrato no puede probar la confirmación correcta: la pasarela no entrega el código ni en `DEV_MODE`.
- `integrationTest` con Testcontainers: en la Mac se corrió contra un Postgres temporal, cambiando la base de prueba sin commitear.
- Capturas de la pantalla nueva (tres anchos, dos temas) y goldens.
- Que Coolify cree la red `aportaya-whatsapp` y resuelva `whatsapp` entre las dos aplicaciones.
- La cookie `Secure` del panel sobre `http://localhost` por el túnel.
- `scripts/test_entradas_de_pruebas.py` (se detuvo para no correr dos Gradle a la vez).

## Desvíos del plan
- La pasarela va en un compose aparte, no en un perfil del principal.
- Cuatro pruebas existentes se ajustaron porque el primer paso ahora pide los canales: `repetir_contrasena` exceptúa esa
  consulta de «no se pidió nada»; `estructura_del_alta` y `proteccion_alta_ingreso` le dan un cuadro para terminar.

## Riesgos residuales
- WhatsApp puede bloquear el número (modo no oficial). Proyecto de pocos días, un solo autor, commit fijado.
- Cualquiera puede provocar un mensaje a un `+591` ajeno; lo frenan los topes (10 por red por hora, 30 en total cada 15 min).
- Los códigos viven en la memoria de la pasarela: un reinicio los pierde.
- `auth_info` es la sesión del número: quien la copie escribe desde él.
- La pasarela sale a internet (WhatsApp, GitHub) y su red no lo restringe.

## Decisiones y ambigüedades (confirma el dueño)
1. Por celular no se pide correo: la cuenta no puede recuperar la clave sola, recibir códigos de dinero por correo ni
   retomar un alta cortada. Recomendación: dejar agregar y confirmar el correo desde el perfil.
2. La recuperación de clave no se tocó. Por WhatsApp haría falta decidirlo en un ADR que enmiende el 099.
3. Un número con cuenta recibe el código igual (respuesta idéntica).
