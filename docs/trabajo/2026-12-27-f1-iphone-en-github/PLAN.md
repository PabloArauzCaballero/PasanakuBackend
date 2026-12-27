# Prueba de iPhone en una Mac de GitHub

**Problema.** «App — navegación en simulador iOS (macOS)» falla en la Mac propia desde el 27/12: Xcode no lista ningún iPhone simulado. Los guiones del pase a TEST exigen esa prueba en verde.

**Cambio.** Solo dónde corre el trabajo: `macos-15` con Xcode 26.3, igual que «Release iOS». No cambian los pasos, la prueba ni lo que se exige.

**Riesgo.** Las Mac de GitHub pueden quedar en fila; por eso se había pasado a la propia. Si vuelve a pasar, se deshace este cambio.

**Se fusiona solo con el sí de la persona dueña.**
