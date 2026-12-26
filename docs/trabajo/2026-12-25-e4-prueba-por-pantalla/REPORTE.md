# Reporte — Prueba por pantalla con los servicios reales, para TEST

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h22`
- Peldaño de evidencia alcanzado: `VERIFIED` en los flujos completados, en navegador y contra servicios reales locales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Se entra por la pantalla | guion de navegador | PASS, `evidencia/resumen.txt` |
| H1.S1.M2 | Crear un grupo, sin duplicarlo al perder la respuesta | guion | PASS |
| H1.S1.M3 | Entrar por el enlace y firmar una sola vez | guion | PASS |
| H1.S1.M4 | Todos ven el mismo orden de cobro | guion y base | PASS |
| H1.S1.M5 | El extracto coincide con el libro, también con cierres atrasados | guion y consulta, sobre `88e35be31` | PASS |
| H1.S1.M6 | Cambiar y recuperar la contraseña | guion | PASS, con los arreglos de la 239 |
| H1.S1.M7 | Abrir un ticket de soporte y seguirlo | guion | PASS |

## A medias
ninguna

## Pendiente
ninguna

## Fallas encontradas
| Qué | Prioridad | Dueña | Estado |
|---|---|---|---|
| «Cambiar contraseña» y «Verificación adicional» no llamaban al servidor | P1 | E4 | Corregidas (239, 243) |
| «Tus dispositivos» ofrecía una casilla sin efecto | P2 | E4 | Corregida (244) |
| Un enlace abierto en el navegador se perdía | P1 | E4 | Corregida |
| Cierre diario y saldo de cierre | P1 | E15 | Corregida; repetida con servicios reales |
| «Este mes» del extracto falla si el teléfono ya está en el día siguiente a La Paz | P2 | E15 | Avisada |
| Un segundo retiro igual, confirmado, no sale | P1 | E2 | En su rama |
| «Ver mis grupos» desde el Inicio lleva a un cartel | P1 | E8 (224) | En su rama |
| Un grupo iniciado decía «listo para empezar» | P2 | E4 | Corregida |

## Evidencia
Ver [`evidencia/resumen.txt`](./evidencia/resumen.txt). Las capturas se miraron y no se versionan; no hay artifact porque CI no corrió.

## No cubierto
- Un teléfono: biometría, cámara, avisos push y falta de señal real.
- Las fotos del alta y el paso de la edad por pantalla.
- Que la pausa de 24 horas tras recuperar la contraseña frene un retiro: se leyó en la pantalla, no se intentó.
- Llegar al máximo de grupos.

## Desvíos del plan
- La base cambió a mitad de camino: lo último se recorrió sobre la unión 8+9.

## Riesgos residuales
- Los flujos del 2026-12-25 se probaron antes de esa unión y no se repitieron enteros después.

## Decisiones y ambigüedades
- Para tener días sin cerrar se movieron fechas en la base descartable; no se tocó ningún otro entorno.
- La cuenta bancaria de prueba se dio por verificada en la base descartable: el paso real lo hace una persona.
