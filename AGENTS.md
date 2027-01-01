# Gym Tracker

## Cierre de cambios y releases

- Antes de cerrar un lote, consulta los hilos del mismo repositorio, sus últimas instrucciones, resultados y cambios. Si el usuario ya eligió en cualquiera de ellos entre solo commit y push o desplegar una release conjunta, aplica esa decisión al lote sin repetir la pregunta. Una release anterior o una mención sin petición de despliegue no cuenta como autorización.
- Si falta la decisión, pregunta una sola vez por lote «¿Quieres solo commit y push o también desplegar una release con los cambios reunidos?». Si hay indicaciones incompatibles, aclara el alcance antes de desplegar.
- Los hilos que terminen primero documentan sus cambios, pruebas y cualquier decisión sobre la release. El último hilo verifica que los demás hayan terminado, integra los cambios del lote y comprueba de nuevo la decisión antes de publicar. Evita commits, incrementos de versión y despliegues simultáneos.
- Con solo commit, conserva la versión y la APK de distribución. Con release, reúne lo acumulado desde la última versión, incrementa la versión una sola vez y prepara una única entrega. La APK personal y los datos privados se mantienen fuera de Git.
- En ambos casos, el último hilo hace pull, verifica el conjunto con las pruebas pertinentes, hace un único commit de los cambios pendientes y push a origin. Comprueba que la rama quede limpia y sincronizada. No reescribas commits publicados para agruparlos.
