> **AVANCE: 4 / 4 — 100,0 %.**

# Reporte — Código por correo para operadores en TEST (D39)

- Fecha: 2026-12-11 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec11-lote22-20261211`
- Peldaño de evidencia alcanzado: `TESTED` (suites de identidad contra Postgres 16 real en verde) para el código; el guion de siembra quedó `VERIFIED` contra un Postgres local. **No `VERIFIED` de punta a punta en TEST**: falta ejercitarlo en el servidor (ver No cubierto).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Interruptor `aportaya.identidad.operador.factor-por-correo` (apagado por omisión); con él encendido el operador con correo verificado y sin TOTP recibe AP-CU04-10 y entra con el código del correo; con TOTP sigue TOTP; sin correo verificado AP-CU04-06; apagado igual que hoy | `./gradlew :servicios:identidad:integrationTest` | PASS · `evidencia/identidad-suites.txt` |
| H1.S1.M2 | Step-up de operador (`CU04StepUp`, desafío `CORREO`) admitido con el interruptor encendido; apagado sigue 4.6 | ídem (`CU04FactorPorCorreoDeOperadorTest`, 10 pruebas) | PASS |
| H1.S1.M3 | Variable `IDENTIDAD_FACTOR_CORREO_OPERADOR` con `:-false` (opcional) en `scripts/generar_compose.py`, compose regenerado; D39 en `DECISIONES.md`; sección y pasos previos en `despliegue/TEST.md` | `python3 scripts/generar_compose.py --coolify` | PASS · sin diff al repetir |
| H1.S1.M4 | `despliegue/ensayos/sembrar_operador_test.sh`: 1.ª corrida crea, 2.ª «cambios: 0», `--estado`, `--retirar` y re-siembra; aborta con perfil distinto de `local` | corrida doble contra Postgres 16 local | PASS · `evidencia/sembrar_operador_corridas.txt` |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Carga de `IDENTIDAD_FACTOR_CORREO_OPERADOR=true`, aplicación del esquema y siembra en TEST | TODO (acción de Pablo, fuera del código) | Pasos 1–3 de `despliegue/TEST.md` § «Operador de TEST con código por correo» |

## Evidencia
- Tres niveles (regla 65), contra Postgres real, envío de correo con doble `CorreoEnMemoria`:
  correcto (ingreso por correo + step-up por correo), límite (con TOTP sigue TOTP; sin correo verificado AP-CU04-06; participante sin cambio),
  inválido (apagado = hoy, AP-CU04-06 en ingreso y 4.6 en step-up; código equivocado AP-CU04-04; la **base** rechaza R-SEG-10 sin la declaración de TEST).
- Producción: `ConfiguracionDeFactorPorCorreoDeOperadorTest` — con `production`, `production,local`, `PRODUCTION,local`, `prod` o sin perfil el interruptor queda apagado aunque la variable sea `true`.
- Suites de identidad en verde (`evidencia/identidad-suites.txt`): test 235, webTest 219, integrationTest 439, 0 fallos; `testBarrido` y `spotlessCheck` verdes.
- Gates: `verificar_criterios.py` (sin divergencias), `verificar_matriz_negativa.py` (huecos=0), `verificar_boveda.py` (TODO OK), `catalogo_de_datos.py --escribir`, `generar_catalogo_operaciones.py`, `generar_postman.py`, `generar_gateway.py --verificar` (exit 0).
- Hallazgo del propio test: la primera versión de la excepción en el trigger fallaba **abierta** (`NULL = 'si'` no levanta); se corrigió con `COALESCE` y el test «la BASE rechaza sin la declaración» lo cubre.
- Seguridad (regla 90.6): amenaza = que un operador de producción entre sin TOTP. Control: interruptor apagado por omisión + lista blanca de perfiles (`ConfiguracionDeFactorPorCorreoDeOperador`) + la base solo cede con `set_config('aportaya.factor_correo_operador','si',true)` en la misma transacción **y** un token `VERIFICACION_CORREO` consumido (`docs/Restricciones.md`, `fn_seg_sesion_operador_exige_mfa`). Riesgo residual abajo.

## No cubierto
- Ingreso real contra el servicio desplegado en TEST con el correo de Pablo y envío real por Gmail: no se ejercitó (el correo es un doble en las pruebas).
- La huella HMAC del correo que calcula el guion se comparó con `ProteccionDeVerificacionCorreo` por lectura de código y con la lógica de las pruebas, no con un ingreso real del usuario sembrado.
- Aplicación de la función modificada sobre la base de TEST (solo se aplicó a Postgres local).
- Evidencia de deriva ORM/jOOQ: no cambió ninguna tabla ni columna; solo el cuerpo de una función.

## Desvíos del plan
- La base impedía abrir sesión al operador sin TOTP (R-SEG-10); no estaba en el pedido, pero sin tocarla el ingreso nunca abría sesión. Se modificó la función en la fuente de verdad (`docs/Restricciones.md`) y se regeneró `restricciones.sql`.
- El guion pone una fecha de nacimiento sintética (`1990-01-01`) y un teléfono sintético (`+59170009104`): el modelo los exige (R-SEG-18, NOT NULL). Los datos de la persona (correo, nombres, clave) salen de un archivo fuera del repo.

## Riesgos residuales y deuda
- La excepción en la base depende de que la aplicación declare el `set_config`; con el interruptor apagado (producción) nadie lo hace, pero un acceso directo a la base con permiso de escritura podría declararlo. Es el mismo nivel de confianza que ya tiene la base hacia su rol de servicio.
- Si D39 no se confirma, revertir = apagar la variable; el cuerpo de la función queda compatible.

## Decisiones y ambigüedades
- D39 (supuesto a confirmar con Pablo): código por correo para operadores, solo en TEST, interruptor apagado por omisión; producción sigue con TOTP.
