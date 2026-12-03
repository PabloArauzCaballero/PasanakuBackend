# Cola de integración de la tanda 2 (la escribe SOLO la orquestadora)

Formato de cada línea: `LISTA <rama> <sha-mínimo>` — la integradora integra esa rama en
`claude/nice-mayer-29szbv` (en ese sha o uno posterior de la misma rama). `FIN` = no vendrán más.

LISTA claude/mvp-ejec12-notificaciones 75a5d4429
LISTA claude/mvp-ejec7-importe-con-moneda 505a458fd
LISTA claude/mvp-ejec18-pasarela-simulada a8853ec4b
LISTA claude/mvp-ejec19-p16-periodo-con-impagas 14573ba61
LISTA claude/mvp-ejec10-entregas-stepup 41b38f551
EN-ARREGLO claude/mvp-ejec20-periodo-recaudado (integración 31 roja: spotless + CU21CobrarAporte 302 líneas; vuelve con el sha de EJEC-20c — no la reintentes)

AVISO 2026-12-03 09:40Z (orquestadora): el relevo INTEG-T2d arrancó DOS VECES por error. Integra SOLO la sesión
cuyos scripts de gates viven en /home/user/integ-scripts/. Si los tuyos están en /tmp/claude-0/g/, sos el
duplicado: no empujes nada a nice-mayer, cerrá tu turno diciendo «duplicado, me retiro» y terminá.
LISTA claude/mvp-ejec3y-cierre a62b8de24
