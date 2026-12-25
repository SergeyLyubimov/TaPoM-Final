import argparse
import csv
import json
from pathlib import Path


def samples(directory, method):
    with (directory / (method + ".jtl")).open(encoding="utf-8-sig") as file:
        return list(csv.DictReader(file))


def pauses(directory):
    events = []
    for line in (directory / "gc.txt").read_text().splitlines():
        if " Pause " in line:
            timestamp = int(line.split("ms]")[0][1:])
            events.append((timestamp, "Pause Young" in line, float(line.split()[-1][:-2])))
    return events


def compare(before, after, out):
    out.mkdir(exist_ok=True, parents=True)
    with (out / "gc.csv").open("w", newline="", encoding="utf-8-sig") as gc, (
            out / "jmeter.csv").open("w", newline="", encoding="utf-8-sig") as http:
        timings = csv.writer(http)
        timings.writerow(["Версия", "Метод", "Запросы", "Запросов/с", "Среднее, мс",
                          "p90, мс", "p95, мс", "p99, мс", "Ошибки, %"])
        collections = csv.writer(gc)
        collections.writerow(["Версия", "Серия", "Начало", "Конец", "Длительность, мс",
                              "Молодые GC", "Пауз всего", "Сумма пауз, мс", "Максимум, мс", "Пауз/с"])
        for directory, label, name in [(before, "До", "before"), (after, "После", "after")]:
            events = pauses(directory)
            for method in ["parse", "answer", "status"]:
                rows = samples(directory, method)
                stats = json.loads((directory / method / "statistics.json").read_text(encoding="utf8"))[method]
                start = min(int(row["timeStamp"]) for row in rows)
                end = max(int(row["timeStamp"]) + int(row["elapsed"]) for row in rows)
                if len(rows) != stats["sampleCount"] or abs(len(rows) * 1000 / (end - start) - stats["throughput"]) > .01:
                    raise ValueError(f"JTL и отчёт расходятся: {directory} / {method}")
                timings.writerow([label, method, len(rows), *[round(stats[key], 3) for key in
                                  ("throughput", "meanResTime", "pct1ResTime", "pct2ResTime",
                                   "pct3ResTime", "errorPct")]])
                if method == "parse":
                    end = start + 5000
                selected = [(young, ms) for stamp, young, ms in events if start <= stamp <= end]
                times = [ms for _, ms in selected]
                collections.writerow([name, method, start, end, end - start, sum(y for y, _ in selected),
                                      len(times), round(sum(times), 3), max(times, default=0),
                                      round(len(times) * 1000 / (end - start), 2)])


if __name__ == "__main__":
    cli = argparse.ArgumentParser()
    cli.add_argument("before", type=Path)
    cli.add_argument("after", type=Path)
    cli.add_argument("out", type=Path)
    args = cli.parse_args()
    compare(args.before, args.after, args.out)
