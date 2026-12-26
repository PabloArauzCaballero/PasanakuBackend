> **Viejo: era para el pase en dos pasos. No usar.** El pase es uno solo; el texto del PR lo escribe la orquestadora con el código final, y qué lleva está en [DIFERENCIA-PASE-COMPLETO.md](./DIFERENCIA-PASE-COMPLETO.md).

Pase a TEST, paso 1 de 2: 27/12, de 08:00 a 14:00 de Bolivia

**NO FUSIONAR antes del pase del domingo; lo fusiona la orquestadora**, el 27/12, con el respaldo hecho y el despliegue automático en pausa. El mensaje de la fusión no puede decir `[skip ci]`: la app no se construiría y TEST quedaría cerrado sin poder seguir.

**Qué lleva.** Lo que ya está en `dev`: las corridas 8 y 9 (#1189), la última unión y la corrida chica (#1196).

**Qué no lleva, y va en el paso 2.** Pagar la cuota con código, el aviso de transferencia repetida, el diseño nuevo, los enlaces de los avisos, los anuncios y el alta de negocios con revisión.

**Unión con `test`.** Chocan 18 archivos y se resolvieron todos con la versión de `dev`. El código queda idéntico al de `dev`; de `test` se suman solo documentos. Lo de #1190 y #1199 ya estaba en `dev`, por #1191 y #1200.

**Comprobado, con datos sintéticos**
- Base con datos de `test`, actualizada: ninguna tabla pierde filas, el libro cuadra antes y después, la segunda corrida no cambia nada y volver atrás deja todo igual.
- Servicios reales, ida y vuelta: 144 y 169 segundos de corte, sin contar la construcción.
- Comparación contra 507 ramas: no falta nada de lo previsto.

**No cubierto.** Nada se probó en el servidor de TEST. Falta leer cuánto tarda en construir, y ensayar el cambio sobre una copia de su base: son los pasos 1-E y 3-B.

**Cambios que nota quien prueba.** Hay que actualizar la app: con la anterior no se puede comprar.

**Cómo se hace:** la guía, los pasos de la persona y los avisos están en `docs/trabajo/2026-12-25-d1-pases/` de la rama `claude/d1-pases-20261225`.

🤖 Generated with [Claude Code](https://claude.com/claude-code)

https://claude.ai/code/session_017i5ct7uoYJBLounR2rYA4U
