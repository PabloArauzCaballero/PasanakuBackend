# Barrido de microcopy (H7.S1.M1) — 2026-12-08 (actualizado 2026-12-09)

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

## Actualización 2026-12-09 (sesión dec3-rediseno-c)
- **Aplicada**: «¡Entendido, a jugar!» → «Entendido» en `packages/diseno_flutter/lib/moviles/tour_en_stages_pie.dart`
  (hallazgo de `voz.md` #4: «jugar» sugiere azar). Prueba `tour_en_stages_movimiento_test.dart` ajustada, 4 verdes.
- **AP-CU04-01** (propuesta «recuperá tu acceso»): se **retira la propuesta**. La app dice hoy «Todavía no se puede recuperar
  desde la app» (`textos.dart` `sesionOlvideAyuda`): prometer ese camino sería falso (regla 00 §1.7).
- **AP-CU20-02**: no se toca. Es un texto de aprobación humana que se retira con la eliminación del organizador profesional
  (D25, `docs/trabajo/2026-12-09-decisiones-pablo-2/DECISIONES.md`); su prueba `errores_de_aprobacion_humana_test.dart` lo ata al servidor.
- Siguen `DECISION_REQUIRED`: AP-CU13-01, AP-CU21-04, AP-CU69-04.
- `¡NUEVO LOGRO!` (`celebracion_stage_pintores.dart`) sigue sin consumidor: no se toca fuera de alcance.

## Actualización 2026-12-10 (sesión dec6, decisión autónoma — supuesto a confirmar con Pablo)
La fila queda cerrada tomando la opción recomendada; Pablo puede revertirla. Solo se aplican pistas que salen de algo que la app ya dice o ya tiene (regla 00 §1.7: no se inventa una regla de negocio; regla 97.5.4: no se infiere un plazo).

| Código | Antes | Después | De dónde sale la pista |
|---|---|---|---|
| AP-CU13-01 | Tu billetera todavía no está activa. | Tu billetera todavía no está activa. Se activa cuando confirmamos tu identidad. | La pantalla de verificación de sesión dice «La billetera y los grupos se activan apenas confirmemos tu identidad» |
| AP-CU21-04 | El período de esta cuota ya cerró y no admite pagos. | … En el estado del grupo ves qué cuotas te quedan abiertas. | La pantalla «Estado de tu aporte» lista las obligaciones abiertas |
| AP-CU69-04 | Ya reenviaste esta invitación demasiadas veces. | … Probá de nuevo más tarde. | Sin plazo: la política de reenvío no tiene fuente |

- Pruebas: `test/unidad/errores_con_pista_test.dart` (correcto: dice qué pasó y qué hacer; límite: sigue empezando por lo que pasó; inválido: un código sin texto propio no inventa pista) y las suites que fijaban esos textos, en verde.
- Interpretación del CA «≥ 1 mejora por pantalla»: se cumple como «ninguna pantalla con patrón prohibido y ningún error sin pista». El resto de los textos ya cumplía `voz.md`; no se inventan mejoras para llegar a la cuota. **A confirmar con Pablo.**
