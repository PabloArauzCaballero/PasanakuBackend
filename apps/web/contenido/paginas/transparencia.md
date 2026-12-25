---
ruta: /transparencia
titulo: "Transparencia: cómo se sella y se verifica"
bajada: "Cómo se decide el orden de los turnos, y cómo comprobar la historia de cada grupo por tu cuenta."
descripcion: "Cómo se decide el orden de los turnos y cómo se comprueba la historia de cada grupo: períodos sellados, encadenados por hash."
indexable: true
actualizado: 2026-12-25
---

## Cómo se decide el orden de los turnos

Cobra primero quien tiene mejor calificación. El orden se calcula cuando el grupo arranca y queda fijo: no lo cambia el organizador ni lo cambiamos nosotros. Todos ven el orden completo; el puntaje de cada persona lo ve solo ella, con los factores que lo explican.

Quien todavía no tiene historial va al final. Entre esas personas decide un sorteo que cualquiera puede volver a calcular:

1. **Compromiso.** Se guarda el hash de una semilla al azar, junto con la lista de participantes y las reglas del grupo. Desde ese momento no se puede cambiar.
2. **Revelación.** Se publica la semilla. Cualquiera puede recalcular el hash y el barajado (Fisher-Yates determinista) y comprobar que el resultado es el mismo.

El sorteo de un grupo se verifica en `/publico/sorteos/:id`, con el paquete completo en JSON para hacerlo con tu propio código. Lo que este método no evita es que la semilla la genere la plataforma: evita que se cambie después.

## La historia del grupo, en bloques encadenados

Cada período cerrado, cada entrega y cada hito del grupo se sella en un bloque que incluye el hash del bloque anterior. Alterar un dato antiguo obliga a rehacer todos los bloques posteriores — y eso se nota, porque la cadena deja de cerrar.

La página pública `/publico/grupos/:codigo` muestra el veredicto de esa verificación: si la cadena está íntegra, o desde qué bloque se rompió.

## Por qué no alcanza con que lo digamos nosotros

Un algoritmo que solo corre en nuestros servidores es una promesa. Un algoritmo publicado, con el paquete de datos descargable, es algo que cualquiera comprueba por su cuenta.
