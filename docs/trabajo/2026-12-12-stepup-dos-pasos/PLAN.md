# PLAN — Segundo factor en dos pasos en el backoffice (2026-12-12)

## Encuadre
**Resultado observable.** Una operadora sin autenticador, que recibe el segundo factor por correo (D39 en TEST),
puede crear un usuario interno, registrar, rotar o revocar una cuenta de servicio y hacer cualquier otro acto de
gobierno (`ap-dialogo-de-acto`). Al abrirse el diálogo ve de dónde sale el código: «te enviamos un código a tu
correo» o «tu aplicación de autenticación».

**Kill-test.** Abrir «Nuevo usuario interno» con el super admin de TEST, escribir el código que llega al correo y
confirmar. Hoy siempre falla con «Ese código no sirve».

## Hechos (con ruta)
- El front abría el desafío y lo verificaba en el MISMO clic, con un código escrito antes de que existiera:
  `apps/backoffice/src/app/rutas/sistemas/dominio/paso-de-seguridad-v2.ts:142-148`. Además mandaba siempre `tipo: 'TOTP'`.
- Identidad resuelve el factor al abrir. Si es CORREO, manda en ese momento un código nuevo
  (`CU04StepUp.java:166-186`) e invalida los anteriores (`CodigosDeDesafioEnBase.java:77-86`).
- El desafío se gasta en el primer intento, acierte o no (`CU04StepUp.verificar`). Dura 5 minutos.
- `SalidaDesafioDeStepUp.tipoDeFactor` existe desde identidad.yaml 2.2.0. Ninguna pantalla del backoffice lo leía.
- El super admin de TEST se sembró sin TOTP y con correo (`despliegue/TEST.md:133-149`).

## Alcance
**Dentro.**
- `dominio/desafio-en-curso.ts` (nuevo): el desafío en dos pasos.
- `compartido/dialogo-de-acto.ts`: abre el desafío al abrirse, muestra la etiqueta según el factor, permite reenviar
  y manda uno nuevo si un código de correo falla.
- Pruebas del diálogo, partidas en archivos de 200 líneas o menos.

**Fuera (anotado, va en otro PR).**
- `FirmaAtada` (actos de dinero) sigue con `obtenerEvidenciaAtada` de un solo paso.
- Recuperaciones de acceso no manda `evidenciaMfa` (catálogo 3.9).
- Enrolamiento del TOTP con QR al primer ingreso y `URL_BACKOFFICE` (catálogo 3.3 y 3.4).

## Microtareas
| # | Microtarea | DoD | Estado |
|---|---|---|---|
| M1 | `DesafioEnCurso`: abrir / evidencia / descartar | spec del diálogo en verde | EN CURSO |
| M2 | Diálogo: abrir al entrar, etiqueta por factor, reenviar, reabrir tras un fallo con correo | spec del diálogo (TOTP y correo) en verde | EN CURSO |
| M3 | typecheck + lint + `verificar_frontend.py backoffice` | salidas pegadas en el REPORTE | PENDIENTE |
