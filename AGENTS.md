# Gym Tracker

## Redacción de la interfaz

- Evita los resúmenes que encadenan etiquetas y cifras con comas, como «Últimos 3, 72 kg». Si una tabla o gráfica ya muestra la información, no la repitas debajo. Cuando haga falta explicar una comparación, usa una frase breve y natural que identifique las medidas, sus unidades y los períodos comparados.

## Cierre de cambios y releases

- Por defecto, haz solo commit y push. No preguntes si se desea una release. Despliega una release únicamente cuando el usuario la solicite explícitamente para el lote actual.
- Antes del cierre, consulta las últimas instrucciones, resultados y cambios de los hilos del mismo repositorio. Aplica al lote la petición explícita de release de cualquiera de ellos. Una release anterior o una simple mención no cuentan como autorización.
- Los hilos que terminen primero documentan sus cambios, pruebas y cualquier decisión sobre la release. El último hilo verifica que los demás hayan terminado, integra los cambios del lote y comprueba de nuevo la decisión antes de publicar. Evita commits, incrementos de versión y despliegues simultáneos.
- Con solo commit, conserva la versión y la APK de distribución. Con release, reúne lo acumulado desde la última versión, incrementa la versión una sola vez y prepara una única entrega. La APK personal y los datos privados se mantienen fuera de Git.
- Para una release solicitada, usa GitHub Releases en este repositorio con etiqueta `vX.Y.Z` igual a `versionName`. Compila `assembleDistribution` con la firma habitual y adjunta únicamente `app/build/outputs/apk/distribution/app-distribution.apk` con el nombre `gym-tracker.apk`. Comprueba la firma, la ausencia de recursos privados y la descarga pública. Nunca subas la APK personal de la raíz. Publica como última versión estable para que la app la detecte.
- En ambos casos, el último hilo hace pull, verifica el conjunto con las pruebas pertinentes, hace un único commit de los cambios pendientes y push a origin. Comprueba que la rama quede limpia y sincronizada. No reescribas commits publicados para agruparlos.

## Capturas del README

- Antes de cerrar cada lote, compara las imágenes de `docs/capturas/` con la interfaz actual. Si cambia una pantalla visible, incluidos sus textos, estilos o navegación, vuelve a capturarla y actualiza el README en el mismo commit.
- Usa la compilación pública en un emulador en español con datos ficticios. Mantén el mismo tema y tamaño en todas las imágenes. Comprueba los enlaces, los textos alternativos y que no aparezcan datos personales.
