## Что изменено
- 

## Чем проверено
- [ ] `./gradlew --no-daemon :app:assembleDebug :app:assembleRelease :app:lintDebug :app:testDebugUnitTest :app:checkLicense`
- [ ] `python3 -B -m unittest discover -s .github/scripts -p 'test_*.py'`
- [ ] Проверка отсутствия персональных данных, секретов и служебных файлов агента (`.agents/`, `.agent/`, `GEMINI.md`)

## Замечания по безопасности и данным
- Сохраняется ли обратная совместимость Room-схемы и формата архива `KOSHWLT1`?
- Сохраняется ли существующий ключ подписи APK?
