> **AVANCE: 4 / 4 — 100,0 %.** Falta el CI, con turno de F1.

# Reporte — Ningún rechazo de grupos, chat o tienda termina en «Algo salió mal» (condición 208)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h15`, sobre `3d06cb021`
- Peldaño de evidencia: **TESTED**. Los rechazos se simularon; no se provocaron contra el servidor real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 30 rechazos de grupos dicen qué pasó y qué hacer | suite de la app | PASS, 2.894, [`pruebas.txt`](./evidencia/pruebas.txt) |
| H1.S1.M2 | Al abrir un chat: «este negocio es tuyo» y «ese producto ya no está publicado» | ídem | PASS |
| H1.S1.M3 | La prueba recorre los contratos de grupos, chat y tienda; un código nuevo sin texto la hace fallar | `codigos_de_grupos_y_chat_test.dart` | PASS, y falla con un código agregado a propósito |
| H1.S1.M4 | Los códigos de la 185: pasar un cupo está apagado y se dice; nadie lo aconseja | ídem, con el contrato de `3cee05d72` | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Evidencia
- [`pruebas.txt`](./evidencia/pruebas.txt). Capturas: ninguna; cambian textos dentro de avisos que ya existían.

## No cubierto
- Cómo se ven los textos más largos en un teléfono angosto. V1 está mirando esas pantallas.
- Los códigos anotados como «no llegan a la app» se revisaron leyendo el contrato y las llamadas de la app.

## Desvíos del plan
- `AP-CU69-12`, `AP-CU69-17` y `AP-CU68-02` no estaban en la lista de E8. Los dos primeros solo tenían texto en la pantalla de iniciar; el servidor también los manda al pedir un lugar.
- Dos pruebas usaban como «código sin texto» a `AP-CU68-03` y `AP-CU68-15`. La primera ahora usa un código inventado y además comprueba los textos nuevos. La segunda decía que el servidor no emite `AP-CU68-15`, y hoy lo emite: ahora comprueba su texto.

## Riesgos residuales
- E2 cambia el mismo catálogo: queda una línea en común (`...erroresDeGrupos`).

## Decisiones y ambigüedades
- Los rechazos por etapa o por máximo de grupos los puede leer quien organiza, sobre otra persona: el texto no dice de quién se habla. Si se prefiere que solo los vea quien pide entrar, es una decisión del producto y del servidor.
