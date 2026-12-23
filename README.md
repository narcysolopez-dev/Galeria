# Galería

[![Versión](https://img.shields.io/github/v/release/narcysolopez-dev/Galeria?label=Versi%C3%B3n&color=2979FF)](https://github.com/narcysolopez-dev/Galeria/releases/latest)

Galería Android de uso local, en español, desarrollada con Kotlin y Jetpack Compose. No tiene cuentas, publicidad, telemetría ni permiso de Internet.

- Fotos y vídeos de MediaStore, búsqueda y agrupación por fecha.
- Tres pestañas deslizables: Fotos, Álbumes y Vídeos. Vídeos muestra un contador, cuadrícula de 3 o 4 columnas o lista con nombre, fecha, tamaño y duración; conserva la preferencia de vista con DataStore y un filtro Todo/Cámara independiente. Abre el mismo visor y reproductor interno; no requiere permisos adicionales ni Internet.
- Álbumes, filtro Cámara, orden y tamaño de cuadrícula. El selector Todo | Cámara usa tonos neutros según el tema, se oculta al avanzar hacia fotos antiguas y reaparece al retroceder o llegar al inicio.
- Visor con zoom, desplazamiento, diapositivas y reproductor Media3 integrado. Al abrir una foto o vídeo, se expande desde su miniatura (200 ms); al deslizar hacia abajo una foto sin zoom o la vista previa de un vídeo, sigue el dedo en X e Y, reduce su escala, desvanece el fondo para mostrar la cuadrícula y oculta las cortinas. Si superas 100 dp (o lo haces con un gesto rápido) vuela hacia su miniatura; si no, regresa con un resorte.
- Carga de miniaturas de fotos de 300 × 300 y vídeos de hasta 320 px, caché global de Coil (28 % del presupuesto de memoria y hasta 128 MiB en disco), reutilización de miniaturas mientras se decodifica la imagen del visor, claves estables y agrupaciones en segundo plano. Las portadas de vídeo evitan el inicio negro: fotograma posterior, respaldo local de ContentResolver/MediaMetadataRetriever en IO, rechazo de cuadros casi negros, caché de portadas válidas de hasta 64 MiB y marcador gris con icono mientras cargan o si el códec no permite extraer una imagen. Pestañas principales de 19 sp, seminegrita activa y peso medio inactivo.
- Collage de 1 a 6 fotos con selección por fotos/álbumes, editor de fondo negro con acento amarillo, plantillas de Póster, Diseño y Rollo de película, márgenes, relaciones de aspecto, zoom y arrastre por celda, reemplazo, espejo y rotación. Exportación JPEG (calidad 96) a Pictures/Galería mediante MediaStore; originales intactos. Clip MP4 de fotos guardado localmente.
- Editor de imágenes offline desde Editar o Ajustar: belleza selectiva por tonos de piel, recorte e inclinación, filtros, ajustes, cielo procedural, borrador por difusión local para manchas pequeñas, calcomanías vectoriales originales, garabato, texto, marcos y mosaicos. Barra principal con 11 iconos vectoriales propios de trazo fino (24 dp), círculos de 56 dp y etiquetas de una línea; cuadrícula de calcomanías, carruseles de proporciones y filtros, controles de intensidad amarillos y navegación de herramientas desplazable. Deshacer, confirmar/cancelar cada herramienta y guardar una copia JPEG de calidad 96 (hasta 4096 px por lado según la memoria disponible). Sin modelos de IA ni descargas; cielo y retoque usan heurísticas y no segmentación semántica.
- Temas Automático, Oscuro y Claro. Preferencias DataStore cargadas antes de mostrar la galería.
- Vídeos con fotograma inicial y reproducción solamente al pulsar Play; recorte como copia. Toque simple alterna las cortinas tanto en vista previa como durante la reproducción; los controles también se ocultan tras tres segundos de reproducción sin interacción. Los toques progresivos conservan los saltos sin alternar la visibilidad.
- Selección múltiple por pulsación prolongada en Fotos y dentro de álbumes: Todos/Reciente (últimos 30 días), selección por fecha, compartir, creatividad con fotos, copiar a un álbum y eliminar.
- Visor de vídeos con rotación real, modo inmersivo, barra de progreso fina y salto de 10 segundos en cada dirección.
- Gestos de vídeo acumulativos de 5 segundos por toque rápido después del primero; una sola acción de rotación abajo.
- Tipografía ligera, cortina superior y barra de acciones adaptadas al tema, fila de acciones de al menos 96 dp con 36 dp de relleno inferior, más el margen de navegación e iconos vectoriales de 22 dp. En Android 12+ activa Ajustes → Eliminar sin confirmación del sistema. El visor y la selección múltiple muestran la confirmación de Galería antes de enviar a la papelera; si la escritura directa no está permitida, se utiliza la solicitud silenciosa de MediaStore. En Android 10–11 se usa el flujo nativo cuando es necesario; en Android 8–9 el borrado es definitivo.
- Visor de fotos con fecha y hora, favoritos locales, papelera, ajuste y marca de agua como copia, fondo de pantalla, renombrado, detalles y acceso opcional a Google Lens si está disponible.
- Álbumes principales y álbumes creados por el usuario; Más álbumes muestra Facebook_24, Pictures, Descargas y Otros álbumes (Facebook) si existen. Las demás carpetas siguen disponibles en Fotos.
- Retrato y Selfies: clasificación local por nombres de archivos/carpetas; no reconoce rostros. Elementos eliminados consulta la papelera visible de MediaStore (Android 11+); Álbumes redundantes muestra álbumes creados vacíos y nombres iguales en rutas distintas, sin borrar nada.
- Álbumes nuevos: se conserva el nombre incluso si está vacío; al añadir elementos se copian a Pictures o Movies sin borrar el original.
- Selección de mejores fotos: sugerencia local por resolución dentro de intervalos de tres segundos; no analiza personas ni elimina imágenes.
- Primer inicio: tras conceder acceso a multimedia se muestra un diálogo opcional de gestión multimedia (Android 12+). La decisión se guarda en DataStore. Si se rechaza, se usa la confirmación nativa al eliminar; el permiso puede activarse desde Ajustes.
- Durante la reproducción de vídeo se mantiene la pantalla encendida en ambas orientaciones; se desactiva al pausar, terminar o salir.
- HEIF opcional al compartir desde Android 9; requiere codificador compatible. Los originales permanecen intactos.

- Editor de vídeo local desde las tijeras del visor: recorte con fotogramas, rotación, 23 filtros, títulos personalizados y estilos, música propia o tres bucles instrumentales generados localmente, silencio del audio original y ocho proporciones. Media3 aplica los efectos en la vista previa y exporta una copia MP4 a Movies/Galería. La exportación depende de los códecs y recursos disponibles en el dispositivo.

- Orientación según la preferencia del sistema (automática si está activada); el botón del reproductor permite horizontal fijo y restaura la rotación del sistema al desactivarlo o salir. Los iconos vectoriales XML con trazos usan un grosor de 2.2 sobre viewport de 24, con extremos y uniones redondeados.

## Compilar

JDK 17, Gradle 8.9, Android SDK 35. Android 8.0 o superior. Versión 3.9 (29), paquete `com.galeria.plus`. Configuración ABI arm64-v8a (si las dependencias no contienen código nativo, Android puede tratar el APK como independiente de la ABI).

```sh
gradle :app:assembleDebug
gradle :app:assembleRelease
```

## Publicación y firma

El workflow compila y verifica la versión release con R8 y reducción de recursos, y publica únicamente en GitHub Releases: `Galeria-v3.9.apk` en `v3.9`.

La versión 3.9 puede publicarse con una clave temporal generada en el runner. El APK queda firmado e instalable. Una futura publicación con otra clave no podrá actualizarlo directamente; será necesario desinstalar la versión anterior.

Para utilizar una firma de producción fija opcional, configurar los secretos del repositorio (Settings → Secrets and variables → Actions):

- `KEYSTORE_BASE64`: archivo JKS/PKCS12 de producción codificado en Base64.
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

Conservar una copia segura del mismo almacén de claves para las actualizaciones. Nunca incluir la clave privada en Git. Si no se configuran los cuatro secretos, el workflow usa una clave temporal y verifica la firma del APK antes de publicarlo. Para firmar localmente, establecer las mismas variables de contraseña y alias, y `KEYSTORE_PATH` con la ruta absoluta del almacén.

El logo proviene de la imagen suministrada para este proyecto; se utiliza como icono adaptativo sobre fondo blanco y en las densidades estándar.

[Descargas en GitHub Releases](https://github.com/narcysolopez-dev/Galeria/releases)
