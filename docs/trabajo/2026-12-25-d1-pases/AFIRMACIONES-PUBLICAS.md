# Qué promete el sitio público y qué lo respalda

Cubre la landing (`landing/index.html`) y el sitio (`apps/web`). Lo que no tenía respaldo se sacó o se corrigió en #1039. Condición 61.

## Lo que queda publicado

| Tema | Qué dice | Respaldo |
|---|---|---|
| Orden | Cobra primero la mejor calificación; sin historial, un sorteo comprobable | ADR-059; `CU137AsignarOrdenPorCalificacion`; `DesempateSorteado` |
| Orden | Queda fijo cuando el grupo arranca, y cada uno ve solo su puntaje | ADR-059; `miCalificacion` en `openapi/grupos.yaml` |
| Plata | Recibís el fondo completo; la comisión va aparte | ADR-051 (D-04); `CU22EntregarPozoCompleto` |
| Plata | Si alguien no paga, la entrega espera y AportaYa no pone la plata | `CU22EntregarPozoCompleto`; auditoría de A1, G6 |
| Plata | Recargás con QR; no hay efectivo | ADR-039; `CU10RecargarSaldo` |
| Plata | Retirás a tu cuenta bancaria cuando quieras | CU-11 |
| Plata | Para retirar te piden un código | #1036. **Todavía no está en `dev`** |
| Plata | Si lo guardado no alcanza, no salen retiros nuevos | `CU11InstruirRetiro` (`AP-CU11-06`); `CU50ConciliarCustodia` |
| Plata | Nada se borra: se corrige con el movimiento inverso | `sql/35_append_only/append_only.sql` |
| Costos | La comisión se muestra antes de confirmar, y el organizador no cobra | `CU30CotizarComision`; ADR-051; RN-18 |
| Costos | Si una tarifa sube, se avisa antes | `CU34PublicarTarifario` |
| Plazos | Reclamos: 5 días hábiles, con prórroga hasta 10 | `servicios/cumplimiento/src/main/resources/application.yml`; `CU52AtenderReclamo` |
| Plazos | El plazo del descargo no se acorta después de notificar | `PlazoDeDescargo` |
| Garantías | Descargo, decisión motivada y apelación por otra persona | `CU25DeclararIncumplimiento`; `ApelacionDelDescargo` |
| Garantías | Los períodos sellados se pueden comprobar | `CadenaDeBloques`; `CU72SellarAlRecaudarseElPeriodo` |
| Avisos | Recordatorio en la app o por correo | `RecordatoriosDeAportes`; plantillas `APORTE_POR_VENCER_*` |
| Norma | «Diseñado contra» ASFI, UIF, BCB, SIN e ISO | `docs/Cumplimiento.md` |
| Licencia | Todavía sin autorización de la ASFI | `docs/Cumplimiento.md`; aviso que ya traía la landing |

## Lo que se sacó

| Decía | Por qué |
|---|---|
| Un fondo de garantía cubre a quien no paga | Está apagado (`MODELO_A_HABILITADO=false`) |
| El orden se sortea; cada participante suma su azar | ADR-059 lo reemplazó, y hoy la semilla usa solo la foto del grupo |
| Efectivo y puntos de atención | ADR-039 |
| Recarga por transferencia | No confirmé que la app la ofrezca |
| Avisos por WhatsApp | ADR-035: salió del producto |
| «Solicitud de licencia en trámite ante la ASFI» | No hay constancia en el repositorio |
| El encaje y la historia se revisan todos los días | No encontré un proceso diario que lo haga |
| Una porción del dinero se guarda como encaje | Tiene que ser el total, no una porción |
| Segundo factor para entrar y para toda operación | Un cliente entra solo con su clave |
| Respaldo cifrado a un punto en el tiempo, ya ensayado | ADR-013 lo decide, pero no está montado en `despliegue/` |
| El plazo del descargo es en días hábiles | Son 5 días corridos (`P5D`) |
| El sistema cierra cada período | A1 comprobó que hoy no se cierran (G5) |
| Los criterios del puntaje están publicados, y lo viejo prescribe | No lo encontré en el código |
| Una nota técnica interna en la página legal | No era para el público |

## Para confirmar con el usuario

- **¿Hay una solicitud presentada ante la ASFI?** El sitio lo afirmaba desde septiembre. Si es cierto y hay constancia, se vuelve a poner.
- El descargo son 5 días corridos. Si la intención era días hábiles, lo que está mal es el código.
