> **AVANCE: 30 / 31 — 96,8 %.** Al 2026-12-30; ver «Cierre del 2026-12-30».

# Reporte — Autenticador del backoffice y usuarios por correo (E12)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e12-autenticador-20261225` (incluye `dev` y #970)
- Peldaño: `VERIFIED` contra un Gmail falso local. reemplaza a #988, que R4 aprobó en `f1b6ce609`: mismo contenido en un
  solo commit, con `dev` (#982) integrado. Sin fusionar.

Un operador invitado define su clave, activa Google Authenticator, guarda sus códigos de respaldo y entra. Si ya tenía clave y
nunca activó un autenticador, lo activa desde el ingreso. Qué cargar y en qué orden:
[`docs/operacion/ingreso-al-backoffice.md`](../../operacion/ingreso-al-backoffice.md).

**Ojo:** los avisos de seguridad al dueño se emiten, pero hoy **no llegan por correo** (ver Pendiente).

## Cierre del 2026-12-30

### A medias
| ID | Qué anda | Qué no anda y qué falta | Dónde quedó |
|---|---|---|---|
| H6.S1.M7 | El canal de correo se registra y el aviso obligatorio de seguridad llega a un doble local de Gmail | No hay correo real recibido: falta el envío con la cuenta real y mirar la casilla | `../2026-12-25-e13-roles-segregacion/evidencia/h3-h4-correo-recorrido.txt` |

Con esto, la fila H6.S1.M7 de «Pendiente» (BLOQUEADO) quedó vieja: el canal ya se registra.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Clave y código del correo dan un permiso de 10 minutos y un uso; no abre sesión ni reemplaza un autenticador | `integrationTest` · `CU194SesionDeEnrolamientoTest` | PASS, 8 pruebas · `evidencia/identidad.txt` |
| H1.S1.M4 | Ninguna ruta protegida de identidad acepta el permiso | `ArranquePermisoDeEnrolamientoTest` y recorrido real | PASS: 401 con permiso donde la sesión recibe 200 |
| H1.S1.M5 | Un superadministrador invitado entra con clave, correo y autenticador | `CU197InvitacionTest` y recorrido real | PASS |
| H1.S2.M1 | Activación desde la pantalla de ingreso | `test:front`, Playwright y recorrido real | PASS |
| H2.S1.M1–M5 | Diez códigos de un uso, solo para entrar; en la base, solo hash; dos usos a la vez, entra uno; con uno no se cambia el autenticador | `CU195CodigosDeRespaldoTest` y pantallas | PASS, 6 pruebas |
| H3.S1.M1–M4 | Aprobar cierra sesiones; el dueño cancela entrando; clave y autenticador no se encadenan; tras el cambio, 24 h sin firmar | `CU196RecuperacionTest`, `CU194SesionDeEnrolamientoTest` | PASS |
| H4.S1.M1–M5 | `URL_BACKOFFICE` obligatoria; estado real del envío; reenvío con límite | `UrlDelBackofficeTest`, `CU197InvitacionTest`, `InvitacionDeOperadorWebTest` | PASS |
| H5.S1.M1–M4 | Una persona por rol, sin duplicar ni reenviar, sin contraseñas | `ListaDeSiembraTest`, `CU197SiembraTest` y recorrido real | PASS: 35 roles, 35 correos, 0 repetidos |
| H6.S1.M4 | Capturas en móvil, tablet y escritorio, en claro y oscuro, miradas y publicadas por el CI | artifact de la corrida de #993 | PASS |
| H6.S1.M1–M3, M5, M6 | ADR-092, CU-194 a 197, guía, regresión y recorrido real | `evidencia/gates.txt`, `identidad.txt`, `recorrido-real.txt` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H6.S1.M7 · El aviso llega al correo | BLOQUEADO | `notificaciones` suprimió los avisos: «El CORREO del destinatario no esta verificado». En `dev` ningún código de producción escribe `canal_vinculado` para CORREO; solo los datos de desarrollo. Afecta a todos los avisos por correo, no solo a estos. Hay que decidir quién lo registra |
| Revisión de R4 y fusión del PR | TODO | R4 |

## Evidencia
```text
test: 267 · webTest: 234 · contractTest: 22 · testBarrido: 3 · integrationTest: 482 — 0 fallos, 0 omitidas
backoffice: 1829 pruebas · accesibilidad: 107 · Playwright: 14 — 0 fallos
siembra: {CORREO_NO_SALIO=35} → {REINTENTADO=35} → {YA_EXISTIA=35}
```
- Seguridad (regla 90.6). **Amenazas:** clave robada, correo tomado, hoja de códigos encontrada, recuperación usada como
  atajo. **Controles:** `CU194AccesoDeOperador`, `CodigosDeRespaldo`, `RecuperacionesDeAcceso`. **Pruebas negativas:** CU-194 a
  CU-196. **Riesgo residual:** más abajo.
- Artifact de capturas: `backoffice-capturas-058a72ac7851e9a46dd76263f709ec9c6b98dff3` — [corrida de #993](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/51721097925).

## No cubierto
- **Gmail real y el servidor de TEST.** El recorrido usó un doble; ningún correo real salió.
- Un teléfono real con Google Authenticator. Los códigos los calculó un programa según RFC 6238.
- El recorrido real usó Kafka solo en su último tramo; los demás servicios no estaban levantados.
- La integración corre como dueño de la base. Las piezas de la siembra corren como `svc_identidad` en sus pruebas, y el
  recorrido real completo también. La suite entera con ese rol da 59 fallos por sus datos de prueba, los mismos que en el
  commit de partida.

## Desvíos del plan
- Al integrar `dev` (#989 y #990), la siembra de operadores pasó de un hilo virtual a uno de plataforma, como exige ADR-076.
  Después se integraron #1037 (E1) y #1043 (E15); `identidad.yaml` pasó a 2.8.0 porque la 2.7.0 la usa #1037.
  Identidad completa sobre el árbol integrado (d421a8a2c): 1026 pruebas, 0 fallos.
- **Revisión de R4 (P1-1).** La primera versión dejaba cambiar el autenticador con un código de respaldo: quien tuviera la clave y
  la hoja ponía su teléfono y firmaba en el acto. Ahora el respaldo solo sirve para entrar y el cambio pasa por otra persona.
- **Condición de R4.** Prueba de la espera de 24 horas con sesión `OPERADOR`; sin #982 esa prueba falla.
- **Revisión de R4 (P2-1).** Con la clave recuperada hace menos de 72 horas no se puede activar el primer autenticador.
- `CORREO_NO_SALIO` en el resumen de la siembra: sin eso, un rechazo de Gmail figuraba como invitación hecha.
- Rol `OPERADOR` agregado a las rutas del propio autenticador, cierre de sesión y cambio de clave: esos operadores no podían usarlas.
- Tres pruebas anteriores cambiaron lo que esperan, porque cambió el requisito: dos esperaban el callejón (`AP-CU04-06`) y una,
  el enlace en `EMITIDO` en vez de `ENVIADO`.
- El recorrido real encontró un defecto que las pruebas no veían: la política nueva empezaba a regir unas horas después de
  sembrarla, y el primer ingreso daba 500. Corregido en el seeder.

## Riesgos residuales
- Cambiar `INVITACIONES_CLAVE` anula los códigos de respaldo y los enlaces vivos.
- Si queda una sola persona con permiso de aprobar y pierde todo, nadie puede aprobarle: conviene tener dos.
- Con todos los alias en una casilla, quien entra a esa casilla recibe las invitaciones de todos los roles. Sirve para prueba.
- Reenviar una invitación pide permiso, pero no segundo factor en el momento.
- Al fallar Kafka, la plataforma escribe en el registro el contenido del evento. Es anterior a este trabajo; no se tocó.

## Decisiones y ambigüedades
A confirmar con Pablo, todas en ADR-092 (estado: propuesta):
1. Los códigos de respaldo sirven solo para entrar.
2. La siembra no corre con perfil productivo.
3. La activación desde el ingreso vale solo si la cuenta nunca tuvo un autenticador.
4. 72 horas entre recuperar la clave y recuperar el autenticador.
5. En TEST hay que poner `IDENTIDAD_FACTOR_CORREO_OPERADOR=false` (hoy, D39, en `true`) para que se pida el autenticador.
