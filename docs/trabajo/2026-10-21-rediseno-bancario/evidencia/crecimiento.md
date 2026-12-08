# Ideas de crecimiento priorizadas — PROPUESTA, nada implementado (H7.S3.M1)

Formato de la skill `marketing-ideas`: idea · palanca · por qué ahora · costo · riesgo · qué decide el negocio.
Reglas: ninguna cifra de prueba social inventada (regla 00.2); ningún beneficio económico para quien invita o es invitado
sin decisión de negocio (regla 97.5.4: no se infieren tasas ni comisiones); el organizador no es caja (RN-18, regla 91.5).
Prioridad = impacto esperado ÷ costo, juicio cualitativo; no hay datos de conversión que lo respalden todavía.

| # | Idea | Palanca | Por qué ahora (hecho verificable) | Costo | Riesgo | Lo que decide el negocio |
|---|---|---|---|---|---|---|
| 1 | **Tarjeta del grupo para compartir** con QR y vista previa del enlace (WhatsApp) | Referidos | Ya existe «Invitar con QR» (commit `86b70f2bb`, `pantallas/pasanaku/acciones_de_grupo.dart`); falta la tarjeta compartible y el mensaje listo (H6.S2.M4, H7.S2.M2) | Bajo: reutiliza `CodigoQR` | Que la vista previa muestre datos de personas sin consentimiento (regla 90.2.8): solo nombre del grupo, monto por período y cupos libres | Si hay beneficio para ambos: hoy NO se promete ninguno |
| 2 | **«Mi turno llegó»**: tarjeta celebratoria al cobrar el pozo | Momento de orgullo → compartir | El sorteo y la rueda ya existen (`pintor_de_rueda`); la celebración existe para el alta (`CelebracionDeExito`) | Medio: nuevo estado tras desembolso confirmado | Mostrar un importe que no está cobrado: solo tras confirmación (regla 91.3) | Si el importe se comparte o solo el turno |
| 3 | **Checklist de activación en Inicio** (identidad, primer grupo, primera recarga) | Activación | El estado de verificación y la bienvenida ya existen (H6.S3.M6, A MEDIAS) | Bajo-medio | Que se vea como presión: se oculta al completarse | Orden de los pasos y qué cuenta como «activo» |
| 4 | **Transparencia como argumento**: «mirá cómo se sortea» enlazado desde la portada | Confianza | El sorteo aparece en el tour y en las columnas del grupo (`laminas_del_tour.dart`, `columnas_del_grupo.dart`); que sea verificable por la persona queda por confirmar (H6.S2.M7 sin hacer) | Bajo: contenido, no mecánica | Prometer garantías que el negocio no da | Texto legal aprobado por cumplimiento |
| 5 | **Grupos públicos descubribles** con reputación visible | Adquisición orgánica | El móvil ya maneja el pedido de cupo (`pedido_enviado.dart`); el descubrimiento público no se verificó en código: confirmar antes de prometerlo | Alto | Exponer personas: exige consentimiento verificado en servidor | Si habrá grupos públicos y bajo qué reglas |

No cubierto: ninguna idea tiene prueba, medición ni diseño visual; no hay línea base de conversión en el repo.
Ambigüedad registrada: el orden de prioridad es juicio de quien escribe → confirmar con Pablo.
