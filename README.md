# NEMI TV
Player offline para Android TV / projetor Android — lê filmes e séries de um pendrive USB.

## Como compilar
1. Abra a pasta no Android Studio (Koala ou mais novo, JDK 17) e aguarde o Gradle sincronizar
   (o wrapper é gerado automaticamente; ou rode `gradle wrapper` na raiz).
2. Build > Build APK(s) → app/build/outputs/apk/debug/app-debug.apk
3. Instale: `adb connect IP_DA_TV` e `adb install app-debug.apk`

## Pendrive
- /Filmes/*.mp4|mkv|avi|mov
- /Series/<Série>/<Temporada>/episodio.mkv
- Capa opcional: mesmo nome do vídeo + .jpg/.png (ex.: Filme.mkv + Filme.jpg)
- Legenda opcional: mesmo nome + .srt (ex.: Filme.srt, Filme.pt.srt, Filme.en.srt)
- Sem as pastas acima, a raiz do pendrive é varrida inteira.

## Permissões
Ao abrir, o app pede READ_MEDIA_VIDEO e depois "Acesso a todos os arquivos".
Se a TV não tiver essa tela: adb shell appops set com.nemi.tv MANAGE_EXTERNAL_STORAGE allow
