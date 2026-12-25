import argparse
import csv
import json
import shutil
import subprocess
import time
from pathlib import Path
from urllib.request import urlopen

root = Path(__file__).resolve().parent
cli = argparse.ArgumentParser()
cli.add_argument("--export", action="store_true")
cli.add_argument("--demo", action="store_true")
cli.add_argument("--local", action="store_true")
cli.add_argument("--before", action="store_true")
cli.add_argument("--out", type=Path, default=root.parent / "target" / time.strftime("run-%Y%m%d-%H%M%S"))
cli.add_argument("--loops", type=int, default=100)
args = cli.parse_args()
port = 18672 if args.local else 8080
fixture = "http://127.0.0.1:18673/reviews.html" if args.local else "http://fixture/reviews.html"
api = f"http://127.0.0.1:{port}"
act = "http://127.0.0.1:" + ("18674" if args.local else "9091") + "/actuator"
out = args.out.resolve()
out.mkdir(parents=True, exist_ok=True)
jmeter = shutil.which("jmeter")
if not jmeter:
    raise RuntimeError("Добавьте каталог bin JMeter в PATH")


def read(url):
    with urlopen(url, timeout=60) as response:
        return response.read()


def get(url):
    return json.loads(read(url))


def run(name, loops, code, warm=False):
    label = "warmup" if warm else name
    jtl = out / (label + ".jtl")
    if jtl.exists():
        raise FileExistsError(jtl)
    command = [jmeter, "-n", "-t", str(root / (name + ".jmx")), "-l", str(jtl),
               "-j", str(out / (label + ".log")), f"-Jport={port}", f"-Jfixture={fixture}",
               f"-Jloops={loops}", "-Jjmeter.reportgenerator.overall_granularity=1000"]
    if args.demo:
        command.append("-Jdelay=" + str({"parse": 350, "answer": 50, "status": 80}[name]))
    if not warm:
        command.extend(["-e", "-o", str(out / name)])
    subprocess.run(command, check=True)
    with jtl.open(encoding="utf-8-sig") as file:
        rows = list(csv.DictReader(file))
    errors = sum(r["responseCode"] != code or r["success"] != "true" for r in rows)
    if len(rows) != loops * 8 or errors:
        raise RuntimeError(f"{jtl}: {len(rows)} запросов, {errors} ошибок")
    if warm:
        return
    stats = json.loads((out / name / "statistics.json").read_text(encoding="utf8"))[name]
    writer.writerow([name, len(rows), *[round(stats[key], 3) for key in
                     ("throughput", "meanResTime", "pct1ResTime", "pct2ResTime", "pct3ResTime", "errorPct")]])
    print(name, stats, flush=True)


if get(api + "/answer")["totalElements"] != 0:
    raise RuntimeError("Требуется пустая H2")
if not args.before and get(act + "/health")["status"] != "UP":
    raise RuntimeError("Actuator недоступен")
with (out / "summary.csv").open("w", newline="", encoding="utf-8-sig") as file:
    writer = csv.writer(file)
    writer.writerow(["Метод", "Запросы", "Запросов/с", "Среднее, мс", "p90, мс", "p95, мс", "p99, мс", "Ошибки, %"])
    run("parse", 10, "202")
    for _ in range(900):
        status = get(api + "/status")
        if status["totalReviewsSaved"] == 8000 and status["tasksInFlight"] == 0:
            break
        time.sleep(.1)
    else:
        raise TimeoutError(status)
    (out / "state.json").write_text(json.dumps(status, indent=2))
    answer = get(api + "/answer?sortBy=rating&direction=desc&source=html&minRating=4&size=20")
    if answer["totalElements"] != 3200 or len(answer["content"]) != 20 or any(
            row["rating"] != 5 for row in answer["content"]):
        raise RuntimeError("Ошибка выборки")
    run("answer", 10, "200", warm=True)
    run("answer", args.loops, "200")
    run("status", 50, "200")
if not args.before:
    for path in ["health", "info", "metrics", "metrics/http.server.requests",
                 "metrics/http.server.requests?tag=uri:/answer", "threaddump", "prometheus"]:
        (out / (path.replace("/", "-").split("?")[0] + ("-answer" if "?" in path else "") + ".txt")).write_bytes(read(act + "/" + path))
print(out)
if args.export and not args.before:
    from jaeger_trace import collect
    time.sleep(8)
    collect(out, args.local)
if args.export and not args.before and not args.local:
    png = read("http://127.0.0.1:3000/render/d/reviews/review-parser?orgId=1&from=now-3m&to=now&width=1600&height=1900&theme=light")
    if not png.startswith(b"\x89PNG"):
        raise RuntimeError("Проверьте Grafana Image Renderer")
    (out / "grafana.png").write_bytes(png)

