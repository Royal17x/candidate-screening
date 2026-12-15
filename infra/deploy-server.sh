#!/usr/bin/env bash
set -Eeuo pipefail

service=candidate-screening
root=/opt/candidate-screening
live="$root/server"
health=http://127.0.0.1:8080/health

if (( EUID != 0 || $# != 0 )); then
    echo 'Запустите установленный скрипт через sudo без аргументов.' >&2
    exit 1
fi

exec 9>/run/lock/candidate-screening-deploy.lock
flock -n 9

if [[ $(systemctl show "$service" -p WorkingDirectory --value) != "$live" ||
      ! -x "$live/bin/server" ]]; then
    echo 'Размещение службы отличается от ожидаемого.' >&2
    exit 1
fi

wait_for_health() {
    for attempt in {1..20}; do
        if [[ $(curl -fsS --max-time 2 "$health" 2>/dev/null || true) == OK ]]; then
            return 0
        fi
        sleep 1
    done
    return 1
}

if [[ $(curl -fsS --max-time 5 "$health" 2>/dev/null || true) != OK ]]; then
    echo 'Текущая версия не отвечает на /health. Обновление остановлено.' >&2
    exit 1
fi

stage=$(mktemp -d "$root/.deploy.XXXXXXXX")
backup="$root/server-before-$(date -u +%Y%m%dT%H%M%SZ)-${stage##*.}"
stopped=false
cleanup() {
    local status=$?
    trap - EXIT
    trap '' HUP INT TERM
    if (( status != 0 )) && [[ "$stopped" == true ]]; then
        if [[ -d "$backup" ]]; then
            systemctl stop "$service" || true
            if [[ -e "$live" ]] && ! mv -T -- "$live" "$stage/failed-server"; then
                echo "Сохранённая версия: $backup" >&2
                exit "$status"
            fi
            if ! mv -T -- "$backup" "$live"; then
                echo "Сохранённая версия: $backup" >&2
                exit "$status"
            fi
        fi
        if systemctl start "$service" && wait_for_health; then
            echo 'Предыдущая версия снова отвечает на /health.' >&2
        else
            echo 'После отката /health недоступен. Проверьте журнал службы.' >&2
        fi
    fi
    rm -rf -- "$stage"
    exit "$status"
}
trap cleanup EXIT
trap 'exit 143' HUP TERM
trap 'exit 130' INT

# Ограничение пакета до 256 МиБ защищает диск при оборванной или ошибочной передаче.
head -c 268435457 > "$stage/server.tar.gz"
if (( $(stat -c %s "$stage/server.tar.gz") > 268435456 )); then
    echo 'Размер пакета превышает 256 МиБ.' >&2
    exit 1
fi

# В пакете допускаются только обычные файлы и каталоги внутри server/.
tar -tzf "$stage/server.tar.gz" > "$stage/entries"
awk '$0 !~ /^server(\/[-a-zA-Z0-9_.+]+)*\/?$/ || $0 ~ /(^|\/)\.{1,2}(\/|$)/ { exit 1 }' "$stage/entries"
tar -tvzf "$stage/server.tar.gz" > "$stage/entry-types"
awk '$1 !~ /^[-d]/ { exit 1 }' "$stage/entry-types"
tar --no-same-owner --no-same-permissions -xzf "$stage/server.tar.gz" -C "$stage"
test -x "$stage/server/bin/server"
test -d "$stage/server/lib"

stopped=true
systemctl stop "$service"
mv -T -- "$live" "$backup"
mv -T -- "$stage/server" "$live"
systemctl start "$service"

if ! wait_for_health; then
    echo 'Новая версия не ответила на /health. Возвращаем прежнюю.' >&2
    exit 1
fi

echo 'Новая версия отвечает на /health.'
printf 'Предыдущая версия сохранена в %s\n' "$backup"
