import html
import json
import sys
from pathlib import Path
from urllib.request import urlopen

def render(path):
    data = json.loads(path.read_text())
    spans = sorted(data['spans'], key=lambda s: s['startTime'])
    start = spans[0]['startTime']
    end = max(s['startTime']+s['duration'] for s in spans)
    scale = 100/max(1,end-start)
    lines = ['<!doctype html><meta charset="utf-8"><title>Jaeger</title>',
             '<style>body{font:17px Arial;margin:5%;color:#122e43}section{display:grid;grid-template-columns:30% auto 12%;gap:12px;margin:12px}div{background:#edf4f6}b{display:block;background:#00796f;height:24px;min-width:2px}</style>',
             '<h1>Jaeger · '+html.escape(data['traceID'])+'</h1>',
             f'<p>Время от начала запроса до конца последнего этапа, {(end-start)/1000:.2f} мс</p>']
    for span in spans:
        left = (span['startTime']-start)*scale
        width = span['duration']*scale
        label = html.escape(span['operationName'])
        lines.append(f'<section><span>{label}</span><div><b style="margin-left:{left}%;width:{width}%"></b></div><span>{span["duration"]/1000:.2f} мс</span></section>')
    path.with_suffix('.html').write_text('\n'.join(lines), encoding='utf-8')

def collect(directory, local):
    import csv
    with (directory / "parse.jtl").open(encoding="utf-8-sig") as file:
        start = min(int(r["timeStamp"]) for r in csv.DictReader(file)) * 1000
    url = 'http://127.0.0.1:16686/api/traces?service=review-parser&operation=parser.store&limit=1000&lookback=1h'
    with urlopen(url, timeout=30) as response:
        traces = json.load(response)['data'] or []
    links = {'parser.duration': 'http post /parse', 'parser.store': 'parser.duration',
             'parser.extract': 'parser.duration', 'parser.fetch': 'parser.extract',
             'http get': 'parser.fetch'}
    if local:
        links['GET /reviews.html'] = 'http get'
    valid = []
    for trace in traces:
        if min(s["startTime"] for s in trace["spans"]) < start:
            continue
        spans = {s['operationName']: s for s in trace['spans']}
        if local and not any(p['serviceName'] == 'review-fixture' for p in trace['processes'].values()):
            continue
        if all(child in spans and parent in spans and any(
                ref['spanID'] == spans[parent]['spanID'] for ref in spans[child]['references'])
                for child, parent in links.items()):
            valid.append(trace)
    if not valid:
        raise RuntimeError('В Jaeger нет связанных спанов')
    latest = max(valid, key=lambda t: min(s['startTime'] for s in t['spans']))
    path = directory / 'jaeger.json'
    path.write_text(json.dumps(latest, indent=2))
    render(path)
    print('http://127.0.0.1:16686/trace/' + latest['traceID'])


if __name__ == '__main__':
    render(Path(sys.argv[1]))
