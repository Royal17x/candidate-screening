# Обновление сервера через GitHub Actions

Рабочий VPS использует службу `candidate-screening` и каталог `/opt/candidate-screening/server`. Процесс запускается из `bin/server`. Скрипт обновления проверяет это расположение перед установкой.

## Обычное обновление

1. Слейте pull request в `main` и дождитесь зелёного запуска **Проверка проекта**. В конце серверной задачи GitHub сохранит пакет `server-<коммит>`.
2. В основном репозитории откройте **Actions → Обновление сервера → Run workflow**. Выберите `main`. Первый запуск сделайте без отметки `deploy`: workflow найдёт пакет текущего коммита и проверит его контрольную сумму.
3. Когда готов VPS, запустите тот же workflow с отметкой `deploy`. GitHub передаст пакет по SSH. Скрипт заменит файлы приложения, запустит службу и проверит локальный `/health`.

Если новая версия не запустилась, скрипт восстанавливает прежние файлы приложения и проверяет её запуск. После удачного обновления прежняя папка остаётся в `/opt/candidate-screening` под именем `server-before-…`. Откат приложения не откатывает PostgreSQL. Обновления со сменой схемы базы требуют резервной копии и совместимости миграции с предыдущей версией.

## Настроить один раз

На VPS создайте отдельного пользователя `candidate-deploy`. Установите [серверный скрипт](../infra/deploy-server.sh) в каталог, которым управляет root:

```sh
sudo install -o root -g root -m 0755 infra/deploy-server.sh /usr/local/sbin/deploy-candidate-screening
sudo visudo -f /etc/sudoers.d/candidate-screening-deploy
```

Запишите одну строку для запуска этого скрипта без аргументов:

```text
candidate-deploy ALL=(root) NOPASSWD: /usr/local/sbin/deploy-candidate-screening ""
```

Создайте отдельную пару ключей SSH для обновлений. В `authorized_keys` пользователя `candidate-deploy` добавьте публичный ключ с ограничением команды. Замените текст после `ssh-ed25519` содержимым своего публичного ключа:

```text
restrict,command="sudo -n /usr/local/sbin/deploy-candidate-screening" ssh-ed25519 AAAA…
```

В GitHub откройте **Settings → Environments → New environment** и создайте `production`. В разделе **Deployment branches and tags** разрешите `main`. В этом окружении задайте:

| Где | Имя | Значение |
| --- | --- | --- |
| Variables | `DEPLOY_HOST` | DNS-имя или IPv4 вашего VPS |
| Variables | `DEPLOY_USER` | `candidate-deploy` |
| Secrets | `DEPLOY_SSH_KEY` | Приватный ключ только для обновлений |
| Secrets | `DEPLOY_KNOWN_HOSTS` | Строка из `known_hosts` с подтверждённым ключом хоста VPS |

Сверьте отпечаток ключа хоста в доверенной консоли провайдера перед добавлением строки в `DEPLOY_KNOWN_HOSTS`. Пока эти значения отсутствуют, проверка пакета доступна, а задача установки остановится перед соединением с VPS.

Чтобы проверить сам вход после настройки или замены ключа, откройте **Actions → Проверка SSH к VPS → Run workflow** и выберите `main`. GitHub откроет SSH-соединение и сразу закроет его. Команда на сервере при этом не запускается.
