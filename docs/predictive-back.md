# Gesto predictivo de atrás

En el emulador Gym, arrastra desde cualquiera de los bordes laterales hacia el centro. Mantén el dedo para ver el destino. Vuelve al borde antes de soltar para cancelar. Si sueltas en el centro, la app completa el regreso.

Los lanzadores piden navegación por gestos al iniciar una instancia temporal de Gym compatible. Si el emulador ya está abierto, conservan su configuración. La aplicación respeta el modo de navegación del teléfono.

## Comprobaciones en Android 16

| Origen | Resultado al completar el gesto |
| --- | --- |
| Entrenar | Android muestra el inicio. La sesión en curso se conserva. |
| Historial, Progreso o Peso | Se vuelve a Entrenar. |
| Historial con fecha elegida | Se quita el filtro sin salir del historial. |
| Editor sin cambios | Se vuelve al listado de origen, conservando la fecha elegida. |
| Editor con cambios | Con el teclado cerrado, se pide confirmación antes de descartar. |
| Copias y archivos, Papelera, Sincronización o Health Connect desde Ajustes | Se vuelve a la misma posición en Ajustes. |
| Papelera desde Peso o Sincronización desde la barra superior | Se vuelve a la pestaña desde la que se abrió. |
| Selector de rutina o registro de serie | Se cierra la hoja inferior. El entrenamiento sigue abierto. |

Para cada recorrido, prueba primero cancelar y después completar el gesto desde el otro borde. Comprueba también el botón Atrás con `adb shell input keyevent 4`. Este botón ejecuta el regreso completo sin avance interactivo.

La transición usa [PredictiveBackHandler de AndroidX](https://developer.android.com/develop/ui/compose/system/predictive-back-progress). La ruta cambia al finalizar. Android controla el regreso al inicio y el teclado. Las hojas inferiores utilizan el comportamiento de Material 3.
