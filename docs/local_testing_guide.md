# Руководство по локальному тестированию API бэкенда

Данный документ содержит пошаговую инструкцию по настройке локального окружения, созданию тестовых данных, генерации авторизационных токенов и проверке публичных и защищенных эндпоинтов, а также сборник решений для часто возникающих ошибок.

---

## 1. Архитектура локального окружения

Локальный стек разворачивается через Docker Compose из каталога `dev-local/`:

* **Backend (`http://localhost:8080`)**: Scala 3 + http4s + Tapir + Doobie. Запускается в Docker-контейнере `dev-local-backend-1` в режиме sbt watch (`~runMain ru.tpu.project.app.run.local.Main`).
* **PostgreSQL (`localhost:5432`)**: Контейнер `dev-local-postgres-1`. Доступ извне: `localhost:5432`, внутри сети: `postgres:5432`.
* **DbGate (`http://localhost:8081`)**: Веб-интерфейс для работы с БД.

> [!IMPORTANT]
> Все маршруты бэкенда монтируются с префиксом `/api` (например, `http://localhost:8080/api/users/me`, а не `http://localhost:8080/users/me`).

Параметры подключения к БД берутся из `dev-local/.env` (шаблон конфигурации: `dev-local/.env.example`).

Подключение через CLI (PowerShell / Bash):

```bash
docker exec -it dev-local-postgres-1 psql -U docker -d mydb
```

---

## 2. Создание тестового пользователя в БД

При первой инициализации базы таблица пользователей пуста. Чтобы аутентификация и проверки прав работали штатно, необходимо добавить пользователя в `users` и связать его с ролями в `user_roles`.

### Каталог ролей (`user_roles_catalog`)

* `1` — **Admin** (`CanManageOwnProjects`, полный доступ ко всем полям, статус `isModeratorOrAdmin = true`)
* `2` — **Curator**
* `3` — **Default**
* `4` — **Mentor** (`CanCreateProjects`, `CanManageOwnProjects`)
* `5` — **Moderator** (`isModeratorOrAdmin = true`, модерация проектов)
* `6` — **Roop**
* `7` — **Student**
* `8` — **Teacher**

### SQL-скрипт создания тестового пользователя

Рекомендуется создать пользователя с ID `1` и назначить ему роли `Admin` (1) и `Mentor` (4), чтобы иметь права и на создание проектов, и на их полный апдейт без ограничений:

```sql
-- Вставка профиля пользователя
INSERT INTO users (user_id, email, first_name, last_name, bio)
VALUES (1, 'admin@tpu.ru', 'Тест', 'Админ', 'Тестовый профиль разработчика')
ON CONFLICT (user_id) DO NOTHING;

-- Назначение ролей Admin (1) и Mentor (4)
INSERT INTO user_roles (user_id, role_id)
VALUES (1, 1), (1, 4)
ON CONFLICT (user_id, role_id) DO NOTHING;
```

Команда запуска из терминала:

```bash
docker exec dev-local-postgres-1 psql -U docker -d mydb -c "INSERT INTO users (user_id, email, first_name, last_name, bio) VALUES (1, 'admin@tpu.ru', 'Тест', 'Админ', 'Тестовый профиль') ON CONFLICT (user_id) DO NOTHING; INSERT INTO user_roles (user_id, role_id) VALUES (1, 1), (1, 4) ON CONFLICT (user_id, role_id) DO NOTHING;"
```

---

## 3. Генерация JWT-токена

Бэкенд использует алгоритм **HS256** для подписи токенов доступа.

* **Секретный ключ (`TOKENS_SECRET_KEY`):** берется из `dev-local/.env`.

* **Payload токена:**
  * `sub` (String) — строковый ID пользователя (например, `"1"`).
  * `iat` (Int) — timestamp создания (в секундах).
  * `exp` (Int) — timestamp истечения срока действия (например, `iat + 3600`).
* **Передача в запросах:** токен передается в заголовке `Cookie: accessToken=<jwt_token>`.

### Генерация токена через Python (без внешних зависимостей)

Скрипт автоматически считывает `TOKENS_SECRET_KEY` из файла `dev-local/.env` или из переменной окружения:

```python
import base64
import hashlib
import hmac
import json
import os
import re
import sys
import time

def get_secret_key() -> str:
    # 1. Проверяем переменную окружения
    secret = os.getenv("TOKENS_SECRET_KEY")
    if secret:
        return secret

    # 2. Ищем dev-local/.env в текущей или родительской директории
    candidates = [
        os.path.join("dev-local", ".env"),
        os.path.join("..", "dev-local", ".env"),
        os.path.join(os.path.dirname(__file__), "..", "dev-local", ".env") if "__file__" in globals() else None
    ]
    for path in candidates:
        if path and os.path.exists(path):
            with open(path, "r", encoding="utf-8") as f:
                for line in f:
                    m = re.match(r'^\s*TOKENS_SECRET_KEY\s*=\s*["\']?(.*?)["\']?\s*$', line)
                    if m:
                        return m.group(1)

    raise RuntimeError("Не найден TOKENS_SECRET_KEY ни в переменных окружения, ни в dev-local/.env")

def generate_access_token(user_id: int = 1, ttl_seconds: int = 86400) -> str:
    secret_key = get_secret_key()
    b64url = lambda b: base64.urlsafe_b64encode(b).decode('utf-8').rstrip('=')
    
    header = {"alg": "HS256", "typ": "JWT"}
    header_bytes = json.dumps(header, separators=(',', ':')).encode('utf-8')
    header_b64 = b64url(header_bytes)
    
    now = int(time.time())
    payload = {
        "sub": str(user_id),
        "iat": now,
        "exp": now + ttl_seconds
    }
    payload_bytes = json.dumps(payload, separators=(',', ':')).encode('utf-8')
    payload_b64 = b64url(payload_bytes)
    
    signing_input = f"{header_b64}.{payload_b64}".encode('utf-8')
    signature = hmac.new(secret_key.encode('utf-8'), signing_input, hashlib.sha256).digest()
    sig_b64 = b64url(signature)
    
    return f"{header_b64}.{payload_b64}.{sig_b64}"

if __name__ == "__main__":
    uid = int(sys.argv[1]) if len(sys.argv) > 1 else 1
    token = generate_access_token(uid)
    print(token)
```

Быстрая генерация однострочником (автоматически читает ключ из `dev-local/.env`):

```bash
python -c "import hmac, hashlib, base64, json, time, re; secret=re.search(r'TOKENS_SECRET_KEY=[\"\\\']?(.*?)[\"\\\']?\s*$', open('dev-local/.env').read(), re.M).group(1); b64=lambda b: base64.urlsafe_b64encode(b).decode().rstrip('='); h=b64(json.dumps({'alg':'HS256','typ':'JWT'}, separators=(',',':')).encode()); now=int(time.time()); p=b64(json.dumps({'sub':'1','iat':now,'exp':now+86400}, separators=(',',':')).encode()); sig=b64(hmac.new(secret.encode(), f'{h}.{p}'.encode(), hashlib.sha256).digest()); print(f'{h}.{p}.{sig}')"
```

---

## 4. Подготовка тестовых данных для работы с проектами

Для проектов и связанных сущностей используются типизированные `NanoId` строгой длины:

* `ProjectId` — 8 символов (например, `proj0001`)
* `ProjectPartnerId` — 8 символов (например, `part0001`)
* `ProjectTagId`, `TagGroupId`, `CheckpointsId` — 16 символов (например, `tag0123456789abc`, `grp0123456789abc`, `chk0123456789abc`)

Инициализация базового учебного проекта в PostgreSQL:

```sql
-- Группы тегов и теги
INSERT INTO tag_groups (group_id, group_name) 
VALUES ('grp0123456789abc', 'General') 
ON CONFLICT DO NOTHING;

INSERT INTO tags (tag_id, tag_name, group_id) 
VALUES ('tag0123456789abc', 'Scala', 'grp0123456789abc') 
ON CONFLICT DO NOTHING;

-- Чекпоинты
INSERT INTO checkpoints (checkpoints_id) 
VALUES ('chk0123456789abc') 
ON CONFLICT DO NOTHING;

-- Партнеры
INSERT INTO project_partners (partner_id, name) 
VALUES ('part0001', 'Партнер ТПУ') 
ON CONFLICT DO NOTHING;

-- Сам проект
INSERT INTO projects (
  project_id, title, description, type_id, status_id, 
  checkpoint_id, owner_id, real_partner_id, primary_tag_id, 
  created_at, edited_at
) VALUES (
  'proj0001',
  'Тестовый учебный проект для проверки API',
  'Это подробное описание тестового учебного проекта, созданного специально для проверки работы нового патч-мерж API бэкенда.',
  1, -- 1 = Study
  1, -- 1 = Pending
  'chk0123456789abc',
  1, -- owner_id
  'part0001',
  'tag0123456789abc',
  NOW(), NOW()
) ON CONFLICT DO NOTHING;

-- Специфичные детали учебного проекта
INSERT INTO study_project_details (project_id, prerequisites, project_goal, key_functionality)
VALUES (
  'proj0001',
  'Базовые знания программирования',
  'Проверить работу API обновления проекта',
  ARRAY['Функционал 1', 'Функционал 2']
) ON CONFLICT DO NOTHING;
```

---

## 5. Примеры проверки эндпоинтов

### 5.1. Публичный эндпоинт (Public)

Проверка доступности сервера и маршрутизации без авторизации:

```bash
curl -i http://localhost:8080/api/sprints/current
```

**Ожидаемый ответ:**

```http
HTTP/1.1 200 OK
Content-Type: application/json

[]
```

---

### 5.2. Защищенный эндпоинт (Authed): получение профиля текущего пользователя

```bash
curl -i -b "accessToken=<ВАШ_ТОКЕН>" http://localhost:8080/api/users/me
```

**Ожидаемый ответ:**

```http
HTTP/1.1 200 OK
Content-Type: application/json

{
  "userId": 1,
  "email": "admin@tpu.ru",
  "capabilities": ["CanManageOwnProjects", "CanPromoteProject", ...],
  "roles": { "Admin": {}, "Mentor": {} },
  "meta": {
    "firstName": "Тест",
    "lastName": "Админ",
    "bio": "Тестовый профиль"
  }
}
```

---

### 5.3. Защищенный эндпоинт: частичное обновление проекта

Обновление **только заголовка** проекта (остальные поля не передаются и остаются нетронутыми):

```bash
curl -i -X PATCH http://localhost:8080/api/projects/proj0001 \
  -H "Content-Type: application/json" \
  -b "accessToken=<ВАШ_ТОКЕН>" \
  -d '{
    "type": "Study",
    "title": "Новый заголовок проекта через Patch API"
  }'
```

**Ожидаемый ответ:** `200 OK`. В объекте ответа и в PostgreSQL обновится только `title`, а описание, теги, чекпоинты и детали сохранят прежние значения.

---

## 6. Решение частых ошибок (Troubleshooting)

### Ошибка 1: `403 Forbidden` (`AUTHORIZATION_FAILED`)

* **Причина:**
  1. Не передан Cookie `accessToken` (или в curl использован флаг `-H "Authorization: Bearer ..."` вместо `-b "accessToken=..."`).
  2. Токен подписан другим секретом (не совпадающим с `TOKENS_SECRET_KEY` из `dev-local/.env`).
  3. Истёк срок годности токена (`exp`).
* **Решение:** Проверьте генерацию токена с правильным `TOKENS_SECRET_KEY` и передавайте его именно в cookie: `-b "accessToken=<token>"`.

---

### Ошибка 2: `422 Unprocessable Content` (`USER_NOT_FOUND`)

* **Причина:** Токен успешно расшифрован, но пользователя с данным ID (claim `sub`) нет в базе данных.
* **Решение:** Добавьте пользователя в таблицу `users` (см. Раздел 2).

> [!NOTE]
> В архитектуре проекта согласно соглашениям Tapir ошибка `AppError.NotFound` транслируется в HTTP-статус **422 Unprocessable Entity**, а не 404.

---

### Ошибка 3: `500 Internal Server Error` (`requirement failed: Invalid NanoId: ...`)

* **Причина:** В базу данных вручную вставлена запись, где ID не удовлетворяет ограничениям длины или алфавита `NanoId`.
* **Требования к длинам:**
  * `ProjectId`: **8** символов.
  * `ProjectPartnerId`: **8** символов.
  * `ProjectTagId`: **16** символов.
  * `TagGroupId`: **16** символов.
  * `CheckpointsId`: **16** символов.
* **Решение:** Используйте ровно 8 или 16 символов из разрешённого алфавита `[0-9a-zA-Z_-]`.

---

### Ошибка 4: `500 Internal Server Error` (`IllegalStateException: Project ... has no partner!`)

* **Причина:** При загрузке проекта Doobie пытается разрешить партнера. Если в таблице `projects` указан `real_partner_id`, но соответствующей записи нет в `project_partners`, маппинг выбрасывает исключение.
* **Решение:** Создайте партнера в таблице `project_partners` перед привязкой его к проекту:

  ```sql
  INSERT INTO project_partners (partner_id, name) VALUES ('part0001', 'Партнер ТПУ');
  ```

---

### Ошибка 5: `400 Bad Request` (`expected " got '\'`) при вызове через PowerShell

* **Причина:** PowerShell парсит экранированные кавычки `\"` внутри строки `-d "{...}"` нестандартным образом.
* **Решение:**
  1. Либо использовать синтаксис остановки парсинга `--%`:

     ```powershell
     curl.exe --% -i -X PATCH -H "Content-Type: application/json" -b "accessToken=..." -d "{\"type\":\"Study\"}" http://localhost:8080/api/...
     ```

  2. Либо сохранять JSON во временный файл и передавать через `-d @payload.json`.
  3. Либо отправлять запросы через Python-скрипт (`urllib.request` / `requests`) или HTTP-клиенты (Postman / Bruno / VSCode REST Client).

---

### Ошибка 6: `400 Bad Request` (`String length ... is not in range [100, 500]`)

* **Причина:** Валидаторы Tapir строго проверяют ограничения доменных типов `SafeString[Min, Max]`:
  * `title`: от 35 до 100 символов.
  * `description`: от 100 до 500 символов.
* **Решение:** Убедитесь, что передаваемый текст удовлетворяет ограничениям по длине.

---

### Ошибка 7: `403 Forbidden` (`FORBIDDEN_EDIT_FIELD: Mentors are not allowed to edit roles...`)

* **Причина:** В домене действует бизнес-правило: если у пользователя есть роль `Mentor`, но **нет** роли `Admin` или `Moderator`, ему запрещено редактировать роли, чекпоинты и теги проекта.
* **Решение:** Назначьте пользователю роль `Admin` (`role_id = 1`) в таблице `user_roles`.
