# GitLab CI/CD

Push запускает тесты. Если у ветки открыт merge request, тесты входят в MR-пайплайн вместе с форматированием и генерацией OpenAPI. Ветка `dev` всегда получает отдельный push-пайплайн для деплоя. Теги не деплоятся.

## Перед первым запуском

- Подключите Linux runner (Docker executor, поддержка rootless BuildKit). Защитите ветку `dev` и включите Prevent outdated deployment jobs в настройках CI/CD.
- Для автокоммитов в исходную ветку MR включите Settings → CI/CD → Job token permissions → Allow Git push requests to the repository. Для MR из форков и merged-results pipeline изменения нужно применить локально командой из задания `merge-request`.
- Добавьте protected CI/CD variables: `DOCKER_USERNAME`, `DOCKER_PASSWORD` (masked, токен Docker Hub с правом записи), `DEV_SERVER_HOST`, `DEV_SERVER_SSH_PORT`, `DEV_SERVER_USER`. `DEV_SERVER_SSH_KEY` и `DEV_SERVER_KNOWN_HOSTS` задайте как **File**. Запишите в known_hosts заранее проверенный ключ сервера; для нестандартного порта используйте `[host]:port`. Закрытый ключ должен оканчиваться переводом строки.
- На сервере нужны Docker Compose v2, доступ пользователя SSH к Docker и заполненный `~/dev-backend/dev-server/.env` (см. `.env.example`). CI этот файл не копирует.

После успешных тестов `dev` публикует `andreevegortpu/showcase-backend` в Docker Hub с тегами `dev` и SHA коммита. На сервер уходит образ по SHA вместе с Compose-конфигурацией и `openapi.yaml` из того же коммита. Именованные тома сохраняются.
