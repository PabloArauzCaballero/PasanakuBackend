> **AVANCE: 11 / 11 — 100 %.** 2026-12-30: H1.S3.M3 cerrada con E17 y E1 reales ([salida](evidencia/H1.S3.M3-suspension-real.txt)). Lo de abajo es del corte del doble.

# Reporte — La pantalla de una cuenta suspendida (E4, condición 70)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h6`, sobre la unión de #1065
- Peldaño: `TESTED` contra un doble. **No cierra**: falta el recorrido con E17 y E1 reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 y M2 | Una sesión limitada llega siempre a esta pantalla; una ruta nueva cae ahí sola | `flutter test test/cuenta_suspendida` | PASS, 13 |
| H1.S2.M1 | Sin expediente se ve siempre lo mismo, letra por letra, en cinco respuestas distintas del servidor | ídem | PASS |
| H1.S2.M2 | Motivo permitido, fecha límite y qué sigue en cada estado | ídem | PASS |
| H1.S2.M3 | Responder y apelar; un corte conserva el texto y reintentar usa la misma clave | ídem | PASS |
| H1.S2.M4 | Las cuotas se ofrecen solo si el servidor las abre | ídem | PASS |
| H1.S2.M5 | Una cuota con el pago en proceso ofrece «Ver cómo va»; en la cuota no se puede pagar otra vez (2026-12-27) | ídem | PASS |
| H1.S2.M6 | Soporte se ofrece solo si el servidor lo abre; abierto, lee y contesta, sin foto, cierre ni reclamo (2026-12-27) | ídem | PASS |
| H1.S3.M1 | Mirada en 360, 768 y 1280 px, claro y oscuro; 320 px con la letra al doble | capturas, 30 | PASS |
| H1.S3.M2 | Recorrido contra el doble en tres niveles: correcto, límite e inválido | `flutter test test/cuenta_suspendida` | PASS, 13, contra un doble |

Regresión de la app: front 2134, goldens 492, accesibilidad 32, lint y analyze sin observaciones.

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S3.M3 | TODO | Que E17 publique `GET /identidad/medidas-cuenta/mia` y que E1 -h21 esté en la unión |

## Evidencia
- Capturas: en el contenedor, sin versionar. Se publican como adjunto del PR.

## No cubierto
- E2 recorrió ver y pagar la cuota suspendido contra E1 real (09f905530), sin esta pantalla: un solo débito. Falta repetirlo con ella.
- Nada contra servicios reales. El doble usa los campos acordados con E17; `descargoPresentado` lo propongo yo y falta que lo acepte.
- La pantalla de aportar (E2) con una cuenta suspendida: si el QR está cerrado, muestra el texto de AP-SEG-02.
- Lector de pantalla y teléfono real.

## Desvíos del plan
- El formulario del caso por mora se partió para usarlo en las dos pantallas; su comportamiento no cambia (sus pruebas pasan igual).

## Riesgos residuales
- La lista de rutas abiertas vive en la app y en cada servicio. Si un servicio abre otra, la app no la usa hasta sumarla; al revés, se ve el texto de AP-SEG-02.

## Decisiones y ambigüedades
- Una causal que la app no conoce no se nombra. A confirmar con E17 los textos de las cuatro.
- El canal de ayuda ya está en la app, pero no se ve: el interruptor del servidor va apagado (CU-134 A-4).
- Si una cuenta suspendida puede pagar lo decide el usuario; no cambia la pantalla.
