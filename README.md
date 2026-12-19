# lang-svg-gen

Небольшая утилита для Hyprland: отслеживает активную раскладку клавиатуры и записывает соответствующий SVG в `/tmp/generated_lang.svg`.

## Сборка и запуск

Нужны Linux x64, установленный Hyprland и `hyprctl`.

```sh
./gradlew linkReleaseExecutableLinuxX64
./build/bin/linuxX64/releaseExecutable/lang-svg-gen.kexe
```

Рекомендуется добавить как systemd-сервис для стабильной работы
