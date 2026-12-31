# Gym Tracker 0.4.8. Registro y consulta durante una sesión

## Qué se revisó

Se compararon las operaciones documentadas de cinco aplicaciones de fuerza, dos conversaciones de usuarios y los patrones de Android con la versión 0.4.7 de Gym Tracker. El criterio fue poder registrar una serie, mirar un resultado y volver al ejercicio con una mano. Las comprobaciones en Android se hicieron en Gym Tracker. Las conversaciones sirven para detectar problemas de uso y no permiten estimar qué porcentaje de personas los encuentra.

## Decisiones de producto

| Referencia | Hallazgo | Cambio para Gym Tracker |
| --- | --- | --- |
| [Hevy](https://www.hevyapp.com/features/track-exercises/) y [StrengthLog](https://help.strengthlog.com/help-article/retrieve-from-training-log/) | El dato anotado anteriormente se puede reutilizar durante el registro. | Tocar Anterior rellena ambos campos. Una marca confirma la copia. Guardar serie sigue siendo la única acción que registra la serie nueva. |
| [Strong](https://help.strongapp.io/article/237-about-exercise-detail) | La ficha del movimiento ofrece acceso al historial, las gráficas y las marcas. | Cada nombre en Historial abre el informe del ejercicio en un panel inferior. Al volver se conserva la posición y el filtro. Las series siguen visibles. |
| [FitNotes](https://www.fitnotesapp.com/progress_tracking/) | Cada gráfica tiene su propia medida. Para puntos muy próximos se puede avanzar una sesión cada vez. | Un único selector gobierna toda la comparación. Al tocar la gráfica aparecen la fecha y los controles para recorrerla. |
| [Alpha Progression](https://alphaprogression.com/en/blog/alpha-progression-guide) | El progreso puede expresarse en distintas medidas y los registros anteriores alimentan la consulta. | Se distinguen carga, asistencia, repeticiones, volumen y estimación de 1RM. El récord usa todo el historial disponible para esa medida. |

Hay dos problemas de descubrimiento en las conversaciones sobre [copiar una serie](https://www.reddit.com/r/Hevy/comments/1yku9zk/copying_set_weight_from_last_session/) y [distinguir valores anteriores de sugerencias](https://www.reddit.com/r/Hevy/comments/1deh8bg). El icono de copia acompaña el valor histórico y el campo activo conserva la selección. Se puede ajustar una cifra tras la copia. La referencia corresponde a la misma posición entre las series de trabajo del último registro del ejercicio. Se mantiene el criterio existente entre rutinas.

## Qué significa cada cifra

- El resumen usa los dos últimos registros válidos para la medida elegida y muestra sus fechas. Si la última sesión carece de datos suficientes se identifica el último dato disponible. Las sesiones del mismo día incluyen la hora en la comparación.
- La gráfica toma los 20 registros válidos más recientes como máximo. El mínimo y el máximo corresponden a esa ventana. El récord puede ser anterior. Las sesiones se separan por orden de registro y el eje horizontal no representa días transcurridos.
- En carga se toma la serie de trabajo más pesada y en asistencia la de menor ayuda. En empate se toma la de más repeticiones. El cambio expresa la diferencia numérica de peso y repeticiones. Una asistencia menor puede ser una mejora.
- Las repeticiones totales suman todas las series de trabajo aunque falte una carga. El volumen exige carga conocida en todas las series de trabajo. El 1RM estimado usa la mejor estimación de una serie con carga positiva. Los ejercicios asistidos omiten volumen y 1RM.
- Las series de calentamiento se conservan en el desglose. Una referencia sin peso, con más precisión que el teclado, con repeticiones no enteras o fuera de los límites del equipo se muestra para consulta y no ofrece el atajo de copia.

## Interfaz y rendimiento

Se conserva el teclado numérico que caracteriza a Gym Tracker y la referencia de [Buckwheat](https://github.com/danilkinkin/buckwheat) para entradas frecuentes. El color de acento destaca el campo seleccionado y la acción principal. Los nombres se mantienen en el idioma original. Las etiquetas de navegación y de fecha se ajustan al ancho, y carga y repeticiones se apilan en pantallas estrechas. El nuevo icono utiliza la barra en tensión sobre fondo oscuro y la misma silueta para el tema del dispositivo.

Los nuevos controles de consulta y copia tienen al menos 48 dp de alto. La gráfica también dispone de acciones de accesibilidad. La lectura de SQLite sigue en un hilo de entrada y salida, el informe reutiliza la lista de series por sesión y el reloj actualiza su propio texto cada segundo. La app conserva la misma base local, el formato de las copias y las operaciones de sincronización. No se añadieron peticiones de red al registro.

Referencias de Android para [jerarquía visual](https://design.google/library/material-design-eras), [paneles inferiores](https://developer.android.com/develop/ui/compose/components/bottom-sheets), [áreas táctiles](https://developer.android.com/develop/ui/compose/accessibility/api-defaults), [texto escalable](https://developer.android.com/develop/ui/compose/accessibility/scalable-content), [rendimiento en Compose](https://developer.android.com/develop/ui/compose/performance/bestpractices) e [iconos adaptativos](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive).

## Cómo comprobarlo

1. Abre un ejercicio con una serie previa. Cambia repeticiones, toca Anterior y verifica ambos campos y la marca. El contador de series debe cambiar únicamente al guardar.
2. Desde Historial busca un ejercicio. Abre su nombre, cambia de medida y cierra el panel. Deben permanecer la búsqueda y la sesión. La pestaña Progreso conserva su propia selección.
3. En Progreso cambia entre carga, repeticiones, volumen y 1RM cuando estén disponibles. Contrasta las cifras con las series de la parte inferior. Toca la gráfica y avanza hasta un extremo. El control correspondiente debe quedar deshabilitado.
4. Repite la comparación con texto ampliado y en modo claro y oscuro. Comprueba un ejercicio con varias sesiones el mismo día y otro sin series de trabajo.
5. Ejecuta las pruebas de Gradle descritas en el README. WorkoutUxTest cubre los límites de la copia, la asistencia, los datos incompletos, la ventana de 20 sesiones, los récords y el formato de las repeticiones.

## Próximas decisiones

Antes de filtrar los valores previos por rutina conviene medir cuántas veces se alternan objetivos distintos para un mismo ejercicio. El historial antiguo puede carecer de nombre de rutina. Un filtro automático podría ocultar una carga relevante. También queda por evaluar si conviene iniciar una sesión desde un día anterior. Una prueba con usuarios debería observar cuántas veces necesitan buscar, cuántas cifras corrigen tras copiar y si distinguen una referencia de una serie guardada.
