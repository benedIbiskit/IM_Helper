"""Weekly GitHub Actions summary. Optional aggregate counters only, never raw events."""
import json
import os
from datetime import datetime, timedelta, timezone
from statistics import median
from urllib.request import Request, urlopen

repo = os.getenv("GITHUB_REPOSITORY", "benedIbiskit/IM_Helper")
since = (datetime.now(timezone.utc) - timedelta(days=7)).strftime("%Y-%m-%dT%H:%M:%SZ")


def runs():
    for page in range(1, 11):
        url = f"https://api.github.com/repos/{repo}/actions/runs?created=%3E%3D{since}&per_page=100&page={page}"
        headers = {}
        if os.getenv("GH_TOKEN"):
            headers["Authorization"] = "Bearer " + os.environ["GH_TOKEN"]
        with urlopen(Request(url, headers=headers), timeout=30) as response:
            data = json.load(response)
        if data["total_count"] > 1000:
            raise ValueError("Split the date range before generating this report")
        yield from data["workflow_runs"]
        if len(data["workflow_runs"]) < 100:
            break


def process(items):
    ci = [r["conclusion"] for r in items if r["name"] == "Android CI"
          and r["conclusion"] in ("success", "failure", "timed_out")]
    failures = len(ci) - ci.count("success")
    rate = f"{failures}/{len(ci)} ({failures / len(ci):.1%})" if ci else "нет данных"
    releases = [r for r in items if r["name"] == "Android CD" and r["conclusion"] == "success"]
    delays = [(datetime.fromisoformat(r["updated_at"]) -
               datetime.fromisoformat(r["head_commit"]["timestamp"])).total_seconds() / 60
              for r in releases if r.get("head_commit")]
    duration = f"{median(delays):.1f} мин" if delays else "нет данных"
    print("## Процесс за 7 дней")
    print("| Успешные выпуски APK | От коммита до конца CD, медиана | Ошибки CI |")
    print("|---:|---:|---:|")
    print(f"| {len(releases)} | {duration} | {rate} |")


def application(raw):
    print("\n## Приложение за 7 дней")
    if not raw:
        print("Нет выгрузки Sentry. Сведения о стабильности недоступны.")
        return
    data = json.loads(raw)
    total, crashed, opens = (data[key] for key in ("sessions", "crashed_sessions", "opens"))
    if any(type(n) is not int or n < 0 for n in (total, crashed, opens)) or crashed > total:
        raise ValueError("Invalid counters")
    stable = f"{1 - crashed / total:.2%}" if total else "нет данных"
    print("| Сессии | Сессии со сбоем | Без сбоев | Открытия приложения |")
    print("|---:|---:|---:|---:|")
    print(f"| {total} | {crashed} | {stable} | {opens} |")


if __name__ == "__main__":
    print(f"Период с {since} по момент запуска (UTC).\n")
    process(list(runs()))
    application(os.getenv("APP_WEEK_JSON"))
