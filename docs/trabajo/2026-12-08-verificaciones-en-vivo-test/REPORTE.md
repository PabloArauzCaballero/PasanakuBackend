# Reporte — Verificaciones en vivo en TEST que la nube no podía hacer

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `pablo/plataforma/verificaciones-en-vivo-test`
- Peldaño de evidencia alcanzado: `VERIFIED` (camino real en TEST, persistencia comprobada en la base, red revisada)

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El backoffice de TEST lista los grupos reales | `node vivo/m1m2.mjs` | PASS — `evidencia/H1.S1.M1-M2.txt` + captura |
| H1.S1.M2 | El menú desplegado es el nuevo: fijo, con íconos y sin «Inicio» | idem | PASS — captura `H1.S1.M2-tablero-test.png` |
| H1.S1.M3 | El cambio de estado de una ficha del catálogo persiste, y se revirtió | `node vivo/m3.mjs` ×2 + psql | PASS — `evidencia/H1.S1.M3-ficha.txt` |
| H1.S1.M4 | Foto de perfil real con la cuenta A | `node vivo/m4.mjs` + psql | PASS — `evidencia/H1.S1.M4-foto.txt` |
| H1.S1.M5 | Admisión directa resuelta desde el navegador | `node vivo/m5a.mjs` + `m5.mjs` + psql | PASS — `evidencia/H1.S1.M5-admision.txt` + captura |

Las filas de origen quedaron en HECHO con su referencia: grupos-en-backoffice H1.S3.M3,
rediseno-backoffice-al-repo-desplegado H1.S2.M3, catalogo-de-metadata H4.S1.M1, foto-de-perfil H1.S3.M2 y
admision-directa-backoffice H3.S1.M2.

## A medias

ninguna

## Pendiente

ninguna

## Evidencia

```text
GET /api/v1/grupos/backoffice 200 · tabla con 3 grupos
PUT .../catalogo-de-datos/aportes/evento_consumido/gobierno 200 → NECESITA_REVISION v1 → revertido DETECTADA v2
PUT /usuarios/yo/foto-de-perfil 204 · GET 200 bytes iguales · sin sesión 401 · texto 422 AP-DOM-01 · url_avatar s3://perfil/…
POST /grupos/<Grupo2>/postulaciones 201 → POST /grupos/solicitudes/<id>/decision 200 → RECHAZADA con revisor
```

Los scripts eran desechables y vivieron fuera del repo, en el scratchpad de la sesión: leían las credenciales
de `/opt/aportaya/cuentas-test.txt` y las pasaban a variables de entorno, sin escribirlas a disco y filtrándolas de
toda salida.

## No cubierto

- Viewports móvil y tablet y el tema oscuro del backoffice: solo se verificó escritorio 1280×900 en tema claro.
- Rama ACEPTAR de la admisión directa: se eligió rechazar para no ocupar un cupo de un grupo de TEST.

## Desvíos del plan

- M5: no había solicitudes PENDIENTE (las 2 de octubre ya estaban APROBADA), así que se creó una con la cuenta
  sintética B.

## Riesgos residuales

- En TEST quedan: la cuenta A con una foto sintética (no hay operación de borrado), una solicitud RECHAZADA de B en
  «Grupo2», y la ficha `aportes.evento_consumido` creada con valores iguales a los mostrados por defecto.

## Decisiones y ambigüedades

- #766 dejó estas cinco como DECISION_REQUIRED («¿autorizás…?»), pero no eran decisiones de negocio: eran falta de
  acceso a TEST. Se hicieron bajo la autorización permanente de Pablo para trabajar contra TEST (regla 65), y solo
  con cuentas sintéticas.
