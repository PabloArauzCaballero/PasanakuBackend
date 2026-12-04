# Revisión visual — CORR-D2

Comando: `flutter test test/capturas/escritorio_resto --update-goldens` → `00:23 +104: All tests passed!`
(12 pantallas × 1280/1440/768/412 × claro/oscuro = 96, más carga/vacío/error/sin-permiso de `unirse` y
`verificacion-de-sesion` a 1280 claro = 8). PNG en `evidencia/capturas/` (no versionados, `.gitignore`).
Cada test exige además «sin excepción».

## Miradas (abiertas una por una)
| Captura | Qué se ve | Veredicto |
|---|---|---|
| `ingreso__1280__claro` | columna de 480 centrada sobre `surface2`, bordes finos; banda de marca arriba; formulario y pie como en el celular; sin menú, sin marco | PASS |
| `portada__1440__oscuro` | idem en oscuro; garantías y botones a ancho de columna (no cruzan la pantalla) | PASS |
| `registro__1280__oscuro` | alta en la columna; contraste correcto en oscuro | PASS |
| `unirse__1280__oscuro` y `estados/unirse__error__1280__claro` | invitación en columna, botón apagado con su motivo debajo | PASS (ver nota 1) |
| `escanear__1280__claro` | menú lateral con «Escanear invitación» encendido (antes, al elegirla, el menú desaparecía); visor y «¿No podés escanear?» en lectura de 720 | PASS |
| `verificar-identidad__1440__oscuro` | menú con «Perfil» encendido; verificación en lectura | PASS |
| `estados/verificacion-de-sesion__error__1280__claro` | menú + error accionable («Volver a intentar») | PASS |
| `ingreso__768__claro` | tablet: el marco de teléfono de siempre (AD2) | PASS |
| `contrato__412__oscuro` | celular: igual que hoy | PASS |

## Rúbrica `ui-quality-review` (lo que cambia este trabajo)
Jerarquía y composición: OK (una columna, foco en el formulario) · Ancho de lectura: OK (480 / 720) ·
Tokens: OK (`surface2`, `border`, `Borde.fino`; sin literales) · Claro/oscuro: OK · Navegación: OK
(menú donde hay sesión, sin menú en entrada) · Responsive: OK (412 y 768 sin cambios).

## Notas
1. `unirse` muestra los nombres de campo del ejemplo del contrato («nombre», «montoAporte moneda») y su
   estado `error` se ve igual que `datos`: es el adaptador de capturas con sesión anónima, no este cambio
   (el contenido es idéntico al de 412). Queda en «No cubierto».
2. El indicador de foco no se capturó; el test «a11y» comprueba que Tab cae en un control dentro de la
   columna. Se ve en navegador real.
