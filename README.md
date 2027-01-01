# Gym Tracker para Android

Registra tus entrenamientos y consulta tu progreso sin conexión ni cuenta. Compatible con Android 9 y versiones posteriores.

| Elige tu rutina | Registra una serie | Consulta el historial | Revisa el progreso |
| :---: | :---: | :---: | :---: |
| <img src="docs/capturas/entrenar.png" width="240" alt="Rutina Torso A con ejercicios, series y repeticiones"> | <img src="docs/capturas/serie.png" width="240" alt="Elevaciones laterales con 9 kg y 12 repeticiones junto a la serie anterior"> | <img src="docs/capturas/historial.png" width="240" alt="Historial con el intervalo de fechas alineado a la izquierda, mapa muscular y series equivalentes en dos columnas"> | <img src="docs/capturas/progreso.png" width="240" alt="Trabajo por músculo en orden alfabético con barras de series directas e indirectas"> |

## Tu primera sesión

1. En **Entrenar**, toca el nombre de la rutina para elegir un plan o un entrenamiento libre. Pulsa **Empezar sesión**.
2. Abre un ejercicio, introduce el peso y las repeticiones y pulsa **Guardar serie**. Toca **kg** o **lb** para cambiar de unidad.
3. Pulsa **Finalizar** y confirma con **Guardar**. Solo se guardan los ejercicios que tengan series registradas.

En **Historial** puedes repetir o corregir sesiones. En **Progreso**, compara tus resultados o toca una barra de **Rutina** para ver las series directas e indirectas por músculo. En **Peso** registra tu peso corporal.

Para ajustar los [grupos musculares](docs/grupos-musculares.md), toca el nombre de la rutina y abre **Catálogo de ejercicios**. Cada grupo adicional puede recibir una serie completa o media serie. El cambio se aplica también al historial.

En [**Ajustes**](docs/capturas/ajustes.png) puedes cambiar el descanso, el tema, el idioma y los formatos. Si eliges **Auto**, la unidad de peso y el separador decimal siguen el idioma de la app.

## Actualizaciones

En **Ajustes**, pulsa **Buscar actualizaciones**. Si hay una versión nueva en [GitHub Releases](https://github.com/lviloriabas/gimnasio-android/releases), toca **Descargar APK**. Al terminar, Android te pedirá que confirmes la instalación. Si cambiaste de app, vuelve a Gym Tracker para continuar. La primera vez, Android puede pedirte que autorices a Gym Tracker para instalar aplicaciones.

## Copias de seguridad

En **Ajustes**, abre **Copias y archivos** para exportar o restaurar tus datos en JSON o SQLite. Guarda las copias en un lugar privado porque contienen datos sin cifrar.

## Desarrollo

Con JDK 21, Android SDK 36 y Build Tools 36.0.0, ejecuta las pruebas, lint y la compilación en PowerShell.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

[Diseño](docs/design.md) y [guía de progresión, objetivos y récords](docs/routine-progress.md).

Las [ilustraciones](docs/design.md#biblioteca-de-dibujos) incluyen adaptaciones de [Open Exercise Art](https://github.com/AlexMollard/Open-Exercise-Art) de Alex Mollard y cinco diseños propios, bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
