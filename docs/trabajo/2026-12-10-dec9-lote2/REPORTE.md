> **AVANCE: 1 / 4 filas abiertas cerradas HECHO (H2.S1.M1); 3 siguen A MEDIAS por hardware o TEST vivo.** Las 6 filas H1.* de alta-atlas ya estaban HECHO.

# Reporte — dec9 lote2

- Fecha: 2026-12-10 · Rama: `claude/dec9-lote2-20261210` · Peldaño: H2.S1.M1 `VERIFIED` (corrida local); resto sin cambio.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S1.M1 (dec6) | `invitacion.e2e.ts:71` 150/150 verde bajo estrés (8 bucles CPU/4 núcleos, 1 worker). Causa NO demostrada; se declara N/N verde (CA lo admite) | `npx playwright test pruebas/e2e/invitacion.e2e.ts -g 'sin código' --workers=1 --repeat-each=150` | PASS, `evidencia/h2-s1-m1-estres-150.txt` |
| H1.S1.M1, H1.S1.M2, H1.S2.M1, H1.S2.M2, H1.S3.M1, H1.S3.M2 (alta-atlas) | Ya figuraban HECHO en su plan (líneas 1012-1013, 1235-1236, 1401-1402); sin trabajo nuevo. Los otros «H1.*» que aparecen en ese archivo pertenecen a planes de ejemplo incrustados, no a esta fila | lectura del plan | sin re-ejecución |

## A medias
### H6.S2.M3 y H10.S2.M4 (alta-atlas), H1.S1.M3 (dec7-atlas)
- Qué anda / no anda / falta / dónde quedó: iguales a lo escrito en cada fila (juez de pose sin 10 altas reales; arranque en frío nativo y biometría; cámara/escáner/prueba de vida). Hardware físico: el contenedor no tiene Flutter ni dispositivo. Sin cambios de código.
### H2.S2.M2 (recorrido-real-local)
- Qué anda: 57 rutas estáticas × 6 roles. Qué no anda: rutas con parámetro, móvil/tablet/oscuro, mutaciones. Falta: recorrido en servidor vivo; la fila lleva la línea `TEST:` con el comando. Dónde quedó: solo docs.

## Pendiente
Ninguna fila nueva (regla 1 de la tanda).

## Evidencia
`evidencia/h2-s1-m1.md`, `evidencia/h2-s1-m1-estres-150.txt`. Preparación: `yarn install --immutable` 0, `yarn workspace @aportaya/tokens build`, `./gradlew generarClienteAngular` BUILD SUCCESSFUL, `yarn build` (web) exit 0.

## No cubierto
Gates completos (testBarrido, matriz negativa, spotless, generadores): no se ejecutaron; el cambio es solo documentación y evidencia, sin código. Corrida en CI/TEST no hecha.

## Desvíos del plan
Ninguno. Se descartó levantar el stack completo de 16 servicios para el barrido (la fila exige servidor vivo → `TEST:`).

## Riesgos residuales
El intermitente de CI puede persistir; la próxima ocurrencia deja trace (config actual).

## Decisiones y ambigüedades
Se tomó «N/N verde declarado» como cierre de H2.S1.M1 por su CA; supuesto a confirmar con Pablo.
