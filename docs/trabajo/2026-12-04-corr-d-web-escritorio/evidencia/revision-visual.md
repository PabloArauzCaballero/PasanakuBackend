# Revisión visual — web de escritorio, ciclo central (H4.S1.M1)

Capturas: `flutter test test/capturas/escritorio --update-goldens --dart-define=FASE=despues`
→ `evidencia/capturas/despues/<pantalla>__<ancho>__<tema>.png` (42: 7 pantallas × 1280/1440/768 ×
claro/oscuro; no versionadas). Test de widget con la app real, el enrutador real y la app envuelta como en
la web (`ComoEnUnTelefono(esWeb: true, sinMarco: shellALaVista)` + `EscritorioHabilitado`). Datos: ejemplos
`ok` de los contratos OpenAPI (sintéticos). **No es un navegador real.**

## Miradas (herramienta Read)

| Captura | Qué se ve |
|---|---|
| `inicio__1280__claro`, `inicio__1440__oscuro` | Menú lateral fijo (Tu plata · Tus grupos · Tu cuenta, cada entrada con ícono, «Billetera» encendida). Dos columnas: saldo, acciones, retenido y «Tus pasanakus» a la izquierda; «Movimientos» como tabla Fecha/Concepto/Sentido/Importe a la derecha, con «Ver extracto». |
| `grupo__1280__claro`, `grupo__1440__oscuro` | «Pagar mi cuota», resumen, firma y botones en la columna izquierda; orden de cobro e integrantes a la derecha. |
| `mis-grupos__1280__claro`, `mis-grupos__1440__oscuro` | Tarjetas en grilla (mínimo 380 px por tarjeta); acciones (organizar, unirse) en la columna principal, no a todo el ancho. |
| `perfil__1440__claro`, `cobrar__1440__claro`, `aportar__1280__oscuro`, `extracto__1440__oscuro` | Columna de lectura centrada de 720 px: formularios y lecturas no se estiran. |
| `inicio__768__oscuro`, `cobrar__768__claro` | Tablet: el marco de teléfono y la barra inferior de siempre (AD2). |

## Rúbrica `ui-quality-review`

| # | Dimensión | Puntaje | Nota |
|---|---|---|---|
| 1 | Jerarquía | 2 | Un primario por vista (el de la pantalla); el menú no compite: superficie neutra, entrada activa en `brandBg`. |
| 2 | Alineación y grilla | 2 | Contenido alineado a la izquierda del área, columnas 5/6 y 6/5 con hueco `s6`. |
| 3 | Espaciado | 2 | Solo `Espacio.*`; aire lateral `s4` agregado tras la primera pasada (el título quedaba pegado al menú). |
| 4 | Consistencia con el sistema | 2 | Tokens y piezas existentes (`Marca`, `PalabraDeMarca`, `Panel`, `Monto`, `TituloDeSeccion`); ningún color ni duración literal. |
| 5 | Contraste / accesibilidad | 2 | Roles `text2/text3/brandTexto` del tema; el sentido del movimiento va con palabra e ícono; foco con anillo `Borde.foco` en `brand`; entrada activa anunciada como seleccionada. |
| 6 | Densidad | 1 | Con los datos del contrato (un grupo, un movimiento) las pantallas quedan con mucho vacío abajo; con datos reales hay que mirarlo en la web. |
| 7 | Estados | 2 | Carga, vacío y error siguen siendo los de cada pantalla (no se tocaron); la tabla vive dentro del mismo `when`. |
| 8 | Pulido | 1 | Ver hallazgos. |

**VEREDICTO: APROBADA CON NITS** · 14/16 (bloqueantes 1, 4, 5, 7 = 2/2/2/2).

## Hallazgos

- [Menor] Pantallas interiores abiertas desde el menú con `go` (aportar, cobrar, extracto) no muestran «volver»: no hay a dónde volver dentro de la rama. En escritorio el menú cumple ese papel. A mirar en la web.
- [Menor] La guía de primeros pasos dice «la barra de abajo» (`pantallas/soporte/catalogo/primeros_pasos.dart`); en escritorio el ancla `shell.pestanas` señala el menú lateral, pero el texto no cambió (fuera de alcance: build siguiente).
- [Menor] En el detalle del grupo hay cinco botones apilados en la columna izquierda; en escritorio podrían ir en fila. No se tocó para no reescribir `seccion_del_grupo.dart` (CORR-C).
- [Nit] Botones primarios de los formularios a 720 px de ancho; correcto para la columna, se puede afinar con un ancho de acción.

## No cubierto

- Navegador real (Chrome/Safari): hover y foco reales, scroll con rueda, cambio de tamaño de la ventana en vivo cruzando 1024 px, zoom de texto 200 %.
- Estados vacío, error y cargando en escritorio: no se capturaron (solo `datos`).
- Pantallas fuera del ciclo central dentro del shell (transferir, retirar, recargar, escanear, ayuda, dispositivos): van en columna de lectura, sin captura.
