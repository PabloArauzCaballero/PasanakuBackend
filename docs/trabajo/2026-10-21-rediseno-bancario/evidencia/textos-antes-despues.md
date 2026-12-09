# Barrido de microcopy (H7.S1.M1) — 2026-12-08

**Estado: A MEDIAS.** Hay barrido y hay tabla; **no hay una mejora aplicada por pantalla**, porque lo que el barrido
encontró es de dos clases y ninguna se puede cerrar sin una persona: (a) copy que exige saber qué hace el negocio
(`DECISION_REQUIRED`) y (b) copy que ya cumple la guía de voz (`voz.md`) y no hay nada que mejorar.

## Qué se barrió
- 1070 textos estáticos en 32 archivos `textos*.dart` de `apps/movil/lib/pantallas`, más los `Text(` con literal en 151 archivos.
- 69 códigos de error del catálogo (`lib/dominio/errores*.dart`), ya auditados en `h7-s1-m2-errores-crudos.txt`.
- Patrones prohibidos por `voz.md` §3 y la tabla «Decimos / no decimos»:
  `git grep -n -E "(¡|Felicitaciones|[Gg]anaste|[Pp]remio|Ocurrió un error|Por favor|Ingrese|Eliminar|Enviar solicitud|Error [0-9]|Network error|Fondear)"`
  sobre `apps/movil/lib/pantallas` y `packages/diseno_flutter/lib`.

## Resultado del barrido de patrones (6 coincidencias, ninguna es una violación de dinero)
| Dónde | Texto | Veredicto |
|---|---|---|
| `alianzas/textos_de_mis_compras.dart:16` | «Ya la calificaste. ¡Gracias!» | Cumple: la exclamación es de cortesía, no de un estado de dinero |
| `identidad/textos_de_captura.dart:69` | «¡Foto tomada!» | Cumple por la misma razón; se puede sacar la exclamación, no es necesario |
| `identidad/textos_de_captura.dart:71` | «¡Listo! Tus tres fotos están…» | Ídem |
| `identidad/textos_del_alta.dart:57` | «…«premio de una rifa»» | Es un ejemplo de origen de fondos que dicta quien cumple; no es nuestra promesa |
| `diseno_flutter/moviles/tour_en_stages_pie.dart:66` | «¡Entendido, a jugar!» | **Hallazgo**: «jugar» sugiere azar (`voz.md` #4). El componente no tiene consumidor en `apps/movil/lib` (0 archivos) |
| `diseno_flutter/organismos/celebracion_stage_pintores.dart:37` | «¡NUEVO LOGRO!» | Sin consumidor en `apps/movil/lib`; mayúsculas y exclamación |

## Mensajes de error sin pista de acción: propuestas (no aplicadas)
Los textos están fijados por pruebas y goldens (p. ej. `AP-CU04-01` por 7 archivos de prueba). Reescribirlos sin que alguien confirme
qué puede hacer la persona sería inventar una regla de negocio (regla 00 §1.7), así que quedan como propuesta.

| Código | Antes | Propuesta | Bloqueo |
|---|---|---|---|
| AP-CU04-01 | El celular o la contraseña no coinciden. | El celular o la contraseña no coinciden. Revisalos o recuperá tu acceso. | Confirmar que «recuperar acceso» es el nombre y el camino vigentes |
| AP-CU13-01 | Tu billetera todavía no está activa. | (sin acción posible hoy) | `DECISION_REQUIRED`: qué activa la billetera |
| AP-CU20-02 | Tu cuenta todavía no está habilitada para organizar grupos. | … Completá tu verificación para organizar. | `DECISION_REQUIRED`: si lo que falta es la verificación |
| AP-CU21-04 | El período de esta cuota ya cerró y no admite pagos. | … Escribinos desde Ayuda para ver cómo ponerte al día. | `DECISION_REQUIRED`: qué pasa con una cuota de un período cerrado |
| AP-CU69-04 | Ya reenviaste esta invitación demasiadas veces. | (acción según política de reenvío) | `DECISION_REQUIRED` |

## No cubierto / qué falta exactamente
- La mejora «≥ 1 por pantalla» no se cumple: faltan los textos de las 17 pantallas revisados uno a uno con `ux-writing-microcopy`
  y cada propuesta confirmada por Pablo (voz) o por negocio (las `DECISION_REQUIRED`).
- No se aplicó ningún cambio de texto en esta sesión.
